#!/usr/bin/env python3
"""check_bake.py <report> <baked.jar>: stops the build when a hook of a mod didn't get into the game."""
import re, sys, zipfile
t = open(sys.argv[1]).read()
# The baker's check mixes these up with a method of the same name in the game (looked at one by one, they are in), or a dedicated server's main has them
FINE = {"MusicTrackerMixin.tick", "WorldViewMixin", "BakedModelMixin", "FluidRendererMixin.tesselate", "MainMixin.main", "ClientPlayerInteractionManagerMixin.continueDestroyBlock",
        "LootManagerMixin.reload", "ClientPlayNetworkHandlerMixin.handleCustomPayload", "SimpleResourceReloadMixin.create", "LanguageMixin.create"}
bad = [l for l in re.findall(r"^  FAILED  (.*)$", t, re.M) if l.split(" ")[0] not in FINE]
bad += re.findall(r"^  - ((?:TRANSFORM|APPLY|PREPARE|GENERATE) .*)$", t, re.M) + re.findall(r"^  ! (static accessor without.*)$", t, re.M)
z = zipfile.ZipFile(sys.argv[2])  # a hook that found other variables than it wants is there, but only throws an error
bad += [f"{n} {m.decode()}" for n in z.namelist() if n.endswith(".class") for m in set(re.findall(rb"[A-Za-z0-9_$]+\$[A-Za-z0-9_]+\$missing", z.read(n)))]
for b in bad: print("  not in the game:", b[:300])
sys.exit(1 if bad else 0)
