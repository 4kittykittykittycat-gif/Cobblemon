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
				}
				out.putNextEntry(new ZipEntry(e.getName())); out.write(b); out.closeEntry();
			}
		}
		System.out.println("Lambdas: " + same + " the same as Mojang's, " + order + " matched by their order, " + ours + " only ours");
		System.out.println("Captured: " + n + " classes with Mojang's names again");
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
