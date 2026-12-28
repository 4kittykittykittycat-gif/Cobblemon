import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.GeneratorAdapter;
import org.objectweb.asm.commons.Method;
import org.objectweb.asm.signature.*;
import org.objectweb.asm.tree.*;

/** KeepTypes &lt;out dir&gt; &lt;annotation prefixes, comma&gt; &lt;woven jars or folders&gt;... : see cobble.rt.Generics */
public class KeepTypes {
	static final String G = "cobble/rt/Generics", T = "cobble/rt/GenericTable";
	static final Type TYPE = Type.getObjectType("java/lang/reflect/Type"), CLASS = Type.getType(Class.class), ANN = Type.getObjectType("java/lang/annotation/Annotation");
	static Map<String, ClassNode> all = new TreeMap<>();
	static Map<String, String> outer = new HashMap<>();
	static Path out; static int anns;

	public static void main(String[] a) throws Exception {
		out = Path.of(a[0]); String[] prefixes = a[1].split(",");
		for (int i = 2; i < a.length; i++) read(Path.of(a[i]));
		for (ClassNode c : all.values()) for (InnerClassNode in : c.innerClasses) if (in.outerName != null) outer.put(in.name, in.outerName);
		// 1. the table, from the classes as they were
		table(prefixes);
		// 2. final fields can be set by reflection in Java, TeaVM has no setter for them; and the calls go to Generics
		int fields = 0, calls = 0, made = emptyConstructors();
		reflected();
		System.out.println("KeepTypes: " + touches() + " places that only set a class up");
		for (ClassNode c : all.values()) {
			if (!c.name.startsWith("kotlin/")) for (FieldNode f : c.fields) if ((f.access & Opcodes.ACC_FINAL) != 0 && (f.access & Opcodes.ACC_STATIC) == 0) { f.access &= ~Opcodes.ACC_FINAL; fields++; }
			for (MethodNode m : c.methods) calls += calls(c, m);
			if (c.name.endsWith("/bedrock/animation/BedrockKeyFrameBoneValue")) remembers(c);
			ClassWriter w = new ClassWriter(0); c.accept(w); write(c.name, w.toByteArray());
		}
		System.out.println("KeepTypes: " + all.size() + " classes, " + fields + " fields opened, " + calls + " calls moved, " + anns + " annotations kept, " + made + " empty constructors added");
	}

	/** In Kotlin a line with only the name of an object sets it up (its game rules, its criteria). TeaVM drops a value that nobody uses, and
	 * the setting up with it. So these lines become a call. */
	static int touches() {
		int n = 0; Set<String> need = new TreeSet<>();
		for (ClassNode c : all.values()) if (c.name.startsWith("com/cobblemon/")) for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions.toArray()) {
			if (!(i instanceof FieldInsnNode f) || f.getOpcode() != Opcodes.GETSTATIC || mod(f.owner) == null || f.owner.equals(c.name)) continue;
			AbstractInsnNode x = i.getNext(); while (x != null && x.getOpcode() < 0) x = x.getNext(); if (x == null) continue;
			boolean unused = x.getOpcode() == Opcodes.POP;
			if (x instanceof VarInsnNode v && v.getOpcode() == Opcodes.ASTORE) { unused = true; for (AbstractInsnNode k : m.instructions) if (k instanceof VarInsnNode w && w.var == v.var && w.getOpcode() == Opcodes.ALOAD) unused = false; }
			if (!unused) continue;
			m.instructions.insertBefore(i, new MethodInsnNode(Opcodes.INVOKESTATIC, f.owner, "cobble$setUp", "()V", (mod(f.owner).access & Opcodes.ACC_INTERFACE) != 0)); need.add(f.owner); n++;
		}
		for (String o : need) { MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "cobble$setUp", "()V", null, null); m.instructions.add(new InsnNode(Opcodes.RETURN)); mod(o).methods.add(m); System.out.println("KeepTypes: set up " + o); }
		return n;
	}

	static ClassNode mod(String n) { return n != null && n.startsWith("com/cobblemon/") ? all.get(n) : null; }
	/** Blocks, screens, entities, commands... never go through Gson */
	static boolean plain(ClassNode c) { while (true) { if (c.superName == null || c.superName.equals("java/lang/Object") || c.superName.equals("java/lang/Enum")) return true; c = mod(c.superName); if (c == null) return false; } }
	/** A Pokemon's model written as JSON (Blastoise, the Substitute doll). Models are Mojang's classes further up, but Gson fills in these */
	static boolean posed(ClassNode c) {
		if (c.name.endsWith("/blockbench/PoseableEntityModel")) return true;
		ClassNode x = c; if (!c.name.contains("/Json")) return false;
		while ((x = mod(x.superName)) != null) if (x.name.endsWith("/blockbench/PoseableEntityModel")) return true;
		return false;
	}
	static final Set<String> MADE_WITH = Set.of("()V", "(Ljava/util/UUID;)V", "(Ljava/util/UUID;Ljava/util/UUID;)V", "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/advancements/critereon/ContextAwarePredicate;)V");
	/** Reflection on every class is more than TeaVM can take. These are the classes that Gson or Cobblemon can get their hands on: the ones
	 * whose class is named somewhere in the code, and everything that their fields hold. TeaVM's side of it is CobbleReflection. */
	static void reflected() throws IOException {
		Set<String> named = new TreeSet<>(), want = new TreeSet<>(); Deque<String> todo = new ArrayDeque<>();
		for (ClassNode c : all.values()) if (c.name.startsWith("com/cobblemon/")) for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions) if (i instanceof LdcInsnNode l && l.cst instanceof Type t && t.getSort() == Type.OBJECT) {
			AbstractInsnNode n = i.getNext(); // the owner of a property that Kotlin only wants the name of
			if (n instanceof LdcInsnNode && n.getNext() instanceof LdcInsnNode) continue;
			named.add(t.getInternalName());
		}
		named.add("com/cobblemon/mod/common/api/pokemon/PokemonSpecies$ShowdownSpecies"); // only ever written
		todo.addAll(named);
		while (!todo.isEmpty()) {
			String n = todo.poll(); ClassNode c = mod(n); if (c == null || !want.add(n)) continue;
			if (posed(c)) for (ClassNode x = c; x != null; x = mod(x.superName)) todo.add(x.name);
			if (!plain(c) && !posed(c)) { System.out.println("KeepTypes: named, but not reflected " + n); continue; }
			todo.add(c.superName);
			for (FieldNode f : c.fields) if ((f.access & (Opcodes.ACC_STATIC | Opcodes.ACC_TRANSIENT)) == 0) {
				var x = java.util.regex.Pattern.compile("com/cobblemon/[A-Za-z0-9_/$]+").matcher(f.signature != null ? f.signature : f.desc); while (x.find()) todo.add(x.group());
			}
		}
		StringBuilder o = new StringBuilder(); int fs = 0, cs = 0, ns = 0;
		for (String n : want) {
			ClassNode c = all.get(n); List<String> f = new ArrayList<>(), k = new ArrayList<>(); boolean en = (c.access & Opcodes.ACC_ENUM) != 0;
			if ((c.access & Opcodes.ACC_INTERFACE) != 0) continue;
			if (plain(c) || posed(c)) for (FieldNode x : c.fields) if (en ? (x.access & Opcodes.ACC_ENUM) != 0 : (x.access & Opcodes.ACC_STATIC) == 0 && !x.name.contains("$")) f.add(x.name);
			if (!en && (c.access & Opcodes.ACC_ABSTRACT) == 0) for (MethodNode m : c.methods) if (m.name.equals("<init>") && MADE_WITH.contains(m.desc)) k.add(m.desc);
			if (f.isEmpty() && k.isEmpty()) continue;
			o.append(n.replace('/', '.')).append(' ').append(String.join(",", f)).append(' ').append(String.join(",", k)).append('\n'); ns++; fs += f.size(); cs += k.size();
		}
		o.append("com.bedrockk.molang.runtime.struct.VariableStruct map \nnet.minecraft.resources.ResourceLocation namespace,path \n");
		Files.createDirectories(out); Files.writeString(out.resolve("cobble-reflected.txt"), o);
		System.out.println("KeepTypes: reflection for " + ns + " classes, " + fs + " fields, " + cs + " constructors");
	}

	/** Java can make an object without calling a constructor, and Gson does that for classes without an empty one. TeaVM can't, so they get one. */
	static int emptyConstructors() {
		Set<String> has = new HashSet<>(); has.add("java/lang/Object"); int n = 0;
		for (ClassNode c : all.values()) for (MethodNode m : c.methods) if (m.name.equals("<init>") && m.desc.equals("()V")) has.add(c.name);
		for (boolean again = true; again;) {
			again = false;
			for (ClassNode c : all.values()) {
				if (!c.name.startsWith("com/cobblemon/") || has.contains(c.name) || !has.contains(c.superName) || (c.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ENUM | Opcodes.ACC_ANNOTATION)) != 0 || c.name.matches(".*\\$\\d+") || c.name.contains("/mixin/")) continue;
				MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "<init>", "()V", null, null);
				m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, c.superName, "<init>", "()V")); m.instructions.add(new InsnNode(Opcodes.RETURN)); m.maxStack = 1; m.maxLocals = 1;
				c.methods.add(m); has.add(c.name); n++; again = true;
			}
		}
		return n;
	}

	/** The place where KeyFrames keeps the order */
	static void remembers(ClassNode c) {
		c.interfaces.add("chromium/fabric/KeyFrames$Remembers"); String d = "[Ljava/lang/Object;"; c.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT, "cobble$sorted", d, null, null));
		MethodNode g = new MethodNode(Opcodes.ACC_PUBLIC, "cobble$sorted", "()" + d, null, null); g.maxStack = 1; g.maxLocals = 1;
		g.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); g.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, c.name, "cobble$sorted", d)); g.instructions.add(new InsnNode(Opcodes.ARETURN)); c.methods.add(g);
		MethodNode s = new MethodNode(Opcodes.ACC_PUBLIC, "cobble$sorted", "(" + d + ")V", null, null); s.maxStack = 2; s.maxLocals = 2;
		s.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); s.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1)); s.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, c.name, "cobble$sorted", d)); s.instructions.add(new InsnNode(Opcodes.RETURN)); c.methods.add(s);
	}

	static int calls(ClassNode c, MethodNode m) {
		int n = 0;
		if (c.name.equals("com/google/gson/internal/$Gson$Types")) {
			String to = m.name.equals("getCollectionElementType") ? "element" : m.name.equals("getMapKeyAndValueTypes") ? "keyValue" : null;
			if (to != null) {
				m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables = null;
				m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
				m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, G, to, m.desc)); m.instructions.add(new InsnNode(Opcodes.ARETURN));
				m.maxStack = 2; return 1;
			}
		}
		// checks the number of arguments against the class, which is only known for the mod's own classes
		if (c.name.equals("com/google/gson/reflect/TypeToken") && m.name.equals("getParameterized")) {
			m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables = null;
			m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
			m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, G, "parameterized", "(Ljava/lang/reflect/Type;[Ljava/lang/reflect/Type;)Lcom/google/gson/reflect/TypeToken;")); m.instructions.add(new InsnNode(Opcodes.ARETURN));
			m.maxStack = 2; return 1;
		}
		// asked for every Pokemon in every picture, see CobbleFast
		if (c.name.equals("com/cobblemon/mod/common/util/PlayerExtensionsKt") && m.name.equals("isLookingAt")) {
			m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables = null;
			m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1)); m.instructions.add(new VarInsnNode(Opcodes.FLOAD, 2)); m.instructions.add(new VarInsnNode(Opcodes.FLOAD, 3));
			m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "chromium/fabric/CobbleFast", "isLookingAt", m.desc)); m.instructions.add(new InsnNode(Opcodes.IRETURN));
			m.maxStack = 4; System.out.println("KeepTypes: isLookingAt is quick"); return 1;
		}
		if (c.name.equals("com/cobblemon/mod/common/client/CobblemonClient") && m.name.equals("beforeChatRender")) for (AbstractInsnNode i : m.instructions)
			if (i instanceof MethodInsnNode s && s.owner.endsWith("/PartyOverlay") && s.name.equals("render")) { s.setOpcode(Opcodes.INVOKESTATIC); s.desc = "(L" + s.owner + ";" + s.desc.substring(1); s.owner = "chromium/fabric/CobbleFast"; s.name = "party"; n++; System.out.println("KeepTypes: the party is drawn to the side"); }
		if (c.name.equals("com/cobblemon/mod/common/client/util/ClientDistributionUtilsKt") && m.name.equals("exists")) {
			m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables = null; m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
			m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "chromium/fabric/CobbleFast", "exists", m.desc)); m.instructions.add(new InsnNode(Opcodes.IRETURN)); m.maxStack = 1; System.out.println("KeepTypes: files are looked for once"); return 1;
		}
		// files that an older version of ours wrote may have the end of an even older text behind them
		if (c.name.matches("com/cobblemon/mod/common/(Cobblemon|api/storage/player/adapter/JsonPlayerData|api/spawning/preset/BestSpawnerConfig.*)")) for (AbstractInsnNode i : m.instructions) {
			if (i instanceof MethodInsnNode s && s.owner.equals("com/google/gson/Gson") && s.name.equals("fromJson") && s.desc.startsWith("(Ljava/io/Reader;")) {
				s.setOpcode(Opcodes.INVOKESTATIC); s.owner = "chromium/fabric/CobbleFast"; s.name = "json"; s.desc = "(Lcom/google/gson/Gson;Ljava/io/Reader;Ljava/lang/reflect/Type;)Ljava/lang/Object;"; n++; System.out.println("KeepTypes: reads old files in " + c.name);
			}
		}
		if (c.name.equals("com/cobblemon/mod/common/client/CobblemonClient") && m.name.equals("reloadCodedAssets")) { m.instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, "chromium/fabric/CobbleFast", "reloaded", "()V")); n++; }
		if (c.name.endsWith("/bedrock/animation/BedrockKeyFrameBoneValue") && m.name.equals("resolve")) {
			m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables = null; m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); m.instructions.add(new VarInsnNode(Opcodes.DLOAD, 1)); m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
			m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "chromium/fabric/KeyFrames", "resolve", "(Ljava/util/Map;" + m.desc.substring(1))); m.instructions.add(new InsnNode(Opcodes.ARETURN)); m.maxStack = 4; System.out.println("KeepTypes: a bone's points in time are sorted once"); return 1;
		}
		// choosing a wild Pokemon, see CobbleFast
		if (c.name.matches("com/cobblemon/mod/common/api/conditional/RegistryLike(Tag|Identifier)Condition") && m.name.equals("fits") && m.desc.endsWith("Registry;)Z") && (m.access & Opcodes.ACC_STATIC) == 0) {
			m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables = null; for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
			m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "chromium/fabric/CobbleFast", "fits", "(L" + c.name + ";Ljava/lang/Object;Lnet/minecraft/core/Registry;)Z")); m.instructions.add(new InsnNode(Opcodes.IRETURN)); m.maxStack = 3; System.out.println("KeepTypes: remembered in " + c.name); return 1;
		}
		if (c.name.equals("com/cobblemon/mod/common/api/spawning/influence/RestrictedSpawnBlocksInfluence") && m.name.equals("affectSpawnable")) {
			m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables = null; m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1)); m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
			m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "chromium/fabric/CobbleFast", "notOnRails", m.desc)); m.instructions.add(new InsnNode(Opcodes.IRETURN)); m.maxStack = 2; System.out.println("KeepTypes: rails are looked for once"); return 1;
		}
		// small things of Java that TeaVM doesn't have
		for (AbstractInsnNode i : m.instructions) {
			if (i instanceof TypeInsnNode t && t.desc.equals("java/security/InvalidParameterException")) { t.desc = "java/lang/IllegalArgumentException"; n++; }
			if (!(i instanceof MethodInsnNode s)) continue;
			if (s.owner.equals("java/security/InvalidParameterException")) s.owner = "java/lang/IllegalArgumentException";
			if (s.owner.equals("java/io/PrintWriter") && s.name.equals("<init>") && s.desc.equals("(Ljava/io/File;)V")) { m.instructions.insertBefore(i, new MethodInsnNode(Opcodes.INVOKESTATIC, "cobble/rt/Java", "writer", "(Ljava/io/File;)Ljava/io/Writer;")); s.desc = "(Ljava/io/Writer;)V"; n++; }
			if (s.owner.equals("java/util/concurrent/ConcurrentHashMap") && s.name.equals("forEachValue")) { s.setOpcode(Opcodes.INVOKESTATIC); s.owner = "cobble/rt/Java"; s.desc = "(Ljava/util/concurrent/ConcurrentHashMap;" + s.desc.substring(1); n++; }
		}
		// Cobblemon doesn't send its data to a player in the same program. Here the page and the world are two programs
		if (c.name.equals("com/cobblemon/mod/common/data/CobblemonDataProvider") && m.name.equals("sync")) {
			int k = 0;
			for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode s && s.name.equals("isMemoryConnection")) { m.instructions.insertBefore(i, new InsnNode(Opcodes.POP)); m.instructions.set(i, new InsnNode(Opcodes.ICONST_0)); k++; }
			if (k != 1) throw new IllegalStateException("CobblemonDataProvider.sync looks different");
		}
		for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode s) {
			String key = s.owner + "." + s.name, to = switch (key) {
				case "java/lang/reflect/Field.getGenericType" -> "field";
				case "java/lang/Class.getGenericSuperclass" -> "superclass";
				case "java/lang/Class.getGenericInterfaces" -> "interfaces";
				case "java/lang/Class.getTypeParameters" -> "params";
				case "java/lang/reflect/Field.getAnnotations", "java/lang/reflect/Field.getDeclaredAnnotations" -> "annotations";
				case "java/lang/reflect/Field.getAnnotation", "java/lang/reflect/Method.getAnnotation" -> "annotation";
				default -> null; };
			if (to == null) continue;
			s.setOpcode(Opcodes.INVOKESTATIC); s.desc = "(L" + s.owner + ";" + s.desc.substring(1); s.owner = G; s.name = to; n++;
		}
		return n;
	}

	static class Entry { ClassNode c; String params; String[] supers; Map<String, String> sig = new LinkedHashMap<>(), flags = new LinkedHashMap<>(); Map<String, List<AnnotationNode>> ann = new LinkedHashMap<>(); }

	static void table(String[] prefixes) throws Exception {
		List<Entry> list = new ArrayList<>();
		for (ClassNode c : all.values()) {
			if (c.name.startsWith("kotlin/") || c.name.startsWith("com/google/gson/internal/")) continue;
			Entry e = new Entry(); e.c = c;
			Set<String> late = new HashSet<>();
			for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode s && s.name.equals("throwUninitializedPropertyAccessException") && s.getPrevious() instanceof LdcInsnNode l) late.add((String) l.cst);
			for (FieldNode f : c.fields) {
				if (f.signature != null && !f.signature.contains("juuxel/")) e.sig.put(f.name, f.signature);
				if ((f.access & Opcodes.ACC_STATIC) != 0) continue;
				String fl = ((f.access & Opcodes.ACC_FINAL) != 0 ? "f" : "") + (late.contains(f.name) ? "l" : ""); if (!fl.isEmpty()) e.flags.put(f.name, fl);
			}
			for (FieldNode f : c.fields) if (f.visibleAnnotations != null) for (AnnotationNode n : f.visibleAnnotations) for (String p : prefixes) if (n.desc.startsWith("L" + p)) e.ann.computeIfAbsent(f.name, k -> new ArrayList<>()).add(n);
			if (c.signature != null) {
				List<String> names = new ArrayList<>(), sup = new ArrayList<>();
				new SignatureReader(c.signature).accept(new SignatureVisitor(Opcodes.ASM9) { @Override public void visitFormalTypeParameter(String n) { names.add(n); } });
				e.params = names.isEmpty() ? null : String.join(",", names); e.supers = split(c.signature);
			} else if (Collection.class != null && !c.name.equals("java/lang/Object") && c.superName != null) {
				e.supers = new String[1 + c.interfaces.size()]; e.supers[0] = "L" + c.superName + ";"; for (int i = 0; i < c.interfaces.size(); i++) e.supers[i + 1] = "L" + c.interfaces.get(i) + ";";
			}
			boolean generic = c.signature != null || !e.sig.isEmpty() || !e.ann.isEmpty() || !e.flags.isEmpty(); if (generic) list.add(e);
		}
		ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES) { @Override protected String getCommonSuperClass(String x, String y) { return "java/lang/Object"; } };
		w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, T, null, "java/lang/Object", null);
		w.visitField(Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "INDEX", "Ljava/util/HashMap;", null, null);
		// the class names go in as text, so that a class isn't pulled into the build only for being listed
		StringBuilder names = new StringBuilder(); for (Entry e : list) names.append(e.c.name.replace('/', '.')).append('\n');
		GeneratorAdapter g = gen(w, "<clinit>", "()V"); Type map = Type.getType(HashMap.class);
		g.newInstance(map); g.dup(); g.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false); g.putStatic(Type.getObjectType(T), "INDEX", map);
		int base = 0; for (String part : parts(names.toString())) { g.push(part); g.push(base); g.visitMethodInsn(Opcodes.INVOKESTATIC, T, "add", "(Ljava/lang/String;I)V", false); base += part.chars().filter(x -> x == '\n').count(); }
		g.returnValue(); g.endMethod();
		g = gen(w, "add", "(Ljava/lang/String;I)V"); int pos = g.newLocal(Type.INT_TYPE), end = g.newLocal(Type.INT_TYPE); g.push(0); g.storeLocal(pos); Label loop = g.mark(), done = g.newLabel();
		g.loadArg(0); g.push(10); g.loadLocal(pos); g.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "indexOf", "(II)I", false); g.storeLocal(end); g.loadLocal(end); g.ifZCmp(GeneratorAdapter.LT, done);
		g.getStatic(Type.getObjectType(T), "INDEX", map); g.loadArg(0); g.loadLocal(pos); g.loadLocal(end); g.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "substring", "(II)Ljava/lang/String;", false);
		g.loadArg(1); g.box(Type.INT_TYPE); g.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/HashMap", "put", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false); g.pop(); g.iinc(1, 1);
		g.loadLocal(end); g.push(1); g.math(GeneratorAdapter.ADD, Type.INT_TYPE); g.storeLocal(pos); g.goTo(loop); g.mark(done); g.returnValue(); g.endMethod();
		dispatch(w, list, "field", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/reflect/Type;", e -> !e.sig.isEmpty(), (e, x) -> byName(x, e.sig, s -> type(x, e, s)));
		dispatch(w, list, "supers", "(Ljava/lang/String;)[Ljava/lang/reflect/Type;", e -> e.supers != null, (e, x) -> { array(x, TYPE, Arrays.asList(e.supers), s -> type(x, e, s)); x.returnValue(); });
		dispatch(w, list, "params", "(Ljava/lang/String;)Ljava/lang/String;", e -> e.params != null, (e, x) -> { x.push(e.params); x.returnValue(); });
		dispatch(w, list, "flags", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", e -> !e.flags.isEmpty(), (e, x) -> byName(x, e.flags, x::push));
		dispatch(w, list, "annotations", "(Ljava/lang/String;Ljava/lang/String;)[Ljava/lang/annotation/Annotation;", e -> !e.ann.isEmpty(), (e, x) -> byName(x, e.ann, l -> array(x, ANN, l, n -> { String i = annotation(n); x.visitTypeInsn(Opcodes.NEW, i); x.dup(); x.visitMethodInsn(Opcodes.INVOKESPECIAL, i, "<init>", "()V", false); })));
		w.visitEnd(); write(T, w.toByteArray());
	}

	interface Body { void put(Entry e, GeneratorAdapter g); }
	static <V> void byName(GeneratorAdapter g, Map<String, V> m, java.util.function.Consumer<V> f) {
		for (var x : m.entrySet()) { Label no = g.newLabel(); g.push(x.getKey()); g.loadArg(0); g.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false); g.ifZCmp(GeneratorAdapter.EQ, no); f.accept(x.getValue()); g.returnValue(); g.mark(no); }
		g.visitInsn(Opcodes.ACONST_NULL); g.returnValue();
	}
	static <V> void array(GeneratorAdapter g, Type t, List<V> l, java.util.function.Consumer<V> f) { g.push(l.size()); g.newArray(t); for (int i = 0; i < l.size(); i++) { g.dup(); g.push(i); f.accept(l.get(i)); g.arrayStore(t); } }
	/** name(className, ...): finds the class's number, then a two-step switch, since one method may not get too long */
	static void dispatch(ClassWriter w, List<Entry> list, String name, String desc, java.util.function.Predicate<Entry> has, Body body) {
		String rest = "(" + desc.substring(desc.indexOf(';') + 1); boolean arg = !rest.startsWith("()");
		GeneratorAdapter g = gen(w, name, desc); int n = g.newLocal(Type.INT_TYPE); Type map = Type.getType(HashMap.class); Label no = g.newLabel();
		g.getStatic(Type.getObjectType(T), "INDEX", map); g.loadArg(0); g.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/HashMap", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", false); g.dup(); g.ifNull(no); g.unbox(Type.INT_TYPE); g.storeLocal(n);
		int groups = (list.size() + 255) / 256; Label dflt = g.newLabel(); Label[] ls = new Label[groups]; for (int i = 0; i < groups; i++) ls[i] = g.newLabel();
		g.loadLocal(n); g.push(8); g.math(GeneratorAdapter.SHR, Type.INT_TYPE); g.visitTableSwitchInsn(0, groups - 1, dflt, ls);
		String gd = "(I" + rest.substring(1);
		for (int i = 0; i < groups; i++) { g.mark(ls[i]); g.loadLocal(n); if (arg) g.loadArg(1); g.visitMethodInsn(Opcodes.INVOKESTATIC, T, name + "$" + i, gd, false); g.returnValue(); }
		g.mark(no); g.pop(); g.mark(dflt); g.visitInsn(Opcodes.ACONST_NULL); g.returnValue(); g.endMethod();
		for (int i = 0; i < groups; i++) {
			GeneratorAdapter h = gen(w, name + "$" + i, gd); Label d = h.newLabel(); int lo = i * 256, hi = Math.min(lo + 256, list.size()); Label[] hs = new Label[hi - lo];
			for (int k = lo; k < hi; k++) hs[k - lo] = has.test(list.get(k)) ? h.newLabel() : d;
			h.loadArg(0); h.visitTableSwitchInsn(lo, hi - 1, d, hs);
			for (int k = lo; k < hi; k++) if (hs[k - lo] != d) { h.mark(hs[k - lo]); if (arg) h.loadArg(1); h.visitMethodInsn(Opcodes.INVOKESTATIC, T, name + "_" + k, rest, false); h.returnValue(); }
			h.mark(d); h.visitInsn(Opcodes.ACONST_NULL); h.returnValue(); h.endMethod();
		}
		for (int k = 0; k < list.size(); k++) if (has.test(list.get(k))) { GeneratorAdapter h = gen(w, name + "_" + k, rest); body.put(list.get(k), h); h.endMethod(); }
	}
	static GeneratorAdapter gen(ClassWriter w, String name, String desc) { int acc = Opcodes.ACC_STATIC; return new GeneratorAdapter(w.visitMethod(acc, name, desc, null, null), acc, name, desc); }

	/** pushes the java.lang.reflect.Type of a signature */
	static int type(GeneratorAdapter g, Entry e, String s) { return type(g, e, s, 0); }
	static void call(GeneratorAdapter g, String n, String d) { g.visitMethodInsn(Opcodes.INVOKESTATIC, G, n, d, false); }
	static int type(GeneratorAdapter g, Entry e, String s, int p) {
		char c = s.charAt(p);
		if (c == '[') { int b = p; while (s.charAt(b) == '[') b++; if (s.charAt(b) != 'L' && s.charAt(b) != 'T') { g.push(Type.getType(s.substring(p, b + 1))); call(g, "raw", "(Ljava/lang/Class;)Ljava/lang/reflect/Type;"); return b + 1; } int q = type(g, e, s, p + 1); call(g, "array", "(Ljava/lang/reflect/Type;)Ljava/lang/reflect/Type;"); return q; }
		if (c == 'T') { int q = s.indexOf(';', p); String n = s.substring(p + 1, q); String own = declares(e, n); if (own == null) { g.push(Type.getType(Object.class)); call(g, "raw", "(Ljava/lang/Class;)Ljava/lang/reflect/Type;"); } else { g.push(Type.getObjectType(own)); g.push(n); call(g, "var", "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/reflect/Type;"); } return q + 1; }
		if (c != 'L') { g.push(Type.getType(s.substring(p, p + 1))); call(g, "raw", "(Ljava/lang/Class;)Ljava/lang/reflect/Type;"); return p + 1; }
		// name<args>.Inner<args>;  -> the last part counts
		StringBuilder name = new StringBuilder(); int q = p + 1; int args = -1;
		while (true) { char x = s.charAt(q); if (x == ';') break; if (x == '<') { args = q + 1; int depth = 1; q++; while (depth > 0) { char y = s.charAt(q++); if (y == '<') depth++; else if (y == '>') depth--; } continue; } if (x == '.') { name.append('$'); args = -1; } else name.append(x); q++; }
		String raw = name.toString();
		if (args < 0) { g.push(Type.getObjectType(raw)); call(g, "raw", "(Ljava/lang/Class;)Ljava/lang/reflect/Type;"); return q + 1; }
		String own = outer.get(raw); if (own == null) g.visitInsn(Opcodes.ACONST_NULL); else g.push(Type.getObjectType(own)); g.push(Type.getObjectType(raw));
		int count = 0, r = args; while (s.charAt(r) != '>') { char x = s.charAt(r); if (x == '*') r++; else { if (x == '+' || x == '-') r++; r = skip(s, r); } count++; }
		g.push(count); g.newArray(TYPE); r = args;
		for (int i = 0; i < count; i++) { g.dup(); g.push(i); char x = s.charAt(r);
			if (x == '*') { r++; g.push(Type.getType(Object.class)); call(g, "raw", "(Ljava/lang/Class;)Ljava/lang/reflect/Type;"); call(g, "upper", "(Ljava/lang/reflect/Type;)Ljava/lang/reflect/Type;"); }
			else { if (x == '+' || x == '-') r++; r = type(g, e, s, r); if (x == '+' || x == '-') call(g, x == '+' ? "upper" : "lower", "(Ljava/lang/reflect/Type;)Ljava/lang/reflect/Type;"); }
			g.arrayStore(TYPE); }
		call(g, "param", "(Ljava/lang/Class;Ljava/lang/Class;[Ljava/lang/reflect/Type;)Ljava/lang/reflect/Type;"); return q + 1;
	}
	static int skip(String s, int p) { while (s.charAt(p) == '[') p++; char c = s.charAt(p); if (c != 'L' && c != 'T') return p + 1; int d = 0; for (;; p++) { char x = s.charAt(p); if (x == '<') d++; else if (x == '>') d--; else if (x == ';' && d == 0) return p + 1; } }
	static String declares(Entry e, String n) { String c = e.c.name; while (c != null) { ClassNode k = all.get(c); if (k != null && k.signature != null && k.signature.startsWith("<")) { boolean[] f = {false}; new SignatureReader(k.signature).accept(new SignatureVisitor(Opcodes.ASM9) { @Override public void visitFormalTypeParameter(String x) { if (x.equals(n)) f[0] = true; } }); if (f[0]) return c; } c = outer.get(c); } return null; }
	static String[] split(String sig) { int p = 0; if (sig.charAt(0) == '<') { int d = 0; do { char c = sig.charAt(p++); if (c == '<') d++; else if (c == '>') d--; } while (d > 0); } List<String> l = new ArrayList<>(); while (p < sig.length()) { int q = skip(sig, p); l.add(sig.substring(p, q)); p = q; } return l.toArray(new String[0]); }
	static List<String> parts(String s) { List<String> l = new ArrayList<>(); while (s.length() > 40000) { int q = s.lastIndexOf('\n', 40000) + 1; l.add(s.substring(0, q)); s = s.substring(q); } if (!s.isEmpty()) l.add(s); return l; }

	/** a class that is this annotation with these values */
	static String annotation(AnnotationNode n) {
		String type = Type.getType(n.desc).getInternalName(), name = "cobble/rt/Ann" + anns++; ClassNode def = all.get(type); if (def == null) throw new IllegalStateException("annotation " + type + " is not in the woven classes");
		Map<String, Object> v = new HashMap<>(); for (MethodNode m : def.methods) if (m.annotationDefault != null) v.put(m.name, m.annotationDefault); if (n.values != null) for (int i = 0; i < n.values.size(); i += 2) v.put((String) n.values.get(i), n.values.get(i + 1));
		ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS); w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, name, null, "java/lang/Object", new String[] { type });
		GeneratorAdapter g = new GeneratorAdapter(w.visitMethod(1, "<init>", "()V", null, null), 1, "<init>", "()V"); g.loadThis(); g.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false); g.returnValue(); g.endMethod();
		g = new GeneratorAdapter(w.visitMethod(1, "annotationType", "()Ljava/lang/Class;", null, null), 1, "annotationType", "()Ljava/lang/Class;"); g.push(Type.getObjectType(type)); g.returnValue(); g.endMethod();
		for (MethodNode m : def.methods) { if ((m.access & Opcodes.ACC_ABSTRACT) == 0) continue; g = new GeneratorAdapter(w.visitMethod(1, m.name, m.desc, null, null), 1, m.name, m.desc); value(g, Type.getReturnType(m.desc), v.get(m.name)); g.returnValue(); g.endMethod(); }
		w.visitEnd(); try { write(name, w.toByteArray()); } catch (IOException x) { throw new UncheckedIOException(x); } return name;
	}
	static void value(GeneratorAdapter g, Type t, Object v) {
		if (v == null) throw new IllegalStateException("no value");
		if (t.getSort() == Type.ARRAY) { List<?> l = v instanceof List<?> x ? x : null; Type el = t.getElementType(); int n = l == null ? java.lang.reflect.Array.getLength(v) : l.size(); g.push(n); g.newArray(el); for (int i = 0; i < n; i++) { g.dup(); g.push(i); value(g, el, l == null ? java.lang.reflect.Array.get(v, i) : l.get(i)); g.arrayStore(el); } }
		else if (v instanceof String s) g.push(s); else if (v instanceof Type c) g.push(c); else if (v instanceof String[] en) g.getStatic(Type.getType(en[0]), en[1], Type.getType(en[0]));
		else if (v instanceof Long x) g.push(x); else if (v instanceof Float x) g.push(x); else if (v instanceof Double x) g.push(x); else if (v instanceof Boolean x) g.push(x); else if (v instanceof Character x) g.push((int) x); else if (v instanceof Number x) g.push(x.intValue());
		else throw new IllegalStateException("annotation value " + v.getClass());
	}

	static void read(Path p) throws IOException {
		if (Files.isDirectory(p)) { try (var s = Files.walk(p)) { for (Path f : (Iterable<Path>) s::iterator) if (f.toString().endsWith(".class")) add(Files.readAllBytes(f)); } }
		else try (ZipFile z = new ZipFile(p.toFile())) { for (var e : Collections.list(z.entries())) if (e.getName().endsWith(".class") && !e.getName().contains("module-info") && !e.getName().startsWith("META-INF/")) add(z.getInputStream(e).readAllBytes()); }
	}
	static void add(byte[] b) { ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0); all.putIfAbsent(c.name, c); }
	static void write(String name, byte[] b) throws IOException { Path f = out.resolve(name + ".class"); Files.createDirectories(f.getParent()); Files.write(f, b); }
}
