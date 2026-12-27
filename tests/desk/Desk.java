import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.lax1dude.eaglercraft.v1_8.minecraft.EaglerHosted;

/** The modded game's classes in ordinary Java, without a window: start the mods as the world's worker does, then load all data. */
public class Desk {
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
		System.exit(0);
	}
}
