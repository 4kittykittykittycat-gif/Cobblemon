package cobble.rt;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Small things of Java that TeaVM doesn't have. KeepTypes sends the calls here. */
public final class Java {
	private Java() {}
	public static Writer writer(File f) throws FileNotFoundException { return new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)); }
	public static <V> void forEachValue(ConcurrentHashMap<?, V> m, long parallel, Consumer<? super V> to) { for (V v : new ArrayList<>(m.values())) to.accept(v); }
}
