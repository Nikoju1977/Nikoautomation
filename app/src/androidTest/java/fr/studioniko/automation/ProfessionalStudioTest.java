package fr.studioniko.automation;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.chaquo.python.Python;
import com.chaquo.python.PyObject;
import com.chaquo.python.android.AndroidPlatform;
import java.io.File;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ProfessionalStudioTest {
    @Test public void actualTwelveStudios()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(ctx));}
        File root=new File(ctx.getCacheDir(),"studio-pro-"+java.util.UUID.randomUUID());assertTrue(root.mkdirs());
        PyObject bridge=Python.getInstance().getModule("android_bridge").callAttr("Bridge",root.getAbsolutePath());
        JSONArray catalog=new JSONObject(bridge.callAttr("request","/api/studios/catalog","").toString()).getJSONArray("value");
        assertEquals(12,catalog.length());
        for(int i=0;i<catalog.length();i++){
            JSONObject item=catalog.getJSONObject(i);
            String kind=item.getString("id");
            String body=new JSONObject().put("studio",kind).put("parameters",item.getJSONObject("example")).toString();
            JSONObject envelope=new JSONObject(bridge.callAttr("request","/api/studios/run",body).toString());
            assertEquals(envelope.toString(),200,envelope.getInt("status"));
            JSONObject report=envelope.getJSONObject("value");
            assertEquals(kind,report.getString("studio"));
            assertEquals(64,report.getString("inputSha256").length());
            assertTrue(report.getJSONObject("result").length()>0);
            byte[] raw=bridge.callAttr("create_file","json",report.toString()).toJava(byte[].class);
            JSONObject exported=new JSONObject(new String(raw,StandardCharsets.UTF_8));
            assertEquals(report.getString("inputSha256"),exported.getString("inputSha256"));
            if(kind.equals("calculator"))assertEquals("0.3",exported.getJSONObject("result").getString("result"));
            if(kind.equals("statistics"))assertEquals(5.0,exported.getJSONObject("result").getDouble("mean"),0);
        }
    }
}
