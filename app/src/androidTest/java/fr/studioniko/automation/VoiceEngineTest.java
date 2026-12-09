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
            VoiceSegments result=VoiceEngine.runTimed(model,wav,2,false,()->android.os.SystemClock.elapsedRealtime()-start>180000);
            String text=result.text;
            assertTrue("Expected usable native segment times",result.timed);
            assertFalse(result.cues.isEmpty());
            int previous=0,maxMs=VoiceWav.read(wav).length/16;
            org.json.JSONArray cues=new org.json.JSONArray();
            for(VoiceSegments.Cue cue:result.cues){assertTrue(cue.startMs>=previous);assertTrue(cue.endMs>cue.startMs&&cue.endMs<=maxMs);assertEquals(0,cue.startMs%10);assertEquals(0,cue.endMs%10);previous=cue.endMs;cues.put(new org.json.JSONObject().put("start_ms",cue.startMs).put("end_ms",cue.endMs).put("text",cue.text));}
            synchronized(com.chaquo.python.Python.class){if(!com.chaquo.python.Python.isStarted())com.chaquo.python.Python.start(new com.chaquo.python.android.AndroidPlatform(ctx));}
            com.chaquo.python.PyObject writer=com.chaquo.python.Python.getInstance().getModule("format_extensions");
            for(String fmt:new String[]{"srt","vtt"}){byte[] captions=writer.callAttr("create",fmt,cues.toString()).toJava(byte[].class);assertTrue(new String(captions,java.nio.charset.StandardCharsets.UTF_8).contains(" --> "));}
            String lower=text.toLowerCase(Locale.ROOT);
            assertTrue("Expected recognizable French speech: "+text,lower.contains("bonjour")||lower.contains("monde"));
            try{VoiceEngine.run(model,wav,1,false,()->true);fail("Cancellation ignored");}
            catch(IOException expected){assertTrue(expected.getMessage().contains("Annul"));}
            try(RandomAccessFile f=new RandomAccessFile(model,"rw")){int first=f.read();f.seek(0);f.write(first^1);}
            try{VoiceEngine.run(model,wav,1,false,()->false);fail("Corrupt model accepted");}
            catch(IOException expected){assertTrue(expected.getMessage().contains("Empreinte"));}
        }finally{if(model!=null)model.delete();if(wav!=null)wav.delete();dir.delete();}
    }

    @Test public void actualLongSpeechWithOffsets()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dir=new File(ctx.getCacheDir(),"voice-long-"+java.util.UUID.randomUUID());assertTrue(dir.mkdirs());
        File model=null,wav=null;
        try{
            model=fixture("tiny.bin",dir);wav=fixture("french-long.wav",dir);
            final int samples;
            try(VoiceWav.Reader reader=new VoiceWav.Reader(wav,VoiceWav.LONG_MAX)){samples=reader.samples;}
            assertEquals(1120000,samples);
            final long start=android.os.SystemClock.elapsedRealtime();
            VoiceSegments result=VoiceEngine.runTimed(model,wav,3,false,()->android.os.SystemClock.elapsedRealtime()-start>900000);
            assertTrue("Long transcription missing",!result.text.isEmpty());
            assertTrue("Invalid timing in long transcription",result.timed);
            boolean late=false;int previous=0;
            for(VoiceSegments.Cue cue:result.cues){
                assertTrue(cue.startMs>=previous&&cue.endMs>cue.startMs&&cue.endMs<=70000);
                assertEquals(0,cue.startMs%10);assertEquals(0,cue.endMs%10);
                if(cue.startMs>=60000)late=true;previous=cue.endMs;
            }
            assertTrue("No native cue after first window",late);
        }finally{if(model!=null)model.delete();if(wav!=null)wav.delete();dir.delete();}
    }

    @Test public void actualCompressedMediaSpeech()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dir=new File(ctx.getCacheDir(),"voice-media-"+java.util.UUID.randomUUID());assertTrue(dir.mkdirs());
        File model=null,source=null;
        try{
            model=fixture("tiny.bin",dir);
            for(String name:new String[]{"french.mp3","french.flac","french.mp4"}){
                source=fixture(name,dir);
                byte[] original=java.nio.file.Files.readAllBytes(source.toPath());
                final long start=android.os.SystemClock.elapsedRealtime();
                VoiceEngine.MediaResult media=VoiceEngine.runMediaWithTiming(model,source,dir,2,false,()->android.os.SystemClock.elapsedRealtime()-start>180000);
                assertNotNull(name+": timeline audit missing",media.timeline);
                assertTrue(name+": expected observable decoder timestamps",media.timeline.measured());
                assertTrue(name+": no observed PCM blocks",media.timeline.blocks()>0);
                assertTrue(media.timeline.maxDeviationUs()>=0);
                VoiceSegments result=media.segments;
                String lower=result.text.toLowerCase(Locale.ROOT);
                assertTrue(name+": "+result.text,lower.contains("bonjour")||lower.contains("monde"));
                assertTrue(name+": no usable cue times",result.timed);
                assertTrue(name+": empty cues",!result.cues.isEmpty());
                assertArrayEquals(original,java.nio.file.Files.readAllBytes(source.toPath()));
                String[] leftovers=dir.list((parent,file)->file.startsWith("niko-voice-"));
                assertNotNull(leftovers);assertEquals(0,leftovers.length);
                assertTrue(source.delete());source=null;
            }
        }finally{
            if(source!=null)source.delete();if(model!=null)model.delete();
            File[] files=dir.listFiles();if(files!=null)for(File file:files)file.delete();dir.delete();
        }
    }
}
