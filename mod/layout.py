#!/usr/bin/env python3
"""layout.py <baked.jar> <our EntityDataLayout.java> <out.java>: the mod adds entities with synced values of their own.
Writes the table of how many each class has from the real classes. Kotlin defines them in the class or in its Companion."""
import collections, re, subprocess, sys, zipfile
from pathlib import Path
z = zipfile.ZipFile(sys.argv[1]); c = [n[:-6] for n in z.namelist() if n.endswith(".class") and b"defineId" in z.read(n) and b"SynchedEntityData" in z.read(n)]
n = collections.Counter()
for k in c:
    t = subprocess.run(["javap", "-c", "-p", "-constants", "-cp", sys.argv[1], k.replace("/", ".")], capture_output=True, text=True).stdout
    prev = ""
    for l in t.splitlines():
        m = re.search(r"// class (\S+)$", l)
        if m and "ldc" in l: prev = m[1].strip('"')
        if re.search(r"SynchedEntityData\.defineId:", l): n[prev.replace("/", ".")] += 1
s = Path(sys.argv[2]).read_text(); i = s.index("\tstatic {\n") + len("\tstatic {\n"); e = s.index("\t}\n", i); o = Path(sys.argv[3]); o.parent.mkdir(parents=True, exist_ok=True)
o.write_text(s[:i] + "".join(f'\t\tCOUNTS.put("{k}", {v});\n' for k, v in sorted(n.items()) if v and k) + s[e:]); print("synced values of", len(n), "entity classes")
