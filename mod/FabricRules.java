import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** FabricRules &lt;sponge-mixin.jar&gt; &lt;out dir&gt;: Fabric's loader gives a mod the mixin rules of the loader version it was made for.
 * Fabric API's modules get the old one (its particles only fit the new one). The baker sets nothing, so the rule is written into Mixin's FabricUtil. */
public class FabricRules {
	public static void main(String[] a) throws Exception {
		String n = "org/spongepowered/asm/mixin/FabricUtil", cfg = "org/spongepowered/asm/mixin/extensibility/IMixinConfig"; ClassNode c = new ClassNode();
		try (ZipFile z = new ZipFile(a[0])) { new ClassReader(z.getInputStream(z.getEntry(n + ".class"))).accept(c, 0); }
		for (MethodNode m : c.methods) if (m.name.equals("getCompatibility") && m.desc.equals("(L" + cfg + ";)I")) {
			m.instructions.clear(); m.tryCatchBlocks.clear(); m.localVariables = null; LabelNode no = new LabelNode();
			m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, cfg, "getName", "()Ljava/lang/String;"));
			m.instructions.add(new LdcInsnNode("fabric-")); m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "startsWith", "(Ljava/lang/String;)Z"));
			m.instructions.add(new JumpInsnNode(Opcodes.IFEQ, no)); m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0)); m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, cfg, "getName", "()Ljava/lang/String;"));
			m.instructions.add(new LdcInsnNode("fabric-particles")); m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "startsWith", "(Ljava/lang/String;)Z")); m.instructions.add(new JumpInsnNode(Opcodes.IFNE, no)); m.instructions.add(new IntInsnNode(Opcodes.SIPUSH, 9002)); m.instructions.add(new InsnNode(Opcodes.IRETURN));
			m.instructions.add(no); m.instructions.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null)); m.instructions.add(new IntInsnNode(Opcodes.SIPUSH, 14000)); m.instructions.add(new InsnNode(Opcodes.IRETURN)); m.maxStack = 2;
		}
		ClassWriter w = new ClassWriter(0); c.accept(w); Path p = Path.of(a[1], n + ".class"); Files.createDirectories(p.getParent()); Files.write(p, w.toByteArray());
	}
}
