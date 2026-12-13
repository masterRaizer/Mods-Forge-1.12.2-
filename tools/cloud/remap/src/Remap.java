import java.io.*; import java.util.*; import java.util.zip.*;
import org.objectweb.asm.*; import org.objectweb.asm.commons.*;
public class Remap {
  public static void main(String[] a) throws Exception {
    final Map<String,String> cls=new HashMap<>(), fld=new HashMap<>(), mth=new HashMap<>();
    for (String l : java.nio.file.Files.readAllLines(new File(a[0]).toPath())) {
      String[] p=l.split(" ");
      if (l.startsWith("CL:")) cls.put(p[1],p[2]);
      else if (l.startsWith("FD:")) { int i=p[1].lastIndexOf('/'); fld.put(p[1], p[2].substring(p[2].lastIndexOf('/')+1)); }
      else if (l.startsWith("MD:")) { mth.put(p[1]+p[2], p[3].substring(p[3].lastIndexOf('/')+1)); }
    }
    Remapper r=new Remapper(){
      public String map(String t){ String v=cls.get(t); if(v!=null) return v; int i=t.indexOf('$'); return t; }
      public String mapFieldName(String o,String n,String d){ String v=fld.get(o+"/"+n); return v==null?n:v; }
      public String mapMethodName(String o,String n,String d){ String v=mth.get(o+"/"+n+d); return v==null?n:v; }
    };
    ZipInputStream in=new ZipInputStream(new FileInputStream(a[1])); ZipOutputStream out=new ZipOutputStream(new FileOutputStream(a[2]));
    ZipEntry e; Set<String> seen=new HashSet<>();
    while((e=in.getNextEntry())!=null){
      String n=e.getName(); if(!n.endsWith(".class")) continue;
      String base=n.substring(0,n.length()-6);
      if(a.length<4 && base.contains("/") && !cls.containsKey(base)) continue;
      ClassReader cr=new ClassReader(in); ClassWriter cw=new ClassWriter(0);
      final Remapper rr=r; cr.accept(new ClassRemapper(cw,r){
        public void visitInnerClass(String name,String outer,String inner,int acc){
          String m=rr.map(name); String in2=inner; if(inner!=null){int k=m.lastIndexOf('$'); if(k>=0) in2=m.substring(k+1);} 
          cv.visitInnerClass(m, outer==null?null:rr.map(outer), in2, acc);}
      },0);
      String nn=r.map(base)+".class"; if(!seen.add(nn)) continue;
      out.putNextEntry(new ZipEntry(nn)); out.write(cw.toByteArray()); out.closeEntry();
    }
    out.close();
  }
}
