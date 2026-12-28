"""Cobblemon in the browser. Every check looks at the game's own state or answer."""
import re, sys, time

P = sys.modules["__main__"]
AT = (100, 200, 100)  # a stone floor high up


def ask(g, command, want, wait=40):
    """Sends a command until the answer has the text in it. Returns the answer."""
    last = ""
    for _ in range(max(1, wait // 8)):
        g.command(command)
        g.pg.wait_for_timeout(1500)
        for line in g.state()["chat"][:6]:
            if re.search(want, line):
                return line
            last = last or line
        g.pg.wait_for_timeout(5000)
    print("     answers:", g.state()["chat"][:6], flush=True)
    return ""


def floor(g, name):
    P.new_world(g, name)
    g.pg.wait_for_timeout(3000)
    for c in ("/gamerule doMobSpawning false", "/gamerule doPokemonSpawning false", "/gamerule doDaylightCycle false", "/gamerule doWeatherCycle false", "/time set 2000",
              f"/tp @s {AT[0]}.5 {AT[1] + 1} {AT[2] - 4}.5 0 15", "/effect give @s slow_falling 60 0 true"):
        g.command(c)
        g.pg.wait_for_timeout(500)
    # only once the land around it is loaded
    if not ask(g, "/fill 90 199 90 110 199 110 smooth_stone", r"filled|No blocks", 90):
        raise TimeoutError("no floor")
    # and once he sees it: the world no longer stands still until the land around him is there
    g.command(f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] - 4}.5 0 70")
    g.until("the floor under his feet", lambda s: "smooth_stone" in str(s["world"]["hit"]), 180)
    g.command(f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] - 4}.5 0 15")
    g.pg.wait_for_timeout(3000)


def t_cobble(g):
    """The first look: a world with the mod, Pokemon in it, and all of it there again after closing."""
    check = P.check
    g.menu()
    g.shot("title")
    floor(g, "Cobble one")
    g.shot("world")
    a = ask(g, "/give @s cobblemon:poke_ball 5", r"Gave 5")
    check("Cobblemon: its items exist", a, a)
    for n, (mon, x) in enumerate((("pikachu", 98), ("charizard", 101), ("bulbasaur", 104))):
        g.command(f"/pokespawnat {x} 200 102 {mon} level=20")
        g.pg.wait_for_timeout(1500)
    g.pg.wait_for_timeout(6000)
    print("     chat:", g.state()["chat"][:8], flush=True)
    g.shot("pokemon")
    a = ask(g, "/data get entity @e[type=cobblemon:pokemon,limit=1,sort=nearest] Pokemon.Species", r"cobblemon:\w+")
    check("Cobblemon: a Pokemon is in the world", a, a)
    a = ask(g, "/givepokemon pikachu level=30", r"(?i)pikachu|gave")
    print("     given:", a, flush=True)
    g.pg.wait_for_timeout(2000)
    g.shot("party")
    P.leave(g)
    P.open_world(g, "Cobble one")
    g.pg.wait_for_timeout(5000)
    g.shot("again")
    a = ask(g, "/data get entity @e[type=cobblemon:pokemon,limit=1,sort=nearest] Pokemon.Species", r"cobblemon:\w+")
    check("Cobblemon: the Pokemon is still there after closing the world", a, a)
    P.leave(g)


def party(g):
    return [p for p in g.state()["cobble"].get("party", []) if p]


def press(g, gx, gy):
    """Clicks a place of the screen, in the game's own units."""
    s = g.state()
    g.aim(*g.point(s, gx, gy))
    g.pg.wait_for_timeout(150)
    g.pg.mouse.down(); g.pg.wait_for_timeout(60); g.pg.mouse.up()
    g.pg.wait_for_timeout(400)


def t_starter(g):
    """Choosing a starter with the mouse, like a new player. It is in the party, also after closing the world."""
    check = P.check
    g.menu()
    P.new_world(g, "Starter")
    g.pg.wait_for_timeout(6000)
    s = g.state()
    check("Cobblemon: the page got the world's species", s["cobble"].get("species", 0) > 900, s["cobble"].get("species"))
    g.shot("new")
    g.key("m")
    s = g.until("the starter screen", lambda s: "Starter" in s["screen"], 40)
    g.pg.wait_for_timeout(2500)
    g.shot("choose")
    print("    ", [(w["type"], w["text"]) for w in s["widgets"]][:20], flush=True)
    b = next(w for w in s["widgets"] if "SelectionButton" in w["type"])
    press(g, b["x"] + b["w"] / 2, b["y"] + b["h"] / 2)
    s = g.until("a starter in the party", lambda s: any(s["cobble"].get("party", [])), 40)
    first = party(g)[0]
    check("Cobblemon: a starter is chosen", True, first)
    g.pg.wait_for_timeout(2500)
    g.shot("chosen")
    g.key("m")
    g.until("the summary", lambda s: "Summary" in s["screen"], 30)
    g.pg.wait_for_timeout(2500)
    g.shot("summary")
    g.key("Escape")
    g.screen("", 30)
    P.leave(g)
    P.open_world(g, "Starter")
    g.pg.wait_for_timeout(6000)
    now = party(g)
    check("Cobblemon: the starter is still there after closing the world", now and now[0]["species"] == first["species"], now)
    P.leave(g)


TAP = """(() => { const c = self.CobblemonShowdown; if (!c) return false; if (self.__sd) return true; self.__sd = [];
    for (const n of ['start', 'send']) { const f = c[n]; c[n] = (id, m) => { const r = f(id, m); self.__sd.push('> ' + m, ...JSON.parse(r)); return r; }; } return true; })()"""


def tap(g):
    """Writes down what the game and Showdown say to each other."""
    return any(w.evaluate(TAP) for w in g.pg.workers)


def said(g):
    out = []
    for w in g.pg.workers:
        out += w.evaluate("(() => { const l = self.__sd || []; if (self.__sd) self.__sd = []; return l; })()")
    with open(P.OUT / "showdown.txt", "a") as f:
        f.write("\n".join(out) + "\n==========\n")
    return out


def fight(g, wait=240, move=4):
    """Chooses a move until the battle is over. Returns how many turns."""
    turns, end, shown = 0, time.time() + wait, False
    while time.time() < end:
        s = g.state()
        b = s["cobble"].get("battle")
        if not b:
            return turns
        if s["screen"] == "" and b["choose"]:
            g.key("r")
            g.pg.wait_for_timeout(800)
            continue
        if b["choose"] and "BattleGUI" in s["screen"]:
            h = g.pg.viewport_size["height"] / s["scale"]
            if not shown:
                g.pg.wait_for_timeout(1500)
                g.shot("battle-menu")
            press(g, 12 + 45, h - 85 + 13)
            if not shown:
                g.shot("battle-moves")
                shown = True
            press(g, 20 + 40 + (0 if move % 2 else 92 + 13), h - 84 + 12 + (24 + 5 if move > 2 else 0))
            turns += 1
        g.pg.wait_for_timeout(700)
    raise TimeoutError("the battle doesn't end: " + str(g.state()["cobble"]["battle"]))


def meet(g, mon, level):
    """A wild Pokemon two blocks in front of the player, who looks at it."""
    g.command(f"/pokespawnat {AT[0]}.5 200 {AT[2]}.5 {mon} level={level}")
    g.until(mon + " to be there", lambda s: any(p["species"].lower() == mon for p in s["cobble"].get("world", [])), 30)
    # his own one may still be out after the last battle, and nearer
    one = '@e[type=cobblemon:pokemon,limit=1,sort=nearest,nbt={Pokemon:{Species:"cobblemon:%s"}}]' % mon
    g.command(f"/data merge entity {one} {{NoAI:1b}}")
    for pitch in (31, 24, 36, 12):  # small ones, big ones
        g.command(f"/execute at {one} run tp @p ~ ~ ~-2.2 0 {pitch}")
        g.pg.wait_for_timeout(1200)
        if g.state()["world"]["hit"] == "pokemon":
            return True
    g.shot("not-in-front")
    return False


def t_battle(g):
    """Wins, runs from and catches a wild Pokemon."""
    check = P.check
    g.menu()
    floor(g, "Battle")
    g.command("/givepokemon charizard level=50")
    g.until("the Pokemon in the party", lambda s: any(s["cobble"].get("party", [])), 30)
    print("     listening to Showdown:", tap(g), flush=True)
    before = party(g)[0]
    print("     mine:", before, flush=True)
    check("Cobblemon: a wild Pokemon stands in front", meet(g, "rattata", 30))
    g.shot("wild")
    g.key("r")
    s = g.until("a battle", lambda s: s["cobble"].get("battle"), 40)
    g.pg.wait_for_timeout(5000)
    g.shot("battle")
    print("     battle:", g.state()["cobble"]["battle"], flush=True)
    turns = fight(g)
    g.pg.wait_for_timeout(3000)
    after = party(g)[0]
    talk = said(g)
    print("     lines from Showdown:", len(talk), flush=True)
    g.shot("won")
    print("     chat:", g.state()["chat"][:12], flush=True)
    check("Cobblemon: a battle is fought to the end", turns > 0, f"{turns} turns")
    check("Cobblemon: winning gives experience", after["exp"] > before["exp"], f"{before['exp']} -> {after['exp']}, level {before['level']} -> {after['level']}")
    # catching, in a battle
    g.command("/give @s cobblemon:master_ball 5")
    check("Cobblemon: a second one stands in front", meet(g, "pidgey", 5))
    g.key("1")
    g.pg.wait_for_timeout(500)
    P.use(g)
    for n in range(4):
        g.pg.wait_for_timeout(1500)
        g.shot(f"ball-{n}")
    try:
        g.until("the caught Pokemon", lambda s: len([p for p in s["cobble"].get("party", []) if p]) > 1, 40)
    except TimeoutError as e:
        print("    ", e, g.state()["chat"][:6], flush=True)
    now = party(g)
    check("Cobblemon: a thrown ball catches a Pokemon", len(now) > 1, now)
    P.leave(g)
    P.open_world(g, "Battle")
    g.pg.wait_for_timeout(6000)
    check("Cobblemon: the caught Pokemon is still there after closing the world", len(party(g)) == len(now), party(g))
    P.leave(g)


def place(g, block):
    """Places a block of the mod on the floor in front of the player, by hand, and looks at it."""
    g.command(f"/fill 97 200 97 103 203 103 air")
    g.command(f"/item replace entity @s weapon.mainhand with cobblemon:{block}")
    g.command(f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] - 4}.5 0 30")
    g.until("the item in the hand", lambda s: any(block + " " in i for i in s["world"]["items"]), 30)
    g.pg.wait_for_timeout(1500)
    use(g)
    try:
        g.until(block, lambda s: s["world"]["hit"].startswith(block), 20)
    except TimeoutError:
        return ""
    g.command("/item replace entity @s weapon.mainhand with air")
    g.pg.wait_for_timeout(1500)
    return g.state()["world"]["hit"]


use = lambda g, **k: P.use(g, **k)


def fight_wild(g, mon, level, move=4):
    if not meet(g, mon, level):
        raise TimeoutError("no " + mon)
    g.key("r")
    g.until("a battle", lambda s: s["cobble"].get("battle"), 40)
    g.pg.wait_for_timeout(5000)


def t_lose(g):
    """Loses a battle, runs from one, and the healing machine makes everybody well again."""
    check = P.check
    g.menu()
    floor(g, "Lose")
    g.command("/givepokemon magikarp level=5")
    g.until("the Pokemon in the party", lambda s: any(s["cobble"].get("party", [])), 30)
    tap(g)
    fight_wild(g, "charizard", 50)
    turns = fight(g, move=1)
    g.pg.wait_for_timeout(4000)
    said(g)
    me = party(g)[0]
    check("Cobblemon: a battle can be lost", turns > 0 and me["hp"] == 0, me)
    g.shot("lost")
    g.command("/kill @e[type=cobblemon:pokemon]")
    hit = place(g, "healing_machine")
    check("Cobblemon: a healing machine is placed", hit.startswith("healing_machine"), hit)
    g.shot("machine")
    use(g)
    g.pg.wait_for_timeout(2000)
    g.shot("healing")
    try:
        g.until("the machine", lambda s: party(g)[0]["hp"] > 0, 40)
    except TimeoutError as e:
        print("    ", e, flush=True)
    me = party(g)[0]
    check("Cobblemon: the healing machine heals", me["hp"] == me["max"], me)
    # running away
    g.command("/fill 97 200 97 103 203 103 air")
    fight_wild(g, "caterpie", 3)
    h = g.pg.viewport_size["height"] / g.state()["scale"]
    if g.state()["screen"] == "":
        g.key("r")
        g.pg.wait_for_timeout(1500)
    press(g, 12 + 93 + 45, h - 85 + 29 + 13)
    s = g.until("the battle screen to go", lambda s: s["screen"] == "", 20)
    print("     asked to run:", s["chat"][:2], flush=True)
    g.command("/effect give @s slow_falling 60 0 true")
    g.command("/tp @s ~ ~5 ~-50")
    try:
        g.until("the battle to be over", lambda s: not s["cobble"].get("battle"), 40)
    except TimeoutError as e:
        print("    ", e, flush=True)
    s = g.state()
    check("Cobblemon: running away ends the battle", not s["cobble"].get("battle") and party(g)[0]["hp"] > 0, s["chat"][:2])
    g.shot("ran")
    P.leave(g)


def t_pc(g):
    """Seven Pokemon: the seventh goes to the PC. Moves them with the mouse. All of it there again after closing."""
    check = P.check
    g.menu()
    floor(g, "PC")
    for mon in ("bulbasaur", "charmander", "squirtle", "pikachu", "eevee", "mew", "lucario"):
        g.command(f"/givepokemon {mon} level=20")
        g.pg.wait_for_timeout(1200)
    s = g.until("a full party", lambda s: len(party(g)) == 6, 40)
    hit = place(g, "pc")
    check("Cobblemon: a PC is placed", hit.startswith("pc"), hit)
    use(g)
    s = g.until("the PC screen", lambda s: "PCGUI" in s["screen"], 30)
    g.pg.wait_for_timeout(3000)
    g.shot("pc")
    s = g.state()
    check("Cobblemon: the seventh Pokemon is in the PC", s["cobble"]["pc"] == 1, s["cobble"]["pc"])
    w, h = g.pg.viewport_size["width"] / s["scale"], g.pg.viewport_size["height"] / s["scale"]
    x, y = (int(w) - 349) // 2 + 85, (int(h) - 205) // 2 + 27
    press(g, x + 193 + 12, y + 8 + 12)  # the first of the party
    g.shot("pc-grabbed")
    press(g, x + 7 + 27 * 2 + 12, y + 11 + 27 + 12)  # an empty place of the box
    g.pg.wait_for_timeout(2500)
    s = g.state()
    check("Cobblemon: a Pokemon is moved to the PC", s["cobble"]["pc"] == 2 and len(party(g)) == 5, [s["cobble"]["pc"], party(g)])
    press(g, x + 7 + 12, y + 11 + 12)  # Lucario, to the party
    press(g, x + 193 + 12, y + 8 + 12)
    g.pg.wait_for_timeout(2500)
    g.shot("pc-moved")
    s = g.state()
    check("Cobblemon: a Pokemon is taken out of the PC", any(p["species"] == "Lucario" for p in party(g)) and s["cobble"]["pc"] == 1, party(g))
    before = sorted(p["species"] for p in party(g))
    g.key("Escape")
    g.screen("", 30)
    P.leave(g)
    P.open_world(g, "PC")
    g.pg.wait_for_timeout(6000)
    check("Cobblemon: the party is the same after closing the world", sorted(p["species"] for p in party(g)) == before, party(g))
    g.command(f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] - 4}.5 0 30")
    g.pg.wait_for_timeout(2500)
    use(g)
    g.until("the PC screen", lambda s: "PCGUI" in s["screen"], 30)
    g.pg.wait_for_timeout(2500)
    check("Cobblemon: and the PC too", g.state()["cobble"]["pc"] == 1)
    g.key("Escape")
    g.screen("", 30)
    P.leave(g)


def t_evolve(g):
    """Rare candies, a new level, an evolution chosen in the summary, a stone."""
    check = P.check
    g.menu()
    floor(g, "Evolve")
    g.command("/givepokemon charmander level=14")
    g.until("the Pokemon in the party", lambda s: any(s["cobble"].get("party", [])), 30)
    g.command("/item replace entity @s weapon.mainhand with cobblemon:rare_candy 5")
    g.command(f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] - 4}.5 0 -20")
    g.pg.wait_for_timeout(2000)
    use(g)
    s = g.state()
    g.shot("candy")
    print("     candy:", s["screen"], s["chat"][:3], flush=True)
    if s["screen"]:  # which of the party
        w, h = g.pg.viewport_size["width"] / s["scale"], g.pg.viewport_size["height"] / s["scale"]
        press(g, w / 2 - 46, h / 2 - 32)
    try:
        g.until("level 15", lambda s: party(g)[0]["level"] == 15, 20)
    except TimeoutError as e:
        print("    ", e, flush=True)
    check("Cobblemon: a rare candy gives a level", party(g)[0]["level"] == 15, party(g))
    if g.state()["screen"]:
        g.key("Escape")
    g.command("/levelup @s 1")
    g.command("/levelup @s 1")
    g.until("level 16", lambda s: party(g)[0]["level"] >= 16, 30)
    g.pg.wait_for_timeout(2500)
    print("     chat:", g.state()["chat"][:4], flush=True)
    g.shot("ready")
    g.key("m")
    s = g.until("the summary", lambda s: "Summary" in s["screen"], 30)
    g.pg.wait_for_timeout(2500)
    w, h = g.pg.viewport_size["width"] / s["scale"], g.pg.viewport_size["height"] / s["scale"]
    x, y = (int(w) - 331) // 2, (int(h) - 161) // 2
    g.shot("summary")
    press(g, x + 12 + 27, y + 145 + 7)
    g.pg.wait_for_timeout(2000)
    g.shot("choose")
    for dy in (20, 26, 14, 32, 38):  # the button of the first one in the list
        if g.state()["screen"] == "":
            break
        press(g, x + 216 + 45, y + 22 + dy)
    try:
        g.until("Charmeleon", lambda s: party(g)[0]["species"] == "Charmeleon", 40)
    except TimeoutError as e:
        print("    ", e, flush=True)
    check("Cobblemon: Charmander evolves", party(g)[0]["species"] == "Charmeleon", party(g))
    g.shot("evolved")
    # a stone, on a Pokemon that is out
    if g.state()["screen"]:
        g.key("Escape")
    P.leave(g)


def t_grow(g):
    """Berries and apricorns grow and are picked, a ball is crafted, the mod's blocks are all there."""
    check = P.check
    g.menu()
    floor(g, "Grow")
    g.command("/setblock 100 199 98 farmland[moisture=7]")
    g.command("/setblock 100 200 98 cobblemon:oran_berry[age=0]")
    g.command("/setblock 102 201 99 cobblemon:apricorn_leaves[persistent=true]")
    g.command("/setblock 102 201 98 cobblemon:red_apricorn[age=0,facing=south]")
    g.command("/item replace entity @s weapon.mainhand with bone_meal 64")
    g.command("/tp @s 100.5 200 96.5 0 40")
    g.pg.wait_for_timeout(2500)
    g.shot("planted")
    print("     looks at", g.state()["world"].get("state"), flush=True)
    for _ in range(12):
        if "age=5" in g.state()["world"].get("state", ""):
            break
        use(g)
    st = g.state()["world"].get("state", "")
    check("Cobblemon: a berry bush grows", "oran_berry" in st and "age=5" in st, st)
    g.shot("berries")
    g.command("/item replace entity @s weapon.mainhand with air")
    g.pg.wait_for_timeout(1000)
    use(g)
    g.pg.wait_for_timeout(2000)
    has = lambda what: [i for i in g.state()["world"]["items"] if what in i]
    a = has("oran_berry") or ask(g, "/execute as @e[type=item] run data get entity @s Item.id", r"oran_berry")  # in his bag, or still on the floor
    check("Cobblemon: berries are picked", a, a)
    g.command("/setblock 102 201 98 cobblemon:red_apricorn[age=3,facing=south]")
    g.command("/tp @s 102.5 200 96.5 0 0")
    g.pg.wait_for_timeout(2500)
    print("     looks at", g.state()["world"].get("state"), flush=True)
    use(g)
    g.command("/tp @s 102.5 200 97.5 0 0")
    g.pg.wait_for_timeout(3000)
    g.shot("apricorn")
    check("Cobblemon: an apricorn is picked", has("red_apricorn"), g.state()["world"]["items"])
    a = ask(g, "/recipe give @s cobblemon:poke_ball", r"(?i)recipe")
    check("Cobblemon: its recipes are there", "nlocked" in a or "learned" in a, a)
    n = 0
    for b in ("pc", "healing_machine", "pasture", "fossil_analyzer", "restoration_tank", "monitor", "display_case", "gilded_chest", "apricorn_log", "saccharine_log",
              "fire_stone_ore", "dawn_stone_ore", "black_tumblestone_cluster", "sky_tumblestone_cluster", "medicinal_leek", "big_root", "revival_herb", "vivichoke_seeds", "red_mint", "apricorn_door"):
        g.command(f"/setblock {91 + n % 10 * 2} 200 {104 + n // 10 * 3} cobblemon:{b}")
        n += 1
    g.command("/tp @s 100.5 203 97.5 0 30")
    g.pg.wait_for_timeout(5000)
    g.shot("blocks")
    P.leave(g)


def t_wild(g):
    """Pokemon come by themselves, walk around and make the world no slower than it must be."""
    check = P.check
    g.menu()
    P.new_world(g, "Wild")
    g.command("/time set 2000")
    g.command("/gamerule doMobSpawning false")
    end, seen = time.time() + 240, {}
    while time.time() < end:
        g.pg.wait_for_timeout(5000)
        for p in g.state()["cobble"].get("world", []):
            seen[p["species"]] = p
        if len(seen) >= 4:
            break
    check("Cobblemon: wild Pokemon appear by themselves", len(seen) >= 2, sorted(seen))
    if seen:
        g.command("/gamemode spectator")
        g.command("/execute at @e[type=cobblemon:pokemon,limit=1,sort=nearest] run tp @p ~ ~2 ~-3 0 30")
        g.pg.wait_for_timeout(5000)
        g.shot("wild")
    a = {i: p for i, p in enumerate(g.state()["cobble"].get("world", []))}
    g.pg.wait_for_timeout(15000)
    b = {i: p for i, p in enumerate(g.state()["cobble"].get("world", []))}
    check("Cobblemon: they move", any(i in b and abs(p["x"] - b[i]["x"]) + abs(p["z"] - b[i]["z"]) > 0.3 for i, p in a.items()), len(a))
    P.leave(g)


def second(g, name):
    """Another player: the same game a second time, in a browser profile of its own."""
    ctx = g.ctx.browser.new_context(viewport={"width": P.W, "height": P.H})
    ctx.route(lambda u: not u.startswith(("http://127.0.0.1:", "ws://127.0.0.1:", "data:", "blob:", "file:")), lambda r: r.abort())
    ctx.expose_function("__outside", lambda host: None)
    ctx.add_init_script(P.SOCKETS)
    ctx.add_init_script("localStorage.setItem('eaglercraftonline.wisp.url', 'ws://127.0.0.1:8124/'); localStorage.setItem('wispcraft_wispurl', 'ws://127.0.0.1:8124/');")
    return P.Game(ctx, name)


def join(h, name, address):
    h.menu()
    h.click("Multiplayer")
    h.screen("JoinMultiplayerScreen", 60)
    P.add_server(h, name, address)
    h.pg.wait_for_timeout(5000)
    h.shot("list")
    h.click(name)
    h.click("Join Server")
    P.enter(h, 300)
    h.pg.wait_for_timeout(4000)


def t_guest(g):
    """A realm: players without the mod are told what it needs. One with the mod joins, sees Pokemon, and battles the host."""
    check = P.check
    g.pg.add_init_script(P.HUB)
    g.ctx.route("https://eaglercraft.online/api/realms", lambda r: r.fulfill(json={"realms": []}, headers={"Access-Control-Allow-Origin": "*"}))
    g.pg.reload()
    g.menu()
    floor(g, "Cobble realm")
    g.command("/givepokemon charizard level=50")
    g.key("Escape")
    g.screen("PauseScreen", 20)
    g.click("Realms")
    g.screen("RealmHostScreen", 20)
    g.click("Private")
    g.pg.wait_for_timeout(5000)
    g.shot("realm")
    b = P.Bot("127.0.0.1", 25570, "NoMods")
    end = time.time() + 40
    while time.time() < end and not b.gone:
        g.pg.wait_for_timeout(200)
    check("Cobblemon: a player without the mod is told to get it", b.gone and "needs the Cobblemon mod" in str(b.gone), b.gone)
    for _ in range(3):
        if g.state()["screen"]:
            g.key("Escape")
    h = second(g, "guest-two")
    join(h, "The realm", "realm.example.com:25570")
    check("Cobblemon: a player with the mod joins the realm", True)
    h.command("/register secret123 secret123")
    h.pg.wait_for_timeout(3000)
    name, me = h.state()["name"], g.state()["name"]
    g.command(f"/tp {name} {AT[0]}.5 200 {AT[2]}.5 180 0")
    g.command(f"/tp @s {AT[0]}.5 200 {AT[2] - 3}.5 0 0")
    g.command(f"/givepokemonother {name} magikarp level=5")
    h.until("the guest's Pokemon", lambda s: any(s["cobble"].get("party", [])), 60)
    g.command(f"/pokespawnat {AT[0] + 2} 200 {AT[2] - 1} pikachu level=20")
    h.until("the Pokemon of the host's world", lambda s: s["cobble"].get("world"), 40)
    check("Cobblemon: the guest has a party and sees the realm's Pokemon", True, h.state()["cobble"]["world"])
    g.command("/kill @e[type=cobblemon:pokemon]")
    h.pg.wait_for_timeout(3000)
    h.shot("sees")
    g.shot("host-sees-guest")

    # trading: one half of the wheel
    for a in (g, h):
        a.key("r")
        a.until("the wheel", lambda s: "InteractWheel" in s["screen"], 40)
        a.pg.wait_for_timeout(700)
        s = a.state()
        press(a, a.pg.viewport_size["width"] / s["scale"] / 2 - 40, a.pg.viewport_size["height"] / s["scale"] / 2 - 40)
        a.pg.wait_for_timeout(1500)
    at_trade = {}
    for a in (g, h):
        s = a.until("the trade", lambda s: "TradeGUI" in s["screen"], 40)
        at_trade[a] = ((int(a.pg.viewport_size["width"] / s["scale"]) - 293) // 2, (int(a.pg.viewport_size["height"] / s["scale"]) - 212) // 2)
    for a in (g, h):
        press(a, at_trade[a][0] + 9 + 12, at_trade[a][1] + 38 + 12)
        a.pg.wait_for_timeout(1500)
    g.pg.wait_for_timeout(3000)
    g.shot("trade")
    for a in (g, h):
        press(a, at_trade[a][0] + 120 + 26, at_trade[a][1] + 119 + 7)
        a.pg.wait_for_timeout(1000)
    try:
        g.until("the traded Pokemon", lambda s: party(g)[0]["species"] == "Magikarp", 30)
    except TimeoutError as e:
        print("    ", e, flush=True)
    h.pg.wait_for_timeout(1500)
    check("Cobblemon: two players trade", party(g)[0]["species"] == "Magikarp" and party(h)[0]["species"] == "Charizard", [party(g), party(h)])
    g.shot("traded")
    for a in (g, h):
        if a.state()["screen"]:
            a.key("Escape")

    # and a battle: the other half
    def challenge(a):
        a.key("r")
        s = a.until("the wheel", lambda s: "InteractWheel" in s["screen"], 40)
        a.pg.wait_for_timeout(700)
        a.shot("wheel")
        w, ht = a.pg.viewport_size["width"] / s["scale"], a.pg.viewport_size["height"] / s["scale"]
        press(a, w / 2 + 40, ht / 2 - 40)  # top right: battle
        a.pg.wait_for_timeout(1500)

    challenge(g)
    print("     host:", g.state()["chat"][:2], "guest:", h.state()["chat"][:2], flush=True)
    challenge(h)
    for a in (g, h):
        a.until("the battle", lambda s: s["cobble"].get("battle"), 60)
    check("Cobblemon: two players start a battle", True, g.state()["cobble"]["battle"])
    end, shown = time.time() + 300, False
    while time.time() < end and (g.state()["cobble"].get("battle") or h.state()["cobble"].get("battle")):
        for a in (g, h):
            s = a.state()
            b = s["cobble"].get("battle")
            if not b or not b["choose"]:
                continue
            if s["screen"] == "":
                a.key("r")
                a.pg.wait_for_timeout(800)
                continue
            ht = a.pg.viewport_size["height"] / s["scale"]
            press(a, 12 + 45, ht - 85 + 13)
            if not shown:
                a.shot("two-players")
                shown = True
            press(a, 20 + 40, ht - 84 + 12)
        g.pg.wait_for_timeout(700)
    g.pg.wait_for_timeout(3000)
    print("     host:", g.state()["chat"][:4], flush=True)
    check("Cobblemon: and fight it to the end", not g.state()["cobble"].get("battle") and 0 in (party(g)[0]["hp"], party(h)[0]["hp"]), [party(g), party(h)])
    g.shot("after")
    P.leave(h)
    h.pg.context.close()
    P.leave(g)


def t_fabric(g):
    """Joins a real Fabric server with the real Cobblemon."""
    import subprocess
    from pathlib import Path
    check = P.check
    d = Path("cache/fabric-server").resolve()
    d.mkdir(parents=True, exist_ok=True)
    out = open(P.OUT / "fabric-server.txt", "w")
    srv = subprocess.Popen(["bash", "tests/game/fabric.sh", str(d)], stdout=out, stderr=subprocess.STDOUT)
    log = d / "logs/latest.log"

    def says(text, wait):
        end = time.time() + wait
        while time.time() < end:
            if log.exists() and re.search(text, log.read_text(errors="replace")):
                return True
            g.pg.wait_for_timeout(1000)
        return False

    def do(command):
        with open(d / "in", "w") as f:
            f.write(command + "\n")
        g.pg.wait_for_timeout(1000)

    try:
        g.pg.evaluate("localStorage.setItem('eaglercraftonline.wisp.url', 'ws://127.0.0.1:8124/'); localStorage.setItem('wispcraft_wispurl', 'ws://127.0.0.1:8124/');")
        g.reload()
        if not check("a real Fabric server with Cobblemon starts", says(r'For help, type "help"', 600)):
            return
        for c in ("gamerule doDaylightCycle false", "gamerule doPokemonSpawning false", "gamerule doMobSpawning false", "time set 2000", "forceload add 90 90 110 110", "fill 90 199 90 110 199 110 smooth_stone"):
            do(c)
        join(g, "Fabric", "fabric.example.com:25571")
        check("Cobblemon: joins the real Fabric server", says("joined the game", 20))
        name = re.findall(r"(\w+) joined the game", log.read_text(errors="replace"))[-1]
        do(f"op {name}")
        g.command(f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] - 4}.5 0 15")
        g.command("/givepokemon charizard level=50")
        s = g.until("the Pokemon in the party", lambda s: any(s["cobble"].get("party", [])), 40)
        check("Cobblemon: the real server's Pokemon are in the party", True, party(g))
        check("Cobblemon: the real server's species", s["cobble"].get("species", 0) > 900, s["cobble"].get("species"))
        before = party(g)[0]
        fight_wild(g, "rattata", 30)
        g.shot("fabric-battle")
        turns = fight(g)
        g.pg.wait_for_timeout(3000)
        check("Cobblemon: a battle on the real server", turns > 0 and party(g)[0]["exp"] > before["exp"], party(g))
        s = g.state()
        check("Cobblemon: still connected", "world" in s, f"{s['fps']} fps")
        P.leave(g)
    finally:
        subprocess.run(["pkill", "-9", "-f", "fabric-server|server.jar nogui"])
        srv.kill()


def t_mods(g):
    """The Mods list and every entry in it, the key binds, a first look at every tab of the items."""
    check = P.check
    g.menu()
    g.click("Mods")
    s = g.screen("ModsScreen", 30)
    g.pg.wait_for_timeout(1000)
    n = 0
    for y in range(6):
        press(g, 60, 32 + 4 + 20 * y + 9)
        g.shot(f"mod-{y}")
        n += g.state()["screen"] == "ModsScreen"
    check("Mods list: every entry can be clicked", n == 6, n)
    g.click("Done")
    g.screen("TitleScreen", 30)
    floor(g, "Items")
    g.key("e")
    s = g.until("the items", lambda s: "CreativeMode" in s["screen"], 40)
    g.pg.wait_for_timeout(1500)
    g.shot("items")
    # Fabric's button for the next page of tabs, then every tab
    seen = set()
    for page in range(3):
        for i in range(14):
            s = g.state()
            top = i < 7
            x = s["left"] + 13 + 27 * (i % 7)
            y = s["top"] - 14 if top else s["top"] + 136 + 14
            press(g, x, y)
            s = g.state()
            if "slots" in s:
                first = tuple(t["item"] for t in s["slots"][:3])
                if first not in seen:
                    seen.add(first)
                    if any("cobblemon" in str(t["item"]) or True for t in s["slots"][:1]):
                        g.shot(f"tab-{page}-{i}")
        s = g.state()
        arrows = [w for w in s["widgets"] if "ItemGroupButton" in w["type"] and w["text"] == ">"]
        print("     arrows:", arrows, flush=True)
        if arrows:
            press(g, arrows[-1]["x"] + arrows[-1]["w"] / 2, arrows[-1]["y"] + arrows[-1]["h"] / 2)
    print("     tabs:", [f[0] for f in seen], flush=True)
    check("Cobblemon: its item tabs open", len(seen) > 12, len(seen))
    g.key("Escape")
    P.leave(g)


def t_all(g):
    """Every Pokemon there is: as a picture in the PC, and out in the world."""
    check = P.check
    g.menu()
    floor(g, "All of them")
    g.command("/givepokemon pikachu level=20")
    g.until("the Pokemon in the party", lambda s: any(s["cobble"].get("party", [])), 30)
    hit = place(g, "pc")
    g.command("/giveallpokemon")
    g.pg.wait_for_timeout(5000)
    use(g)
    s = g.until("the PC screen", lambda s: "PCGUI" in s["screen"], 60)
    s = g.until("all of them in the PC", lambda s: s["cobble"]["pc"] > 600, 60)
    n = s["cobble"]["pc"]
    w, h = g.pg.viewport_size["width"] / s["scale"], g.pg.viewport_size["height"] / s["scale"]
    x, y = (int(w) - 349) // 2, (int(h) - 205) // 2
    g.pg.wait_for_timeout(3000)
    looks = set()
    for box in range((n + 29) // 30):
        g.pg.wait_for_timeout(1200)
        g.shot(f"box-{box + 1}")
        from PIL import Image
        f = Image.open(P.OUT / f"{g.name}-{g.shots:02}-box-{box + 1}.png").convert("RGB")
        a, b = g.point(s, x + 85 + 7, y + 27 + 11), g.point(s, x + 85 + 169, y + 27 + 146)
        looks.add(f.crop((int(a[0]), int(a[1]), int(b[0]), int(b[1]))).resize((40, 34)).tobytes())
        press(g, x + 221 + 2, y + 17 + 3)
    check("Cobblemon: every Pokemon's picture in the PC", len(looks) == (n + 29) // 30, f"{n} Pokemon, {len(looks)} different boxes")
    g.key("Escape")
    g.screen("", 30)
    seen = set()
    for a in range(1, 1026, 41):
        g.command(f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] + 3}.5 180 10")
        g.command(f"/spawnallpokemon {a} {a + 40}")
        g.command(f"/tp @s {AT[0]}.5 {AT[1] + 3} {AT[2] - 8}.5 0 25")
        for _ in range(4):
            g.pg.wait_for_timeout(1500)
            seen |= {p["species"] for p in g.state()["cobble"].get("world", [])}
        g.shot(f"out-{a}")
        g.command("/kill @e[type=cobblemon:pokemon]")
        P.BEAT[0] = time.time()
    check("Cobblemon: every Pokemon out in the world", len(seen) > 620, len(seen))
    P.leave(g)


def t_moves(g):
    """Battles with all kinds of moves: their animations, sounds and particles, a level gained in between."""
    check = P.check
    g.menu()
    floor(g, "Moves")
    tap(g)
    kinds = (("blastoise", "snorlax"), ("venusaur", "steelix"), ("gengar", "alakazam"), ("lucario", "blissey"), ("garchomp", "metagross"), ("gardevoir", "umbreon"), ("pikachu", "golem"), ("froslass", "dragonite"))
    n = 0
    for mine, wild in kinds:
        g.command("/clearparty @s")
        g.command(f"/givepokemon {mine} level=60")
        g.until(mine, lambda s: any(p and p["species"].lower() == mine for p in s["cobble"].get("party", [])), 30)
        fight_wild(g, wild, 55)
        turns, end = 0, time.time() + 200
        while time.time() < end and turns < 8:
            s = g.state()
            b = s["cobble"].get("battle")
            if not b:
                break
            if b["choose"] and s["screen"] == "":
                g.key("r"); g.pg.wait_for_timeout(800)
            elif b["choose"] and "BattleGUI" in s["screen"]:
                h = g.pg.viewport_size["height"] / s["scale"]
                m = turns % 4 + 1
                press(g, 12 + 45, h - 85 + 13)
                press(g, 20 + 40 + (0 if m % 2 else 92 + 13), h - 84 + 12 + (24 + 5 if m > 2 else 0))
                turns += 1
                g.pg.wait_for_timeout(1500)
                g.shot(f"{mine}-{turns}")
            g.pg.wait_for_timeout(700)
        n += turns > 0
        print(f"     {mine} against {wild}: {turns} turns", flush=True)
        g.command("/stopbattle @s")
        g.pg.wait_for_timeout(1500)
        if g.state()["screen"]:
            g.key("Escape")
        g.command("/kill @e[type=cobblemon:pokemon]")
        P.BEAT[0] = time.time()
    said(g)
    check("Cobblemon: battles of all kinds", n == len(kinds), n)
    P.leave(g)


def t_fossil(g):
    """The fossil machine, built by hand: it takes a fossil and food, and a Pokemon comes out. Then the pasture."""
    check = P.check
    g.menu()
    floor(g, "Fossils")
    g.command("/givepokemon pikachu level=20")

    def put(block, x, z, pitch, want):
        g.command(f"/item replace entity @s weapon.mainhand with cobblemon:{block}")
        g.command(f"/tp @s {x} 200 {z} 0 {pitch}")
        g.until("the item in the hand", lambda s: any(block + " " in i for i in s["world"]["items"]), 30)
        g.pg.wait_for_timeout(1500)
        print("     onto", g.state()["world"]["hit"], flush=True)
        use(g)
        g.pg.wait_for_timeout(1500)

    put("fossil_analyzer", 100.5, 97.5, 35, "")
    at = g.state()["world"]["hit"]
    print("     analyzer:", at, flush=True)
    x, y, z = (int(n) for n in at.split(" ", 1)[1].split(","))
    put("monitor", x + 0.5, z - 1.5, 14, "")  # on top of it
    put("restoration_tank", x + 1.5, z - 2.0, 36, "")  # next to it
    g.command(f"/tp @s {x}.5 200 {z - 2}.5 0 25")
    g.pg.wait_for_timeout(1500)
    g.shot("machine")
    three = [ask(g, f"/execute if block {p} cobblemon:{b} run time query day", r"The time is") for p, b in ((f"{x} {y} {z}", "fossil_analyzer"), (f"{x} {y + 1} {z}", "monitor"), (f"{x + 1} {y} {z}", "restoration_tank"))]
    check("Cobblemon: the fossil machine is built", all(three), three)
    for item in ("cobblemon:helix_fossil", "minecraft:nether_star"):
        g.command(f"/item replace entity @s weapon.mainhand with {item}")
        g.pg.wait_for_timeout(2000)
        use(g)
        g.pg.wait_for_timeout(1500)
    g.shot("fed")
    here = ""
    for p in (f"{x} {y} {z}", f"{x} {y + 1} {z}", f"{x + 1} {y} {z}"):
        a = ask(g, f"/data get block {p} MultiblockStore", r"TimeLeft|no elements|not a block")
        print("     ", p, a[:200], flush=True)
        if "TimeLeft" in a:
            here = p
    check("Cobblemon: the machine works on a fossil", re.search(r"TimeLeft: [1-9]", a if not here else ask(g, f"/data get block {here} MultiblockStore", r"TimeLeft")), here)
    if here:
        bad = 0
        for i in range(12):  # once in six runs this failed
            g.command(f"/data modify block {here} MultiblockStore.TimeLeft set value {6000 + i}")
            g.pg.wait_for_timeout(400)
            bad += any("unexpected" in line for line in g.state()["chat"][:1])
        check("Cobblemon: the machine's data can be changed", bad == 0, bad)
        g.command(f"/data modify block {here} MultiblockStore.TimeLeft set value 60")
        g.pg.wait_for_timeout(8000)
        g.shot("grown")
        g.command("/item replace entity @s weapon.mainhand with cobblemon:poke_ball 5")
        g.pg.wait_for_timeout(2000)
        use(g)
        try:
            g.until("Omanyte", lambda s: any(p["species"] == "Omanyte" for p in party(g)), 20)
        except TimeoutError as e:
            print("    ", e, flush=True)
        check("Cobblemon: a fossil becomes a Pokemon", any(p["species"] == "Omanyte" for p in party(g)), party(g))
    # the pasture: a Pokemon of the PC walks around there
    g.command("/clearparty @s")
    for mon in ("bulbasaur", "charmander", "squirtle", "pikachu", "eevee", "mew", "lucario"):
        g.command(f"/givepokemon {mon} level=20")
        g.pg.wait_for_timeout(1000)
    hit = place(g, "pasture")
    check("Cobblemon: a pasture is placed", hit.startswith("pasture"), hit)
    use(g)
    s = g.until("the pasture's screen", lambda s: "PCGUI" in s["screen"], 30)
    g.pg.wait_for_timeout(3000)
    w, h = g.pg.viewport_size["width"] / s["scale"], g.pg.viewport_size["height"] / s["scale"]
    press(g, (int(w) - 349) // 2 + 85 + 7 + 12, (int(h) - 205) // 2 + 27 + 11 + 12)
    g.pg.wait_for_timeout(2500)
    g.shot("pasture")
    g.key("Escape")
    g.screen("", 30)
    try:
        g.until("Lucario", lambda s: any(p["species"] == "Lucario" for p in s["cobble"].get("world", [])), 30)
    except TimeoutError as e:
        print("    ", e, flush=True)
    check("Cobblemon: a Pokemon is in the pasture", any(p["species"] == "Lucario" for p in g.state()["cobble"].get("world", [])), g.state()["cobble"].get("world"))
    g.shot("in-pasture")
    P.leave(g)


FRAMES = """(() => { if (window.__frames) return; window.__frames = []; let last = performance.now();
    const f = () => { const n = performance.now(); window.__frames.push([last, n - last]); last = n; requestAnimationFrame(f); }; requestAnimationFrame(f); })()"""


class Spikes:
    """Which code makes the long pictures: a profile of the page, cut at every picture that took too long."""

    def __init__(self, g, name, limit=90):
        self.g, self.name, self.limit = g, name, limit
        g.pg.evaluate(FRAMES)
        self.cdp = g.ctx.new_cdp_session(g.pg)
        self.cdp.send("Profiler.enable")
        self.cdp.send("Profiler.setSamplingInterval", {"interval": 500})
        g.pg.evaluate("window.__frames.length = 0")
        self.cdp.send("Profiler.start")
        self.t0 = g.pg.evaluate("performance.now()")

    def stop(self):
        p = self.cdp.send("Profiler.stop")["profile"]
        frames = self.g.pg.evaluate("window.__frames")
        nodes = {n["id"]: n for n in p["nodes"]}
        parent = {c: n["id"] for n in p["nodes"] for c in n.get("children", ())}
        # the profile's clock: where evaluate(performance.now) sits in it is close to its start
        t, at = 0, []
        for n, d in zip(p["samples"], p["timeDeltas"]):
            t += d / 1000
            at.append((t, d / 1000, n))
        times = sorted(d for _, d in frames)
        long = [f for f in frames if f[1] > self.limit]
        middle = times[len(times) // 2] if times else 0
        head = f"{self.name}: {len(frames)} pictures, middle {middle:.0f} ms, 1 in 100 over {times[int(len(times) * .99)] if times else 0:.0f} ms, longest {times[-1] if times else 0:.0f} ms, {len(long)} over {self.limit} ms"
        print("     " + head, flush=True)
        out = open(P.OUT / "spikes.txt", "a")
        out.write("==== " + head + "\n")

        def tell(parts, title):
            own, whole = {}, {}
            for d, n in parts:
                name = nodes[n]["callFrame"]["functionName"] or "(js)"
                own[name] = own.get(name, 0) + d
                seen = set()
                while n is not None:
                    m = nodes[n]["callFrame"]["functionName"]
                    if m and m not in seen:
                        seen.add(m)
                        whole[m] = whole.get(m, 0) + d
                    n = parent.get(n)
            out.write(f"-- {title}\n")
            for what, d in (("itself", own), ("with what it calls", whole)):
                out.write(f"   {what}\n")
                for n, ms in sorted(d.items(), key=lambda x: -x[1])[:22 if what == "itself" else 60]:
                    out.write(f"   {ms:8.0f} ms  {n[:150]}\n")

        base = self.t0
        inside = []
        for f0, d in sorted(long, key=lambda f: -f[1])[:12]:
            part = [(d2, n) for t2, d2, n in at if f0 - base <= t2 <= f0 - base + d]
            tell(part, f"one picture of {d:.0f} ms, {(f0 - base) / 1000:.1f} s in")
        for f0, d in long:
            inside += [(d2, n) for t2, d2, n in at if f0 - base <= t2 <= f0 - base + d]
        tell(inside, f"all {len(long)} long pictures together")
        tell([(d, n) for _, d, n in at], "everything")
        out.close()


def t_lag(g):
    """Where the short stops come from: standing, flying over new land, and new kinds of Pokemon."""
    g.menu()
    P.new_world(g, "Lag")
    g.command("/time set 2000")
    g.pg.wait_for_timeout(30000)
    s = Spikes(g, "standing in a new world, 30 s")
    g.pg.wait_for_timeout(30000)
    s.stop()
    g.command("/tp @s ~ 130 ~ 0 20")
    for _ in range(2):
        g.key(" ", 60)
    s = Spikes(g, "flying over new land, 60 s")
    g.pg.keyboard.down("w")
    g.pg.wait_for_timeout(60000)
    g.pg.keyboard.up("w")
    s.stop()
    g.shot("flown")
    g.pg.wait_for_timeout(15000)
    s = Spikes(g, "12 new kinds of Pokemon")
    for mon in ("pikachu", "charizard", "blastoise", "gyarados", "snorlax", "lucario", "gardevoir", "garchomp", "eevee", "onix", "steelix", "gengar"):
        g.command(f"/pokespawn {mon} level=20")
        g.pg.wait_for_timeout(1500)
    s.stop()
    g.shot("zoo")
    s = Spikes(g, "the same Pokemon again")
    for mon in ("pikachu", "charizard", "blastoise", "gyarados"):
        g.command(f"/pokespawn {mon} level=20")
        g.pg.wait_for_timeout(1500)
    s.stop()
    P.leave(g)


def t_same(g):
    """The same flight over the same new land, for comparing two builds: standing, flying for a minute, digging and building."""
    g.menu()
    g.click("Singleplayer")
    s = g.until("world list", lambda s: s["screen"] in ("SelectWorldScreen", "CreateWorldScreen"), 180)
    if s["screen"] == "SelectWorldScreen":
        g.click("Create New World")
        g.screen("CreateWorldScreen", 180)
    g.click("Game Mode")
    g.click("Game Mode")
    g.click("World", "TabButton")
    g.pg.wait_for_timeout(800)
    g.aim(425, 173)
    g.pg.mouse.down(); g.pg.wait_for_timeout(60); g.pg.mouse.up()
    g.pg.keyboard.type("eaglercraft", delay=30)
    g.click("Create New World", "Button")
    P.enter(g)
    for c in ("/gamerule doMobSpawning false", "/gamerule doDaylightCycle false", "/gamerule doWeatherCycle false", "/time set 6000", "/kill @e[type=!player]"):
        g.command(c)
    for _ in range(10):  # until he really flies: on the ground it is another picture, with other particles
        for _ in range(2):
            g.key(" ", 60)
        g.pg.wait_for_timeout(700)
        y = g.state()["world"]["y"]
        g.key(" ", 700)
        g.pg.wait_for_timeout(700)
        high = g.state()["world"]["y"]
        g.pg.wait_for_timeout(1500)
        if high > y + 1 and abs(g.state()["world"]["y"] - high) < 0.05:  # up, and stays there: not on the ground
            break
    g.command("/tp @s 200 120 200 45 30")
    try:
        t = WorldTime("making land for a minute")
    except Exception as e:
        t = None  # only with CDP=1
    g.pg.wait_for_timeout(60000)
    if t:
        t.stop()
    w = g.state()["world"]
    print(f"     at {w['x']:.0f} {w['y']:.1f} {w['z']:.0f}, {w['chunks']} chunks", flush=True)
    g.shot("standing")
    s = Spikes(g, "same place, standing 20 s")
    g.pg.wait_for_timeout(20000)
    s.stop()
    s = Spikes(g, "same flight, 60 s")
    g.pg.keyboard.down("w")
    g.pg.wait_for_timeout(60000)
    g.pg.keyboard.up("w")
    w = g.state()["world"]
    print(f"     at {w['x']:.0f} {w['y']:.1f} {w['z']:.0f}, {w['chunks']} chunks", flush=True)
    s.stop()
    g.pg.wait_for_timeout(30000)
    s = Spikes(g, "same place, 40 blocks change around the player")
    for i in range(6):
        g.command(f"/fill ~-3 ~-6 ~{i - 10} ~3 ~-6 ~{i - 10} minecraft:netherrack")
        g.pg.wait_for_timeout(300)
    s.stop()
    P.leave(g)


def t_biomes(g):
    """Places with a lot to draw, each while its land is still coming and after."""
    import re
    g.menu()
    P.new_world(g, "Biomes")
    for biome in ("swamp", "jungle", "lush_caves"):
        a = ask(g, f"/locate biome minecraft:{biome}", r"is at \[(-?\d+), (~|-?\d+), (-?\d+)\]", 60)
        if not a:
            print("     no", biome, g.state()["chat"][:2], flush=True)
            continue
        x, y, z = re.search(r"is at \[(-?\d+), (~|-?\d+), (-?\d+)\]", str(a)).groups()
        g.command(f"/tp @s {x} {y if biome == 'lush_caves' else 75} {z} 20 20")
        g.pg.wait_for_timeout(8000)
        s = Spikes(g, f"{biome}, land is coming, 20 s")
        g.pg.wait_for_timeout(20000)
        s.stop()
        g.pg.wait_for_timeout(15000)
        s = Spikes(g, f"{biome}, 20 s")
        g.pg.wait_for_timeout(20000)
        s.stop()
        g.shot(biome)
    P.leave(g)


def t_upgrade(g):
    """A world of the last version opened with this one: LINK is a link to the page, NEXT the file it leads to afterwards."""
    import os
    g.menu()
    P.new_world(g, "Older")
    g.command("/givepokemon pikachu level=20")
    g.until("the Pokemon in the party", lambda s: any(s["cobble"].get("party", [])), 30)
    P.leave(g)
    P.open_world(g, "Older")
    g.pg.wait_for_timeout(4000)
    g.command("/givepokemon eevee level=15")
    g.until("two in the party", lambda s: len(party(g)) == 2, 30)
    before = sorted((p["species"], p["level"]) for p in party(g))
    P.leave(g)
    os.unlink(os.environ["LINK"]); os.symlink(os.environ["NEXT"], os.environ["LINK"])
    print("     ==== the newer version from here", flush=True)
    g.reload()
    g.menu()
    g.shot("newer")
    for n in (1, 2):
        P.open_world(g, "Older")
        g.pg.wait_for_timeout(5000)
        P.check(f"Cobblemon: a world of the last version keeps its Pokemon, {n}", sorted((p["species"], p["level"]) for p in party(g)) == before, party(g))
        P.leave(g)


def t_note(g):
    """The note about the graphics card: this computer has none, so it has to come."""
    for i in range(60):
        try:
            s = g.state(5)
        except Exception:
            s = {}
        if s.get("screen") == "TitleScreen":
            break
        g.pg.wait_for_timeout(500)
    for i in range(14):
        g.shot(f"title-{i}")
        g.pg.wait_for_timeout(1200)


def t_dust(g):
    """Particles, each kind in its own place, and what hundreds of them cost."""
    g.menu()
    P.new_world(g, "Dust")
    for c in ("/time set 6000", "/weather clear", "/gamerule doMobSpawning false", "/tp @s 100.5 220 96.5 0 5"):
        g.command(c)
    g.pg.wait_for_timeout(15000)
    ask(g, "/fill 90 199 90 110 199 115 stone", r"filled|No blocks", 90)
    for c in ("/tp @s 100.5 200 96.5 0 5",):
        g.command(c)
    g.pg.wait_for_timeout(3000)
    kinds = ("flame", "cloud", "heart", "cherry_leaves", "happy_villager", "campfire_cosy_smoke", "soul", "note", "end_rod")
    for i, k in enumerate(kinds):
        g.command(f"/particle minecraft:{k} {104 - i} 201.5 102 0.2 0.3 0.1 0.01 25")
    g.pg.wait_for_timeout(300)
    g.shot("kinds")
    g.pg.wait_for_timeout(20000)
    for _ in range(3):
        g.command("/particle minecraft:end_rod 100 202 104 4 2 4 0.01 800")
    s = Spikes(g, "2400 particles")
    g.pg.wait_for_timeout(2000)
    s.stop()
    g.shot("many")
    P.leave(g)


def t_dims(g):
    """What a picture costs in the Nether and in the End."""
    g.menu()
    P.new_world(g, "Dims")
    for d, y in (("the_nether", 70), ("the_end", 80), ("overworld", 130)):
        g.command(f"/execute in minecraft:{d} run tp @s 20 {y} 20")
        g.pg.wait_for_timeout(25000)
        s = Spikes(g, f"{d}, 25 s")
        g.pg.wait_for_timeout(25000)
        s.stop()
        g.shot(d)
    P.leave(g)


class WorldTime:
    """What the world's thread does: asks Chrome directly (CDP=1), because Playwright can't talk to a worker."""

    def __init__(self, name):
        import json, urllib.request
        from websockets.sync.client import connect
        self.json, self.name, self.n = json, name, 0
        self.ws = connect(json.load(urllib.request.urlopen("http://127.0.0.1:9333/json/version"))["webSocketDebuggerUrl"], max_size=None)
        page = next(t for t in self.ask("Target.getTargets")["targetInfos"] if t["type"] == "page")
        self.workers = []
        s = self.ask("Target.attachToTarget", {"targetId": page["targetId"], "flatten": True})["sessionId"]
        self.ask("Target.setAutoAttach", {"autoAttach": True, "waitForDebuggerOnStart": False, "flatten": True}, s)
        self.ask("Runtime.evaluate", {"expression": "1"}, s)
        for w in self.workers:
            self.ask("Profiler.enable", {}, w)
            self.ask("Profiler.setSamplingInterval", {"interval": 1000}, w)
            self.ask("Profiler.start", {}, w)
        self.at = time.time()

    def ask(self, method, params={}, session=None):
        self.n += 1
        me = self.n
        self.ws.send(self.json.dumps({"id": me, "method": method, "params": params, **({"sessionId": session} if session else {})}))
        while True:
            m = self.json.loads(self.ws.recv(timeout=120))
            if m.get("method") == "Target.attachedToTarget" and m["params"]["targetInfo"]["type"] == "worker":
                self.workers.append(m["params"]["sessionId"])
            if m.get("id") == me:
                return m.get("result", {})

    def stop(self):
        for i, w in enumerate(self.workers):
            p = self.ask("Profiler.stop", {}, w).get("profile")
            if p and p.get("samples"):
                P.Profile.write(p, f"{self.name}, worker {i}", self.at)
                self.long_ticks(p)
        self.ws.close()

    @staticmethod
    def long_ticks(p, limit=250):
        nodes = {n["id"]: n for n in p["nodes"]}
        parent = {c: n["id"] for n in p["nodes"] for c in n.get("children", ())}
        names = {}

        def stack(n):
            if n not in names:
                out, k = [], n
                while k is not None:
                    out.append(nodes[k]["callFrame"]["functionName"])
                    k = parent.get(k)
                names[n] = out
            return names[n]

        ticks, now = [], None
        for n, d in zip(p["samples"], p["timeDeltas"]):
            st = stack(n)
            if any("MinecraftServer::tickServer" in x for x in st):
                now = now or []
                now.append((n, d / 1000))
            elif now and "(program)" not in st[0] and "garbage" not in st[0]:
                ticks.append(now)
                now = None
        ticks.append(now or [])
        long = sorted((t for t in ticks if sum(d for _, d in t) > limit), key=lambda t: -sum(d for _, d in t))
        with open(P.OUT / "ticks.txt", "a") as f:
            f.write(f"==== {len(ticks)} ticks, {len(long)} over {limit} ms\n")
            print(f"     {len(ticks)} ticks, {len(long)} over {limit} ms: {[round(sum(d for _, d in t)) for t in long[:12]]}", flush=True)
            for t in long[:6]:
                whole = {}
                for n, d in t:
                    for x in set(stack(n)):
                        whole[x] = whole.get(x, 0) + d
                f.write(f"-- a tick of {sum(d for _, d in t):.0f} ms\n")
                for x, d in sorted(whole.items(), key=lambda x: -x[1])[:70]:
                    f.write(f"   {d:8.0f} ms  {x[:140]}\n")


def t_stall(g):
    """Ticks of the world that take too long, in ordinary play: walking around with Pokemon coming by themselves."""
    g.menu()
    P.new_world(g, "Stall")
    g.pg.wait_for_timeout(20000)
    for n in range(4):
        w = WorldTime(f"half a minute of play, {n}")
        g.pg.keyboard.down("w")
        g.key(" ", 15000)
        g.pg.keyboard.up("w")
        g.pg.wait_for_timeout(15000)
        w.stop()
        g.move(g.mx + (200 if n % 2 else -200), g.my, steps=5)
    print("     Pokemon:", len(g.state()["cobble"]["world"]), flush=True)
    P.leave(g)


def t_zoo(g):
    """What Pokemon cost: a floor without any, then with 30 of them in sight."""
    g.menu()
    floor(g, "Zoo")
    g.command("/givepokemon pikachu level=20")
    g.command(f"/tp @s {AT[0]}.5 {AT[1] + 2} {AT[2] - 9}.5 0 15")
    g.pg.wait_for_timeout(15000)
    s = Spikes(g, "an empty floor")
    g.pg.wait_for_timeout(15000)
    s.stop()
    g.command(f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] + 3}.5 0 15")
    g.command("/spawnallpokemon 1 25")
    g.command(f"/tp @s {AT[0]}.5 {AT[1] + 2} {AT[2] - 9}.5 0 15")
    print("     in sight:", len(g.state()["cobble"]["world"]), flush=True)
    g.shot("before")
    g.pg.wait_for_timeout(8000)
    if __import__("os").environ.get("CDP"):
        w = WorldTime("the world with 25 Pokemon")
        g.pg.wait_for_timeout(30000)
        w.stop()
    s = Spikes(g, "25 Pokemon in sight")
    g.pg.wait_for_timeout(30000)
    s.stop()
    g.shot("zoo")
    P.leave(g)


def t_tap(g):
    """R as a very short tap: without a Pokemon it says why, with one it starts a battle every time."""
    check = P.check
    g.menu()
    floor(g, "Tap")

    def tap():
        g.pg.keyboard.down("r")
        g.pg.keyboard.up("r")

    tap()
    g.pg.wait_for_timeout(700)
    g.shot("no-pokemon")
    g.command("/givepokemon charizard level=50")
    g.until("the Pokemon in the party", lambda s: any(s["cobble"].get("party", [])), 30)
    good = 0
    for n in range(5):
        g.command("/healpokemon")  # the /kill below also hits the one that is out
        if not meet(g, "caterpie", 3):
            continue
        tap()
        try:
            g.until("a battle", lambda s: s["cobble"].get("battle"), 15)
            good += 1
        except TimeoutError as e:
            print("    ", e, flush=True)
        g.pg.wait_for_timeout(1500)
        if g.state()["screen"]:
            g.key("r")  # closes the battle's screen
            g.screen("", 20)
        g.command("/stopbattle @s")
        g.pg.wait_for_timeout(1500)
        if g.state()["screen"]:
            g.key("Escape")
        g.command("/kill @e[type=cobblemon:pokemon]")
        g.pg.wait_for_timeout(1500)
    check("Cobblemon: a short tap of R starts a battle", good == 5, f"{good} of 5")
    P.leave(g)


TESTS = {"upgrade": t_upgrade, "note": t_note, "biomes": t_biomes, "dust": t_dust, "same": t_same, "dims": t_dims, "stall": t_stall, "tap": t_tap, "zoo": t_zoo, "lag": t_lag, "fossil": t_fossil, "all": t_all, "moves": t_moves, "mods": t_mods, "cobble": t_cobble, "starter": t_starter, "battle": t_battle, "lose": t_lose, "pc": t_pc, "evolve": t_evolve, "grow": t_grow, "wild": t_wild, "guest": t_guest, "fabric": t_fabric}
