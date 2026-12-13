import java.nio.file.*; import org.objectweb.asm.*;
public class PatchVersion {
  public static void main(String[] a) throws Exception {
    ClassReader r = new ClassReader(Files.readAllBytes(Paths.get(a[0])));
    ClassWriter w = new ClassWriter(r, 0);
    final int[] changed = {0};
    r.accept(new ClassVisitor(Opcodes.ASM5, w) {
      public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
        AnnotationVisitor av = super.visitAnnotation(desc, visible);
        if (!desc.equals("Lnet/minecraftforge/fml/common/Mod;")) return av;
        return new AnnotationVisitor(Opcodes.ASM5, av) {
          public void visit(String name, Object value) {
            if ("version".equals(name)) { System.out.println("old=" + value); value = a[1]; changed[0]++; }
            super.visit(name, value);
          }
        };
      }
    }, 0);
    if (changed[0] != 1) throw new IllegalStateException("version not found");
    Files.write(Paths.get(a[0]), w.toByteArray());
  }
}
