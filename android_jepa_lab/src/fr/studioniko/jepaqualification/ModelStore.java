package fr.studioniko.jepaqualification;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;

final class ModelStore {
    static final long MODEL_BYTES = 47160059L;
    static final String SHA256 = "7b7899b4179f819a254614eaa5bf8a1cbfd2dd08a2f28b7316768fc2725f00ce";
    static File model(File directory) { return new File(directory, "predictor.onnx"); }

    private static String hex(byte[] value) {
        StringBuilder text = new StringBuilder(value.length * 2);
        for (byte b : value) {
            text.append(Character.forDigit((b & 0xff) >>> 4, 16));
            text.append(Character.forDigit(b & 15, 16));
        }
        return text.toString();
    }

    static void verify(File file) throws Exception {
        if (!file.isFile() || file.length() != MODEL_BYTES) throw new IOException("Taille du modèle invalide");
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] data = new byte[65536];
            int n;
            while ((n = input.read(data)) != -1) sha.update(data, 0, n);
        }
        if (!SHA256.equals(hex(sha.digest()))) throw new IOException("Empreinte SHA-256 inconnue");
    }

    static void install(InputStream source, File directory) throws Exception {
        File candidate = File.createTempFile("predictor-", ".part", directory);
        try {
            long bytes = 0;
            try (FileOutputStream stream = new FileOutputStream(candidate)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = source.read(buffer)) != -1) {
                    bytes += n;
                    if (bytes > MODEL_BYTES) throw new IOException("Fichier trop volumineux");
                    stream.write(buffer, 0, n);
                }
                stream.getFD().sync();
            }
            verify(candidate);
            Files.move(candidate.toPath(), model(directory).toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            if (candidate.exists() && !candidate.delete()) candidate.deleteOnExit();
        }
    }

    private ModelStore() {}
}
