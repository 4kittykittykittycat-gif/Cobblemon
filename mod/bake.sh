#!/bin/bash
# bake.sh <program.txt> <cache> <work>: puts Cobblemon and Fabric into our compiled game, before TeaVM turns it into browser code.
# program.txt is the list of jars that TeaVM gets. The game's jars in it become one jar with the mods in it.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); P=$(realpath "$1"); C=$(realpath "$2"); mkdir -p "$3"; W=$(realpath "$3"); cd "$W"
run() { "$@" 2>&1 | { grep -vE '^Picked up|^Note:' || true; }; return "${PIPESTATUS[0]}"; }
python3 -I "$R/mod/fetch.py" "$C/mod"
I=$C/mod; ASM=$(ls "$I"/asm*.jar | paste -sd:); TOOLS=$ASM:$(ls "$I"/{failureaccess,gson,guava,mixinextras,sponge}*.jar | paste -sd:)
cmp -s "$R/mod/fabric_names.py" names.py && cmp -s "$R/mod/prepare_mods.py" prep.py || { rm -rf mods whole; cp "$R/mod/fabric_names.py" names.py; cp "$R/mod/prepare_mods.py" prep.py; }
[ -f mods/cobblemon.jar ] || python3 -I "$R/mod/prepare_mods.py" "$I" "$C/dl/client.txt" "$W"
rm -rf tool baker rt late woven; mkdir -p tool baker rt late woven
unzip -qo "$I/baker.jar" 'META-INF/*' 'chromium/*' 'chromium-bundled/*' -d baker # not the class of 26.2's game
run javac -nowarn -cp "$ASM" -d tool "$R"/mod/{Captured,FabricRules}.java "$R/mod/types/KeepTypes.java"
run java -cp "tool:$ASM" FabricRules "$I"/sponge-mixin-*.jar tool

grep -E '/game/(build/libs/|libs/client-base)' "$P" > game.txt; grep -vE '/game/(build/libs/|libs/client-base)|/gson-[0-9]|/teavm-' "$P" > libs.txt; GSON=$(grep -m1 '/gson-[0-9]' "$P")
python3 -I - <<'E2'
import zipfile
seen = set()
with zipfile.ZipFile("game0.jar", "w", zipfile.ZIP_DEFLATED, compresslevel=1) as o:
    for j in sorted(open("game.txt").read().split(), key=lambda x: "client-base" in x):  # our classes win
        z = zipfile.ZipFile(j)
        for i in z.namelist():
            if i.endswith(".class") and i not in seen: seen.add(i); o.writestr(zipfile.ZipInfo(i), z.read(i))
print(len(seen), "classes in the game")
E2
run java -cp "tool:$ASM" Captured game0.jar "$C/client-mapped.jar" game.jar
L=(); while read -r j; do case $j in *.jar) L+=(--lib "$j");; esac; done < libs.txt; L+=(--lib "$GSON")
# Baker.<init> has its own list of mods that can't be switched off, mod/late's ModGate keeps all on
java -Xmx5g -cp "tool:baker:$TOOLS" chromium.fabric.Baker --game game.jar --out baked.jar --report report.txt --mods mods "${L[@]}" --runtime "$I"/mixinextras-*.jar --runtime "$I"/sponge-mixin-*.jar > bake.log 2>&1 || { tail -30 bake.log; exit 1; }
grep -E '^Injections' report.txt; python3 -I "$R/mod/check_bake.py" report.txt baked.jar

LIBS=$(paste -sd: libs.txt):$(grep '/teavm-' "$P" | paste -sd:)
run javac -nowarn -proc:none --release 17 -cp "$GSON" -d rt "$R"/mod/types/rt/cobble/rt/*.java "$R"/mod/types/stub/cobble/rt/*.java; rm -f rt/cobble/rt/GenericTable.class
python3 -I "$R/mod/layout.py" baked.jar "$(ls "$R"/versions/1.20.{1,4}/overlay/net/minecraft/network/syncher/EntityDataLayout.java 2>/dev/null | head -1)" gen/net/minecraft/network/syncher/EntityDataLayout.java
run javac -nowarn -proc:none --release 17 -cp "rt:baked.jar:$GSON:$LIBS" -d late $(find "$R/mod/late" gen -name '*.java')
python3 -I - "$GSON" <<'E3'
import sys, zipfile
from pathlib import Path
b, g = zipfile.ZipFile("baked.jar"), zipfile.ZipFile(sys.argv[1]); late = {p.relative_to("late").as_posix() for p in Path("late").rglob("*.class")}
with zipfile.ZipFile("toweave.jar", "w", zipfile.ZIP_DEFLATED, compresslevel=1) as o:
    for i in b.namelist():
        if i.startswith(("com/cobblemon/", "com/bedrockk/")) and i not in late: o.writestr(zipfile.ZipInfo(i), b.read(i))
    for i in late:
        if i.startswith("com/cobblemon/"): o.write(Path("late") / i, i)
    for i in g.namelist():
        if i.endswith(".class") and "module-info" not in i: o.writestr(zipfile.ZipInfo(i), g.read(i))
E3
run java -Xmx3g -cp "tool:$ASM" KeepTypes woven com/google/gson/annotations/,com/cobblemon/ toweave.jar
python3 -I - "$R" <<'E4'
import sys, zipfile
from pathlib import Path
seen = set()
with zipfile.ZipFile("final.jar", "w", zipfile.ZIP_DEFLATED, compresslevel=1) as o:
    for d in ("woven", "late", "rt", sys.argv[1] + "/mod/types/bin/kreflect"):
        for p in sorted(Path(d).rglob("*.class")):
            n = p.relative_to(d).as_posix()
            if n not in seen: seen.add(n); o.write(p, n)
    o.write("woven/cobble-reflected.txt", "cobble-reflected.txt")
    z = zipfile.ZipFile("baked.jar")
    for i in z.namelist():
        if i.endswith(".class") and i not in seen: seen.add(i); o.writestr(zipfile.ZipInfo(i), z.read(i))
print(len(seen), "classes with the mods")
E4
python3 -I - "$P" "$W/final.jar" <<'E5'
import re, sys
l = open(sys.argv[1]).read().split("\n"); out = []; put = False
for j in l:
    if re.search(r"/game/(build/libs/|libs/client-base)|/gson-[0-9]", j):
        if not put: out.append(sys.argv[2]); put = True
    elif j.strip(): out.append(j)
open(sys.argv[1], "w").write("\n".join(out))
E5
