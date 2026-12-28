# Cobblemon 1.5.2 in our 1.20.1: how it is put together

`scripts/link.sh` calls `mod/bake.sh`, which puts the mod into our own compiled game before TeaVM turns it into browser code:

1. `fetch.py`: Cobblemon, Fabric API and the baker, each checked against `files.txt`.
2. `prepare_mods.py`, `fabric_names.py`: leaves out what a browser can't use (GraalJS, ICU, kotlin-reflect, support for other mods), gives everything Mojang's names.
3. `Captured`: our compiled game gets Mojang's variable and lambda names back, mixins look for them.
4. The baker applies the mixins. `check_bake.py` fails the build if a hook didn't land.
5. `layout.py`, `mod/late/`: our own classes that need the mod.
6. `types/KeepTypes`: generic types, annotations and the list of classes for Gson, which TeaVM would drop.

The page starts Fabric as a client, the world's worker as a server: two programs that only talk in packets.
Battles run in the original Showdown, made into one script by `showdown/bundle.js`, in the worker's own JavaScript.
`RealmGate` asks everybody who joins a realm for the mod. `browser.py` has the changes to our own screens.

## Finding bugs fast

- `tests/desk`: the modded game in ordinary Java, without a window. Data packs, mods and every Pokemon's model in 15 seconds.
- `tests/game/cobble.py`: plays the finished file. `tests: mods all moves` in a commit message picks tests, `firefox` in front of them uses Firefox, `machines: 5` splits them.

## Bugs that were only in the browser

| Bug | Why |
|---|---|
| Ids like `1c1c1c1c-b7b7` | TeaVM's `Random.nextBytes` writes every number twice. Fixed in `TUUID`, the other versions have it too |
| Game rule was null | TeaVM drops a Kotlin line with only an object's name, and the object's setting up with it: `touches()` |
| Crash with Blastoise or a Substitute | Their models are JSON that Gson fills in, and the list of classes had left them out: `posed()` |

## The same in Java, so not changed

A Pokemon's health can be a little lower after reopening a world (it is read before its IVs). `/levelup 1` doesn't work, `/levelup @s 1` does.
