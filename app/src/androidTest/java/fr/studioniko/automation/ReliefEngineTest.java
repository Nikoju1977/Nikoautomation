package fr.studioniko.automation;
import android.content.Context;
import android.graphics.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ReliefEngineTest {
    private final Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private JSONObject resources()throws Exception{return new JSONObject().put("threads",2).put("availableMiB",2400).put("thermal",0);}
    private File image(int w,int h,boolean step,boolean color)throws Exception{
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        File f=File.createTempFile("relief-test-",".png",ctx.getCacheDir());
        try{
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){int v=step?(x<w/2?20:230):100;
                b.setPixel(x,y,color?Color.RED:Color.rgb(v,v,v));}
            try(FileOutputStream o=new FileOutputStream(f)){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,o));}
            return f;
        }finally{b.recycle();}
    }
    @Test public void actualExportsAndLod()throws Exception{
        File src=image(32,24,false,false),stl=File.createTempFile("relief-",".stl",ctx.getCacheDir()),glb=File.createTempFile("relief-",".glb",ctx.getCacheDir()),obj=File.createTempFile("relief-",".obj",ctx.getCacheDir());
        try{
            int triangles=2*31*23;
            JSONObject r=ReliefEngine.export(ctx,src,stl,"depth","stl",96,50,32,100,resources(),()->false);
            assertEquals(triangles,r.getInt("trianglesBefore"));assertEquals(triangles,r.getInt("trianglesAfter"));assertEquals(0,r.getInt("cutTriangles"));
            assertEquals(84+50L*triangles,stl.length());
            JSONObject optimized=ReliefEngine.export(ctx,src,glb,"depth","glb",96,50,32,50,resources(),()->false);
            assertTrue(optimized.getInt("trianglesAfter")<triangles);
            CraftMesh.convert(glb,obj,"glb","obj",()->false);assertTrue(obj.length()>0);
            JSONObject direct=ReliefEngine.export(ctx,src,obj,"depth","obj",96,25,32,100,resources(),()->false);
            assertEquals(triangles,direct.getInt("trianglesAfter"));assertTrue(src.exists());
        }finally{src.delete();stl.delete();glb.delete();obj.delete();}
    }
    @Test public void discontinuitiesAndGuards()throws Exception{
        File src=image(20,12,true,false),color=image(20,12,false,true),out=File.createTempFile("relief-",".stl",ctx.getCacheDir());
        try{
            JSONObject r=ReliefEngine.export(ctx,src,out,"depth","stl",96,100,32,100,resources(),()->false);
            assertEquals(22,r.getInt("cutTriangles"));assertEquals(2*19*11-22,r.getInt("trianglesAfter"));
            assertEquals(84+50L*r.getInt("trianglesAfter"),out.length());
            try{ReliefEngine.export(ctx,color,out,"depth","stl",96,100,32,100,resources(),()->false);fail("Color accepted");}catch(IOException expected){}
            try{ReliefEngine.export(ctx,src,src,"depth","stl",96,100,32,100,resources(),()->false);fail("Original modified");}catch(IOException expected){}
            assertTrue(src.exists());
            try{ReliefEngine.export(ctx,src,out,"depth","stl",96,100,32,100,resources(),()->true);fail("Cancellation ignored");}catch(IOException expected){}
            assertArrayEquals(new int[]{224,126},ReliefEngine.gridSize(518,292,224));
        }finally{src.delete();color.delete();out.delete();}
    }
    @Test public void photoToRelief()throws Exception{
        File photo=image(100,75,true,false),out=File.createTempFile("relief-ai-",".glb",ctx.getCacheDir());
        try{
            JSONObject r=ReliefEngine.export(ctx,photo,out,"photo","glb",96,50,255,100,resources(),()->false);
            assertTrue(r.getInt("trianglesAfter")>0);assertTrue(r.getBoolean("openSurface"));
            try(DataInputStream in=new DataInputStream(new FileInputStream(out))){assertEquals(0x676c5446,in.readInt());}
        }finally{photo.delete();out.delete();}
    }
}
