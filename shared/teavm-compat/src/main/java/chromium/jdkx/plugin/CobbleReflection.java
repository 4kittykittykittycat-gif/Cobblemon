package chromium.jdkx.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.teavm.classlib.ReflectionContext;
import org.teavm.classlib.ReflectionSupplier;
import org.teavm.model.MethodDescriptor;
import org.teavm.model.ValueType;

/** Reflection for Cobblemon's own classes, only where it is needed: mod/types/KeepTypes.java writes the list. */
public class CobbleReflection implements ReflectionSupplier {
	/** Gson makes these itself when a field is declared as one of them */
	private static final Set<String> MADE = Set.of("java.util.HashMap", "java.util.LinkedHashMap", "java.util.TreeMap", "java.util.HashSet", "java.util.LinkedHashSet", "java.util.TreeSet",
			"java.util.ArrayList", "java.util.LinkedList", "java.util.ArrayDeque", "java.util.concurrent.ConcurrentHashMap");
	private Map<String, String[]> list;

	private String[] of(ReflectionContext context, String name) {
		if (!name.startsWith("com.cobblemon.") && !name.startsWith("cobbletest.")) return null;
		if (this.list == null) {
			this.list = new HashMap<>();
			try (InputStream in = context.getClassLoader().getResourceAsStream("cobble-reflected.txt")) {
				if (in != null) for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) this.list.put(l.substring(0, l.indexOf(' ')), l.split(" ", -1));
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
		}
		return this.list.get(name);
	}

	@Override
	public Collection<String> getAccessibleFields(ReflectionContext context, String name) {
		String[] l = this.of(context, name);
		return l == null || l[1].isEmpty() ? List.of() : List.of(l[1].split(","));
	}

	@Override
	public Collection<MethodDescriptor> getAccessibleMethods(ReflectionContext context, String name) {
		if (MADE.contains(name)) return List.of(new MethodDescriptor("<init>", ValueType.VOID));
		String[] l = this.of(context, name);
		if (l == null || l[2].isEmpty()) return List.of();
		List<MethodDescriptor> out = new ArrayList<>();
		for (String d : l[2].split(",")) out.add(MethodDescriptor.parse("<init>" + d));
		return out;
	}
}
