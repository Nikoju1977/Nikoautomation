package fr.studioniko.automation;
import java.io.*;
import java.util.function.BooleanSupplier;

/** Resample canonical PCM16 WAV from StreamAudio by bounded area averaging. */
final class VoicePcm {
    static final int RATE=16000;
    static final long MAX_INPUT=128L*1024*1024+44, MAX_FRAMES=9600000;
    private static long u32(RandomAccessFile r)throws IOException{return Integer.toUnsignedLong(Integer.reverseBytes(r.readInt()));}
    private static int u16(RandomAccessFile r)throws IOException{return Short.toUnsignedInt(Short.reverseBytes(r.readShort()));}
    private static void le16(DataOutputStream out,int v)throws IOException{out.writeShort(Short.reverseBytes((short)v));}
    private static void le32(DataOutputStream out,int v)throws IOException{out.writeInt(Integer.reverseBytes(v));}
    private static void check(BooleanSupplier cancel)throws IOException{if(Thread.currentThread().isInterrupted()||cancel.getAsBoolean())throw new IOException("Préparation audio annulée");}
    static int normalize(File source,File target,BooleanSupplier cancel)throws IOException{
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        check(cancel);
        try(RandomAccessFile r=new RandomAccessFile(source,"r")){
            long len=r.length();
            if(len<44||len>MAX_INPUT||r.readInt()!=0x52494646||u32(r)!=len-8||r.readInt()!=0x57415645||r.readInt()!=0x666d7420||u32(r)!=16||u16(r)!=1)throw new IOException("WAV PCM canonique requis");
            int channels=u16(r);long rate=u32(r),byteRate=u32(r);int align=u16(r),bits=u16(r);
            if(channels<1||channels>2||rate<8000||rate>96000||align!=2*channels||bits!=16||byteRate!=rate*align||r.readInt()!=0x64617461)throw new IOException("Format PCM incompatible");
            long size=u32(r),frames=size/align;
            if(size!=len-44||size%align!=0||frames>600*rate)throw new IOException("Durée ou taille PCM invalide");
            long outputFrames=frames*RATE/rate;
            if(outputFrames<1600||outputFrames>MAX_FRAMES)throw new IOException("Audio requis : 0,1 s à 10 min");
            // Every input frame occupies RATE ticks; each output frame occupies rate ticks.
            // Integration is exact in integer ticks, with deterministic downmix and rounding.
            int remaining=(int)rate;long sum=0,produced=0;
            byte[] block=new byte[32768];
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(target)))){
                out.writeBytes("RIFF");le32(out,(int)(36+2*outputFrames));out.writeBytes("WAVEfmt ");le32(out,16);le16(out,1);le16(out,1);le32(out,RATE);le32(out,2*RATE);le16(out,2);le16(out,16);out.writeBytes("data");le32(out,(int)(2*outputFrames));
                for(long read=0;read<frames;){
                    check(cancel);int n=(int)Math.min(frames-read,block.length/align);r.readFully(block,0,n*align);
                    for(int i=0;i<n;i++){
                        int p=i*align,a=(short)((block[p]&255)|((block[p+1]&255)<<8));
                        int mixed=a;if(channels==2){int b=(short)((block[p+2]&255)|((block[p+3]&255)<<8));mixed=(a+b)/2;}
                        int ticks=RATE;
                        while(ticks>0){int weight=Math.min(ticks,remaining);sum+=(long)mixed*weight;ticks-=weight;remaining-=weight;
                            if(remaining==0){long value=sum>=0?(sum+rate/2)/rate:(sum-rate/2)/rate;le16(out,(int)value);produced++;sum=0;remaining=(int)rate;}
                        }
                    }
                    read+=n;
                }
                check(cancel);if(produced!=outputFrames||r.length()!=len)throw new IOException("PCM modifié ou durée incohérente");
            }
            return (int)outputFrames;
        }
    }
}
