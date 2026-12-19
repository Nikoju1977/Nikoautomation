package fr.studioniko.automation;

import java.nio.file.*;
import java.security.MessageDigest;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

public final class WanAdmissionTest {
    private static void require(boolean b) { if (!b) throw new AssertionError("WAN admission"); }
    public static void main(String[] args) throws Exception {
        require(WanModelPack.TOTAL_BYTES == 4725021654L);
        long mib = ResourcePolicy.modelMiB(WanModelPack.TOTAL_BYTES);
        require(mib == 4507);
        for (long ram : new long[]{6144,8192}) {
            require(ResourcePolicy.decideWithPhysicalCap(ram,ram,false,100,true,0,8,mib,false).threads == 0);
        }
        try (AiResourceLease.Token held = AiResourceLease.SHARED.tryAcquire(AiResourceLease.Engine.CRAFT)) {
            require(held != null && AiResourceLease.SHARED.tryAcquire(AiResourceLease.Engine.WAN) == null);
        }
        Path root = Files.createTempDirectory("wan-model-test");
        Path file = root.resolve("model");
        try {
            byte[] data = {1,2,3};
            Files.write(file, data);
            String hash = WanModelPack.hex(MessageDigest.getInstance("SHA-256").digest(data));
            WanModelPack.checkFile(file, 3, hash, () -> false);
            Files.write(file, new byte[]{1,2,4});
            try { WanModelPack.checkFile(file, 3, hash, () -> false); throw new AssertionError("bad hash"); }
            catch (IOException expected) {}
            Files.write(file, data);
            try { WanModelPack.checkFile(file, 3, hash, () -> true); throw new AssertionError("cancel"); }
            catch (IOException expected) {}
            Path link = root.resolve("link");
            Files.createSymbolicLink(link, file);
            try {
                try { WanModelPack.checkFile(link, 3, hash, () -> false); throw new AssertionError("symlink"); }
                catch (IOException expected) {}
            } finally { Files.delete(link); }
            AtomicBoolean probed = new AtomicBoolean();
            try {
                WanGeneration.generate(root, "scene", 12345,
                    () -> { probed.set(true); return new ResourcePolicy.Decision(0,"RAM"); },
                    () -> false);
                throw new AssertionError("admission");
            } catch (IOException e) { require(e.getMessage().contains("RAM")); }
            require(probed.get() && AiResourceLease.SHARED.owner() == null);
        } finally { Files.delete(file); Files.delete(root); }
        System.out.println("PASS: verified model files, existing 6/8 GiB admission and shared engine exclusion");
    }
}
