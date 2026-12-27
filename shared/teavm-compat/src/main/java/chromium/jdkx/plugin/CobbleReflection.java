package chromium.jdkx.plugin;
import java.util.*;
import org.teavm.classlib.ReflectionContext;
import org.teavm.model.MethodDescriptor;
/** Fields and constructors of the mod's own classes, for Gson and Cobblemon. Not for Kotlin's library or Fabric. */
public class CobbleReflection extends ChromiumModReflectionLite {
	/** Gson makes these itself when a field is declared as one of them */
	static final Set<String> MADE = Set.of("java.util.HashMap", "java.util.LinkedHashMap", "java.util.TreeMap", "java.util.HashSet", "java.util.LinkedHashSet", "java.util.TreeSet", "java.util.ArrayList", "java.util.LinkedList", "java.util.ArrayDeque", "java.util.concurrent.ConcurrentHashMap");
	static boolean kotlin(String n) { return !n.startsWith("com.cobblemon."); }
	@Override public Collection<String> getAccessibleFields(ReflectionContext c, String n) { return kotlin(n) ? Collections.emptyList() : super.getAccessibleFields(c, n); }
	@Override public Collection<MethodDescriptor> getAccessibleMethods(ReflectionContext c, String n) { if (MADE.contains(n)) return List.of(new MethodDescriptor("<init>", org.teavm.model.ValueType.VOID)); return kotlin(n) ? Collections.emptyList() : super.getAccessibleMethods(c, n); }
}
