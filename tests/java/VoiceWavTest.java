package fr.studioniko.automation;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
public final class VoiceWavTest {
    static byte[] wav(int rate,int channels,int samples) {
        ByteBuffer b=ByteBuffer.allocate(44+2*samples).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R','I','F','F'}).putInt(36+2*samples).put(new byte[]{'W','A','V','E','f','m','t',' '});
        b.putInt(16).putShort((short)1).putShort((short)channels).putInt(rate).putInt(rate*channels*2).putShort((short)(channels*2)).putShort((short)16);
        b.put(new byte[]{'d','a','t','a'}).putInt(2*samples);
        for(int i=0;i<samples;i++)b.putShort((short)(i==0?-32768:i==1?32767:0));
        return b.array();
    }
    static void reject(Path p,byte[] data)throws Exception {
        Files.write(p,data);try{VoiceWav.read(p.toFile());throw new AssertionError("Invalid WAV accepted");}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception {
        Path p=Files.createTempFile("voice-test-",".wav");
        try {
            byte[] valid=wav(16000,1,1600);Files.write(p,valid);
            float[] x=VoiceWav.read(p.toFile());
            if(x.length!=1600||x[0]!=-1f||x[1]!=32767/32768f||x[2]!=0f)throw new AssertionError("PCM conversion");
            Files.write(p,wav(16000,1,960000));if(VoiceWav.read(p.toFile()).length!=960000)throw new AssertionError("Maximum duration");
            reject(p,wav(44100,1,1600));reject(p,wav(16000,2,1600));reject(p,wav(16000,1,1599));reject(p,wav(16000,1,960001));
            reject(p,java.util.Arrays.copyOf(valid,valid.length-1));
            byte[] invalid=valid.clone();invalid[0]='X';reject(p,invalid);
            invalid=valid.clone();ByteBuffer.wrap(invalid).order(ByteOrder.LITTLE_ENDIAN).putInt(40,Integer.MAX_VALUE);reject(p,invalid);
            invalid=valid.clone();invalid[20]=3;reject(p,invalid);
            invalid=valid.clone();invalid[36]='J';reject(p,invalid);
            System.out.println("VoiceWav: 11 cases PASS (2 accepted, 9 rejected)");
        }finally{Files.deleteIfExists(p);}
    }
}
