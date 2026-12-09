package fr.studioniko.automation;
import java.io.*;
/** Strict, bounded RIFF PCM reader; no native parsing of untrusted audio. */
final class VoiceWav {
    private static long u32(RandomAccessFile r)throws IOException{return Integer.toUnsignedLong(Integer.reverseBytes(r.readInt()));}
    private static int u16(RandomAccessFile r)throws IOException{return Short.toUnsignedInt(Short.reverseBytes(r.readShort()));}
    static float[] read(File file)throws IOException{
        try(RandomAccessFile r=new RandomAccessFile(file,"r")){
            long len=r.length();
            if(len<44||len>4*1024*1024||r.readInt()!=0x52494646||u32(r)!=len-8||r.readInt()!=0x57415645)throw new IOException("WAV RIFF invalide");
            boolean format=false;long offset=-1,size=0;int chunks=0;
            while(r.getFilePointer()<len){
                if(++chunks>128||len-r.getFilePointer()<8)throw new IOException("Chunks WAV invalides");
                int tag=r.readInt();long n=u32(r),start=r.getFilePointer(),end=start+n+(n&1);
                if(end>len)throw new IOException("WAV tronqué");
                if(tag==0x666d7420){
                    if(format||n<16||u16(r)!=1||u16(r)!=1||u32(r)!=16000||u32(r)!=32000||u16(r)!=2||u16(r)!=16)throw new IOException("WAV requis : PCM 16 bits, mono, 16 kHz");
                    format=true;
                }else if(tag==0x64617461){
                    if(offset>=0||n<3200||n>1920000||(n&1)!=0)throw new IOException("Audio : 0,1 à 60 secondes");
                    offset=start;size=n;
                }
                r.seek(end);
            }
            if(!format||offset<0)throw new IOException("Piste WAV absente");
            float[] pcm=new float[(int)(size/2)];r.seek(offset);
            for(int i=0;i<pcm.length;i++)pcm[i]=Short.reverseBytes(r.readShort())/32768f;
            return pcm;
        }
    }
}
