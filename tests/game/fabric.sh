#!/bin/bash
# The real thing: a Fabric server with Cobblemon, for the browser to join. fabric.sh <folder> [port]
set -euo pipefail
D=$1 P=${2:-25571}; J=${JAVA_HOME_17_X64:+$JAVA_HOME_17_X64/bin/}java; mkdir -p "$D/mods"
python3 mod/fetch.py cache/mod
cp cache/mod/cobblemon.jar cache/mod/fabric-api.jar "$D/mods/"
[ -f "$D/server.jar" ] || curl -fsSL -o "$D/server.jar" https://meta.fabricmc.net/v2/versions/loader/1.20.1/0.15.11/1.0.1/server/jar
cd "$D"; echo eula=true > eula.txt
printf 'online-mode=false\nserver-port=%s\nserver-ip=127.0.0.1\nlevel-type=minecraft\\:flat\nspawn-protection=0\nview-distance=5\ngamemode=creative\nlevel-seed=5\nspawn-monsters=false\nmax-tick-time=-1\n' "$P" > server.properties
rm -f in; mkfifo in; sleep 100000 > in &
cat in | "$J" -Xmx2g -jar server.jar nogui
