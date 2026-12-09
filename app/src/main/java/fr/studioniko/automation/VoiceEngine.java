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
        if(!available())throw new IOException("Whisper natif indisponible");
        if(model.length()<1||model.length()>40L*1024*1024)throw new IOException("Modèle Tiny Q5_1 requis");
        MessageDigest sha=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[65536];
        try(InputStream in=new FileInputStream(model)){int n;while((n=in.read(buf))!=-1){if(cancel.getAsBoolean())throw new IOException("Annulé");sha.update(buf,0,n);}}
        if(!TINY.equals(ModelCatalog.hex(sha.digest())))throw new IOException("Empreinte Whisper inconnue");
        try(VoiceWav.Reader reader=new VoiceWav.Reader(wav,VoiceWav.LONG_MAX)){
            if(cancel.getAsBoolean())throw new IOException("Annulé");
            byte[] raw=WhisperNative.transcribe(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8),reader,reader.samples,threads,translate,cancel);
            if(cancel.getAsBoolean())throw new IOException("Annulé ou ressources insuffisantes");
            if(raw==null)throw new IOException("Inférence Whisper échouée ou limite de segments dépassée");
            return VoiceSegments.parse(raw,reader.samples);
        }
    }
}
