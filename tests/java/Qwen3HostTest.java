package fr.studioniko.automation;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public final class Qwen3HostTest {
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected model and prompt paths");
        File model = new File(args[0]);
        require(model.isFile() && model.length() > 0 && model.length() <= ModelCatalog.MAX_BYTES, "Model file size");
        final long[] copied = {0};
        String digest;
        try (InputStream input = new BufferedInputStream(new FileInputStream(model))) {
            digest = ModelCatalog.copyVerified(input, OutputStream.nullOutputStream(), ModelCatalog.MAX_BYTES, () -> false, n -> copied[0] = n);
        }
        require(copied[0] == model.length(), "Full byte count");
        require(ModelCatalog.byHash(digest) == ModelCatalog.QWEN3, "Actual model SHA-256 must match catalog");
        try (InputStream input = new FileInputStream(model)) {
            require(java.util.Arrays.equals(input.readNBytes(4), new byte[]{71,71,85,70}), "GGUF magic");
        }
        String prompt = ModelCatalog.formatPrompt(ModelCatalog.QWEN3, "Answer only with the number. Do not explain.", "What is 2 + 2?");
        Files.writeString(Path.of(args[1]), prompt, StandardCharsets.UTF_8);
        System.out.println("QWEN3_HOST_IMPORT_OK bytes=" + copied[0]);
    }
}
