#!/usr/bin/env python3
"""assets.py <downloads> <the converted mods> <output of make_assets.py>: the mods' files, each mod in a folder of its own
("mod-cobblemon/assets/..", read by mod/late's ModNioResourcePack), and the Showdown script.

Sounds go to the sounds file and get packed smaller. JSON loses its spaces (33 MB of models and animations).
"""
import io, json, os, shutil, subprocess, sys, tempfile, zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
down, mods, out = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3]); here = Path(__file__).resolve().parent
ffmpeg = shutil.which("ffmpeg")


class Twice(Exception):
    pass


def pairs(p):
    d = dict(p)
    if len(d) != len(p): raise Twice
    return d


def smaller(name, d):
    if name.endswith(".ogg") and ffmpeg:
        r = subprocess.run([ffmpeg, "-v", "error", "-f", "ogg", "-i", "-", "-map", "0:a:0", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "0", "-f", "ogg", "-"], input=d, capture_output=True)
        return r.stdout if r.returncode == 0 and 0 < len(r.stdout) < len(d) else d
    if name.endswith((".json", ".mcmeta")):
        try:  # numbers stay as they are written
            class Num(float):
                pass
            t = json.dumps(json.loads(d.decode("utf-8"), object_pairs_hook=pairs, parse_float=lambda x: "\0" + x + "\0"), separators=(",", ":"), ensure_ascii=False)
            t = t.replace('"\\u0000', "").replace('\\u0000"', "").encode()
            return t if len(t) < len(d) else d
        except (ValueError, Twice):
            return d
    return d


def put(mod, z):
    todo = [i for i in z.infolist() if not i.is_dir() and (i.filename.startswith(("assets/", "data/")) or i.filename == "pack.mcmeta" or i.filename.startswith("resourcepacks/") and "adorn" not in i.filename)
            and not i.filename.endswith((".bbmodel", ".psd", ".md", ".txt", ".DS_Store"))]
    data = [(i.filename, z.read(i)) for i in todo]
    with ThreadPoolExecutor(os.cpu_count()) as pool: done = list(pool.map(lambda x: smaller(*x), data))
    for (f, _), d in zip(data, done):
        t = out / ("sounds" if f.endswith(".ogg") else "assets") / f"mod-{mod}" / f
        t.parent.mkdir(parents=True, exist_ok=True); t.write_bytes(d)
    if todo: print(f"{mod}: {len(todo)} files, {sum(len(d) for _, d in data) / 1e6:.1f} MB to {sum(map(len, done)) / 1e6:.1f} MB")
    return len(todo)


if not put("cobblemon", zipfile.ZipFile(mods / "cobblemon.jar")): sys.exit("no files for cobblemon")
api = zipfile.ZipFile(mods / "fabric-api.jar"); put("fabric-api", api)
for n in api.namelist():
    if n.endswith(".jar"):
        z = zipfile.ZipFile(io.BytesIO(api.read(n))); put(json.loads(z.read("fabric.mod.json"))["id"], z)
with tempfile.TemporaryDirectory() as t:
    jar = zipfile.ZipFile(down / "cobblemon.jar"); zipfile.ZipFile(io.BytesIO(jar.read("assets/cobblemon/showdown.zip"))).extractall(t)
    env = {**os.environ, "NODE_PATH": str(here / "showdown/node_modules")}
    if not (here / "showdown/node_modules/esbuild").exists(): subprocess.run(["npm", "install", "--silent", "--no-audit", "--no-fund", "--prefix", here / "showdown", "esbuild@0.25.0"], check=True)
    subprocess.run(["node", here / "showdown/bundle.js", t, out / "assets/mod-cobblemon/showdown.js", here / "showdown/keep.txt"], check=True, env=env)
