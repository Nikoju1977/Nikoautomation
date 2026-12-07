package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

/** Real model test. The CI copies a verified official GGUF to the target sandbox. */
@RunWith(AndroidJUnit4.class)
public class NativeInferenceTest {
    @Test public void actualModelProducesTokens() {
        LocalAi engine = new LocalAi(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir());
        assertEquals(6500,LocalAi.nativeProbe());
        File model=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir(),"ci-qwen.gguf");
        assertTrue("Verified model must be supplied by CI",model.isFile());
        LocalAi.nativeReset();
        String prompt="<|im_start|>system\nYou are a helpful assistant. Answer briefly.<|im_end|>\n<|im_start|>user\nSay hello and stop.<|im_end|>\n<|im_start|>assistant\n";
        byte[] raw=LocalAi.nativeGenerate(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8),prompt.getBytes(StandardCharsets.UTF_8),2,32);
        assertNotNull(raw);assertTrue(raw.length>0);assertTrue(LocalAi.nativeProgress()>0);
        // This is a genuine token-generation smoke test, not a calculator correctness benchmark.
        System.out.println("NIKO_NATIVE_INFERENCE_OK tokens="+LocalAi.nativeProgress());
        engine.close();
    }
}
