package fr.studioniko.automation;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** Synchronous worker-only candidate: private validated RGB sequence, not a finished MP4. */
final class WanGeneration {
    static final int WIDTH=416, HEIGHT=240, FPS=8, FRAMES=17, FRAME_BYTES=WIDTH*HEIGHT*3;
    interface Probe { ResourcePolicy.Decision sample(); }
    private WanGeneration() {}

    /** Caller owns a complete internal RGB staging file on success, never a partial file. */
    static Path generate(Path appFiles, String prompt, long seed, Probe probe,
                         BooleanSupplier cancelled) throws IOException {
        if (prompt==null || prompt.trim().isEmpty() || prompt.length()>2000 || prompt.indexOf(0)>=0 ||
                seed<0 || probe==null || cancelled==null)
            throw new IllegalArgumentException("Requête Wan invalide");
        AiResourceLease.Token lease=AiResourceLease.SHARED.tryAcquire(AiResourceLease.Engine.WAN);
        if (lease==null) throw new IOException("Un moteur est déjà actif");
        try (AiResourceLease.Token ignored=lease) {
            requireAdmission(probe, cancelled);
            Path[] models=WanModelPack.verify(appFiles,cancelled);
            int threads=requireAdmission(probe,cancelled);
            Path root=appFiles.toRealPath();
            Path stage=Files.createTempFile(root,"wan-stage-",".rgb");
            boolean success=false;
            try {
                try (WanNativeBridge bridge=new WanNativeBridge();
                     OutputStream out=Files.newOutputStream(stage, StandardOpenOption.WRITE)) {
                    AtomicBoolean stopped=new AtomicBoolean(false);
                    ResourcePolicy.RuntimeGuard runtime=new ResourcePolicy.RuntimeGuard();
                    ScheduledExecutorService monitor=Executors.newSingleThreadScheduledExecutor(r -> {
                        Thread t=new Thread(r,"wan-budget-watch"); t.setDaemon(true); return t;
                    });
                    Collector collector=new Collector(out);
                    try {
                        monitor.scheduleWithFixedDelay(() -> {
                            try {
                                if (cancelled.getAsBoolean() || runtime.shouldStop(threads, probe.sample().threads)) {
                                    stopped.set(true); bridge.cancel();
                                }
                            } catch (RuntimeException ex) { stopped.set(true); bridge.cancel(); }
                        },0,1,TimeUnit.SECONDS);
                        int status=bridge.run(models[0].toString(), models[1].toString(), models[2].toString(),
                                prompt,threads,seed,(i,rgb) ->
                                    !stopped.get() && !cancelled.getAsBoolean() && collector.accept(i,rgb));
                        if (collector.error!=null) throw collector.error;
                        if (status!=0 || stopped.get() || cancelled.getAsBoolean() ||
                            collector.count!=FRAMES || !collector.changed)
                            throw new IOException("Wan interrompu ou séquence invalide (code "+status+")");
                    } finally {
                        monitor.shutdownNow();
                        // A late monitor task can only cancel this session, never another.
                    }
                } catch (LinkageError e) { throw new IOException("Bibliothèque native Wan non disponible",e); }
                if (cancelled.getAsBoolean() || Files.size(stage)!=(long)FRAME_BYTES*FRAMES)
                    throw new IOException("Séquence Wan incomplète ou annulée");
                success=true;
                return stage;
            } finally { if (!success) Files.deleteIfExists(stage); }
        }
    }

    private static int requireAdmission(Probe probe,BooleanSupplier cancelled) throws IOException {
        if (cancelled.getAsBoolean()) throw new IOException("Annulé");
        final ResourcePolicy.Decision d;
        try { d=probe.sample(); }
        catch (RuntimeException e) { throw new IOException("Mesure des ressources indisponible",e); }
        if (d==null || d.threads<1 || d.threads>3)
            throw new IOException(d==null?"Budget indisponible":d.reason);
        return d.threads;
    }

    private static final class Collector {
        final OutputStream out;
        byte[] first;
        int count;
        boolean changed;
        IOException error;
        Collector(OutputStream out) { this.out=out; }
        boolean accept(int index,byte[] rgb) {
            if (index!=count || count>=FRAMES || rgb==null || rgb.length!=FRAME_BYTES) return false;
            if (first==null) first=rgb.clone();
            else if (!changed && !Arrays.equals(first,rgb)) changed=true;
            try { out.write(rgb); count++; return true; }
            catch (IOException e) { error=e; return false; }
        }
    }
}
