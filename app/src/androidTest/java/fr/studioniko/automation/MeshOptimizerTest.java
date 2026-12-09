package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class MeshOptimizerTest{
    File temp(String ext)throws Exception{return File.createTempFile("lod-test-","."+ext,InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());}
    static byte[] grid(int side){
        StringBuilder s=new StringBuilder();
        for(int y=0;y<side;y++)for(int x=0;x<side;x++)s.append("v ").append(x).append(' ').append(y).append(" 0\n");
        for(int y=0;y<side-1;y++)for(int x=0;x<side-1;x++){int a=y*side+x+1,b=a+1,c=a+side,d=c+1;s.append("f ").append(a).append(' ').append(b).append(' ').append(d).append('\n');s.append("f ").append(a).append(' ').append(d).append(' ').append(c).append('\n');}
        return s.toString().getBytes(StandardCharsets.UTF_8);
    }
    static int stlCount(File f)throws Exception{byte[] bytes=Files.readAllBytes(f.toPath());int n=ByteBuffer.wrap(bytes,80,4).order(ByteOrder.LITTLE_ENDIAN).getInt();assertEquals(84+50L*n,bytes.length);return n;}
    @Test public void actualLod()throws Exception{
        File src=temp("obj"),full=temp("stl"),lod=temp("stl"),glb=temp("glb"),back=temp("stl");
        try{
            byte[] original=grid(17);Files.write(src.toPath(),original);
            CraftMesh.convert(src,full,"obj","stl",()->false);assertEquals(512,stlCount(full));
            int[] report=CraftMesh.optimize(src,lod,"obj","stl",50,5000,true,()->false);
            assertEquals(512,report[0]);assertTrue(report[1]>0&&report[1]<512);assertTrue(report[2]>=0&&report[2]<=5002);
            assertEquals(report[1],stlCount(lod));assertTrue(lod.length()<full.length());
            int[] r=CraftMesh.optimize(src,glb,"obj","glb",50,5000,true,()->false);
            CraftMesh.convert(glb,back,"glb","stl",()->false);assertEquals(r[1],stlCount(back));
            assertArrayEquals(original,Files.readAllBytes(src.toPath()));
        }finally{src.delete();full.delete();lod.delete();glb.delete();back.delete();}
    }
    @Test public void rejectedInputs()throws Exception{
        File src=temp("obj"),out=temp("stl");
        try{
            Files.write(src.toPath(),grid(5));
            try{CraftMesh.optimize(src,out,"obj","stl",0,5000,true,()->false);fail("Invalid target");}catch(IllegalArgumentException expected){}
            try{CraftMesh.optimize(src,src,"obj","obj",50,5000,true,()->false);fail("Original overwritten");}catch(IOException expected){}
            try{CraftMesh.optimize(src,out,"obj","stl",50,5000,true,()->true);fail("Cancellation ignored");}catch(IOException expected){}
            Files.write(src.toPath(),new byte[]{1,2,3});
            try{CraftMesh.optimize(src,out,"obj","stl",50,5000,true,()->false);fail("Malformed mesh");}catch(IOException expected){}
        }finally{src.delete();out.delete();}
    }
}
