package fr.studioniko.automation;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class VisualMemoryTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    private static float[] basis(int i){float[] v=new float[768];v[i]=1;return v;}
    private static float[] json(String path)throws IOException{
        String s=Files.readString(Paths.get(path)).trim();
        if(!s.startsWith("[")||!s.endsWith("]"))throw new IOException("Bad vector");
        String[] parts=s.substring(1,s.length()-1).split(",");
        if(parts.length!=768)throw new IOException("Bad dimensions");
        float[] v=new float[768];for(int i=0;i<v.length;i++)v[i]=Float.parseFloat(parts[i]);return v;
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("visual-memory").toFile();
        try{
            VisualMemory m=new VisualMemory(root);
            check(m.search(basis(0),3,()->false).isEmpty());
            m.put("a","Plan A",basis(0),()->false);
            m.put("b","Plan B",basis(1),()->false);
            m.put("c","Plan C",basis(0),()->false);
            var results=new VisualMemory(root).search(basis(0),2,()->false);
            check(results.size()==2&&results.get(0).id.equals("a")&&results.get(1).id.equals("c"));
            check(results.get(0).score>0.99999);
            m.put("d","Éclairage néon",basis(1),()->false);
            var text=m.list("ECLAIRAGE NEON",50,()->false);
            check(text.indexed==4&&text.matched==1&&text.items.get(0).id.equals("d"));
            check(m.list("plan",1,()->false).matched==3);
            check(m.list("inexistant",50,()->false).items.isEmpty());
            var filtered=m.search(basis(0),50,0.9,"plan",()->false);
            check(filtered.indexed==4&&filtered.matched==2&&filtered.items.get(0).id.equals("a"));
            check(m.search(basis(0),50,0.9,"neon",()->false).items.isEmpty());
            check(m.search(basis(0),1,-1.0,"plan",()->false).matched==3);
            try{m.search(basis(0),1,Double.NaN,"",()->false);throw new AssertionError();}catch(IllegalArgumentException expected){}
            try{m.list("",50,()->true);throw new AssertionError();}catch(IOException expected){}
            check(m.remove("d",()->false));
            m.put("a","Remplacé",basis(1),()->false);
            check(m.search(basis(0),1,()->false).get(0).id.equals("c"));
            try{m.put("bad","",new float[768],()->false);throw new AssertionError();}catch(IllegalArgumentException expected){}
            float[] nan=basis(0);nan[0]=Float.NaN;
            try{m.search(nan,1,()->false);throw new AssertionError();}catch(IllegalArgumentException expected){}
            try{m.put("cancel","",basis(0),()->true);throw new AssertionError();}catch(IOException expected){}
            check(m.search(basis(0),10,()->false).size()==3);
            check(m.remove("b",()->false)&&!m.remove("b",()->false));
            if(args.length==2){
                float[] image=json(args[0]),repeat=json(args[1]);
                m.put("real","Real JEPA embedding",image,()->false);
                var actual=m.search(repeat,10,()->false);
                check(actual.get(0).id.equals("real")&&actual.get(0).score>=0.999);
                System.out.println("Real repeated-image embedding retrieval cosine="+actual.get(0).score);
            }
            File index=new File(root,"jepa-visual-memory.bin");
            try(RandomAccessFile f=new RandomAccessFile(index,"rw")){f.seek(0);f.writeByte(0xff);}
            try{m.search(basis(0),1,()->false);throw new AssertionError();}catch(IOException expected){}
            check(root.list().length==1);
            System.out.println("PASS: empty, insert, reopen, deterministic ranking, replace, invalid vectors, cancel, delete, corruption");
        }finally{for(File f:root.listFiles())f.delete();root.delete();}
    }
}
