package fr.studioniko.automation.voice;
import java.util.function.BooleanSupplier;
public final class WhisperNative {
    private WhisperNative(){}
    private static final boolean READY;
    static { boolean ok=false; try {System.loadLibrary("niko_whisper");ok=true;}catch(LinkageError ignored){} READY=ok; }
    public static boolean available(){return READY;}
    public static native byte[] transcribe(byte[] modelPath,Object reader,int totalSamples,int threads,boolean translate,BooleanSupplier cancelled);
}
