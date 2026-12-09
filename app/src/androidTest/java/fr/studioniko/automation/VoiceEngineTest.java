package fr.studioniko.automation;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class VoiceEngineTest {
    private File fixture(String name,File dir)throws IOException{
        File dst=new File(dir,name);
        Context test=InstrumentationRegistry.getInstrumentation().getContext();
        try(InputStream in=test.getAssets().open("voice-test/"+name);
            OutputStream out=new FileOutputStream(dst)){
            byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }
        return dst;
    }
    @Test public void actualFrenchSpeechAndCancellation()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dir=new File(ctx.getCacheDir(),"voice-"+java.util.UUID.randomUUID());
        assertTrue(dir.mkdirs());
        File model=null,wav=null;
        try{
            model=fixture("tiny.bin",dir);wav=fixture("french.wav",dir);
            assertTrue("Whisper JNI unavailable",VoiceEngine.available());
            final long start=android.os.SystemClock.elapsedRealtime();
            String text=VoiceEngine.run(model,wav,2,false,()->android.os.SystemClock.elapsedRealtime()-start>180000);
            String lower=text.toLowerCase(Locale.ROOT);
            assertTrue("Expected recognizable French speech: "+text,lower.contains("bonjour")||lower.contains("monde"));
            try{VoiceEngine.run(model,wav,1,false,()->true);fail("Cancellation ignored");}
            catch(IOException expected){assertTrue(expected.getMessage().contains("Annul"));}
            try(RandomAccessFile f=new RandomAccessFile(model,"rw")){int first=f.read();f.seek(0);f.write(first^1);}
            try{VoiceEngine.run(model,wav,1,false,()->false);fail("Corrupt model accepted");}
            catch(IOException expected){assertTrue(expected.getMessage().contains("Empreinte"));}
        }finally{if(model!=null)model.delete();if(wav!=null)wav.delete();dir.delete();}
    }
}
