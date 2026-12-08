package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import android.content.Context;
import android.os.SystemClock;
import java.io.File;
import org.json.JSONObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import com.chaquo.python.PyObject;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

/** Inference uses only the model distributed inside the APK. */
@RunWith(AndroidJUnit4.class)
public class NativeInferenceTest {
    private JSONObject awaitResult(LocalAi engine)throws Exception {
        long deadline=SystemClock.elapsedRealtime()+240000;JSONObject s=engine.snapshot();
        while(s.getString("state").equals("running")&&SystemClock.elapsedRealtime()<deadline){SystemClock.sleep(250);s=engine.snapshot();}
        return s;
    }
    @Test public void actualModelProducesTokens() throws Exception {
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        LocalAi engine=new LocalAi(ctx.getFilesDir());
        try {
            assertEquals(6500,LocalAi.nativeProbe());
            engine.prepareBundled(ctx.getAssets());
            long deadline=SystemClock.elapsedRealtime()+180000;
            JSONObject status=engine.snapshot();
            while(status.getString("state").equals("importing")&&SystemClock.elapsedRealtime()<deadline){SystemClock.sleep(250);status=engine.snapshot();}
            assertTrue(status.optString("error"),status.getJSONArray("models").toString().contains(ModelCatalog.MODELS[1].id));
            File model=new File(ctx.getFilesDir(),"models/"+ModelCatalog.MODELS[1].file);
            assertTrue(model.isFile());
            LocalAi.nativeReset();
            String prompt="<|im_start|>system\nYou are a web developer. Return only a complete functional HTML document, including inline CSS and JavaScript. No external dependencies or network. Make a compact mobile-first app. For calculators implement all four operations, decimals and division by zero. No eval or Function. Do not output explanations.<|im_end|>\n<|im_start|>user\ngenere une calculatrice<|im_end|>\n<|im_start|>assistant\n";
            byte[] raw=LocalAi.nativeGenerate(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8),prompt.getBytes(StandardCharsets.UTF_8),2,32,0);
            assertNotNull(raw);assertTrue(raw.length>0);assertTrue(LocalAi.nativeProgress()>0);
            int[] metrics=LocalAi.nativeMetrics();assertEquals(5,metrics.length);assertEquals(8,metrics[0]);assertTrue(metrics[3]>64);assertEquals(metrics[3],metrics[2]);
            assertTrue(LocalAi.nativePartial().length>0);
            System.out.println("NIKO_BUNDLED_INFERENCE_OK tokens="+LocalAi.nativeProgress());
            synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(ctx));}
            PyObject bridge=Python.getInstance().getModule("android_bridge").callAttr("Bridge",ctx.getFilesDir().getAbsolutePath());
            JSONObject catalog=new JSONObject(bridge.callAttr("request","/api/status","").toString());
            org.json.JSONArray skills=catalog.getJSONObject("value").getJSONArray("skills");
            assertEquals(200,skills.length());
            assertTrue("RC11 skills absent",skills.toString().contains("json_array_chunk"));
            assertTrue("RC10 skills absent",skills.toString().contains("uncertainty_rss"));
            java.util.Set<String> ids=new java.util.HashSet<>();
            for(int i=0;i<skills.length();i++){
                JSONObject skill=skills.getJSONObject(i);
                assertTrue("Duplicate skill: "+skill.getString("id"),ids.add(skill.getString("id")));
                assertFalse(skill.getString("label").trim().isEmpty());
                assertFalse(skill.getString("example").trim().isEmpty());
            }
            assertTrue(ids.contains("stats"));
            assertTrue(ids.contains("pearson"));
            assertTrue(ids.contains("date_weekday"));
            JSONObject newSkill=new JSONObject(bridge.callAttr("request","/api/run","{\"steps\":[{\"tool\":\"niko-python\",\"action\":\"bpm_from_beats\",\"input\":\"{\\\"beats\\\":16,\\\"seconds\\\":8}\"}]}").toString());
            assertTrue(newSkill.toString(),newSkill.getJSONObject("value").getBoolean("ok"));
            assertEquals(120.0,new JSONObject(newSkill.getJSONObject("value").getString("output")).getDouble("bpm"),0.00001);
            JSONObject run=new JSONObject(bridge.callAttr("request","/api/run","{\"steps\":[{\"tool\":\"niko-python\",\"action\":\"stats\",\"input\":\"[2,4,6,8]\"}]}").toString());
            assertTrue(run.getJSONObject("value").getBoolean("ok"));
            assertEquals(5.0,new JSONObject(run.getJSONObject("value").getString("output")).getDouble("mean"),0.00001);
            engine.planSkill(ModelCatalog.MODELS[1].id,"json_array_chunk");
            JSONObject direct=awaitResult(engine);
            assertEquals(direct.toString(),"planned_skill",direct.getString("state"));
            assertEquals("json_array_chunk",direct.getString("testOutput"));
            assertEquals("exact",direct.getString("routeMode"));
            assertEquals(0,direct.getInt("tokens"));
            assertEquals(0,direct.getInt("promptTotal"));
            assertTrue(direct.getLong("elapsedMs")>=0);
            assertEquals(direct.getLong("elapsedMs")/1000,direct.getLong("elapsed"));
            assertEquals("",direct.getString("teamEvidence"));
            engine.plan(ModelCatalog.MODELS[1].id,"Create a calculator");
            JSONObject plan=awaitResult(engine);
            assertEquals(plan.optString("error"),"planned",plan.getString("state"));
            assertEquals("calculator",plan.getString("testOutput"));
            engine.planSkill(ModelCatalog.MODELS[1].id,"Compute descriptive statistics: mean, median and standard deviation");
            JSONObject selected=awaitResult(engine);
            assertEquals(selected.toString(),"planned_skill",selected.getString("state"));
            assertEquals(1,selected.getInt("tokens"));
            assertEquals("model",selected.getString("routeMode"));
            assertTrue(selected.toString(),selected.getInt("promptTotal")<160);
            assertTrue(selected.toString(),selected.getLong("elapsed")<=180);
            assertEquals("stats",selected.getString("testOutput"));
            System.out.println("NIKO_CODE_MODE_REAL_ROUTING_OK");
            for(ModelCatalog.Spec specialist:new ModelCatalog.Spec[]{ModelCatalog.PLANNER,ModelCatalog.REVIEWER}){
                engine.prepareBundled(ctx.getAssets(),specialist.id);
                long until=SystemClock.elapsedRealtime()+180000;
                JSONObject prepared=engine.snapshot();
                while(prepared.getString("state").equals("importing")&&SystemClock.elapsedRealtime()<until){SystemClock.sleep(250);prepared=engine.snapshot();}
                assertTrue(prepared.toString(),prepared.getJSONArray("models").toString().contains(specialist.id));
                engine.planSkill(specialist.id,"Compute descriptive statistics: mean, median and standard deviation");
                JSONObject proposed=awaitResult(engine);
                assertEquals(proposed.toString(),"planned_skill",proposed.getString("state"));
                assertEquals("stats",proposed.getString("testOutput"));
                assertEquals(1,proposed.getInt("tokens"));
                assertTrue(proposed.toString(),proposed.getLong("elapsed")<=180);
            }
            assertTrue(engine.snapshot().getBoolean("teamReady"));
            engine.planTeam("Compute descriptive statistics: mean, median and standard deviation");
            long teamDeadline=SystemClock.elapsedRealtime()+370000;
            JSONObject combined=engine.snapshot();
            while(combined.getString("state").equals("running")&&SystemClock.elapsedRealtime()<teamDeadline){SystemClock.sleep(250);combined=engine.snapshot();}
            assertEquals(combined.toString(),"planned_skill",combined.getString("state"));
            assertEquals("stats",combined.getString("testOutput"));
            assertTrue(combined.getString("teamEvidence").contains(ModelCatalog.PLANNER.id+" : stats"));
            assertTrue(combined.getString("teamEvidence").contains(ModelCatalog.REVIEWER.id+" : stats"));
            System.out.println("NIKO_MULTILLM_CONSENSUS_OK");
        } finally {engine.close();}
    }
}
