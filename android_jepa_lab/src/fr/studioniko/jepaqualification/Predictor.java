package fr.studioniko.jepaqualification;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;

final class Predictor implements AutoCloseable {
    private static final long[] STATE = {1, 3, 192};
    private static final long[] ACTION = {1, 3, 10};
    private final OrtEnvironment environment;
    private final OrtSession session;

    Predictor(File file) throws Exception {
        ModelStore.verify(file);
        environment = OrtEnvironment.getEnvironment();
        OrtSession opened;
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            options.setInterOpNumThreads(1);
            opened = environment.createSession(file.getAbsolutePath(), options);
        }
        if (!opened.getInputNames().equals(new HashSet<>(Arrays.asList("state", "action")))
                || !opened.getOutputNames().equals(Collections.singleton("prediction"))) {
            opened.close();
            throw new IOException("Contrat ONNX invalide");
        }
        session = opened;
    }

    private static void validate(float[] values, int count) throws IOException {
        if (values.length != count) throw new IOException("Dimensions invalides");
        for (float v : values) if (!Float.isFinite(v)) throw new IOException("Valeur non finie");
    }

    float[] predict(float[] state, float[] action) throws Exception {
        validate(state, 576);
        validate(action, 30);
        try (OnnxTensor s = OnnxTensor.createTensor(environment, FloatBuffer.wrap(state), STATE);
             OnnxTensor a = OnnxTensor.createTensor(environment, FloatBuffer.wrap(action), ACTION)) {
            Map<String, OnnxTensor> inputs = new HashMap<>();
            inputs.put("state", s);
            inputs.put("action", a);
            try (OrtSession.Result result = session.run(inputs)) {
                Object output = result.get("prediction").orElseThrow(
                        () -> new IOException("Sortie manquante")).getValue();
                if (!(output instanceof float[][])) throw new IOException("Type de sortie invalide");
                float[][] rows = (float[][]) output;
                if (rows.length != 1) throw new IOException("Batch invalide");
                validate(rows[0], 192);
                return rows[0].clone();
            }
        }
    }

    static final class Evidence {
        final int cases;
        final double maximumError, meanMs;
        Evidence(int cases, double maximumError, double meanMs) {
            this.cases = cases; this.maximumError = maximumError; this.meanMs = meanMs;
        }
    }

    Evidence compare(InputStream fixture) throws Exception {
        double largest = 0, elapsed = 0;
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(fixture))) {
            if (input.readInt() != 0x4a455041 || input.readInt() != 3)
                throw new IOException("Référence CPU invalide");
            for (int i = 0; i < 3; i++) {
                float[] state = read(input, 576), action = read(input, 30), reference = read(input, 192);
                long started = System.nanoTime();
                float[] result = predict(state, action);
                elapsed += (System.nanoTime() - started) / 1e6;
                for (int j = 0; j < reference.length; j++) {
                    double diff = Math.abs((double) result[j] - reference[j]);
                    largest = Math.max(largest, diff);
                    if (diff > 1e-4 + 1e-3 * Math.abs(reference[j]))
                        throw new IOException("Écart CPU au cas " + (i + 1) + ", valeur " + j + ": " + diff);
                }
            }
            if (input.read() != -1) throw new IOException("Référence trop longue");
        }
        return new Evidence(3, largest, elapsed / 3);
    }

    private static float[] read(DataInputStream input, int count) throws IOException {
        float[] values = new float[count];
        for (int i = 0; i < count; i++) values[i] = input.readFloat();
        validate(values, count);
        return values;
    }

    @Override public void close() throws OrtException { session.close(); }
}
