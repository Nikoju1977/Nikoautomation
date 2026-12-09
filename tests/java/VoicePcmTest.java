package fr.studioniko.automation;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.Arrays;
public final class VoicePcmTest {
    interface Attempt{void run()throws IOException;}
    static void reject(Attempt a)throws IOException{try{a.run();throw new AssertionError("Accepted invalid PCM");}catch(IOException expected){}}
    static void check(boolean b){if(!b)throw new AssertionError();}
    static byte[] wav(int rate,int channels,int frames,int left,int right){
        ByteBuffer b=ByteBuffer.allocate(44+frames*channels*2).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R','I','F','F'}).putInt(b.capacity()-8).put(new byte[]{'W','A','V','E','f','m','t',' '});
        b.putInt(16).putShort((short)1).putShort((short)channels).putInt(rate).putInt(rate*channels*2).putShort((short)(channels*2)).putShort((short)16);
        b.put(new byte[]{'d','a','t','a'}).putInt(frames*channels*2);
        for(int i=0;i<frames;i++){b.putShort((short)left);if(channels==2)b.putShort((short)right);}return b.array();
    }
    static int sample(byte[] b,int i){return ByteBuffer.wrap(b,44+i*2,2).order(ByteOrder.LITTLE_ENDIAN).getShort();}
    public static void main(String[] args)throws Exception{
        File a=Files.createTempFile("voice-pcm-source-",".wav").toFile(),b=Files.createTempFile("voice-pcm-target-",".wav").toFile();try{
            for(int rate:new int[]{8000,16000,22050,44100,48000,96000}){
                byte[] original=wav(rate,2,rate/5,-12000,4000);Files.write(a.toPath(),original);int n=VoicePcm.normalize(a,b,()->false);byte[] out=Files.readAllBytes(b.toPath());
                check(n==3200&&out.length==6444&&sample(out,0)==-4000&&sample(out,n-1)==-4000&&Arrays.equals(original,Files.readAllBytes(a.toPath())));
            }
            byte[] src=wav(48000,1,4800,0,0);ByteBuffer.wrap(src).order(ByteOrder.LITTLE_ENDIAN).putShort(44,(short)3000).putShort(46,(short)6000).putShort(48,(short)-3000);Files.write(a.toPath(),src);check(VoicePcm.normalize(a,b,()->false)==1600&&sample(Files.readAllBytes(b.toPath()),0)==2000);
            src=wav(44100,1,4411,-32768,0);Files.write(a.toPath(),src);check(VoicePcm.normalize(a,b,()->false)==1600&&sample(Files.readAllBytes(b.toPath()),0)==-32768);
            reject(()->VoicePcm.normalize(a,a,()->false));reject(()->VoicePcm.normalize(a,b,()->true));
            for(byte[] malformed:new byte[][]{wav(7999,1,1600,0,0),wav(16000,3,1600,0,0),wav(16000,1,1599,0,0),Arrays.copyOf(src,src.length-1)}){Files.write(a.toPath(),malformed);reject(()->VoicePcm.normalize(a,b,()->false));}
            src=wav(16000,1,1600,0,0);src[20]=3;Files.write(a.toPath(),src);reject(()->VoicePcm.normalize(a,b,()->false));
            System.out.println("VoicePcm: 15 checks PASS");
        }finally{a.delete();b.delete();}
    }
}
