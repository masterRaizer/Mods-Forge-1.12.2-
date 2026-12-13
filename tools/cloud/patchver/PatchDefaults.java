import java.nio.file.*; import org.objectweb.asm.*;
/** Flips the default of the unlimitedFreeModifierSlots config key to true and updates its comment. */
public class PatchDefaults {
  public static void main(String[] a) throws Exception {
    ClassReader r = new ClassReader(Files.readAllBytes(Paths.get(a[0])));
    ClassWriter w = new ClassWriter(r, 0);
    final int[] changed = {0};
    r.accept(new ClassVisitor(Opcodes.ASM5, w) {
      public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
        MethodVisitor mv = super.visitMethod(acc, name, desc, sig, ex);
        return new MethodVisitor(Opcodes.ASM5, mv) {
          int state; // 1 = saw key, 2 = saw category
          public void visitLdcInsn(Object v) {
            if ("unlimitedFreeModifierSlots".equals(v)) state = 1;
            else if (state == 1 && "general".equals(v)) state = 2;
            else if (state == 3 && "Optional test mode that bypasses Tinkers slot requirements and consumption.".equals(v)) {
              v = "Upgrades consume no free modifier slots. Set to false to restore the normal Tinkers slot cost."; state = 0; changed[0]++;
            } else state = 0;
            super.visitLdcInsn(v);
          }
          public void visitInsn(int op) {
            if (state == 2 && op == Opcodes.ICONST_0) { op = Opcodes.ICONST_1; state = 3; changed[0]++; }
            else if (state != 3) state = 0;
            super.visitInsn(op);
          }
        };
      }
    }, 0);
    if (changed[0] != 2) throw new IllegalStateException("expected 2 changes, got " + changed[0]);
    Files.write(Paths.get(a[0]), w.toByteArray());
    System.out.println("defaults patched");
  }
}
