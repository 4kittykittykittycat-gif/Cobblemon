import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.lax1dude.eaglercraft.v1_8.minecraft.EaglerHosted;

/** The modded game's classes in ordinary Java, without a window: start the mods as the world's worker does, then load all data. */
public class Anim {
	static PrintStream O = System.out;
	public static void main(String[] a) { PrintStream o = O; try { go(a); } catch (Throwable t) { for (Throwable x = t; x != null; x = x.getCause()) { o.println("DESK FAILED " + x.getClass().getName() + ": " + x.getMessage()); int n = 0; for (var e : x.getStackTrace()) if (n++ < 25) o.println("	at " + e); } o.flush(); System.exit(1); } }
	static void go(String[] a) throws Exception {
		org.slf4j.LoggerFactory.setEaglerRedirector((line, error) -> O.println(line)); Map<String, byte[]> files = new HashMap<>(); Path root = Path.of(a[0]);
		try (var s = Files.walk(root)) { for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) files.put(root.relativize(p).toString(), Files.readAllBytes(p)); }
		EaglerHosted.webAssetMapSupplier = () -> files; System.setProperty("eagler.hosted", "true");
		long t = System.currentTimeMillis();
		net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap(); O.println("DESK bootstrap " + (System.currentTimeMillis() - t) + " ms");
		chromium.fabric.FabricStart.world(); O.println("DESK mods " + (System.currentTimeMillis() - t) + " ms");
		O.println("DESK items " + net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet().stream().filter(k -> k.getNamespace().equals("cobblemon")).count());
		var packs = net.minecraft.server.packs.repository.ServerPacksSource.createPackRepository(Path.of("desk-packs")); 
		var cfg = new net.minecraft.server.WorldLoader.InitConfig(new net.minecraft.server.WorldLoader.PackConfig(packs, net.minecraft.world.level.WorldDataConfiguration.DEFAULT, false, false), net.minecraft.commands.Commands.CommandSelection.INTEGRATED, 2);
		var pool = java.util.concurrent.ForkJoinPool.commonPool(); var q = new java.util.concurrent.LinkedBlockingQueue<Runnable>();
		var f = net.minecraft.server.WorldLoader.<Object, Object>load(cfg, c -> new net.minecraft.server.WorldLoader.DataLoadOutput<>(null, net.minecraft.core.RegistryAccess.EMPTY.freeze()), (r, s, l, d) -> { O.println("DESK packs " + r.listPacks().map(x -> x.packId()).toList()); return s; }, pool, q::add);
		while (!f.isDone()) { Runnable r = q.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS); if (r != null) r.run(); }
		f.get(); O.println("DESK data " + (System.currentTimeMillis() - t) + " ms");
		var sp = com.cobblemon.mod.common.api.pokemon.PokemonSpecies.INSTANCE; O.println("DESK species " + sp.getSpecies().size() + " implemented " + sp.getImplemented().size());
		var p = sp.getByName("pikachu"); O.println("DESK pikachu " + p.getName() + " " + p.getBaseStats() + " " + p.getForms().size() + " forms, drops " + p.getDrops().getEntries());
		models();
		System.exit(0);
	}
	static Object make(sun.misc.Unsafe u, Class<?> c) throws Exception { return u.allocateInstance(c); }
	static void set(sun.misc.Unsafe u, Object o, Class<?> c, String type, Object v) throws Exception { for (var f : c.getDeclaredFields()) if (f.getType().getSimpleName().equals(type)) { boolean st = java.lang.reflect.Modifier.isStatic(f.getModifiers()); if (st) u.putObject(u.staticFieldBase(f), u.staticFieldOffset(f), v); else if (o != null) u.putObject(o, u.objectFieldOffset(f), v); } }
	/** Every number of every animation, to compare two versions of the code */
	static void models() {
		try {
			var uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); uf.setAccessible(true); var u = (sun.misc.Unsafe) uf.get(null);
			Object mc = make(u, net.minecraft.client.Minecraft.class), gr = make(u, net.minecraft.client.renderer.GameRenderer.class);
			set(u, mc, net.minecraft.client.Minecraft.class, "Minecraft", mc); set(u, mc, net.minecraft.client.Minecraft.class, "GameRenderer", gr); set(u, gr, net.minecraft.client.renderer.GameRenderer.class, "Camera", new net.minecraft.client.Camera());
			var type = net.minecraft.server.packs.PackType.CLIENT_RESOURCES; var mod = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("cobblemon").get();
			var pack = net.fabricmc.fabric.impl.resource.loader.ModNioResourcePack.create("cobblemon", mod, null, type, net.fabricmc.fabric.api.resource.ResourcePackActivationType.ALWAYS_ENABLED);
			var rm = new net.minecraft.server.packs.resources.MultiPackResourceManager(type, List.of(pack));
			com.cobblemon.mod.common.client.CobblemonClient.INSTANCE.reloadCodedAssets(rm);
			var f = com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimationRepository.class.getDeclaredField("animationGroups"); f.setAccessible(true);
			var groups = new TreeMap<String, Object>((Map<String, Object>) f.get(null)); double[] now = { 0 };
			var rt = com.cobblemon.mod.common.api.molang.MoLangFunctions.INSTANCE.setup(new com.bedrockk.molang.runtime.MoLangRuntime()); var q = com.cobblemon.mod.common.api.molang.MoLangFunctions.INSTANCE.getQueryStruct(rt.getEnvironment(), "query");
			q.functions.put("anim_time", p -> new com.bedrockk.molang.runtime.value.DoubleValue((Object) now[0]));
			PrintWriter w = new PrintWriter(new FileWriter("anim-" + System.getProperty("tag") + ".txt")); long n = 0, bad = 0, t0 = System.nanoTime(); boolean time = System.getProperty("time") != null;
			for (int again = 0; again < (time ? 5 : 1); again++) for (var g : groups.entrySet()) for (var a : new TreeMap<>(((com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimationGroup) g.getValue()).getAnimations()).entrySet()) for (var b : new TreeMap<>(a.getValue().getBoneTimelines()).entrySet())
				for (int k = 0; k < 3; k++) { var v = k == 0 ? b.getValue().getPosition() : k == 1 ? b.getValue().getRotation() : b.getValue().getScale(); if (v.isEmpty()) continue;
					for (double x : new double[] { 0, 0.0833, 0.41, 0.77, 1.0, 1.61, 2.9, 5.3 }) { now[0] = x + 0.013; String s; try { var r = v.resolve(x, rt); s = r.x + " " + r.y + " " + r.z; } catch (Throwable t) { s = "error"; bad++; } n++; if (!time) w.println(g.getKey() + " " + a.getKey() + " " + b.getKey() + " " + k + " " + x + " " + s); } }
			w.close(); O.println("ANIM " + n + " places, " + bad + " errors, " + (System.nanoTime() - t0) / 1000000 + " ms");
		} catch (Exception e) { throw new RuntimeException(e); }
	}
}
