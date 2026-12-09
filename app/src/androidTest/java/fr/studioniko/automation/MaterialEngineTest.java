package fr.studioniko.automation;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class MaterialEngineTest {
    private final Instrumentation inst=InstrumentationRegistry.getInstrumentation();
    private final Context ctx=inst.getTargetContext();
    private JSONObject resources()throws Exception{return new JSONObject().put("threads",2).put("availableMiB",2400).put("thermal",0);}
    private File image(String suffix,boolean gray)throws Exception{
        File f=File.createTempFile("material-fixture-",suffix,ctx.getCacheDir());
        Bitmap b=Bitmap.createBitmap(64,48,Bitmap.Config.ARGB_8888);
        try{
            for(int y=0;y<48;y++)for(int x=0;x<64;x++){
                int v=50+x*2;
                b.setPixel(x,y,gray?Color.rgb(v,v,v):Color.rgb(x<32?230:30,y<24?200:40,90));
            }
            try(FileOutputStream out=new FileOutputStream(f)){assertTrue(b.compress(gray?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,95,out));}
            return f;
        }finally{b.recycle();}
    }
    private JSONObject check(File file,String mode,int triangles)throws Exception{
        MaterialEngine.Glb g=MaterialEngine.load(file);JSONObject root=g.json;
        JSONObject p=root.getJSONArray("meshes").getJSONObject(0).getJSONArray("primitives").getJSONObject(0);
        JSONObject a=p.getJSONObject("attributes");
        JSONArray access=root.getJSONArray("accessors"),views=root.getJSONArray("bufferViews");
        assertEquals(triangles*3,access.getJSONObject(p.getInt("indices")).getInt("count"));
        assertTrue(a.has("NORMAL"));assertTrue(a.has("TEXCOORD_0"));
        JSONObject uv=access.getJSONObject(a.getInt("TEXCOORD_0")),v=views.getJSONObject(uv.getInt("bufferView"));
        ByteBuffer floats=ByteBuffer.wrap(g.bin,v.getInt("byteOffset"),v.getInt("byteLength")).slice().order(ByteOrder.LITTLE_ENDIAN);
        float lo=1,hi=0;while(floats.hasRemaining()){float t=floats.getFloat();assertTrue(t>=0&&t<=1);lo=Math.min(lo,t);hi=Math.max(hi,t);}assertEquals(0f,lo,1e-4);assertEquals(1f,hi,1e-4);
        JSONObject image=root.getJSONArray("images").getJSONObject(0);
        assertFalse(image.has("uri"));assertEquals("image/jpeg",image.getString("mimeType"));
        JSONObject iv=views.getJSONObject(image.getInt("bufferView"));Bitmap tex=BitmapFactory.decodeByteArray(g.bin,iv.getInt("byteOffset"),iv.getInt("byteLength"));assertNotNull(tex);
        try{assertTrue(Color.red(tex.getPixel(tex.getWidth()/8,tex.getHeight()/8))>Color.red(tex.getPixel(tex.getWidth()*7/8,tex.getHeight()/8)));}finally{tex.recycle();}
        JSONObject mat=root.getJSONArray("materials").getJSONObject(0),pbr=mat.getJSONObject("pbrMetallicRoughness");
        assertEquals(0.8,pbr.getDouble("roughnessFactor"),0.001);assertEquals(0.25,pbr.getDouble("metallicFactor"),0.001);
        assertEquals("photo".equals(mode),mat.has("extensions"));return root;
    }
    @Test public void actualGeometryTextureAndViewer()throws Exception{
        File depth=image(".png",true),photo=image(".jpg",false),mesh=File.createTempFile("material-",".glb",ctx.getCacheDir()),out=File.createTempFile("niko-preview-",".glb",ctx.getCacheDir());
        MeshViewerActivity activity=null;
        try{
            JSONObject relief=ReliefEngine.export(ctx,depth,mesh,"depth","glb",96,50,32,50,resources(),()->false);
            JSONObject r=MaterialEngine.decorate(mesh,photo,out,(float)relief.getDouble("spanX"),(float)relief.getDouble("spanY"),80,25,"pbr",()->false);
            assertEquals(relief.getInt("trianglesAfter"),r.getInt("triangles"));
            check(out,"pbr",r.getInt("triangles"));
            Intent i=new Intent(ctx,MeshViewerActivity.class).putExtra("mesh",out.getName()).putExtra("materialPreview",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity=(MeshViewerActivity)inst.startActivitySync(i);
            long deadline=SystemClock.elapsedRealtime()+20000;
            while(activity.renderedFrames()<3&&SystemClock.elapsedRealtime()<deadline&&activity.error().isEmpty())SystemClock.sleep(100);
            assertEquals(activity.error(),"",activity.error());assertTrue(activity.renderedFrames()>=3);assertTrue(activity.renderedEntities()>0);
        }finally{if(activity!=null){final MeshViewerActivity a=activity;inst.runOnMainSync(a::finish);inst.waitForIdleSync();}depth.delete();photo.delete();mesh.delete();out.delete();}
    }
    @Test public void photoPipelineAndGuards()throws Exception{
        File photo=image(".jpg",false),out=File.createTempFile("material-pipeline-",".glb",ctx.getCacheDir());
        try{
            JSONObject r=MaterialEngine.export(ctx,photo,out,96,50,255,100,1024,80,25,"photo",resources(),()->false);
            assertTrue(r.getInt("triangles")>0);check(out,"photo",r.getInt("triangles"));
            try{MaterialEngine.export(ctx,photo,photo,96,50,255,100,1024,80,25,"photo",resources(),()->false);fail("Original not protected");}catch(IOException expected){}
            assertTrue(photo.exists());
            assertFalse(MaterialEngine.valid(96,50,255,100,4096,80,25,"pbr"));
        }finally{photo.delete();out.delete();}
    }
}
