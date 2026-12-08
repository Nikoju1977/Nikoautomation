package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import android.content.Context;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import com.chaquo.python.PyObject;
import org.json.JSONObject;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class FunctionalRunnerTest {
    private JSONObject execute(Context ctx,JSONObject plan)throws Exception{
        CountDownLatch latch=new CountDownLatch(1);
        AtomicReference<JSONObject> result=new AtomicReference<>();
        AtomicReference<Exception> error=new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            FunctionalRunner runner=new FunctionalRunner(ctx);
            try{runner.start(plan,r->{result.set(r);latch.countDown();});}
            catch(Exception e){runner.cancel();error.set(e);latch.countDown();}
        });
        assertTrue("WebView test timeout",latch.await(20,TimeUnit.SECONDS));
        assertNull(error.get());
        assertNotNull(result.get());
        return result.get();
    }
    @Test public void actualBuiltInDocuments()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(ctx));}
        PyObject bridge=Python.getInstance().getModule("android_bridge").callAttr("Bridge",ctx.getFilesDir().getAbsolutePath());
        int[] counts={7,4,4,2,3,3,3,3,3,3,3,3};
        String[] kinds={"calculator","budget","tasks","portfolio","text","units","contrast","rhythm","exposure","video","statistics","geometry"};
        for(int i=0;i<kinds.length;i++){
            JSONObject project=new JSONObject(bridge.callAttr("request","/api/team/run",new JSONObject().put("kind",kinds[i]).put("prompt","RC18 Android test").toString()).toString()).getJSONObject("value");
            JSONObject plan=new JSONObject(bridge.callAttr("request","/api/team/functional-plan",new JSONObject().put("id",project.getString("id")).toString()).toString()).getJSONObject("value");
            JSONObject result=execute(ctx,plan);
            assertTrue(result.toString(),result.getBoolean("ok"));
            assertEquals(counts[i],result.getInt("passed"));
            if(i==0){
                // Test-only controlled mutation, not exposed to the production planner.
                JSONObject damaged=new JSONObject(plan.toString()).put("html",plan.getString("html").replace("r=a+b","r=a-b"));
                JSONObject failure=execute(ctx,damaged);
                assertFalse(failure.toString(),failure.getBoolean("ok"));
                assertTrue(failure.getInt("passed")<counts[i]);
            }
        }
    }
}
