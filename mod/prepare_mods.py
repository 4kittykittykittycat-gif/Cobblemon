#!/usr/bin/env python3
"""prepare_mods.py <folder with the jars> <client.txt> <out>: the mods with Mojang's names, without the parts a browser doesn't need."""
import io, subprocess, sys, zipfile
from pathlib import Path
inp, client, out = Path(sys.argv[1]), sys.argv[2], Path(sys.argv[3]); here = Path(__file__).parent
tmp = out / "whole"; tmp.mkdir(parents=True, exist_ok=True)
# GraalJS (the browser runs JavaScript itself), kotlin-reflect (mod/types/kreflect stands in)
DROP = ("com/oracle/", "org/graalvm/", "com/ibm/icu/", "kotlin/reflect/jvm/", "kotlin/reflect/full/", "META-INF/services/", "META-INF/versions/", "com/cobblemon/mod/common/integration/jei/",
        "com/cobblemon/mod/fabric/compat/", "com/cobblemon/mod/common/battles/runner/graal/", "com/cobblemon/mod/common/battles/runner/socket/", "assets/cobblemon/showdown")
# parts of Fabric API that only mod authors use, or that replace how blocks are drawn
MODULES = ("fabric-data-generation-api", "fabric-gametest", "fabric-renderer-indigo", "fabric-crash-report-info")


def copy(data, keep):
    zi, b = zipfile.ZipFile(io.BytesIO(data)), io.BytesIO()
    with zipfile.ZipFile(b, "w", zipfile.ZIP_DEFLATED, compresslevel=1) as zo:
        for i in zi.infolist():
            if not i.is_dir() and keep(i.filename): zo.writestr(zipfile.ZipInfo(i.filename), zi.read(i), zipfile.ZIP_DEFLATED)
    return b.getvalue()


subprocess.run([sys.executable, "-I", here / "fabric_names.py", inp / "intermediary.jar", client, tmp, inp / "cobblemon.jar", inp / "fabric-api.jar"], check=True)
d = out / "mods"; d.mkdir(exist_ok=True)
(d / "cobblemon.jar").write_bytes(copy((tmp / "cobblemon.jar").read_bytes(), lambda n: not n.startswith(DROP)))
(d / "fabric-api.jar").write_bytes(copy((tmp / "fabric-api.jar").read_bytes(), lambda n: not any(m in n for m in MODULES)))
print("mods:", ", ".join(f"{f.name} {f.stat().st_size / 1e6:.1f} MB" for f in d.iterdir()))
