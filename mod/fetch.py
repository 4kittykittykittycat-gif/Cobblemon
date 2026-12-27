#!/usr/bin/env python3
"""fetch.py <folder>: Cobblemon, Fabric and the tools, from their official places, each checked."""
import hashlib, sys, time, urllib.request
from pathlib import Path
out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
BAKER = "https://raw.githubusercontent.com/4kittykittykittycat-gif/chromium-26.2-builds/ba97ec49571947f12d0600faa5d6da1029b1d166/fabric/"
FABRIC = "https://maven.fabricmc.net/net/fabricmc/"
FILES = {l.split()[1]: l.split()[0] for l in (Path(__file__).parent / "files.txt").read_text().splitlines() if l.strip()}
URLS = {
    "cobblemon.jar": "https://cdn.modrinth.com/data/MdwFAVRL/versions/EVozVxCq/Cobblemon-fabric-1.5.2%2B1.20.1.jar",
    "fabric-api.jar": FABRIC + "fabric-api/fabric-api/0.89.0+1.20.1/fabric-api-0.89.0+1.20.1.jar",
    "intermediary.jar": FABRIC + "intermediary/1.20.1/intermediary-1.20.1-v2.jar",
    "baker.jar": BAKER + "baker/chromium-fabric-baker.jar",
    **{n: BAKER + "lib/" + n for n in ("asm-9.10.1.jar", "asm-analysis-9.10.1.jar", "asm-commons-9.10.1.jar", "asm-tree-9.10.1.jar", "asm-util-9.10.1.jar", "failureaccess-1.0.3.jar",
                                       "gson-2.13.2.jar", "guava-33.6.0-jre.jar", "mixinextras-fabric-0.5.5.jar", "sponge-mixin-0.17.4+mixin.0.8.7.jar")},
}
for name, url in URLS.items():
    f = out / name
    for i in range(5):
        if f.exists() and hashlib.sha256(f.read_bytes()).hexdigest() == FILES[name]:
            break
        try:
            f.write_bytes(urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "cobblemon-browser-port"}), timeout=180).read())
        except OSError as e:
            print(name, e); time.sleep(10 * (i + 1))
    else:
        sys.exit(f"{name}: not the file this was made for")
print(len(URLS), "files checked")
