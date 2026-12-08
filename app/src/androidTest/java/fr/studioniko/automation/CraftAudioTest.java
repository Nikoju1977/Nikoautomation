package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class CraftAudioTest {
    private static byte[] read(File f)throws Exception{byte[] b=new byte[(int)f.length()];try(DataInputStream in=new DataInputStream(new FileInputStream(f))){in.readFully(b);}return b;}
    @Test public void actualConversion()throws Exception{
        File dir=InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        File src=File.createTempFile("craft-source-",".wav",dir),out=File.createTempFile("craft-output-",".aiff",dir),back=File.createTempFile("craft-back-",".wav",dir);
        try{
            int frames=4410;ByteBuffer b=ByteBuffer.allocate(44+frames*4).order(ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes("US-ASCII")).putInt(36+frames*4).put("WAVEfmt ".getBytes("US-ASCII")).putInt(16).putShort((short)1).putShort((short)2).putInt(44100).putInt(176400).putShort((short)4).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(frames*4);
            for(int i=0;i<frames;i++){short s=(short)(8192*Math.sin(2*Math.PI*440*i/44100));b.putShort(s).putShort((short)(s/2));}
            byte[] original=b.array();try(FileOutputStream f=new FileOutputStream(src)){f.write(original);}
            CraftAudio.convert(src,out,"aiff",48000,true);
            assertEquals("aiff",CraftFormats.inspect(out).getString("extension"));
            byte[] a=read(out);assertEquals(54+4800*4,a.length);
            ByteBuffer p=ByteBuffer.wrap(a).order(ByteOrder.BIG_ENDIAN);assertEquals(4800,p.getInt(22));assertEquals(2,p.getShort(20));
            int peak=0;for(int i=54;i<a.length;i+=4)peak=Math.max(peak,Math.abs((int)p.getShort(i)));
            assertTrue(peak>29100&&peak<29300);
            CraftAudio.convert(out,back,"wav",44100,false);byte[] v=read(back);
            assertEquals(44+4410*4,v.length);assertEquals(44100,ByteBuffer.wrap(v).order(ByteOrder.LITTLE_ENDIAN).getInt(24));
            assertArrayEquals(original,read(src));
            try{CraftAudio.convert(src,src,"wav",48000,false);fail("Original modified");}catch(IOException expected){}
            try(FileOutputStream f=new FileOutputStream(back)){f.write(new byte[64]);}
            try{CraftAudio.convert(back,out,"wav",44100,false);fail("Malformed source accepted");}catch(IOException expected){}
            assertArrayEquals(a,read(out));
        }finally{src.delete();out.delete();back.delete();}
    }
}
