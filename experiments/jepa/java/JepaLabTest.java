package fr.studioniko.automation.jepalab;
import java.io.*;
import java.nio.file.*;

public final class JepaLabTest {
    private static void invalid(File model, byte[] rgb,int frames,int threads)throws Exception {
        try{JepaLab.encode(model,rgb,frames,threads);throw new AssertionError("Invalid input accepted");}
        catch(IllegalArgumentException expected){}
    }
    private static void output(float[] vector){
        if(vector.length!=768)throw new AssertionError("Wrong length");
        System.out.print("[");
        for(int i=0;i<vector.length;i++){
            if(!Float.isFinite(vector[i]))throw new AssertionError("Nonfinite");
            if(i!=0)System.out.print(",");
            System.out.print(vector[i]);
        }
        System.out.println("]");
    }
    public static void main(String[] args)throws Exception {
        File model=new File(args[0]);
        byte[] a=Files.readAllBytes(Paths.get(args[1]));
        byte[] b=Files.readAllBytes(Paths.get(args[2]));
        invalid(model,a,0,2);invalid(model,a,1,3);invalid(model,new byte[0],1,2);
        try{JepaLab.encode(new File(args[0]+".missing"),a,1,2);throw new AssertionError("Missing model accepted");}
        catch(IOException expected){}
        if(args[3].equals("image"))output(JepaLab.encode(model,a,1,2));
        else {
            byte[] clip=new byte[a.length+b.length];
            System.arraycopy(a,0,clip,0,a.length);System.arraycopy(b,0,clip,a.length,b.length);
            output(JepaLab.encode(model,clip,2,2));
        }
    }
}
