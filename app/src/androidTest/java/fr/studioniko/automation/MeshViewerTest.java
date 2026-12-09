package fr.studioniko.automation;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class MeshViewerTest{
    @Test public void actualViewer()throws Exception{
        Instrumentation inst=InstrumentationRegistry.getInstrumentation();Context ctx=inst.getTargetContext();
        File obj=File.createTempFile("viewer-test-",".obj",ctx.getCacheDir()),glb=File.createTempFile("niko-preview-",".glb",ctx.getCacheDir());
        MeshViewerActivity activity=null;
        try{
            Files.write(obj.toPath(),("v 0 0 0\nv 1 0 0\nv 0 1 0\nv 0 0 1\nf 1 3 2\nf 1 2 4\nf 1 4 3\nf 2 3 4\n").getBytes(StandardCharsets.UTF_8));
            CraftMesh.convert(obj,glb,"obj","glb",()->false);
            Intent intent=new Intent(ctx,MeshViewerActivity.class).putExtra("mesh",glb.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity=(MeshViewerActivity)inst.startActivitySync(intent);
            long deadline=SystemClock.elapsedRealtime()+20000;
            while(activity.renderedFrames()<3&&SystemClock.elapsedRealtime()<deadline&&activity.error().isEmpty())SystemClock.sleep(100);
            assertEquals(activity.error(),"",activity.error());assertTrue("No renderable entity",activity.renderedEntities()>0);assertTrue("No render loop",activity.renderedFrames()>=3);
        }finally{
            if(activity!=null){final MeshViewerActivity a=activity;inst.runOnMainSync(a::finish);inst.waitForIdleSync();}
            obj.delete();glb.delete();
        }
    }
}
