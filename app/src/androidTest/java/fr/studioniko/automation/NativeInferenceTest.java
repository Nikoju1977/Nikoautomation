package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import android.content.Context;
import android.os.SystemClock;
import java.io.File;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

/** Inference uses only the model distributed inside the APK. */
@RunWith(AndroidJUnit4.class)
public class NativeInferenceTest {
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
            byte[] raw=LocalAi.nativeGenerate(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8),prompt.getBytes(StandardCharsets.UTF_8),2,32);
            assertNotNull(raw);assertTrue(raw.length>0);assertTrue(LocalAi.nativeProgress()>0);
            int[] metrics=LocalAi.nativeMetrics();assertEquals(5,metrics.length);assertEquals(8,metrics[0]);assertTrue(metrics[3]>64);assertEquals(metrics[3],metrics[2]);
            System.out.println("NIKO_BUNDLED_INFERENCE_OK tokens="+LocalAi.nativeProgress());
        } finally {engine.close();}
    }
}
