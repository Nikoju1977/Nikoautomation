package fr.studioniko.jepaqualification;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Locale;

public final class AndroidSmoke extends Instrumentation {
    private int passed = 0;
    private final StringBuilder evidence = new StringBuilder();

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    private interface Checked { void run() throws Exception; }
    private void check(String name, Checked operation) throws Exception {
        operation.run();
        passed++;
        evidence.append("PASS ").append(name).append('\n');
    }

    private static void rejected(Checked operation) throws Exception {
        try {
            operation.run();
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError("Invalid input accepted");
    }

    private static void install(File source, File directory) throws Exception {
        try (InputStream input = new FileInputStream(source)) { ModelStore.install(input, directory); }
    }

    private static byte[] readAll(InputStream input) throws IOException {
        try (InputStream stream = input; ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = stream.read(buffer)) != -1) bytes.write(buffer, 0, n);
            return bytes.toByteArray();
        }
    }

    private static float[] readFloats(DataInputStream input, int count) throws IOException {
        float[] values = new float[count];
        for (int i = 0; i < count; i++) values[i] = input.readFloat();
        return values;
    }

    private static double difference(float[] a, float[] b) {
        if (a.length != b.length) throw new AssertionError("Wrong latent size");
        double largest = 0;
        for (int i = 0; i < a.length; i++) {
            if (!Float.isFinite(a[i]) || !Float.isFinite(b[i])) throw new AssertionError("Nonfinite latent");
            largest = Math.max(largest, Math.abs((double) a[i] - b[i]));
        }
        return largest;
    }

    @Override public void onStart() {
        Bundle report = new Bundle();
        try {
            Context c = getTargetContext();
            File directory = c.getFilesDir();
            File source = new File(directory, "smoke-source.onnx");
            File admitted = ModelStore.model(directory);
            byte[] fixture = readAll(c.getAssets().open("reference.bin"));
            float[] state, action;
            try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(fixture))) {
                if (input.readInt() != 0x4a455041 || input.readInt() != 3) throw new AssertionError("fixture");
                state = readFloats(input, 576); action = readFloats(input, 30);
            }

            check("missing model rejected", () -> rejected(() -> {
                try (Predictor ignored = new Predictor(new File(directory, "missing.onnx"))) {}
            }));
            check("authentic import and hash", () -> { install(source, directory); ModelStore.verify(admitted); });
            check("truncated import rejected; original preserved", () -> {
                rejected(() -> ModelStore.install(new ByteArrayInputStream(new byte[]{1,2,3}), directory));
                ModelStore.verify(admitted);
            });
            check("same-length bit corruption rejected; original preserved", () -> {
                try (InputStream altered = new FilterInputStream(new FileInputStream(source)) {
                    private boolean changed;
                    @Override public int read(byte[] b, int off, int len) throws IOException {
                        int n = super.read(b, off, len);
                        if (n > 0 && !changed) { b[off] ^= 1; changed = true; }
                        return n;
                    }
                }) { rejected(() -> ModelStore.install(altered, directory)); }
                ModelStore.verify(admitted);
            });
            check("oversized import rejected; original preserved", () -> {
                try (InputStream tooLong = new SequenceInputStream(new FileInputStream(source),
                        new ByteArrayInputStream(new byte[]{0}))) {
                    rejected(() -> ModelStore.install(tooLong, directory));
                }
                ModelStore.verify(admitted);
            });
            check("no abandoned partial imports", () -> {
                String[] parts = directory.list((dir, name) -> name.startsWith("predictor-") && name.endsWith(".part"));
                if (parts == null || parts.length != 0) throw new AssertionError("Partial imports retained");
            });
            check("valid reimport preserves digest", () -> { install(source, directory); ModelStore.verify(admitted); });

            final float[][] baseline = new float[1][];
            final Predictor.Evidence[] parity = new Predictor.Evidence[1];
            try (Predictor predictor = new Predictor(admitted)) {
                check("three CPU-reference parity cases", () -> {
                    parity[0] = predictor.compare(new ByteArrayInputStream(fixture));
                    if (parity[0].cases != 3) throw new AssertionError("Missing cases");
                });
                check("wrong state length rejected", () -> rejected(() -> predictor.predict(new float[575], action)));
                check("wrong action length rejected", () -> rejected(() -> predictor.predict(state, new float[31])));
                check("NaN state rejected", () -> {
                    float[] bad = state.clone(); bad[0] = Float.NaN;
                    rejected(() -> predictor.predict(bad, action));
                });
                check("infinite action rejected", () -> {
                    float[] bad = action.clone(); bad[0] = Float.POSITIVE_INFINITY;
                    rejected(() -> predictor.predict(state, bad));
                });
                check("bad fixture magic rejected", () -> {
                    byte[] bad = fixture.clone(); bad[0] ^= 1;
                    rejected(() -> predictor.compare(new ByteArrayInputStream(bad)));
                });
                check("truncated fixture rejected", () ->
                    rejected(() -> predictor.compare(new ByteArrayInputStream(new byte[0]))));
                check("divergent reference rejected", () -> {
                    byte[] bad = fixture.clone();
                    ByteBuffer.wrap(bad).putFloat(8 + (576 + 30) * 4, 1_000_000f);
                    rejected(() -> predictor.compare(new ByteArrayInputStream(bad)));
                });
                check("20 repeat predictions; finite and stable", () -> {
                    baseline[0] = predictor.predict(state, action);
                    double maxDiff = 0, elapsed = 0, maxMs = 0;
                    for (int i = 0; i < 20; i++) {
                        long t = System.nanoTime();
                        float[] result = predictor.predict(state, action);
                        double ms = (System.nanoTime() - t) / 1e6;
                        elapsed += ms; maxMs = Math.max(maxMs, ms);
                        maxDiff = Math.max(maxDiff, difference(baseline[0], result));
                    }
                    if (maxDiff > 1e-5) throw new AssertionError("Repeat mismatch " + maxDiff);
                    evidence.append(String.format(Locale.US, "REPEAT samples=20 drift=%.9g mean_ms=%.3f max_ms=%.3f%n", maxDiff, elapsed/20, maxMs));
                });
            }
            check("session close and reopen; prediction stable", () -> {
                try (Predictor reopened = new Predictor(admitted)) {
                    if (difference(baseline[0], reopened.predict(state, action)) > 1e-5)
                        throw new AssertionError("reopen drift");
                }
            });
            evidence.append(String.format(Locale.US,
                    "LEWM_ANDROID_REAL_INFERENCE_PASS cases=%d max_error=%.9g mean_ms=%.3f%n",
                    parity[0].cases, parity[0].maximumError, parity[0].meanMs));
            evidence.append("REGRESSION_PASS tests=").append(passed).append('\n');
            report.putString("stream", evidence.toString());
            finish(Activity.RESULT_OK, report);
        } catch (Throwable failure) {
            evidence.append("LEWM_ANDROID_REAL_INFERENCE_FAIL after=").append(passed).append(" ").append(failure).append('\n');
            report.putString("stream", evidence.toString());
            finish(Activity.RESULT_CANCELED, report);
        }
    }
}
