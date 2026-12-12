package fr.studioniko.automation;

import android.content.Context;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import java.nio.charset.StandardCharsets;
import java.io.*;
import static org.junit.Assert.*;

/** Real optional weights staged exclusively by the disposable CI emulator. */
@RunWith(AndroidJUnit4.class)
public class Qwen3OptionalInferenceTest {
    @Test public void actualOptionalModel() throws Exception {
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File model=new File(ctx.getFilesDir(),"models/"+ModelCatalog.QWEN3.file);
        assertTrue("Missing CI fixture",model.isFile());
        String hash;
        try(InputStream in=new BufferedInputStream(new FileInputStream(model))){
            hash=ModelCatalog.copyVerified(in,new OutputStream(){
                @Override public void write(int b){}
                @Override public void write(byte[] b,int off,int len){}
            },ModelCatalog.MAX_BYTES,()->false,n->{});
        }
        assertSame(ModelCatalog.QWEN3,ModelCatalog.byHash(hash));
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(ctx));}
        LocalAi engine=new LocalAi(ctx.getFilesDir());
        try {
            assertEquals(6500,LocalAi.nativeProbe());
            engine.selfTest(ModelCatalog.QWEN3.id);
            long deadline=SystemClock.elapsedRealtime()+240000;
            JSONObject state=engine.snapshot();
            while("running".equals(state.getString("state")) && SystemClock.elapsedRealtime()<deadline){
                SystemClock.sleep(250);state=engine.snapshot();
            }
            assertEquals(state.toString(),"tested",state.getString("state"));
            assertTrue(state.toString(),state.getInt("tokens")>0);
            assertFalse(state.getString("testOutput").trim().isEmpty());
            engine.plan(ModelCatalog.QWEN3.id,"Create a calculator");
            deadline=SystemClock.elapsedRealtime()+240000;
            state=engine.snapshot();
            while("running".equals(state.getString("state")) && SystemClock.elapsedRealtime()<deadline){
                SystemClock.sleep(250);state=engine.snapshot();
            }
            assertEquals(state.toString(),"planned",state.getString("state"));
            assertEquals("calculator",state.getString("testOutput"));
            engine.planSkill(ModelCatalog.QWEN3.id,"Compute descriptive statistics: mean, median and standard deviation");
            deadline=SystemClock.elapsedRealtime()+240000;
            state=engine.snapshot();
            while("running".equals(state.getString("state")) && SystemClock.elapsedRealtime()<deadline){
                SystemClock.sleep(250);state=engine.snapshot();
            }
            assertEquals(state.toString(),"planned_skill",state.getString("state"));
            assertEquals("stats",state.getString("testOutput"));
            assertEquals("model",state.getString("routeMode"));
            assertEquals(1,state.getInt("tokens"));
            System.out.println("QWEN3_ANDROID_ROUTING_OK");
            String prompt=ModelCatalog.formatPrompt(ModelCatalog.QWEN3,"Answer only with the number. Do not explain.","What is 2 + 2?");
            LocalAi.nativeReset();
            byte[] answer=LocalAi.nativeGenerate(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8),prompt.getBytes(StandardCharsets.UTF_8),2,8,0);
            assertNotNull(answer);
            assertEquals("Arithmetic smoke test", "4",new String(answer,StandardCharsets.UTF_8).trim());
            System.out.println("QWEN3_ANDROID_INFERENCE_OK");
        } finally {engine.close();}
    }
}
