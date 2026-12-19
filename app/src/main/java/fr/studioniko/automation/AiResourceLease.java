package fr.studioniko.automation;

/** Experimental process-local exclusive admission. Release only after native cleanup. */
final class AiResourceLease {
    static final AiResourceLease SHARED = new AiResourceLease();
    enum Engine { QWEN, JEPA, CRAFT, WAN }
    private Token active;

    synchronized Token tryAcquire(Engine engine) {
        if (engine == null) throw new IllegalArgumentException("Missing engine");
        if (active != null) return null;
        active = new Token(this, engine);
        return active;
    }

    synchronized Engine owner() { return active == null ? null : active.engine; }

    private synchronized void release(Token token) {
        if (active == token) active = null;
    }

    static final class Token implements AutoCloseable {
        private final AiResourceLease lease;
        final Engine engine;
        private Token(AiResourceLease lease, Engine engine) {
            this.lease = lease;
            this.engine = engine;
        }
        @Override public void close() { lease.release(this); }
    }
}


