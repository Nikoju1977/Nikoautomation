package fr.studioniko.automation;

/** JNI lifecycle contract using mock backend ONLY. */
public final class WanJniTest {
    private static void require(boolean value) {
        if (!value) throw new AssertionError("WAN JNI test failed");
    }
    private static int run(WanNativeBridge bridge, WanNativeBridge.FrameSink sink) {
        return bridge.run("diffusion","text","vae","scene",2,12345,sink);
    }
    public static void main(String[] args) {
        final int[] seen = {0};
        try (WanNativeBridge bridge = new WanNativeBridge()) {
            require(run(bridge, (i, data) -> {
                require(i == seen[0]++ && data.length == 416*240*3 && (data[0] & 255) == i);
                return true;
            }) == 0);
            require(seen[0] == 17);
            try { run(bridge, (i, d) -> true); throw new AssertionError("reuse"); }
            catch (IllegalStateException expected) { }
        }
        try (WanNativeBridge bridge = new WanNativeBridge()) {
            bridge.cancel();
            require(run(bridge, (i,d) -> { throw new AssertionError("cancelled callback"); }) == 3);
        }
        try (WanNativeBridge bridge = new WanNativeBridge()) {
            require(run(bridge, (i,d) -> false) == 8);
        }
        try (WanNativeBridge bridge = new WanNativeBridge()) {
            require(run(bridge, (i,d) -> { bridge.close(); return true; }) == 3);
        }
        try (WanNativeBridge bridge = new WanNativeBridge()) {
            try {
                run(bridge, (i,d) -> { throw new IllegalArgumentException("sentinel"); });
                throw new AssertionError("expected sink exception");
            } catch (IllegalArgumentException ex) { require("sentinel".equals(ex.getMessage())); }
        }
        System.out.println("PASS: real host JNI transport, lifecycle and callback exceptions (fixture only)");
    }
}
