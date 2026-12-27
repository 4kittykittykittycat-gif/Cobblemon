#!/usr/bin/env python3
"""Fabric mods use numbers for the game's names (class_310, method_1551, field_1724). Give them Mojang's names, also in
mixin refmaps, access wideners and nested jars. The numbers are unique, so their text is enough.
Usage: fabric_names.py <intermediary.jar> <client.txt> <out dir> <mod.jar>..."""
import io, json, re, struct, sys, zipfile
from pathlib import Path


def table(inter, proguard):
    cls, member, byname = {}, {}, {}
    prim = {"void": "V", "int": "I", "long": "J", "float": "F", "double": "D", "boolean": "Z", "byte": "B", "char": "C", "short": "S"}
    lines = Path(proguard).read_text().splitlines()
    for l in lines:
        if l[:1] not in " #" and l:
            n, o = l[:-1].split(" -> "); cls[o.replace(".", "/")] = n.replace(".", "/"); byname[n] = o.replace(".", "/")

    def d(t):
        a = t.count("[]"); t = t.replace("[]", "")
        return "[" * a + (prim.get(t) or "L" + byname.get(t, t.replace(".", "/")) + ";")
    cur = None
    for l in lines:
        if not l or l[0] == "#": continue
        if l[0] != " ": cur = l[:-1].split(" -> ")[1].replace(".", "/"); continue
        left, o = l.strip().split(" -> "); t, n = left.split(":")[-1].split(" ", 1) if ":" in left else left.split(" ", 1)
        if "(" in n:
            n, a = n[:-1].split("("); member[cur, o, "(" + "".join(d(x) for x in a.split(",") if x) + ")" + d(t)] = n
        else: member[cur, o, d(t)] = n
    classes, members, clash = {}, {}, {}
    text = zipfile.ZipFile(inter).read("mappings/mappings.tiny").decode().splitlines(); cur = None
    if text[0].split("\t")[:5] != ["tiny", "2", "0", "official", "intermediary"]: sys.exit("not the mapping file this expects: " + text[0])
    for l in text[1:]:
        p = l.split("\t")
        if p[0] == "c": cur = p[1]; classes[p[2]] = cls.get(p[1], p[1])
        elif len(p) == 5 and p[1] in ("m", "f"):
            n = member.get((cur, p[3], p[2])); i = p[4]
            if n is None or not re.match(r"(method|field|comp)_\d+$", i): continue
            if members.setdefault(i, n) != n: clash.setdefault(i, {members[i]}).add(n)
    return classes, members, clash


# numbers that Fabric uses twice: the meaning that mods use
TWICE = {"method_14452": "getPositions"}
WORD = re.compile(r"(?:net([/.])minecraft|com([/.])mojang)[/.](?:[A-Za-z0-9_/.]+\$)*class_\d+(?:\$class_\d+)*|\b(?:method|field|comp)_\d+(?!\d)")


class Names:
    def __init__(self, classes, members): self.c, self.m, self.miss = classes, members, set()

    def text(self, s):
        def f(m):
            t = m[0]
            dot = m[1] or m[2]
            if dot:
                r = self.c.get(t.replace(".", "/"))
                if r is None: self.miss.add(t); return t
                return r.replace("/", dot)
            r = self.m.get(t)
            if r is None: self.miss.add(t); return t
            return r
        return WORD.sub(f, s)

    def klass(self, data):
        count, = struct.unpack_from(">H", data, 8); out, p, i = [data[:10]], 10, 1
        while i < count:
            tag = data[p]
            if tag == 1:
                n, = struct.unpack_from(">H", data, p + 1); end = p + 3 + n; t = data[p + 3:end]
                if b"class_" in t or b"method_" in t or b"field_" in t or b"comp_" in t:
                    t = self.text(t.decode("utf-8", "surrogateescape")).encode("utf-8", "surrogateescape")
                    m = re.fullmatch(rb"class_\d+", t)
                    if m and t.decode() in SHORT: t = SHORT[t.decode()].encode()
                out.append(b"\x01" + struct.pack(">H", len(t)) + t)
            else:
                end = p + {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5, 15: 4, 16: 3, 17: 5, 18: 5, 19: 3, 20: 3}[tag]; out.append(data[p:end])
            p = end; i += 2 if tag in (5, 6) else 1
        return b"".join(out) + data[p:]


SHORT = {}
# support for mods that aren't in the build (Adorn, JEI, LambDynamicLights)
WITHOUT = {"mixins.cobblemon-common.json": ("invoker.AdornRegisterInvoker",), "fabric.mod.json": ("jei_mod_plugin", "dynamiclights", "fabric-gametest", "fabric-datagen")}
MODULES = ("fabric-data-generation-api", "fabric-gametest", "fabric-renderer-indigo", "fabric-crash-report-info")  # as in prepare_mods.py


def without(b, names):
    d = json.loads(b)
    for k in ("mixins", "client"):
        if isinstance(d.get(k), list): d[k] = [x for x in d[k] if x not in names]
    if isinstance(d.get("jars"), list): d["jars"] = [x for x in d["jars"] if not any(m in x["file"] for m in MODULES)]
    if isinstance(d.get("entrypoints"), dict): d["entrypoints"] = {k: v for k, v in d["entrypoints"].items() if k not in names}
    return json.dumps(d, indent=1).encode()



def jar(names, data, out, name, report):
    zi = zipfile.ZipFile(io.BytesIO(data)); buf = io.BytesIO(); n = 0
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED, compresslevel=1) as zo:
        for i in zi.infolist():
            if i.is_dir(): continue
            b = zi.read(i)
            if i.filename.endswith(".class"): b = names.klass(b); n += 1
            elif i.filename.endswith(".jar"): b = jar(names, b, None, i.filename, report)
            elif i.filename.endswith((".accesswidener", ".json")) and (b"class_" in b or b"method_" in b or b"intermediary" in b):
                b = names.text(b.decode()).encode()
                if i.filename.endswith(".accesswidener"): b = b.replace(b"intermediary", b"named", 1)
            if i.filename in WITHOUT: b = without(b, WITHOUT[i.filename])
            zo.writestr(zipfile.ZipInfo(i.filename), b, zipfile.ZIP_DEFLATED)
    report.append((name, n))
    if out: (Path(out) / name).write_bytes(buf.getvalue())
    return buf.getvalue()


if __name__ == "__main__":
    c, m, clash = table(sys.argv[1], sys.argv[2]); m.update(TWICE); names = Names(c, m)
    for k, v in c.items():
        s = k.rsplit("/", 1)[-1].split("$")[-1]
        SHORT[s] = v.rsplit("/", 1)[-1].split("$")[-1]
    out = Path(sys.argv[3]); out.mkdir(parents=True, exist_ok=True); rep = []
    for j in sys.argv[4:]: jar(names, Path(j).read_bytes(), out, Path(j).name, rep)
    print(len(c), "classes,", len(m), "members,", len(clash), "with two names", list(clash.items())[:5])
    print(sum(x[1] for x in rep), "mod classes in", len(rep), "jars; not found:", len(names.miss), sorted(names.miss)[:20])
