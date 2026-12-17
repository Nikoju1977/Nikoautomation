package fr.studioniko.automation;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class AiResourceLeaseTest {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        AiResourceLease gate = new AiResourceLease();
        var q = gate.tryAcquire(AiResourceLease.Engine.QWEN);
        check(q != null && gate.owner() == AiResourceLease.Engine.QWEN);
        check(gate.tryAcquire(AiResourceLease.Engine.JEPA) == null);
        check(gate.tryAcquire(AiResourceLease.Engine.QWEN) == null);
        q.close();
        var j = gate.tryAcquire(AiResourceLease.Engine.JEPA);
        check(j != null);
        q.close(); // stale token cannot free a later lease
        check(gate.owner() == AiResourceLease.Engine.JEPA);
        j.close(); j.close();
        check(gate.owner() == null);
        try { gate.tryAcquire(null); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { }
        try (var token = gate.tryAcquire(AiResourceLease.Engine.QWEN)) {
            check(token != null);
            throw new IllegalStateException("simulated native failure");
        } catch (IllegalStateException expected) { }
        check(gate.owner() == null);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            for (int round = 0; round < 100; round++) {
                CountDownLatch start = new CountDownLatch(1), done = new CountDownLatch(8);
                CountDownLatch release = new CountDownLatch(1);
                AtomicInteger wins = new AtomicInteger();
                Future<?>[] tasks = new Future<?>[8];
                for (int i = 0; i < tasks.length; i++) {
                    var engine = i % 2 == 0 ? AiResourceLease.Engine.QWEN : AiResourceLease.Engine.JEPA;
                    tasks[i] = pool.submit(() -> {
                        start.await();
                        var token = gate.tryAcquire(engine);
                        if (token != null) wins.incrementAndGet();
                        done.countDown();
                        if (token != null) {
                            try { release.await(); } finally { token.close(); }
                        }
                        return null;
                    });
                }
                start.countDown();
                try { check(done.await(5, TimeUnit.SECONDS) && wins.get() == 1); }
                finally { release.countDown(); }
                for (var task : tasks) task.get(5, TimeUnit.SECONDS);
                check(gate.owner() == null);
            }
        } finally { pool.shutdownNow(); }
        System.out.println("PASS: exclusive admission, stale token, double close, exception cleanup, 100 concurrent rounds");
    }
}
