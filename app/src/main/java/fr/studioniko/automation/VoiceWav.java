package fr.studioniko.automation;
import java.io.*;
/** Strict RIFF PCM reader; long audio is read in bounded windows. */
final class VoiceWav {
    static final int SHORT_MAX=960000,LONG_MAX=9600000,MIN=1600;
    private static long u32(RandomAccessFile r)throws IOException{return Integer.toUnsignedLong(Integer.reverseBytes(r.readInt()));}
    private static int u16(RandomAccessFile r)throws IOException{return Short.toUnsignedInt(Short.reverseBytes(r.readShort()));}
    static final class Reader implements Closeable {
        private final RandomAccessFile file;
        private final long offset,length;
        final int samples;
        private boolean closed;
        Reader(File source,int limit)throws IOException{
            if(limit!=SHORT_MAX&&limit!=LONG_MAX)throw new IOException("Limite audio invalide");
            RandomAccessFile r=new RandomAccessFile(source,"r");
            try{
                long len=r.length();
                if(len<44||len>2L*limit+2L*1024*1024||r.readInt()!=0x52494646||u32(r)!=len-8||r.readInt()!=0x57415645)throw new IOException("WAV RIFF invalide");
                boolean format=false;long pos=-1,size=0;int chunks=0;
                while(r.getFilePointer()<len){
                    if(++chunks>128||len-r.getFilePointer()<8)throw new IOException("Chunks WAV invalides");
                    int tag=r.readInt();long n=u32(r),start=r.getFilePointer(),end=start+n+(n&1);
                    if(end>len)throw new IOException("WAV tronqué");
                    if(tag==0x666d7420){
                        if(format||n<16||u16(r)!=1||u16(r)!=1||u32(r)!=16000||u32(r)!=32000||u16(r)!=2||u16(r)!=16)throw new IOException("WAV requis : PCM 16 bits, mono, 16 kHz");
                        format=true;
                    }else if(tag==0x64617461){
                        if(pos>=0||n<2L*MIN||n>2L*limit||(n&1)!=0)throw new IOException("Durée audio hors limites");
                        pos=start;size=n;
                    }
                    r.seek(end);
                }
                if(!format||pos<0)throw new IOException("Piste WAV absente");
                file=r;offset=pos;length=len;samples=(int)(size/2);
            }catch(IOException|RuntimeException e){try{r.close();}catch(IOException ignored){}throw e;}
        }
        // Called synchronously by the native worker; no full-track buffer.
        public synchronized float[] readChunk(int start,int count)throws IOException{
            if(closed||start<0||count<MIN||count>SHORT_MAX||(long)start+count>samples||file.length()!=length)throw new IOException("Fenêtre audio invalide");
            file.seek(offset+2L*start);float[] pcm=new float[count];byte[] block=new byte[32768];
            for(int i=0;i<count;){
                if(Thread.currentThread().isInterrupted())throw new IOException("Lecture annulée");
                int n=Math.min(count-i,block.length/2);file.readFully(block,0,2*n);
                for(int j=0;j<n;j++){short sample=(short)((block[2*j]&255)|((block[2*j+1]&255)<<8));pcm[i+j]=sample/32768f;}
                i+=n;
            }
            return pcm;
        }
        @Override public synchronized void close()throws IOException{if(!closed){closed=true;file.close();}}
    }
    static float[] read(File file)throws IOException{try(Reader r=new Reader(file,SHORT_MAX)){return r.readChunk(0,r.samples);}}
}
