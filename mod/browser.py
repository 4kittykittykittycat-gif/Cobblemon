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
    # faster pictures: see HudCache
    edit("com/mojang/blaze3d/platform/GlStateManager.java",
        ("\tpublic static void _blendFunc(int v0, int v1) {\n\t\tRenderSystem.assertOnRenderThread();\n", """	/** True while something is drawn to the side with a transparent background: its transparency has to add up too. */
	public static boolean toPicture;

	public static void _blendFunc(int v0, int v1) {
		RenderSystem.assertOnRenderThread();
		if (toPicture) {
			_blendFuncSeparate(v0, v1, v0, v1);
			return;
		}
"""),
        ("\tpublic static void _blendFuncSeparate(int v0, int v1, int v2, int v3) {\n\t\tRenderSystem.assertOnRenderThread();\n", """	public static void _blendFuncSeparate(int v0, int v1, int v2, int v3) {
		RenderSystem.assertOnRenderThread();
		if (toPicture) {
			v2 = 1;
			v3 = 771;
		}
"""))
    edit("net/minecraft/client/gui/components/toasts/ToastComponent.java", ("""	private int findFreeIndex(int v0) {""", """	public boolean nothingToShow() {
		return this.visible.isEmpty() && this.queued.isEmpty() || this.minecraft.options.hideGui;
	}

	/** One of them slides in or out. */
	public boolean moving() {
		if (!this.queued.isEmpty() && this.freeSlots() > 0) {
			return true;
		}
		long now = Util.getMillis();
		for (ToastComponent.ToastInstance<?> t : this.visible) {
			if (t.animationTime == -1L || now - t.animationTime < 650L) {
				return true;
			}
		}
		return false;
	}

	private int findFreeIndex(int v0) {"""))
    edit("net/minecraft/client/renderer/GameRenderer.java", ("this.minecraft.getToasts().render(v8);", "chromium.fabric.HudCache.toasts(this.minecraft.getToasts(), v8);"))
    # the height of a world never changes, and it is asked for with every block
    edit("net/minecraft/world/level/Level.java",
        ("\t\tthis.dimensionTypeRegistration = v3;\n", "\t\tthis.dimensionTypeRegistration = v3;\n\t\tthis.lowest = v3.value().minY();\n\t\tthis.high = v3.value().height();\n"),
        ("\t@Override\n\tpublic DimensionType dimensionType() {", """	private final int lowest, high;

	@Override
	public int getMinBuildHeight() {
		return this.lowest;
	}

	@Override
	public int getHeight() {
		return this.high;
	}

	@Override
	public DimensionType dimensionType() {"""))
    # leaves of the Nether's air and so on, 1300 times a tick: the exact edge between two biomes doesn't matter there. And the colour of
    # grass and water, the mean of 25 places: when only one biome is near, which is nearly always, it is asked for once
    edit("net/minecraft/client/multiplayer/ClientLevel.java",
        ("""			this.getBiome(v6)
				.value()""", """			this.getNoiseBiome(v6.getX() >> 2, v6.getY() >> 2, v6.getZ() >> 2)
				.value()"""),
        ("""			int v3 = (v2 * 2 + 1) * (v2 * 2 + 1);
			int v4 = 0;
			int v5 = 0;
			int v6 = 0;
""", """			int v3 = (v2 * 2 + 1) * (v2 * 2 + 1);
			int v4 = 0;
			int v5 = 0;
			int v6 = 0;
			net.minecraft.world.level.biome.Biome only = this.onlyBiome(v0, v2);
			if (only != null) {
				if (v1 != BiomeColors.GRASS_COLOR_RESOLVER || only.getSpecialEffects().getGrassColorModifier() == net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier.NONE) {
					return v1.getColor(only, v0.getX(), v0.getZ()) & 0xFFFFFF;
				}
			}
"""),
        ("\tpublic int calculateBlockTint(BlockPos v0, ColorResolver v1) {", """	/** The biome, if every cell that BiomeManager could choose from around here has the same one. */
	private net.minecraft.world.level.biome.Biome onlyBiome(BlockPos p, int r) {
		net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> one = null;
		int y = p.getY() - 2 >> 2;
		for (int x = p.getX() - r - 2 >> 2, x1 = (p.getX() + r - 2 >> 2) + 1; x <= x1; x++) {
			for (int z = p.getZ() - r - 2 >> 2, z1 = (p.getZ() + r - 2 >> 2) + 1; z <= z1; z++) {
				net.minecraft.world.level.chunk.ChunkAccess c = this.getChunk(x >> 2, z >> 2, net.minecraft.world.level.chunk.ChunkStatus.BIOMES, false);
				for (int i = 0; i < 2; i++) {
					net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> b = c != null ? c.getNoiseBiome(x, y + i, z) : this.getUncachedNoiseBiome(x, y + i, z);
					if (one == null) {
						one = b;
					} else if (one != b) {
						return null;
					}
				}
			}
		}
		return one.value();
	}

	public int calculateBlockTint(BlockPos v0, ColorResolver v1) {"""))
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
