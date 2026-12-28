package chromium.fabric;

import com.cobblemon.mod.common.client.gui.PartyOverlay;
import com.cobblemon.mod.common.api.conditional.RegistryLikeIdentifierCondition;
import com.cobblemon.mod.common.api.conditional.RegistryLikeTagCondition;
import com.cobblemon.mod.common.api.spawning.context.SpawningContext;
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail;
import java.util.HashMap;
import java.util.IdentityHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The same answers as Cobblemon's own code, with less work. KeepTypes puts the calls in. */
public final class CobbleFast {
	private CobbleFast() {
	}

	/** Cobblemon walks along the look in 1000 steps, for every Pokemon in every picture. This is the box and the line at once. */
	public static boolean isLookingAt(Entity me, Entity other, float far, float step) {
		AABB b = other.getBoundingBox();
		double x = me.getX(), y = me.getEyeY(), z = me.getZ();
		// too far away for any direction: no need to know where the player looks
		double dx = Math.max(Math.max(b.minX - x, x - b.maxX), 0), dy = Math.max(Math.max(b.minY - y, y - b.maxY), 0), dz = Math.max(Math.max(b.minZ - z, z - b.maxZ), 0);
		if (dx * dx + dy * dy + dz * dz > (double) far * far) {
			return false;
		}
		Vec3 d = me.getLookAngle();
		double from = step, to = far;
		for (int i = 0; i < 3; i++) {
			double p = i == 0 ? x : i == 1 ? y : z, v = i == 0 ? d.x : i == 1 ? d.y : d.z;
			double lo = i == 0 ? b.minX : i == 1 ? b.minY : b.minZ, hi = i == 0 ? b.maxX : i == 1 ? b.maxY : b.maxZ;
			if (Math.abs(v) < 1.0E-9) {
				if (p < lo || p >= hi) {
					return false;
				}
				continue;
			}
			double a = (lo - p) / v, c = (hi - p) / v;
			from = Math.max(from, Math.min(a, c));
			to = Math.min(to, Math.max(a, c));
			if (from > to) {
				return false;
			}
		}
		return true;
	}

	/** Like Gson, but what comes after the end of the first text doesn't matter. */
	public static Object json(com.google.gson.Gson gson, java.io.Reader file, java.lang.reflect.Type type) {
		return gson.fromJson(new com.google.gson.stream.JsonReader(file), type);
	}

	private static final HashMap<ResourceLocation, Boolean> FILES = new HashMap<>();

	/** For every Pokemon in every picture, and each time through 40 mods' lists of files. */
	public static boolean exists(ResourceLocation file) {
		Boolean b = FILES.get(file);
		if (b == null) {
			b = Minecraft.getInstance().getResourceManager().getResource(file).isPresent();
			FILES.put(file, b);
		}
		return b;
	}

	public static void reloaded() {
		FILES.clear();
	}

	public static void party(PartyOverlay overlay, GuiGraphics g, float delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen != null || mc.options.renderDebug) { // it knows itself whether it is to be seen then
			overlay.render(g, delta);
			return;
		}
		HudCache.party(g, () -> overlay.render(g, delta));
	}

	/** Which biomes and blocks a condition is about. For choosing one wild Pokemon this is asked a hundred thousand times. */
	private static final IdentityHashMap<Object, IdentityHashMap<Object, Boolean>> FITS = new IdentityHashMap<>();

	public static <T> boolean fits(RegistryLikeTagCondition<T> c, T t, Registry<T> registry) {
		IdentityHashMap<Object, Boolean> known = FITS.computeIfAbsent(c, k -> new IdentityHashMap<>());
		Boolean b = known.get(t);
		if (b == null) {
			b = registry.getResourceKey(t).flatMap(registry::getHolder).map(h -> h.is(c.getTag())).orElse(false);
			known.put(t, b);
		}
		return b;
	}

	public static <T> boolean fits(RegistryLikeIdentifierCondition<T> c, T t, Registry<T> registry) {
		IdentityHashMap<Object, Boolean> known = FITS.computeIfAbsent(c, k -> new IdentityHashMap<>());
		Boolean b = known.get(t);
		if (b == null) {
			b = c.getIdentifier().equals(registry.getKey(t));
			known.put(t, b);
		}
		return b;
	}

	/** The world has other tags now. */
	public static void tagsLoaded() {
		FITS.clear();
		place = null;
	}

	private static SpawningContext place;
	private static boolean free;

	/** No Pokemon on rails: the same place is asked about for every kind of Pokemon. */
	public static boolean notOnRails(SpawnDetail detail, SpawningContext ctx) {
		if (!detail.getType().equals("pokemon")) {
			return true;
		}
		if (place != ctx) {
			free = !ctx.getWorld().getBlockState(ctx.getPosition().above()).is(BlockTags.RAILS);
			place = ctx;
		}
		return free;
	}
}
