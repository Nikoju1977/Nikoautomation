package fr.studioniko.automation;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
public final class VoiceLongWavTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    interface Attempt {void run()throws IOException;}
    static void reject(Attempt a)throws IOException{try{a.run();throw new AssertionError("Accepted invalid window");}catch(IOException expected){}}
    static void fixture(File file,int samples)throws IOException{
        ByteBuffer b=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R','I','F','F'}).putInt(36+2*samples).put(new byte[]{'W','A','V','E','f','m','t',' '});
        b.putInt(16).putShort((short)1).putShort((short)1).putInt(16000).putInt(32000).putShort((short)2).putShort((short)16);
        b.put(new byte[]{'d','a','t','a'}).putInt(2*samples);
        try(RandomAccessFile r=new RandomAccessFile(file,"rw")){r.setLength(0);r.write(b.array());r.setLength(44+2L*samples);r.seek(44+2L*960000);if(samples>960000)r.writeShort(Short.reverseBytes((short)-12345));}
    }
    public static void main(String[] args)throws Exception{
        File f=Files.createTempFile("voice-long-",".wav").toFile();try{
            fixture(f,1120000);reject(()->VoiceWav.read(f));
            VoiceWav.Reader r=new VoiceWav.Reader(f,VoiceWav.LONG_MAX);
            try{check(r.samples==1120000);check(r.readChunk(0,960000).length==960000);check(r.readChunk(960000,160000)[0]==-12345/32768f);reject(()->r.readChunk(-1,1600));reject(()->r.readChunk(0,1599));reject(()->r.readChunk(0,960001));reject(()->r.readChunk(1119999,1600));}finally{r.close();}
            reject(()->r.readChunk(0,1600));
            fixture(f,9600000);try(VoiceWav.Reader max=new VoiceWav.Reader(f,VoiceWav.LONG_MAX)){check(max.samples==9600000);check(max.readChunk(9440000,160000).length==160000);}
            fixture(f,9600001);reject(()->{try(VoiceWav.Reader x=new VoiceWav.Reader(f,VoiceWav.LONG_MAX)){} });
            fixture(f,1120000);try(VoiceWav.Reader changed=new VoiceWav.Reader(f,VoiceWav.LONG_MAX)){try(RandomAccessFile x=new RandomAccessFile(f,"rw")){x.setLength(x.length()-2);}reject(()->changed.readChunk(0,1600));}
            System.out.println("VoiceLongWav: 13 checks PASS");
        }finally{f.delete();}
    }
}
