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
			for (ZipEntry e : Collections.list(ours.entries())) {
				byte[] b = ours.getInputStream(e).readAllBytes(); ZipEntry o = orig.getEntry(e.getName());
				if (o != null) {
					byte[] ob = orig.getInputStream(o).readAllBytes(); if (Arrays.equals(b, ob)) { out.putNextEntry(new ZipEntry(e.getName())); out.write(b); out.closeEntry(); continue; }
					ClassNode x = node(b), y = node(ob); List<FieldNode> p = val(x), q = val(y); Map<String, String> m = new HashMap<>();
					if (p.size() == q.size()) for (int i = 0; i < p.size(); i++) { if (!p.get(i).desc.equals(q.get(i).desc)) { m.clear(); break; } if (!p.get(i).name.equals(q.get(i).name)) m.put(x.name + "." + p.get(i).name, q.get(i).name); }
					lambdas(x, y, m);
					if (!m.isEmpty()) { ClassWriter w = new ClassWriter(0); new ClassReader(b).accept(new ClassRemapper(w, new SimpleRemapper(m)), 0); b = w.toByteArray(); n++; }
					b = originals(node(b), y, b);
				}
				out.putNextEntry(new ZipEntry(e.getName())); out.write(b); out.closeEntry();
			}
		}
		System.out.println("Lambdas: " + same + " the same as Mojang's, " + order + " matched by their order, " + ours + " only ours");
		System.out.println("Originals: " + kept + " methods that we didn't change are Mojang's own again, " + changed + " are ours");
		System.out.println("Captured: " + n + " classes with Mojang's names again");
	}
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
		if (!any) return b;
		ClassWriter w = new ClassWriter(0); x.accept(w); return w.toByteArray();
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
