package fr.studioniko.automation;

import java.nio.charset.StandardCharsets;

/** Private one-shot JNI bridge. Only the admission-controlled runner may use it in the app. */
final class WanNativeBridge implements AutoCloseable {
    interface FrameSink { boolean accept(int index, byte[] rgb); }
    private long handle;
    private boolean started, running, closed;
    private static boolean loaded;
    private static synchronized void load() {
        if (!loaded) {
            System.loadLibrary("niko_wan");
            loaded = true;
        }
    }

    WanNativeBridge() {
        load();
        handle = nativeCreate();
        if (handle == 0) throw new IllegalStateException("Initialisation Wan impossible");
    }

    int run(String diffusion, String text, String vae, String prompt,
            int threads, long seed, FrameSink sink) {
        long h;
        synchronized (this) {
            if (started || closed) throw new IllegalStateException("Session Wan déjà utilisée");
            started = running = true;
            h = handle;
        }
        try {
            return nativeRun(h, bytes(diffusion), bytes(text), bytes(vae), bytes(prompt),
                    threads, seed, sink);
        } finally {
            synchronized (this) {
                running = false;
                if (closed) destroy();
            }
        }
    }

    private static byte[] bytes(String s) {
        if (s == null || s.isEmpty() || s.indexOf(0) >= 0)
            throw new IllegalArgumentException("Entrée Wan invalide");
        return s.getBytes(StandardCharsets.UTF_8);
    }

    synchronized void cancel() {
        if (handle != 0) nativeCancel(handle);
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        if (running) nativeCancel(handle);
        else destroy();
    }

    // Always under monitor; nativeRun has returned before deletion.
    private void destroy() {
        if (handle != 0) {
            nativeDestroy(handle);
            handle = 0;
        }
    }

    private static native long nativeCreate();
    private static native void nativeCancel(long h);
    private static native void nativeDestroy(long h);
    private static native int nativeRun(long h, byte[] diffusion, byte[] text,
            byte[] vae, byte[] prompt, int threads, long seed, FrameSink sink);
}
