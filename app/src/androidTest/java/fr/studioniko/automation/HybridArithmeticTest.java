package fr.studioniko.automation;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import com.chaquo.python.PyObject;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Exercises the packaged Python bridge, not a simulated LLM or fixture response. */
@RunWith(AndroidJUnit4.class)
public class HybridArithmeticTest {
    @Test public void actualEmbeddedExactArithmetic() throws Exception {
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(ctx));}
        PyObject bridge=Python.getInstance().getModule("android_bridge").callAttr("Bridge",ctx.getFilesDir().getAbsolutePath());
        String[][] cases={{"2+2","4"},{"0,1+0,2","3/10"},{"1/3","1/3"},{"7÷2","7/2"},{"-3 - -2","-1"},{"2,5×4","10"}};
        for(String[] pair:cases){
            JSONObject response=new JSONObject(bridge.callAttr("request","/api/smart/calculate",new JSONObject().put("expression",pair[0]).toString()).toString());
            assertEquals(response.toString(),200,response.getInt("status"));
            JSONObject value=response.getJSONObject("value");
            assertEquals(pair[1],value.getString("result"));
            assertEquals("exact_rational",value.getString("mode"));
            assertFalse(value.getBoolean("llm_used"));
        }
        for(String input:new String[]{"1/0","2**3","2+3+4","__import__('os')",""}){
            JSONObject response=new JSONObject(bridge.callAttr("request","/api/smart/calculate",new JSONObject().put("expression",input).toString()).toString());
            assertEquals(response.toString(),400,response.getInt("status"));
        }
        System.out.println("HYBRID_ANDROID_ARITHMETIC_OK");
    }
}
