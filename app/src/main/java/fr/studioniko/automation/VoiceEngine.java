package fr.studioniko.automation;
import fr.studioniko.automation.voice.WhisperNative;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.BooleanSupplier;
final class VoiceEngine {
    static final String TINY="818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7";
    static boolean available(){return WhisperNative.available();}
    static String run(File model,File wav,int threads,boolean translate,BooleanSupplier cancel)throws Exception{
        return runTimed(model,wav,threads,translate,cancel).text;
    }
    static VoiceSegments runTimed(File model,File wav,int threads,boolean translate,BooleanSupplier cancel)throws Exception{
        verifyModel(model,cancel);
        return runVerified(model,wav,threads,translate,cancel);
    }
    static final class MediaResult {
        final VoiceSegments segments;final VoiceTimeline timeline;
        MediaResult(VoiceSegments segments,VoiceTimeline timeline){this.segments=segments;this.timeline=timeline;}
    }
    static VoiceSegments runMedia(File model,File source,File cache,int threads,boolean translate,BooleanSupplier cancel)throws Exception{
        return runMediaWithTiming(model,source,cache,threads,translate,cancel).segments;
    }
    static MediaResult runMediaWithTiming(File model,File source,File cache,int threads,boolean translate,BooleanSupplier cancel)throws Exception{
        verifyModel(model,cancel);
        boolean direct;
        try(VoiceWav.Reader probe=new VoiceWav.Reader(source,VoiceWav.LONG_MAX)){direct=true;}
        catch(IOException unsupported){direct=false;}
        if(direct)return new MediaResult(runVerified(model,source,threads,translate,cancel),null);
        File pcm=null,normalized=null;
        try{
            pcm=File.createTempFile("niko-voice-pcm-",".wav",cache);
            normalized=File.createTempFile("niko-voice-16k-",".wav",cache);
            VoiceTimeline timeline=StreamAudio.decodeForVoice(source,pcm,cancel);
            VoicePcm.normalize(pcm,normalized,cancel);
            if(!pcm.delete())throw new IOException("Nettoyage PCM impossible");
            return new MediaResult(runVerified(model,normalized,threads,translate,cancel),timeline);
        }finally{if(pcm!=null)pcm.delete();if(normalized!=null)normalized.delete();}
    }
    private static void verifyModel(File model,BooleanSupplier cancel)throws Exception{
        if(!available())throw new IOException("Whisper natif indisponible");
        if(model.length()<1||model.length()>40L*1024*1024)throw new IOException("Modèle Tiny Q5_1 requis");
        MessageDigest sha=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[65536];
        try(InputStream in=new FileInputStream(model)){int n;while((n=in.read(buf))!=-1){if(cancel.getAsBoolean())throw new IOException("Annulé");sha.update(buf,0,n);}}
        if(!TINY.equals(ModelCatalog.hex(sha.digest())))throw new IOException("Empreinte Whisper inconnue");
    }
    private static VoiceSegments runVerified(File model,File wav,int threads,boolean translate,BooleanSupplier cancel)throws Exception{
        try(VoiceWav.Reader reader=new VoiceWav.Reader(wav,VoiceWav.LONG_MAX)){
            if(cancel.getAsBoolean())throw new IOException("Annulé");
            byte[] raw=WhisperNative.transcribe(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8),reader,reader.samples,threads,translate,cancel);
            if(cancel.getAsBoolean())throw new IOException("Annulé ou ressources insuffisantes");
            if(raw==null)throw new IOException("Inférence Whisper échouée ou limite de segments dépassée");
            return VoiceSegments.parse(raw,reader.samples);
        }
    }
}
