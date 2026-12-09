package fr.studioniko.automation;
import android.content.Context;
import android.graphics.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class DepthEngineTest {
    private JSONObject resources(int threads,long ram)throws Exception{return new JSONObject().put("threads",threads).put("availableMiB",ram).put("thermal",0);}
    @Test public void actualDepth()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File src=File.createTempFile("depth-test-",".png",ctx.getCacheDir()),out=File.createTempFile("depth-out-",".png",ctx.getCacheDir());
        Bitmap fixture=Bitmap.createBitmap(280,210,Bitmap.Config.ARGB_8888);
        try{
            Canvas c=new Canvas(fixture);c.drawColor(Color.rgb(110,170,215));
            Paint p=new Paint();p.setColor(Color.rgb(90,85,70));c.drawRect(0,110,280,210,p);
            p.setColor(Color.rgb(55,60,55));c.drawRect(20,65,90,140,p);
            p.setColor(Color.rgb(210,160,40));c.drawCircle(175,145,55,p);
            try(FileOutputStream f=new FileOutputStream(src)){assertTrue(fixture.compress(Bitmap.CompressFormat.PNG,100,f));}
            JSONObject r=DepthEngine.export(ctx,src,out,392,resources(2,2400),()->false);
            assertEquals(392,r.getInt("width"));assertEquals(294,r.getInt("height"));assertTrue(r.getBoolean("relative"));assertTrue(r.getDouble("max")>r.getDouble("min"));
            Bitmap result=BitmapFactory.decodeFile(out.getAbsolutePath());assertNotNull(result);
            try{
                int[] a=new int[result.getWidth()*result.getHeight()];result.getPixels(a,0,result.getWidth(),0,0,result.getWidth(),result.getHeight());
                int lo=255,hi=0;for(int v:a){int g=Color.red(v);assertEquals(g,Color.green(v));assertEquals(g,Color.blue(v));lo=Math.min(lo,g);hi=Math.max(hi,g);}assertEquals(0,lo);assertEquals(255,hi);
            }finally{result.recycle();}
            assertTrue(src.isFile());
        }finally{fixture.recycle();src.delete();out.delete();}
    }
    @Test public void guards()throws Exception{
        assertArrayEquals(new int[]{518,294},DepthEngine.dimensions(1600,900,518));
        try{DepthEngine.dimensions(10000,1,392);fail("Extreme aspect accepted");}catch(IOException expected){}
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File f=File.createTempFile("depth-guard-",".png",ctx.getCacheDir());
        try{try{DepthEngine.export(ctx,f,f,392,resources(2,2000),()->false);fail("Original not protected");}catch(IOException expected){}assertTrue(f.exists());}finally{f.delete();}
    }
}
