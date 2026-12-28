import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;
import org.objectweb.asm.tree.*;

/** Captured &lt;our game.jar&gt; &lt;Mojang's jar with names&gt; &lt;out.jar&gt;: classes that we compiled ourselves call a variable that an
 * inner class uses val$v1. Mixins look for Mojang's name (val$target), so they get it back. The same for lambdas: every
 * version of Java numbers them its own way, so they are matched by what is in them. */
public class Captured {
	public static void main(String[] a) throws Exception {
		int n = 0;
		try (ZipFile ours = new ZipFile(a[0]); ZipFile orig = new ZipFile(a[1]); ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(a[2])))) {
			out.setLevel(1);
			// an inner class in an inner class uses the outer one's variables, so all the names have to be known first
			Map<String, String> all = new HashMap<>();
			for (ZipEntry e : Collections.list(ours.entries())) if (e.getName().contains("$") && e.getName().endsWith(".class") && orig.getEntry(e.getName()) != null)
				vals(node(ours.getInputStream(e).readAllBytes()), node(orig.getInputStream(orig.getEntry(e.getName())).readAllBytes()), all);
			for (ZipEntry e : Collections.list(ours.entries())) {
				byte[] b = ours.getInputStream(e).readAllBytes(); ZipEntry o = orig.getEntry(e.getName());
				if (o != null) {
					byte[] ob = orig.getInputStream(o).readAllBytes(); if (Arrays.equals(b, ob)) { out.putNextEntry(new ZipEntry(e.getName())); out.write(b); out.closeEntry(); continue; }
					ClassNode x = node(b), y = node(ob); Map<String, String> m = new HashMap<>(); vals(x, y, m);
					if (p.size() == q.size()) for (int i = 0; i < p.size(); i++) { if (!p.get(i).desc.equals(q.get(i).desc)) { m.clear(); break; } if (!p.get(i).name.equals(q.get(i).name)) m.put(x.name + "." + p.get(i).name, q.get(i).name); }
					lambdas(x, y, m);
					if (!m.isEmpty() || uses(x, all)) { ClassWriter w = new ClassWriter(0); new ClassReader(b).accept(new ClassRemapper(w, new SimpleRemapper(with(all, m))), 0); b = w.toByteArray(); n++; }
					b = originals(node(b), y, b);
				}
				out.putNextEntry(new ZipEntry(e.getName())); out.write(b); out.closeEntry();
			}
		}
		System.out.println("Lambdas: " + same + " the same as Mojang's, " + order + " matched by their order, " + ours + " only ours");
		System.out.println("Originals: " + kept + " methods that we didn't change are Mojang's own again, " + changed + " are ours");
		System.out.println("Captured: " + n + " classes with Mojang's names again");
	}
	static void vals(ClassNode x, ClassNode y, Map<String, String> to) {
		List<FieldNode> p = val(x), q = val(y); Map<String, String> m = new HashMap<>(); if (p.size() != q.size()) return;
		for (int i = 0; i < p.size(); i++) { if (!p.get(i).desc.equals(q.get(i).desc)) return; if (!p.get(i).name.equals(q.get(i).name)) m.put(x.name + "." + p.get(i).name, q.get(i).name); }
		to.putAll(m);
	}
	static Map<String, String> with(Map<String, String> a, Map<String, String> b) { Map<String, String> m = new HashMap<>(a); m.putAll(b); return m; }
	static boolean uses(ClassNode c, Map<String, String> all) { for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions) if (i instanceof FieldInsnNode f && all.containsKey(f.owner + "." + f.name)) return true; return false; }
	static int kept, changed;
	/** Mojang's compiler leaves variables out of its tables once they aren't used any more, and some mixins count on that. So a method
	 * of a class we changed that still does the same is taken from Mojang's. */
	static byte[] originals(ClassNode x, ClassNode y, byte[] b) {
		Map<String, MethodNode> o = new HashMap<>(); for (MethodNode m : y.methods) o.put(m.name + m.desc, m);
		Set<String> here = new HashSet<>(); for (MethodNode m : x.methods) here.add(m.name + m.desc); for (FieldNode f : x.fields) here.add(f.name + f.desc);
		boolean any = false;
		for (int i = 0; i < x.methods.size(); i++) {
			MethodNode m = x.methods.get(i), q = o.get(m.name + m.desc); if (m.instructions.size() == 0) continue;
			if (q == null || q.instructions.size() == 0 || (q.access & Opcodes.ACC_STATIC) != (m.access & Opcodes.ACC_STATIC) || m.tryCatchBlocks.size() != q.tryCatchBlocks.size() || !full(m).equals(full(q))) { changed++; continue; }
			boolean fits = true; // everything of this class that it uses has to be in ours
			for (AbstractInsnNode k : q.instructions) {
				if (k instanceof MethodInsnNode s && s.owner.equals(x.name) && s.name.contains("$") && !here.contains(s.name + s.desc) || k instanceof FieldInsnNode f && f.owner.equals(x.name) && f.name.contains("$") && !here.contains(f.name + f.desc)) fits = false;
				if (k instanceof InvokeDynamicInsnNode d) for (Object a : d.bsmArgs) if (a instanceof Handle h && h.getOwner().equals(x.name) && !here.contains(h.getName() + h.getDesc())) fits = false;
			}
			if (!fits) { changed++; continue; }
			q.access = m.access; x.methods.set(i, q); kept++; any = true;
		}
		if (any) { ClassWriter w = new ClassWriter(0); x.accept(w); b = w.toByteArray(); }
		ClassNode c = new ClassNode(); new ClassReader(b).accept(c, ClassReader.EXPAND_FRAMES); for (MethodNode m : c.methods) dead(m);
		ClassWriter w = new ClassWriter(0); c.accept(w); return w.toByteArray();
	}
	/** Takes variables that nobody reads any more out of a method's tables, like Mojang's build does. */
	static void dead(MethodNode m) {
		int n = m.instructions.size(); if (n == 0) return; AbstractInsnNode[] a = m.instructions.toArray(); Map<AbstractInsnNode, Integer> at = new HashMap<>(); boolean frames = false;
		for (int i = 0; i < n; i++) { at.put(a[i], i); if (a[i] instanceof FrameNode) frames = true; } if (!frames) return;
		BitSet[] live = new BitSet[n + 1]; for (int i = 0; i <= n; i++) live[i] = new BitSet();
		List<List<Integer>> handlers = new ArrayList<>(); for (int i = 0; i < n; i++) handlers.add(new ArrayList<>()); for (TryCatchBlockNode t : m.tryCatchBlocks) for (int i = at.get(t.start); i < at.get(t.end); i++) handlers.get(i).add(at.get(t.handler));
		for (boolean again = true; again;) {
			again = false;
			for (int i = n - 1; i >= 0; i--) {
				BitSet v = new BitSet(); int op = a[i].getOpcode();
				if (a[i] instanceof JumpInsnNode j) v.or(live[at.get(j.label)]); else if (a[i] instanceof TableSwitchInsnNode t) { v.or(live[at.get(t.dflt)]); for (LabelNode l : t.labels) v.or(live[at.get(l)]); } else if (a[i] instanceof LookupSwitchInsnNode t) { v.or(live[at.get(t.dflt)]); for (LabelNode l : t.labels) v.or(live[at.get(l)]); }
				if (!(op == Opcodes.GOTO || op == Opcodes.ATHROW || op >= Opcodes.IRETURN && op <= Opcodes.RETURN || op == Opcodes.TABLESWITCH || op == Opcodes.LOOKUPSWITCH)) v.or(live[i + 1]);
				if (a[i] instanceof VarInsnNode x) { if (op >= Opcodes.ILOAD && op <= Opcodes.ALOAD) v.set(x.var); else if (op >= Opcodes.ISTORE && op <= Opcodes.ASTORE) v.clear(x.var); } else if (a[i] instanceof IincInsnNode x) v.set(x.var);
				for (int h : handlers.get(i)) v.or(live[h]);
				if (!v.equals(live[i])) { live[i] = v; again = true; }
			}
		}
		for (int i = 0; i < n; i++) if (a[i] instanceof FrameNode f && f.local != null) {
			List<Object> l = new ArrayList<>(f.local); int slot = 0;
			for (int k = 0; k < l.size(); k++) { Object t = l.get(k); int size = t == Opcodes.LONG || t == Opcodes.DOUBLE ? 2 : 1; if (!(slot == 0 && (m.access & Opcodes.ACC_STATIC) == 0) && t != Opcodes.TOP && !live[i].get(slot)) { l.set(k, Opcodes.TOP); if (size == 2) { l.add(k + 1, Opcodes.TOP); k++; } } slot += size; }
			while (!l.isEmpty() && l.get(l.size() - 1) == Opcodes.TOP) l.remove(l.size() - 1); f.local = l;
		}
	}
	/** body() with the variables and jumps too */
	static String full(MethodNode m) {
		Map<LabelNode, Integer> at = new HashMap<>(); int p = 0; for (AbstractInsnNode i : m.instructions) { if (i instanceof LabelNode l) at.put(l, p); else if (i.getOpcode() >= 0) p++; }
		StringBuilder t = new StringBuilder(body(m));
		for (AbstractInsnNode i : m.instructions) {
			if (i instanceof VarInsnNode v) t.append('v').append(v.var); else if (i instanceof IincInsnNode v) t.append('i').append(v.var).append('+').append(v.incr); else if (i instanceof JumpInsnNode j) t.append('j').append(at.get(j.label));
			else if (i instanceof TableSwitchInsnNode s) { t.append('t').append(s.min).append(at.get(s.dflt)); for (LabelNode l : s.labels) t.append(',').append(at.get(l)); } else if (i instanceof LookupSwitchInsnNode s) { t.append('l').append(s.keys).append(at.get(s.dflt)); for (LabelNode l : s.labels) t.append(',').append(at.get(l)); }
			if (i.getOpcode() == Opcodes.GOTO) t.append('g');
		}
		return t.toString();
	}
	static int same, order, ours;
	static String kind(MethodNode m) { return m.name.substring(0, m.name.lastIndexOf('$') + 1) + m.desc + (m.access & Opcodes.ACC_STATIC); }
	static int number(MethodNode m) { String n = m.name.substring(m.name.lastIndexOf('$') + 1); return n.matches("\\d+") ? Integer.parseInt(n) : -1; }
	/** what a method does, without the numbers of lambdas in it */
	static String body(MethodNode m) {
		StringBuilder t = new StringBuilder();
		for (AbstractInsnNode i : m.instructions) {
			if (i instanceof MethodInsnNode s) t.append(s.owner).append('.').append(s.name.replaceAll("\\$\\d+$", "")).append(s.desc); else if (i instanceof FieldInsnNode f) t.append(f.owner).append('.').append(f.name).append(f.desc);
			else if (i instanceof LdcInsnNode l) t.append(l.cst); else if (i instanceof TypeInsnNode c) t.append(c.desc); else if (i instanceof IntInsnNode c) t.append(c.operand);
			else if (i instanceof InvokeDynamicInsnNode d) { t.append(d.name).append(d.desc); for (Object a : d.bsmArgs) t.append(a instanceof Handle h ? h.getOwner() + h.getName().replaceAll("\\$\\d+$", "") + h.getDesc() : a); }
			if (i.getOpcode() >= 0 && i.getOpcode() != Opcodes.GOTO) t.append(i.getOpcode()).append(' ');
		}
		return t.toString();
	}
	static void lambdas(ClassNode x, ClassNode y, Map<String, String> map) {
		Map<String, List<MethodNode>> a = new LinkedHashMap<>(), b = new LinkedHashMap<>();
		for (MethodNode m : x.methods) if (m.name.startsWith("lambda$") && number(m) >= 0) a.computeIfAbsent(kind(m), k -> new ArrayList<>()).add(m);
		for (MethodNode m : y.methods) if (m.name.startsWith("lambda$") && number(m) >= 0) b.computeIfAbsent(kind(m), k -> new ArrayList<>()).add(m);
		int extra = 100000;
		for (var g : a.entrySet()) {
			List<MethodNode> l = g.getValue(), r = new ArrayList<>(b.getOrDefault(g.getKey(), List.of())); l.sort(Comparator.comparingInt(Captured::number)); r.sort(Comparator.comparingInt(Captured::number));
			List<MethodNode> left = new ArrayList<>(); Map<MethodNode, String> bodies = new HashMap<>(); for (MethodNode m : r) bodies.put(m, body(m));
			for (MethodNode m : l) { String t = body(m); MethodNode hit = null; for (MethodNode o : r) if (bodies.get(o).equals(t)) { hit = o; break; } if (hit == null) left.add(m); else { r.remove(hit); same++; put(map, x, m, hit.name); } }
			boolean byOrder = left.size() == r.size();
			for (int i = 0; i < left.size(); i++) if (byOrder) { order++; put(map, x, left.get(i), r.get(i).name); } else { ours++; MethodNode m = left.get(i); put(map, x, m, m.name.substring(0, m.name.lastIndexOf('$') + 1) + extra++); }
		}
	}
	static void put(Map<String, String> map, ClassNode x, MethodNode m, String to) { if (!m.name.equals(to)) map.put(x.name + "." + m.name + m.desc, to); }
	static ClassNode node(byte[] b) { ClassNode c = new ClassNode(); new ClassReader(b).accept(c, 0); return c; }
	static List<FieldNode> val(ClassNode c) { return c.fields.stream().filter(f -> f.name.startsWith("val$")).toList(); }
}
