package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class StreamAudioTest{
    private File temp(String ext)throws Exception{return File.createTempFile("stream-test-","."+ext,InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());}
    @Test public void actualLongLosslessRoundTrip()throws Exception{
        File src=temp("wav"),flac=temp("flac"),back=temp("wav");
        try{
            int frames=31*8000;ByteBuffer b=ByteBuffer.allocate(44+frames*4).order(ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes("US-ASCII")).putInt(36+frames*4).put("WAVEfmt ".getBytes("US-ASCII")).putInt(16).putShort((short)1).putShort((short)2).putInt(8000).putInt(32000).putShort((short)4).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(frames*4);
            for(int i=0;i<frames;i++){short s=(short)(8192*Math.sin(2*Math.PI*440*i/8000));b.putShort(s).putShort((short)(s/2));}
            byte[] original=b.array();try(FileOutputStream f=new FileOutputStream(src)){f.write(original);}
            StreamAudio.convert(src,flac,"flac",()->false);
            assertEquals("flac",CraftFormats.inspect(flac).getString("extension"));
            StreamAudio.convert(flac,back,"wav",()->false);
            assertArrayEquals(original,Files.readAllBytes(back.toPath()));
            assertArrayEquals(original,Files.readAllBytes(src.toPath()));
            try{StreamAudio.convert(src,src,"wav",()->false);fail("Original modified");}catch(IOException expected){}
            try{StreamAudio.convert(src,back,"wav",()->true);fail("Cancellation ignored");}catch(IOException expected){}
        }finally{src.delete();flac.delete();back.delete();}
    }
    @Test public void compressedInputs()throws Exception{
        for(String ext:new String[]{"mp3","ogg","opus","m4a"}){
            File src=temp(ext),wav=temp("wav");
            try{
                try(InputStream in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("stream-codecs/tone."+ext);FileOutputStream out=new FileOutputStream(src)){
                    byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
                }
                StreamAudio.convert(src,wav,"wav",()->false);
                byte[] v=Files.readAllBytes(wav.toPath());ByteBuffer b=ByteBuffer.wrap(v).order(ByteOrder.LITTLE_ENDIAN);
                assertEquals("wav",CraftFormats.inspect(wav).getString("extension"));
                assertEquals(1,b.getShort(22));assertEquals(16,b.getShort(34));
                int rate=b.getInt(24);assertTrue(rate==44100||rate==48000);
                assertTrue(v.length>rate*2*0.8&&v.length<rate*2*1.3);
                int peak=0;for(int i=44;i<v.length;i+=2)peak=Math.max(peak,Math.abs((int)b.getShort(i)));assertTrue(peak>100);
            }finally{src.delete();wav.delete();}
        }
    }
}
