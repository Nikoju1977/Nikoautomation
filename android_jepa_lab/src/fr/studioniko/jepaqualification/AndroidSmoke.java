package fr.studioniko.jepaqualification;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import java.io.*;
import java.util.Locale;

public final class AndroidSmoke extends Instrumentation {
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    @Override public void onStart() {
        Bundle report = new Bundle();
        try {
            Context c = getTargetContext();
            File directory = c.getFilesDir();
            try (InputStream source = new FileInputStream(new File(directory, "smoke-source.onnx"))) {
                ModelStore.install(source, directory);
            }
            try {
                ModelStore.install(new ByteArrayInputStream(new byte[]{1, 2, 3}), directory);
                throw new AssertionError("Corrupt model accepted");
            } catch (IOException expected) {
                ModelStore.verify(ModelStore.model(directory));
            }
            try (Predictor predictor = new Predictor(ModelStore.model(directory))) {
                Predictor.Evidence e = predictor.compare(c.getAssets().open("reference.bin"));
                report.putString("stream", String.format(Locale.US, "LEWM_ANDROID_REAL_INFERENCE_PASS cases=%d max_error=%.9g mean_ms=%.3f\n", e.cases, e.maximumError, e.meanMs));
            }
            finish(Activity.RESULT_OK, report);
        } catch (Throwable failure) {
            report.putString("stream", "LEWM_ANDROID_REAL_INFERENCE_FAIL " + failure + "\n");
            finish(Activity.RESULT_CANCELED, report);
        }
    }
}
