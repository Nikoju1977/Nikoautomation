package fr.studioniko.automation;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.chaquo.python.Python;
import com.chaquo.python.PyObject;
import com.chaquo.python.android.AndroidPlatform;
import java.io.File;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class RecoveryTest {
    private JSONObject req(PyObject bridge,String route,String body)throws Exception{
        JSONObject r=new JSONObject(bridge.callAttr("request",route,body).toString());
        assertEquals(r.toString(),200,r.getInt("status"));return r.getJSONObject("value");
    }
    @Test public void actualAndroidRecoveryAndRollback()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(ctx));}
        File base=new File(ctx.getCacheDir(),"recovery-test-"+java.util.UUID.randomUUID());assertTrue(base.mkdirs());
        File archive=File.createTempFile("niko-test-",".zip",ctx.getCacheDir());
        PyObject module=Python.getInstance().getModule("android_bridge"),recovery=Python.getInstance().getModule("recovery");
        PyObject b=module.callAttr("Bridge",base.getAbsolutePath());
        try{
            JSONObject p=req(b,"/api/team/run","{\"kind\":\"portfolio\",\"prompt\":\"Niko recovery\"}");
            String id=p.getString("id");
            String steps="{\"steps\":[{\"tool\":\"niko-python\",\"action\":\"uppercase\",\"input\":\"Niko\"}]}";
            req(b,"/api/workflow",steps);
            FileInbox inbox=new FileInbox(new File(base,"inbox"));
            String doc=inbox.deposit(new ByteArrayInputStream("Niko".getBytes(StandardCharsets.UTF_8)),"note.txt","text/plain",()->false);
            b.callAttr("export_snapshot",archive.getAbsolutePath());
            req(b,"/api/workflow","{\"steps\":[]}");
            JSONObject report=new JSONObject(b.callAttr("prepare_recovery",base.getAbsolutePath(),archive.getAbsolutePath()).toString());
            assertEquals(1,report.getInt("projects"));assertEquals(1,report.getInt("documents"));assertFalse(report.getBoolean("activated"));
            assertEquals(0,req(b,"/api/workflow","").getJSONArray("steps").length());
            b.callAttr("select_recovery",base.getAbsolutePath(),"recovered");
            String active=recovery.callAttr("active_workspace",base.getAbsolutePath()).toString();
            assertTrue(active.endsWith("/recovered-v1"));
            PyObject restored=module.callAttr("Bridge",active);
            assertEquals(1,req(restored,"/api/workflow","").getJSONArray("steps").length());
            assertEquals("Niko recovery",req(restored,"/api/team/get",new JSONObject().put("id",id).toString()).getString("title"));
            assertEquals("Niko",req(restored,"/api/inbox/read",new JSONObject().put("id",doc).toString()).getString("text"));
            restored.callAttr("select_recovery",base.getAbsolutePath(),"original");
            assertEquals(base.getCanonicalPath(),recovery.callAttr("active_workspace",base.getAbsolutePath()).toString());
            assertEquals(0,req(module.callAttr("Bridge",base.getAbsolutePath()),"/api/workflow","").getJSONArray("steps").length());
        }finally{archive.delete();}
    }
}
