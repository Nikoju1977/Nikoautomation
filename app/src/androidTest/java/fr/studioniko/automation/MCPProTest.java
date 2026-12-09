package fr.studioniko.automation;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.chaquo.python.Python;
import com.chaquo.python.PyObject;
import com.chaquo.python.android.AndroidPlatform;
import java.io.File;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class MCPProTest {
    private JSONObject req(PyObject bridge,String route,String body)throws Exception{
        return new JSONObject(bridge.callAttr("request","/api/mcp-pro/"+route,body).toString());
    }
    @Test public void actualAndroidMcpPro()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(ctx));}
        File root=new File(ctx.getCacheDir(),"mcp-pro-"+java.util.UUID.randomUUID());assertTrue(root.mkdirs());
        PyObject bridge=Python.getInstance().getModule("android_bridge").callAttr("Bridge",root.getAbsolutePath());
        JSONObject catalog=req(bridge,"catalog","").getJSONObject("value");
        assertEquals(212,catalog.getJSONArray("tools").length());assertEquals(2,catalog.getJSONArray("resources").length());
        assertEquals("2025-11-25",catalog.getString("protocolVersion"));
        JSONObject r=req(bridge,"call","{\"name\":\"studio.calculator\",\"arguments\":{\"a\":\"0.1\",\"b\":\"0.2\",\"operation\":\"+\"}}");
        assertEquals(200,r.getInt("status"));
        assertEquals("0.3",r.getJSONObject("value").getJSONObject("structuredContent").getJSONObject("result").getString("result"));
        assertEquals(400,req(bridge,"read","{\"uri\":\"file:///etc/passwd\"}").getInt("status"));
        JSONObject audit=req(bridge,"audit","").getJSONObject("value");
        assertEquals(1,audit.getInt("calls"));assertFalse(audit.getBoolean("persistent"));
        assertEquals(64,audit.getJSONArray("recent").getJSONObject(0).getString("inputSha256").length());
    }
}
