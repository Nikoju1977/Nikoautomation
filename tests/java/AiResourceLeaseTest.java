package fr.studioniko.automation;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class AiResourceLeaseTest {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        AiResourceLease gate = AiResourceLease.SHARED;
        var q = gate.tryAcquire(AiResourceLease.Engine.QWEN);
        check(q != null && gate.owner() == AiResourceLease.Engine.QWEN);
        check(gate.tryAcquire(AiResourceLease.Engine.JEPA) == null);
        check(gate.tryAcquire(AiResourceLease.Engine.QWEN) == null);
        q.close();
        var j = gate.tryAcquire(AiResourceLease.Engine.JEPA);
        check(j != null);
        q.close();
        check(gate.owner() == AiResourceLease.Engine.JEPA);
        j.close(); j.close();
        check(gate.owner() == null);
        try { gate.tryAcquire(null); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { }
        try (var token = gate.tryAcquire(AiResourceLease.Engine.QWEN)) {
            check(token != null);
            throw new IllegalStateException("synthetic failure");
        } catch (IllegalStateException expected) { }
        check(gate.owner() == null);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            for (int round=0; round<100; round++) {
                CountDownLatch start = new CountDownLatch(1), attempted = new CountDownLatch(8);
                AtomicInteger wins = new AtomicInteger();
                Future<?>[] results = new Future<?>[8];
                for (int i=0; i<8; i++) {
                    var engine = i%2==0 ? AiResourceLease.Engine.QWEN : AiResourceLease.Engine.JEPA;
                    results[i] = pool.submit(() -> {
                        check(start.await(5, TimeUnit.SECONDS));
                        try (var token = gate.tryAcquire(engine)) {
                            if (token != null) wins.incrementAndGet();
                            attempted.countDown();
                            check(attempted.await(5, TimeUnit.SECONDS));
                        }
                        return null;
                    });
                }
                start.countDown();
                for (Future<?> f: results) f.get(10, TimeUnit.SECONDS);
                check(wins.get()==1 && gate.owner()==null);
            }
        } finally { pool.shutdownNow(); }
        System.out.println("PASS: exclusive admission, stale tokens, exception cleanup, 100 x 8 concurrent attempts");
    }
}
