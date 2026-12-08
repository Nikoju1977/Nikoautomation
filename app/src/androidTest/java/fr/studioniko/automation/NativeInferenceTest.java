package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.MediaStore;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

/** Real model test. The CI copies a verified official GGUF to the target sandbox. */
@RunWith(AndroidJUnit4.class)
public class NativeInferenceTest {
    @Test public void actualModelProducesTokens() throws Exception {
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        LocalAi engine = new LocalAi(ctx.getFilesDir());
        assertEquals(6500,LocalAi.nativeProbe());
        File model=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir(),"ci-qwen.gguf");
        assertTrue("Verified model must be supplied by CI",model.isFile());
        ContentResolver resolver=ctx.getContentResolver();
        ContentValues meta=new ContentValues();
        meta.put(MediaStore.MediaColumns.DISPLAY_NAME,"niko-ci-qwen.gguf");
        meta.put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream");
        meta.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/NikoautomationCI");
        meta.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,meta);
        assertNotNull(uri);
        try {
            try(FileInputStream in=new FileInputStream(model); OutputStream out=resolver.openOutputStream(uri,"w")) {
                assertNotNull(out); byte[] buf=new byte[1024*1024]; int n;
                while((n=in.read(buf))!=-1)out.write(buf,0,n);
            }
            ContentValues published=new ContentValues(); published.put(MediaStore.MediaColumns.IS_PENDING,0); resolver.update(uri,published,null,null);
            engine.importModel(resolver,uri);
            long deadline=SystemClock.elapsedRealtime()+180000;
            JSONObject status=engine.snapshot();
            while(status.getString("state").equals("importing")&&SystemClock.elapsedRealtime()<deadline){SystemClock.sleep(250);status=engine.snapshot();}
            assertEquals(status.optString("error"),"ready",status.getString("state"));
            assertTrue(status.getJSONArray("models").toString().contains(ModelCatalog.MODELS[1].id));
        } finally { resolver.delete(uri,null,null); }
        model=new File(ctx.getFilesDir(),"models/"+ModelCatalog.MODELS[1].file);
        assertTrue("Model must have been imported by the application",model.isFile());
        LocalAi.nativeReset();
        String prompt="<|im_start|>system\nYou are a web developer. Return only a complete functional HTML document, including inline CSS and JavaScript. No external dependencies or network. Make a compact mobile-first app. For calculators implement all four operations, decimals and division by zero. No eval or Function. Do not output explanations.<|im_end|>\n<|im_start|>user\ngenere une calculatrice<|im_end|>\n<|im_start|>assistant\n";
        byte[] raw=LocalAi.nativeGenerate(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8),prompt.getBytes(StandardCharsets.UTF_8),2,32);
        assertNotNull(raw);assertTrue(raw.length>0);assertTrue(LocalAi.nativeProgress()>0);
        int[] metrics=LocalAi.nativeMetrics();
        assertEquals(5,metrics.length);assertEquals(8,metrics[0]);assertTrue("Reported prompt must exercise multiple prefill batches",metrics[3]>64);assertEquals(metrics[3],metrics[2]);assertEquals(LocalAi.nativeProgress(),metrics[4]);
        // This is a genuine token-generation smoke test, not a calculator correctness benchmark.
        System.out.println("NIKO_NATIVE_INFERENCE_OK tokens="+LocalAi.nativeProgress());
        engine.close();
    }
}
