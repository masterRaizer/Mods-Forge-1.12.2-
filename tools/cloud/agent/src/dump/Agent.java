package dump;
import java.lang.instrument.*;
import java.nio.file.*;
import java.security.ProtectionDomain;
public class Agent {
  public static void premain(String a, Instrumentation inst) {
    final Path out = Paths.get(a);
    inst.addTransformer(new ClassFileTransformer() {
      public byte[] transform(ClassLoader l, String name, Class<?> c, ProtectionDomain d, byte[] b) {
        if (name != null && (name.startsWith("net/minecraft/") || name.startsWith("net/minecraftforge/")) && l != null && l.getClass().getName().contains("LaunchClassLoader")) {
          try { Path p = out.resolve(name + ".class"); Files.createDirectories(p.getParent()); Files.write(p, b); } catch (Exception e) {}
        }
        return null;
      }
    });
  }
}
