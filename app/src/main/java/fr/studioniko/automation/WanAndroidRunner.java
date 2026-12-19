package fr.studioniko.automation;

import android.content.Context;
import org.json.JSONObject;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

/** Android entry point for a future worker, not attached to an activity or a button. */
final class WanAndroidRunner {
    private final Context app;
    WanAndroidRunner(Context context) { app=context.getApplicationContext(); }
    Path generate(String prompt, long seed, BooleanSupplier cancelled) throws IOException {
        ResourceGuard guard=new ResourceGuard(app);
        final long cost=ResourcePolicy.modelMiB(WanModelPack.TOTAL_BYTES);
        return WanGeneration.generate(app.getFilesDir().toPath(),prompt,seed,() -> {
            JSONObject s=guard.snapshot(cost);
            return new ResourcePolicy.Decision(s.optInt("threads",0),
                    s.optString("reason","Mesure indisponible"));
        },cancelled);
    }
}
