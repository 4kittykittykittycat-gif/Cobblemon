import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;
import org.objectweb.asm.tree.*;

/** Captured &lt;our game.jar&gt; &lt;Mojang's jar with names&gt; &lt;out.jar&gt;: classes that we compiled ourselves call a variable that an
 * inner class uses val$v1. Mixins look for Mojang's name (val$target), so they get it back. */
public class Captured {
	public static void main(String[] a) throws Exception {
		int n = 0;
		try (ZipFile ours = new ZipFile(a[0]); ZipFile orig = new ZipFile(a[1]); ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(a[2])))) {
			out.setLevel(1);
			for (ZipEntry e : Collections.list(ours.entries())) {
				byte[] b = ours.getInputStream(e).readAllBytes(); ZipEntry o = orig.getEntry(e.getName());
				if (o != null && e.getName().contains("$")) {
					ClassNode x = node(b), y = node(orig.getInputStream(o).readAllBytes()); List<FieldNode> p = val(x), q = val(y); Map<String, String> m = new HashMap<>();
					if (p.size() == q.size()) for (int i = 0; i < p.size(); i++) { if (!p.get(i).desc.equals(q.get(i).desc)) { m.clear(); break; } if (!p.get(i).name.equals(q.get(i).name)) m.put(x.name + "." + p.get(i).name, q.get(i).name); }
					if (!m.isEmpty()) { ClassWriter w = new ClassWriter(0); new ClassReader(b).accept(new ClassRemapper(w, new SimpleRemapper(m)), 0); b = w.toByteArray(); n++; }
				}
				out.putNextEntry(new ZipEntry(e.getName())); out.write(b); out.closeEntry();
			}
		}
		System.out.println("Captured: " + n + " classes with Mojang's names again");
	}
	static ClassNode node(byte[] b) { ClassNode c = new ClassNode(); new ClassReader(b).accept(c, ClassReader.SKIP_CODE); return c; }
	static List<FieldNode> val(ClassNode c) { return c.fields.stream().filter(f -> f.name.startsWith("val$")).toList(); }
}
