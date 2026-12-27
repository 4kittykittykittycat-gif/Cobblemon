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
              "/fill 90 199 90 110 199 110 smooth_stone", f"/tp @s {AT[0]}.5 {AT[1]} {AT[2] - 4}.5 0 15"):
        g.command(c)
        g.pg.wait_for_timeout(700)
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


TESTS = {"cobble": t_cobble}
