package fr.studioniko.automation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.BooleanSupplier;

/** Exact qualification pack. No downloader or arbitrary external path acceptance. */
final class WanModelPack {
    static final long TOTAL_BYTES = 4725021654L;
    private static final String[] NAMES = {
        "wan2.1_t2v_1.3B_Q4_K.gguf", "umt5-xxl-encoder-Q4_K_M.gguf", "wan_2.1_vae.safetensors"
    };
    private static final long[] SIZES = {816061024L,3655145312L,253815318L};
    private static final String[] HASHES = {
        "65181afff758fba25cf311399ccb0638a746f8e0e6533e07a84a5a23e0c12318",
        "17cf97a5bbbc60a646d6105b832b6f657ce904a8a1ad970e4b59df0c67584a40",
        "2fc39d31359a4b0a64f55876d8ff7fa8d780956ae2cb13463b0223e15148976b"
    };
    private WanModelPack() {}

    static Path[] verify(Path appFiles, BooleanSupplier cancelled) throws IOException {
        // Caller supplies the application's trusted filesDir, not a document URI.
        Path root = appFiles.toRealPath();
        Path dir = root.resolve("wan-models");
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(dir))
            throw new IOException("Pack Wan absent du stockage privé");
        Path[] models = new Path[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            models[i] = dir.resolve(NAMES[i]);
            checkFile(models[i], SIZES[i], HASHES[i], cancelled);
        }
        return models;
    }

    static void checkFile(Path p, long size, String expected, BooleanSupplier cancelled) throws IOException {
        if (cancelled.getAsBoolean()) throw new IOException("Annulé");
        if (!Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) || Files.size(p) != size)
            throw new IOException("Modèle absent ou taille incorrecte : " + p.getFileName());
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException ex) { throw new IOException("SHA-256 indisponible", ex); }
        long count = 0;
        try (InputStream in = Files.newInputStream(p, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            byte[] buf = new byte[128 * 1024];
            for (int n; (n = in.read(buf)) != -1;) {
                if (cancelled.getAsBoolean()) throw new IOException("Annulé");
                count += n;
                if (count > size) throw new IOException("Taille modifiée");
                digest.update(buf, 0, n);
            }
        }
        if (count != size || !expected.equals(hex(digest.digest())))
            throw new IOException("SHA-256 incorrect : " + p.getFileName());
    }

    static String hex(byte[] bytes) {
        char[] result = new char[bytes.length * 2];
        String digits = "0123456789abcdef";
        for (int i=0; i<bytes.length; i++) {
            int b = bytes[i] & 255;
            result[i*2] = digits.charAt(b >>> 4);
            result[i*2+1] = digits.charAt(b & 15);
        }
        return new String(result);
    }
}
