#!/usr/bin/env python3
"""browser.py <game sources> [start]: what our own files do differently with the mod. scripts/apply_patches.py runs it,
the second time ("start") when Mojang's changed files are there too."""
import sys
from pathlib import Path
D = Path(sys.argv[1])


def edit(f, *pairs):
    p = D / f
    if not p.exists():  # not changed by us before: Mojang's own
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text((Path(sys.argv[3]) / f).read_text())
    s = p.read_text()
    for a, b in pairs:
        if s.count(a) != 1:
            sys.exit(f"browser.py: {f} has {s.count(a)} times {a!r}")
        s = s.replace(a, b, 1)
    p.write_text(s)


if len(sys.argv) > 2:
    # Fabric starts the mods here, before the game reads its options and its files
    # what our tests can see
    edit("net/minecraft/client/gui/components/TestView.java", ('b.append(",\\"chat\\":[");', 'b.append(",\\"cobble\\":").append(chromium.fabric.CobbleView.json());\n\t\tb.append(",\\"chat\\":[");'))
    edit("net/minecraft/client/Minecraft.java", ("\t\tClientPackSource v2 = new ClientPackSource(", "\t\tchromium.fabric.FabricStart.client(this.gameDirectory, this);\n\t\tClientPackSource v2 = new ClientPackSource("))
    edit("eaglercraftonline/RealmHostScreen.java", ("Any version can join, Java too: ", "Players need Cobblemon: "), ("Let friends on any version join this world", "Let friends with Cobblemon join this world"))
    # with "Fast" graphics leaves are drawn without holes, and the holes in Cobblemon's leaves are black
    edit("net/minecraft/client/renderer/ItemBlockRenderTypes.java", ("""		Block v1 = v0.getBlock();
		if (v1 instanceof LeavesBlock) {
			return renderCutout ? RenderType.cutoutMipped() : RenderType.solid();
		} else {
			RenderType v2 = TYPE_BY_BLOCK.get(v1);
			return""", """		Block v1 = v0.getBlock();
		if (v1 instanceof LeavesBlock && !TYPE_BY_BLOCK.containsKey(v1)) {
			return renderCutout ? RenderType.cutoutMipped() : RenderType.solid();
		} else {
			RenderType v2 = TYPE_BY_BLOCK.get(v1);
			return"""))
    # the Mods list, next to Realms
    edit("net/minecraft/client/gui/screens/TitleScreen.java", (""".bounds(this.width / 2 - 100, v0 + v1 * 2, 200, 20)
					.tooltip(v4)
					.build()
			)
			.active = v3;""", """.bounds(this.width / 2 - 100, v0 + v1 * 2, 98, 20)
					.tooltip(v4)
					.build()
			)
			.active = v3;
		this.addRenderableWidget(Button.builder(Component.literal("Mods"), v0x -> this.minecraft.setScreen(new chromium.fabric.ModsScreen(this))).bounds(this.width / 2 + 2, v0 + v1 * 2, 98, 20).build());"""))
else:
    # realms say in every list, also in our other versions, that they need the mod
    edit("eaglercraftonline/RealmHost.java", ("SharedConstants.getCurrentVersion().getName()", 'SharedConstants.getCurrentVersion().getName() + "-Cobblemon"'))
    edit("eaglercraftonline/EaglercraftOnlineBuild.java", ('" by maz_35"', '" by maz_35 + Cobblemon 1.5.2"'))
