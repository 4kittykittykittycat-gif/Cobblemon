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


def between(f, a, b):
    """The game's own lines from a up to b, for moving them somewhere else."""
    p = D / f if (D / f).exists() else Path(sys.argv[3]) / f
    s = p.read_text()
    return s[s.index(a):s.index(b, s.index(a))]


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
    # a shader's numbers go to the browser only when they are other ones. Vanilla sends all of them with every single thing it draws
    edit("com/mojang/blaze3d/shaders/Uniform.java",
        ("""		if (!this.dirty) {
		}

		this.dirty = false;
""", """		this.dirty = false;
		if (this.sameAsSent()) {
			return;
		}
"""),
        ("\tpublic void setLocation(int v0) {\n", "\tpublic void setLocation(int v0) {\n\t\tthis.known = false;\n"),
        ("\tprivate void markDirty() {", """	private int[] sent;
	private boolean known;

	private boolean sameAsSent() {
		int n = this.count;
		if (this.sent == null) {
			this.sent = new int[n];
		}
		boolean same = this.known;
		for (int i = 0; i < n; i++) {
			int v = this.type <= 3 ? this.intValues.get(i) : Float.floatToRawIntBits(this.floatValues.get(i));
			if (v != this.sent[i]) {
				this.sent[i] = v;
				same = false;
			}
		}
		this.known = true;
		return same;
	}

	private void markDirty() {"""))
    edit("com/mojang/blaze3d/shaders/ProgramManager.java",
        ("""		GlStateManager._glUseProgram(v0);""", """		if (v0 != using) {
			using = v0;
			GlStateManager._glUseProgram(v0);
		}"""),
        ("\tpublic static void glUseProgram(int v0) {", "\tprivate static int using = -1;\n\n\tpublic static void glUseProgram(int v0) {"),
        ("\t\tGlStateManager.glDeleteProgram(v0.getId());", "\t\tusing = -1;\n\t\tGlStateManager.glDeleteProgram(v0.getId());"))
    edit("net/minecraft/client/renderer/ShaderInstance.java",
        ("""		RenderSystem.assertOnRenderThread();
		ProgramManager.glUseProgram(0);
		lastProgramId = -1;
		lastAppliedShader = null;
		int v0 = GlStateManager._getActiveTexture();

		for (int v1 = 0; v1 < this.samplerLocations.size(); v1++) {
			if (this.samplerMap.get(this.samplerNames.get(v1)) != null) {
				GlStateManager._activeTexture(33984 + v1);
				GlStateManager._bindTexture(0);
			}
		}

		GlStateManager._activeTexture(v0);
""", """		RenderSystem.assertOnRenderThread();
		// the program and its textures stay: the next thing is mostly drawn with the same ones, and it says so if not
		lastProgramId = -1;
		lastAppliedShader = null;
"""),
        ("""				int v3 = Uniform.glGetUniformLocation(this.programId, v2);
				Uniform.uploadInteger(v3, v1);
""", """				if ((this.samplersSent & 1 << v1) == 0) { // which texture unit it reads never changes
					this.samplersSent |= 1 << v1;
					int v3 = Uniform.glGetUniformLocation(this.programId, v2);
					Uniform.uploadInteger(v3, v1);
				}
"""),
        ("\tpublic void setSampler(String v0, Object v1) {", """	private int samplersSent;
	private int[] units;

	/** Gives the shader the textures it reads. Vanilla puts all twelve into the table for every draw. */
	public void setSamplers() {
		if (this.units == null || this.units.length != this.samplerNames.size()) {
			this.units = new int[this.samplerNames.size()];
			for (int i = 0; i < this.units.length; i++) {
				String n = this.samplerNames.get(i);
				this.units[i] = n.startsWith("Sampler") && n.length() > 7 && Character.isDigit(n.charAt(7)) ? Integer.parseInt(n.substring(7)) : -1;
			}
		}
		for (int i = 0; i < this.units.length; i++) {
			if (this.units[i] >= 0 && this.units[i] < 12) {
				this.samplerMap.put(this.samplerNames.get(i), RenderSystem.getShaderTexture(this.units[i]));
			}
		}
	}

	public void setSampler(String v0, Object v1) {"""))
    edit("com/mojang/blaze3d/vertex/VertexBuffer.java", ("""		for (int v3 = 0; v3 < 12; v3++) {
			int v4 = RenderSystem.getShaderTexture(v3);
			v2.setSampler("Sampler" + v3, v4);
		}
""", """		v2.setSamplers();
"""))
    # all shadows in one go: each one ended the batch before it
    edit("net/minecraft/client/renderer/RenderBuffers.java", ("\t\tput(v0, RenderType.waterMask());\n", "\t\tput(v0, RenderType.waterMask());\n\t\tput(v0, RenderType.entityShadow(new net.minecraft.resources.ResourceLocation(\"textures/misc/shadow.png\")));\n"))
    edit("net/minecraft/client/renderer/LevelRenderer.java", ("\t\tv20.endBatch(RenderType.entitySmoothCutout(TextureAtlas.LOCATION_BLOCKS));\n", "\t\tv20.endBatch(RenderType.entitySmoothCutout(TextureAtlas.LOCATION_BLOCKS));\n\t\tv20.endBatch(RenderType.entityShadow(new net.minecraft.resources.ResourceLocation(\"textures/misc/shadow.png\")));\n"))
    # the points of a model: no objects for every corner, and straight into the buffer's bytes
    edit("net/minecraft/client/model/geom/ModelPart.java", ("""			Matrix4f vw8 = vw0.pose();
			Matrix3f vw9 = vw0.normal();
""", """			Matrix4f vw8 = vw0.pose();
			Matrix3f vw9 = vw0.normal();
			float a00 = vw8.m00(), a01 = vw8.m01(), a02 = vw8.m02(), a10 = vw8.m10(), a11 = vw8.m11(), a12 = vw8.m12(), a20 = vw8.m20(), a21 = vw8.m21(), a22 = vw8.m22(), a30 = vw8.m30(), a31 = vw8.m31(), a32 = vw8.m32();
"""), ("""				Vector3f vw11 = vw9.transform(new Vector3f(vw10.normal));
				float vw12 = vw11.x();
				float vw13 = vw11.y();
				float vw14 = vw11.z();
""", """				float nx = vw10.normal.x, ny = vw10.normal.y, nz = vw10.normal.z;
				float vw12 = vw9.m00() * nx + vw9.m10() * ny + vw9.m20() * nz;
				float vw13 = vw9.m01() * nx + vw9.m11() * ny + vw9.m21() * nz;
				float vw14 = vw9.m02() * nx + vw9.m12() * ny + vw9.m22() * nz;
"""), ("""					Vector4f vw19 = vw8.transform(new Vector4f(vw16, vw17, vw18, 1.0F));
					vw1.vertex(vw19.x(), vw19.y(), vw19.z(), vw4,""", """					vw1.vertex(a00 * vw16 + a10 * vw17 + a20 * vw18 + a30, a01 * vw16 + a11 * vw17 + a21 * vw18 + a31, a02 * vw16 + a12 * vw17 + a22 * vw18 + a32, vw4,"""))
    edit("com/mojang/blaze3d/vertex/BufferBuilder.java", ("""		} else if (this.fastFormat) {
			this.putFloat(0, v0);
""", """		} else if (this.fastFormat && this.buffer.hasArray()) {
			byte[] a = this.buffer.array();
			int p = this.nextElementByte + this.buffer.arrayOffset();
			p = floats(a, p, v0);
			p = floats(a, p, v1);
			p = floats(a, p, v2);
			a[p] = (byte)(v3 * 255.0F);
			a[p + 1] = (byte)(v4 * 255.0F);
			a[p + 2] = (byte)(v5 * 255.0F);
			a[p + 3] = (byte)(v6 * 255.0F);
			p = floats(a, p + 4, v7);
			p = floats(a, p, v8);
			if (this.fullFormat) {
				a[p] = (byte)v9;
				a[p + 1] = (byte)(v9 >> 8);
				a[p + 2] = (byte)(v9 >> 16);
				a[p + 3] = (byte)(v9 >> 24);
				p += 4;
			}
			a[p] = (byte)v10;
			a[p + 1] = (byte)(v10 >> 8);
			a[p + 2] = (byte)(v10 >> 16);
			a[p + 3] = (byte)(v10 >> 24);
			a[p + 4] = BufferVertexConsumer.normalIntValue(v11);
			a[p + 5] = BufferVertexConsumer.normalIntValue(v12);
			a[p + 6] = BufferVertexConsumer.normalIntValue(v13);
			this.nextElementByte += this.fullFormat ? 36 : 32;
			this.endVertex();
		} else if (this.fastFormat) {
			this.putFloat(0, v0);
"""), ("\tvoid releaseRenderedBuffer() {", """	/** The four corners of a particle: around x y z, a to the side and b up. False: not that kind of picture, do it the long way. */
	public boolean particle(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, float u0, float u1, float v0, float v1, int rgba, int light) {
		if (this.format != DefaultVertexFormat.PARTICLE || this.mode != VertexFormat.Mode.QUADS || this.defaultColorSet || this.elementIndex != 0) {
			return false;
		}
		this.corner(x - ax - bx, y - ay - by, z - az - bz, u1, v1, rgba, light);
		this.corner(x - ax + bx, y - ay + by, z - az + bz, u1, v0, rgba, light);
		this.corner(x + ax + bx, y + ay + by, z + az + bz, u0, v0, rgba, light);
		this.corner(x + ax - bx, y + ay - by, z + az - bz, u0, v1, rgba, light);
		return true;
	}

	private void corner(float x, float y, float z, float u, float v, int rgba, int light) {
		byte[] a = this.buffer.array();
		int p = this.nextElementByte + this.buffer.arrayOffset();
		p = floats(a, p, x);
		p = floats(a, p, y);
		p = floats(a, p, z);
		p = floats(a, p, u);
		p = floats(a, p, v);
		a[p] = (byte)rgba;
		a[p + 1] = (byte)(rgba >> 8);
		a[p + 2] = (byte)(rgba >> 16);
		a[p + 3] = (byte)(rgba >> 24);
		a[p + 4] = (byte)light;
		a[p + 5] = (byte)(light >> 8);
		a[p + 6] = (byte)(light >> 16);
		a[p + 7] = (byte)(light >> 24);
		this.nextElementByte += 28;
		this.endVertex();
	}

	/** Four bytes, the lowest first, like every browser's graphics card wants them. */
	private static int floats(byte[] a, int p, float v) {
		int i = Float.floatToRawIntBits(v);
		a[p] = (byte)i;
		a[p + 1] = (byte)(i >> 8);
		a[p + 2] = (byte)(i >> 16);
		a[p + 3] = (byte)(i >> 24);
		return p + 4;
	}

	void releaseRenderedBuffer() {"""))
    # particles, hundreds in a forest or in rain: none behind the player's back, no objects, and the light once a tick
    edit("net/minecraft/client/particle/SingleQuadParticle.java", ("""		Quaternionf v7;
		if (this.roll""", """		Vector3f look = v1.getLookVector();
		float half = this.getQuadSize(v2);
		if (v4 * look.x + v5 * look.y + v6 * look.z < -1.0F - 2.0F * Math.abs(half)) {
			return;
		}
		if (v0 instanceof com.mojang.blaze3d.vertex.BufferBuilder b) {
			Vector3f side = v1.getLeftVector(), up = v1.getUpVector();
			float c = half, s = 0.0F;
			if (this.roll != 0.0F) {
				float r = Mth.lerp(v2, this.oRoll, this.roll);
				c = half * (float)Math.cos(r);
				s = half * (float)Math.sin(r);
			}
			int rgba = (int)(this.rCol * 255.0F) & 255 | ((int)(this.gCol * 255.0F) & 255) << 8 | ((int)(this.bCol * 255.0F) & 255) << 16 | (int)(this.alpha * 255.0F) << 24;
			if (b.particle(v4, v5, v6, side.x * c + up.x * s, side.y * c + up.y * s, side.z * c + up.z * s, up.x * c - side.x * s, up.y * c - side.y * s, up.z * c - side.z * s,
				this.getU0(), this.getU1(), this.getV0(), this.getV1(), rgba, this.getLightColor(v2))) {
				return;
			}
		}
		Quaternionf v7;
		if (this.roll"""))
    edit("net/minecraft/client/particle/Particle.java", ("""		BlockPos v1 = BlockPos.containing(this.x, this.y, this.z);
		return this.level.hasChunkAt(v1) ? LevelRenderer.getLightColor(this.level, v1) : 0;
""", """		long now = this.level.getGameTime();
		if (this.lightOf != now) {
			this.lightOf = now;
			BlockPos v1 = BlockPos.containing(this.x, this.y, this.z);
			this.light = this.level.hasChunkAt(v1) ? LevelRenderer.getLightColor(this.level, v1) : 0;
		}
		return this.light;
"""), ("	protected int getLightColor(float v0) {", """	private long lightOf = Long.MIN_VALUE;
	private int light;

	protected int getLightColor(float v0) {"""))
    # after a long teleport or when joining, the player's tick asked for land that was still being made, and the whole world stood still
    # until it was there: 5 to 30 seconds, for everybody on a realm. He waits alone now. His own game waits for the land in the same way
    edit("net/minecraft/server/network/ServerGamePacketListenerImpl.java", ("""		this.player.doTick();
""", """		if (this.landIsThere(0.0, 0.0)) {
			this.player.doTick();
		}
"""), ("""						this.player.serverLevel().getChunkSource().move(this.player);
					} else {
						double v7""", """						this.player.serverLevel().getChunkSource().move(this.player);
					} else if (!this.landIsThere(0.0, 0.0) || !this.landIsThere(v2 - this.player.getX(), v4 - this.player.getZ())) {
						this.player.absMoveTo(this.player.getX(), this.player.getY(), this.player.getZ(), v5, v6);
						this.player.serverLevel().getChunkSource().move(this.player); // or nobody makes the land around him
					} else {
						double v7"""), ("""	public void resetPosition() {
""", """	/** Around the player, or where he wants to go. */
	private boolean landIsThere(double dx, double dz) {
		net.minecraft.server.level.ServerChunkCache land = this.player.serverLevel().getChunkSource();
		AABB box = this.player.getBoundingBox().inflate(2.0).move(dx, 0.0, dz);
		for (int x = Mth.floor(box.minX) >> 4; x <= Mth.floor(box.maxX) >> 4; x++) {
			for (int z = Mth.floor(box.minZ) >> 4; z <= Mth.floor(box.maxZ) >> 4; z++) {
				if (land.getChunkNow(x, z) == null) {
					return false;
				}
			}
		}
		return true;
	}

	public void resetPosition() {
"""))
    # a whole piece of raw land took 20 to 100 ms in one go, and the world couldn't move meanwhile. It is made in 16 steps
    path = "net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator.java"
    inner = between(path, "				int v20 = v3.getSectionsCount() - 1;", "			}\n\n			v6.swapSlices();")
    edit(path, (inner, """				this.fillColumn(v3, v4, v5, v6, v7, v8, v10, v11, v12, v13, v14, v15, v18, v19);
				net.lax1dude.eaglercraft.v1_8.minecraft.GreenExecutor.breathe();
"""), ("""	private ChunkAccess doFill(""", """	private void fillColumn(ChunkAccess v3, int v4, int v5, NoiseChunk v6, Heightmap v7, Heightmap v8, int v10, int v11, Aquifer v12, BlockPos.MutableBlockPos v13, int v14, int v15, int v18, int v19) {
""" + inner + """	}

	private ChunkAccess doFill("""))
    # "An unexpected error occurred": the console tells which
    edit("net/minecraft/commands/Commands.java", ("""			MutableComponent v9 = Component.literal(var15.getMessage() == null""", """			LOGGER.error("Command exception: /{}", v1, var15);
			MutableComponent v9 = Component.literal(var15.getMessage() == null"""))
    # making land: these run for every block, and made an object for each walk through a list
    edit("net/minecraft/world/level/levelgen/SurfaceRules.java", ("""			for (SurfaceRules.SurfaceRule vw3 : this.rules) {
				BlockState vw4 = vw3""", """			List<SurfaceRules.SurfaceRule> all = this.rules;
			for (int i = 0, n = all.size(); i < n; i++) {
				BlockState vw4 = all.get(i)"""))
    edit("net/minecraft/world/level/levelgen/material/MaterialRuleList.java", ("""		for (NoiseChunk.BlockStateFiller v1 : this.materialRuleList) {
			BlockState v2 = v1""", """		List<NoiseChunk.BlockStateFiller> all = this.materialRuleList;
		for (int i = 0, n = all.size(); i < n; i++) {
			BlockState v2 = all.get(i)"""))
    edit("net/minecraft/world/level/chunk/ChunkAccess.java", ("		return this.levelHeightAccessor.getMinBuildHeight();\n", "		return this.lowest;\n"), ("		return this.levelHeightAccessor.getHeight();\n", "		return this.high;\n"),
        ("		this.levelHeightAccessor = v2;\n", "		this.levelHeightAccessor = v2;\n		this.lowest = v2.getMinBuildHeight();\n		this.high = v2.getHeight();\n"),
        ("	protected final LevelHeightAccessor levelHeightAccessor;\n", "	protected final LevelHeightAccessor levelHeightAccessor;\n	private final int lowest, high;\n"))
    # the colour of the sky and of the fog: 648 biomes looked up for every picture. It changes slowly: 20 times a second is enough
    edit("net/minecraft/client/multiplayer/ClientLevel.java", ("""		Vec3 v5 = CubicSampler.gaussianSampleVec3(v3, (v1x, v2x, v3x) -> Vec3.fromRGB24(v4.getNoiseBiomeAtQuart(v1x, v2x, v3x).value().getSkyColor()));
""", """		long now = net.minecraft.Util.getMillis();
		if (this.sky == null || now - this.skyAt >= 50L || this.skyFrom.distanceToSqr(v3) > 4.0) {
			this.skyAt = now;
			this.skyFrom = v3;
			this.sky = CubicSampler.gaussianSampleVec3(v3, (v1x, v2x, v3x) -> Vec3.fromRGB24(v4.getNoiseBiomeAtQuart(v1x, v2x, v3x).value().getSkyColor()));
		}
		Vec3 v5 = this.sky;
"""), ("	public Vec3 getSkyColor(Vec3 v0, float v1) {", """	private Vec3 sky, skyFrom;
	private long skyAt;

	public Vec3 getSkyColor(Vec3 v0, float v1) {"""))
    edit("net/minecraft/client/renderer/FogRenderer.java", ("""			Vec3 v27 = CubicSampler.gaussianSampleVec3(
				v26, (v3x""", """			long now = net.minecraft.Util.getMillis();
			if (fog == null || fogIn != System.identityHashCode(v2) || now - fogAt >= 50L || fogFrom.distanceToSqr(v26) > 4.0) {
				fogAt = now;
				fogIn = System.identityHashCode(v2);
				fogFrom = v26;
				fog = CubicSampler.gaussianSampleVec3(
				v26, (v3x"""), (""".value().getFogColor()), v24)
			);
""", """.value().getFogColor()), v24)
				);
			}
			Vec3 v27 = fog;
"""), ("public class FogRenderer {\n", """public class FogRenderer {
	private static Vec3 fog, fogFrom;
	private static int fogIn;
	private static long fogAt;
"""))
    # who am I: asked many times for every picture, and it read the id's text each time
    edit("net/minecraft/client/User.java", ("""			return UUIDTypeAdapter.fromString(this.getUuid());
""", """			if (this.id == null) {
				this.id = UUIDTypeAdapter.fromString(this.getUuid());
			}
			return this.id;
"""), ("	private final String uuid;\n", "	private final String uuid;\n	private UUID id;\n"))
    # a full piece of land took up to 60 ms in one go, and the picture waited for it. It stops in the middle now
    edit("net/minecraft/client/renderer/chunk/ChunkRenderDispatcher.java", ("""					for (BlockPos vww14 : BlockPos.betweenClosed(vww6, vww7)) {
""", """					int blocks = 0;
					for (BlockPos vww14 : BlockPos.betweenClosed(vww6, vww7)) {
						if ((++blocks & 31) == 0) {
							net.lax1dude.eaglercraft.v1_8.minecraft.GreenExecutor.breathe();
						}
"""))
    # which of the pictures of a stone it is: a table instead of going through the list for each side of each block
    edit("net/minecraft/client/resources/model/WeightedBakedModel.java", ("""		return WeightedRandom.getWeightedItem(this.list, Math.abs((int)v2.nextLong()) % this.totalWeight)
""", """		if (this.totalWeight > 0 && this.totalWeight <= 1024) {
			if (this.table == null) {
				BakedModel[] t = new BakedModel[this.totalWeight];
				int at = 0;
				for (WeightedEntry.Wrapper<BakedModel> e : this.list) {
					for (int i = e.getWeight().asInt(); i > 0; i--) {
						t[at++] = e.getData();
					}
				}
				this.table = t;
			}
			int n = Math.abs((int)v2.nextLong()) % this.totalWeight;
			return this.table[Math.max(n, 0)].getQuads(v0, v1, v2);
		}
		return WeightedRandom.getWeightedItem(this.list, Math.abs((int)v2.nextLong()) % this.totalWeight)
"""), ("	private final BakedModel wrapped;\n", "	private final BakedModel wrapped;\n	private BakedModel[] table;\n"))
    # the height of a world never changes, and it is asked for with every block
    # a berry bush at the edge of the land asks its neighbours every tick. "Has a chunk" is also true for one that is still being made,
    # and then the whole world waited for it, for seconds
    edit("net/minecraft/world/level/Level.java",
        ("""			if (this.hasChunkAt(v3)) {
				BlockState v4 = this.getBlockState(v3);
				if (v4.is(Blocks.COMPARATOR)) {""", """			if (this.isReady(v3)) {
				BlockState v4 = this.getBlockState(v3);
				if (v4.is(Blocks.COMPARATOR)) {"""),
        ("""					v3 = v3.relative(v2);
					v4 = this.getBlockState(v3);
					if (v4.is(Blocks.COMPARATOR)) {""", """					v3 = v3.relative(v2);
					if (!this.isReady(v3)) {
						continue;
					}
					v4 = this.getBlockState(v3);
					if (v4.is(Blocks.COMPARATOR)) {"""),
        ("""		return this.getChunk(v0, v1, ChunkStatus.FULL, false);
	}
""", """		if (this instanceof net.minecraft.server.level.ServerLevel s && s.getServer().isSameThread()) {
			return s.getChunkSource().getChunkNow(v0, v1); // the same answer, but without waiting for land that is being made
		}
		return this.getChunk(v0, v1, ChunkStatus.FULL, false);
	}
"""),
        ("\tpublic void updateNeighbourForOutputSignal(BlockPos v0, Block v1) {", """	private boolean isReady(BlockPos p) {
		return this.getChunkSource() instanceof net.minecraft.server.level.ServerChunkCache s ? s.getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null : this.hasChunkAt(p);
	}

	public void updateNeighbourForOutputSignal(BlockPos v0, Block v1) {"""),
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
        ("""	public void tickNonPassenger(Entity v0) {
""", """	public void tickNonPassenger(Entity v0) {
		// new land is full of gravel that falls in caves, and of things lying there. Nobody sees them from this far
		if ((v0 instanceof net.minecraft.world.entity.item.FallingBlockEntity || v0 instanceof net.minecraft.world.entity.item.ItemEntity)
			&& this.minecraft.player != null && v0.distanceToSqr(this.minecraft.player) > 2304.0) {
			v0.setOldPosAndRot();
			return;
		}
"""),
        ("""		BlockState v10 = this.getBlockState(v6);
		v10.getBlock().animateTick(v10, this, v6, v4);
""", """		BlockState v10 = this.getBlockState(v6);
		// most of these 1300 places are air, and only the Nether's biomes have something in it
		if (v5 == null && v10.isAir() && this.dimension() == Level.OVERWORLD && !this.particlesHere) {
			return;
		}
		v10.getBlock().animateTick(v10, this, v6, v4);
"""),
        ("""	public void animateTick(int v0, int v1, int v2) {
""", """	private boolean particlesHere;

	public void animateTick(int v0, int v1, int v2) {
		this.particlesHere = this.getNoiseBiome(v0 >> 2, v1 >> 2, v2 >> 2).value().getAmbientParticle().isPresent();
"""),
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
