package fr.studioniko.automation.jepalab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Objects;

/** Developer-only prototype. Call off the UI thread, in an isolated process.
 * Production integration requires the shared resource lease and private storage. */
public final class JepaLab {
    private static final long MODEL_BYTES=118829216L;
    private static final String SHA="2c6fa6bed8349e06f8b2f63e0e7550791bea16971aba0f66493e4dbcca673d95";
    public static final int FRAME_BYTES=384*384*3;
    private static boolean loaded;
    private JepaLab() {}
    private static void verify(File model) throws IOException {
        if(!model.isFile()||model.length()!=MODEL_BYTES) throw new IOException("Wrong model size");
        final MessageDigest md;
        try { md=MessageDigest.getInstance("SHA-256"); }
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
        long total=0;
        try(InputStream in=new BufferedInputStream(new FileInputStream(model))){
            byte[] buf=new byte[65536];
            int n;
            while((n=in.read(buf))!=-1){
                total+=n;
                if(total>MODEL_BYTES) throw new IOException("Model grew");
                md.update(buf,0,n);
            }
        }
        StringBuilder hex=new StringBuilder(64);
        for(byte b:md.digest()) {
            hex.append(Character.forDigit((b>>>4)&15,16));
            hex.append(Character.forDigit(b&15,16));
        }
        if(total!=MODEL_BYTES||!SHA.equals(hex.toString())) throw new IOException("Model SHA-256 mismatch");
    }
    public static synchronized float[] encode(File model,byte[] rgb,int frames,int threads) throws IOException {
        Objects.requireNonNull(model); Objects.requireNonNull(rgb);
        if((frames!=1&&frames!=2)||threads<1||threads>2||rgb.length!=FRAME_BYTES*frames)
            throw new IllegalArgumentException("Expected 1-2 RGB8 384x384 frames and 1-2 threads");
        byte[] stable=rgb.clone();
        File canonical=model.getCanonicalFile();
        byte[] path=canonical.getPath().getBytes(StandardCharsets.UTF_8);
        if(path.length>4096) throw new IOException("Model path too long");
        // This verifies the pathname immediately before use; production must make the
        // admitted model immutable in app-private storage throughout native execution.
        verify(canonical);
        if(!loaded){System.loadLibrary("niko_jepa_lab");loaded=true;}
        float[] result=nativeEncode(path,stable,frames,threads);
        if(result==null||result.length!=768) throw new IllegalStateException("Invalid embedding");
        return result;
    }
    private static native float[] nativeEncode(byte[] modelPath,byte[] rgb,int frames,int threads);
}
