package chromium.fabric;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;
import net.lax1dude.eaglercraft.v1_8.minecraft.EaglerHosted;

/** A mod asks its jar for a file. Here that is the page's list of files, where every mod has a folder. */
public final class ResourceCompat {
	private ResourceCompat() {
	}

	private static InputStream open(String name) {
		while (name.startsWith("/")) {
			name = name.substring(1);
		}
		Map<String, byte[]> all = EaglerHosted.webAssetMapSupplier.get();
		byte[] b = all.get("mod-cobblemon/" + name);
		if (b == null) {
			b = all.get(name);
		}
		return b == null ? null : new ByteArrayInputStream(b);
	}

	public static InputStream getResourceAsStream(Class<?> c, String name) {
		if (!name.startsWith("/")) {
			String n = c.getName();
			name = n.substring(0, n.lastIndexOf('.') + 1).replace('.', '/') + name;
		}
		return open(name);
	}

	public static InputStream classLoaderGetResourceAsStream(ClassLoader l, String name) {
		return open(name);
	}
}
