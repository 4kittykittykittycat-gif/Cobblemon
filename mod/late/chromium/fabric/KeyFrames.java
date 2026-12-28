package chromium.fabric;

import com.bedrockk.molang.runtime.MoLangRuntime;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimationKeyFrame;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.InterpolationType;
import java.util.Comparator;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/** Where a bone is between two points in time. Cobblemon sorts all of a bone's points again for every picture, and works everything
 * out three times, once per direction. KeepTypes sends BedrockKeyFrameBoneValue here, with a place to remember the order. */
public final class KeyFrames {
	private KeyFrames() {
	}

	public interface Remembers {
		Object[] cobble$sorted();

		void cobble$sorted(Object[] frames);
	}

	public static Vec3 resolve(Map<Double, BedrockAnimationKeyFrame> map, double time, MoLangRuntime runtime) {
		Object[] all = ((Remembers) map).cobble$sorted();
		if (all == null || all.length != map.size()) {
			all = map.entrySet().stream().sorted(Comparator.comparing(Map.Entry::getKey)).map(Map.Entry::getValue).toArray();
			((Remembers) map).cobble$sorted(all);
			keys(map, all);
		}
		int n = all.length, next = 0;
		if (n == 0) {
			return new Vec3(0.0, 0.0, 0.0);
		}
		while (next < n && !(((BedrockAnimationKeyFrame) all[next]).getTime() > time)) {
			next++;
		}
		BedrockAnimationKeyFrame after = next < n ? (BedrockAnimationKeyFrame) all[next] : null, before = next > 0 ? (BedrockAnimationKeyFrame) all[next - 1] : null;
		if (after == null) {
			return before.getPost().resolve(time, runtime);
		}
		if (before == null) {
			return after.getPre().resolve(time, runtime);
		}
		Vec3 a = after.getPre().resolve(time, runtime), b = before.getPost().resolve(time, runtime);
		double t = (time - before.getTime()) / (after.getTime() - before.getTime());
		if (before.getInterpolationType() != InterpolationType.SMOOTH && after.getInterpolationType() != InterpolationType.SMOOTH) {
			return new Vec3(b.x + (a.x - b.x) * t, b.y + (a.y - b.y) * t, b.z + (a.z - b.z) * t);
		}
		Vec3 first = next > 1 ? ((BedrockAnimationKeyFrame) all[next - 2]).getPost().resolve(time, runtime) : null;
		Vec3 last = next < n - 1 ? ((BedrockAnimationKeyFrame) all[next + 1]).getPre().resolve(time, runtime) : null;
		int size = 2 + (first != null ? 1 : 0) + (last != null ? 1 : 0);
		double p = (size - 1) * ((t + (first != null ? 1 : 0)) / (size - 1));
		int at = (int) Math.floor(p);
		double w = p - at;
		Vec3[] v = first != null ? last != null ? new Vec3[] { first, b, a, last } : new Vec3[] { first, b, a } : last != null ? new Vec3[] { b, a, last } : new Vec3[] { b, a };
		Vec3 p0 = v[at == 0 ? at : at - 1], p1 = v[at], p2 = v[at > size - 2 ? size - 1 : at + 1], p3 = v[at > size - 3 ? size - 1 : at + 2];
		return new Vec3(curve(w, p0.x, p1.x, p2.x, p3.x), curve(w, p0.y, p1.y, p2.y, p3.y), curve(w, p0.z, p1.z, p2.z, p3.z));
	}

	/** The map's key is the frame's own time. If it ever weren't, the order would still be the map's, so this only has to say so. */
	private static void keys(Map<Double, BedrockAnimationKeyFrame> map, Object[] all) {
		for (Map.Entry<Double, BedrockAnimationKeyFrame> e : map.entrySet()) {
			if (e.getKey() != e.getValue().getTime()) {
				throw new IllegalStateException("a frame at " + e.getKey() + " says " + e.getValue().getTime());
			}
		}
	}

	private static double curve(double t, double p0, double p1, double p2, double p3) {
		double v0 = (p2 - p0) * 0.5, v1 = (p3 - p1) * 0.5, t2 = t * t, t3 = t * t2;
		return (2 * p1 - 2 * p2 + v0 + v1) * t3 + (-3 * p1 + 3 * p2 - 2 * v0 - v1) * t2 + v0 * t + p1;
	}
}
