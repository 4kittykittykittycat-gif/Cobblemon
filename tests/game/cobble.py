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


def fight(g, wait=240):
    """Chooses the first move until the battle is over. Returns how many turns."""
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
            press(g, 20 + 92 + 13 + 40, h - 84 + 24 + 5 + 12)  # the fourth move
            turns += 1
        g.pg.wait_for_timeout(700)
    raise TimeoutError("the battle doesn't end: " + str(g.state()["cobble"]["battle"]))


def meet(g, mon, level):
    """A wild Pokemon two blocks in front of the player, who looks at it."""
    g.command(f"/pokespawnat {AT[0]}.5 200 {AT[2]}.5 {mon} level={level}")
    g.until(mon + " to be there", lambda s: any(p["species"].lower() == mon for p in s["cobble"].get("world", [])), 30)
    one = "@e[type=cobblemon:pokemon,limit=1,sort=nearest]"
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


TESTS = {"cobble": t_cobble, "starter": t_starter, "battle": t_battle}
