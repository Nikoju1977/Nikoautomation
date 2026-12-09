package fr.studioniko.automation;

import android.media.*;
import android.os.SystemClock;
import java.io.*;
import java.nio.*;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Local streaming Android codec pipeline. No entire-track buffers or network. PCM16 output. */
final class StreamAudio {
    static final long MAX_INPUT=64L*1024*1024,MAX_PCM=128L*1024*1024,MAX_SECONDS=600;
    static final int BLOCK=64*1024,PACKET=1024*1024;
    private static final Set<String> ALLOWED=Set.of("audio/raw","audio/flac","audio/mpeg","audio/mp4a-latm","audio/vorbis","audio/opus");
    private static final class Guard {
        final BooleanSupplier cancelled;final long deadline=SystemClock.elapsedRealtime()+180000;
        long checked=0;
        Guard(BooleanSupplier c){cancelled=c;}
        void check()throws IOException{
            long now=SystemClock.elapsedRealtime();
            if(Thread.currentThread().isInterrupted()||now>deadline)throw new IOException("Conversion interrompue ou délai dépassé");
            if(now-checked>=1000){checked=now;if(cancelled.getAsBoolean())throw new IOException("Conversion arrêtée : ressources ou activité indisponibles");}
        }
    }
    private static final class Pcm {
        final int rate,channels,align;
        long bytes=0;
        Pcm(MediaFormat f)throws IOException{
            rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);align=channels*2;
            if(rate<8000||rate>96000||channels<1||channels>2)throw new IOException("Audio mono/stéréo, 8 à 96 kHz uniquement");
            if(f.containsKey(MediaFormat.KEY_PCM_ENCODING)&&f.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT)throw new IOException("Sortie PCM non 16 bits");
        }
        void checkFormat(MediaFormat f)throws IOException{
            Pcm p=new Pcm(f);if(p.rate!=rate||p.channels!=channels)throw new IOException("Changement de format audio en cours de piste");
        }
        void append(RandomAccessFile out,ByteBuffer b,byte[] block)throws IOException{
            int n=b.remaining();
            if(n%align!=0||bytes+n>MAX_PCM||bytes+n>(long)rate*align*MAX_SECONDS)throw new IOException("PCM incomplet ou limite 10 min / 128 Mio dépassée");
            while(b.hasRemaining()){int k=Math.min(b.remaining(),block.length);b.get(block,0,k);out.write(block,0,k);}
            bytes+=n;
        }
    }
    private static void le16(RandomAccessFile f,int x)throws IOException{f.writeByte(x);f.writeByte(x>>>8);}
    private static void le32(RandomAccessFile f,long x)throws IOException{le16(f,(int)x);le16(f,(int)(x>>>16));}
    private static void wavHeader(RandomAccessFile f,Pcm p)throws IOException{
        if(p.bytes<=0)throw new IOException("Audio vide");
        f.seek(0);f.writeBytes("RIFF");le32(f,p.bytes+36);f.writeBytes("WAVEfmt ");le32(f,16);le16(f,1);le16(f,p.channels);
        le32(f,p.rate);le32(f,(long)p.rate*p.align);le16(f,p.align);le16(f,16);f.writeBytes("data");le32(f,p.bytes);f.getFD().sync();
    }
    private static ByteBuffer output(MediaCodec codec,int i,MediaCodec.BufferInfo info)throws IOException{
        ByteBuffer b=codec.getOutputBuffer(i);
        if(b==null||info.offset<0||info.size<0||(long)info.offset+info.size>b.capacity())throw new IOException("Buffer codec invalide");
        b.clear();b.position(info.offset);b.limit(info.offset+info.size);return b;
    }
    private static void closeCodec(MediaCodec c){if(c!=null){try{c.stop();}catch(Exception ignored){}c.release();}}
    private static Pcm decode(File source,File wav,Guard guard,VoiceTimeline timeline)throws Exception{
        MediaExtractor extractor=new MediaExtractor();MediaCodec codec=null;
        try(FileInputStream in=new FileInputStream(source);RandomAccessFile out=new RandomAccessFile(wav,"rw")){
            extractor.setDataSource(in.getFD());
            int track=-1;MediaFormat fmt=null;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("audio/")){
                    if(track!=-1)throw new IOException("Plusieurs pistes audio : sélection non prise en charge");
                    track=i;fmt=f;
                }
            }
            if(fmt==null)throw new IOException("Piste audio introuvable");
            String mime=fmt.getString(MediaFormat.KEY_MIME);
            if(!ALLOWED.contains(mime))throw new IOException("Codec non pris en charge : "+mime);
            if(fmt.containsKey(MediaFormat.KEY_DURATION)&&fmt.getLong(MediaFormat.KEY_DURATION)>MAX_SECONDS*1000000)throw new IOException("Limite de 10 minutes");
            extractor.selectTrack(track);
            out.setLength(0);out.seek(44);
            byte[] block=new byte[BLOCK];Pcm pcm=null;
            if("audio/raw".equals(mime)){
                pcm=new Pcm(fmt);ByteBuffer packet=ByteBuffer.allocate(PACKET);
                while(true){
                    guard.check();long size=extractor.getSampleSize();
                    if(size<0)break;if(size>packet.capacity())throw new IOException("Bloc PCM trop volumineux");
                    packet.clear();int n=extractor.readSampleData(packet,0);
                    if(n<0)break;if(n!=size)throw new IOException("Bloc PCM tronqué");
                    packet.position(0);packet.limit(n);if(timeline!=null&&n>0)timeline.observe(extractor.getSampleTime(),pcm.rate,n/pcm.align);pcm.append(out,packet,block);extractor.advance();
                }
            }else{
                fmt.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
                String decoder=new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(fmt);
                if(decoder==null)throw new IOException("Décodeur indisponible : "+mime);
                codec=MediaCodec.createByCodecName(decoder);codec.configure(fmt,null,null,0);codec.start();
                boolean sent=false,done=false;long last=0;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                while(!done){
                    guard.check();
                    if(!sent){int i=codec.dequeueInputBuffer(5000);if(i>=0){
                        ByteBuffer b=codec.getInputBuffer(i);if(b==null)throw new IOException("Buffer absent");b.clear();
                        long size=extractor.getSampleSize();
                        if(size<0){codec.queueInputBuffer(i,0,0,last,MediaCodec.BUFFER_FLAG_END_OF_STREAM);sent=true;}
                        else{
                            if(size>b.capacity()||size>PACKET||(extractor.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_ENCRYPTED)!=0)throw new IOException("Paquet audio non pris en charge");
                            int n=extractor.readSampleData(b,0);if(n<0||n!=size)throw new IOException("Paquet tronqué");
                            last=Math.max(0,extractor.getSampleTime());codec.queueInputBuffer(i,0,n,last,0);extractor.advance();
                        }
                    }}
                    int i=codec.dequeueOutputBuffer(info,5000);
                    if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){if(pcm==null)pcm=new Pcm(codec.getOutputFormat());else pcm.checkFormat(codec.getOutputFormat());}
                    else if(i>=0){try{
                        if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                            if(pcm==null)pcm=new Pcm(codec.getOutputFormat());
                            if(timeline!=null)timeline.observe(info.presentationTimeUs,pcm.rate,info.size/pcm.align);
                            pcm.append(out,output(codec,i,info),block);
                        }
                        done=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                    }finally{codec.releaseOutputBuffer(i,false);}}
                }
            }
            if(pcm==null)throw new IOException("Aucun PCM décodé");
            wavHeader(out,pcm);return pcm;
        }finally{try{closeCodec(codec);}finally{extractor.release();}}
    }
    // Android FLAC CSD starts with fLaC and STREAMINFO. Emit just STREAMINFO (last metadata block)
    // and fix total sample count, clear optional unknown frame sizes and MD5.
    private static byte[] streamInfo(ByteBuffer csd,Pcm pcm)throws IOException{
        if(csd==null||csd.remaining()<42)throw new IOException("STREAMINFO FLAC absent");
        byte[] h=new byte[42];csd.duplicate().get(h);
        if(h[0]!='f'||h[1]!='L'||h[2]!='a'||h[3]!='C'||(h[4]&127)!=0||h[5]!=0||h[6]!=0||h[7]!=34)throw new IOException("STREAMINFO FLAC invalide");
        long fields=ByteBuffer.wrap(h,18,8).order(ByteOrder.BIG_ENDIAN).getLong();
        int sr=(int)(fields>>>44),channels=(int)((fields>>>41)&7)+1,bits=(int)((fields>>>36)&31)+1;
        if(sr!=pcm.rate||channels!=pcm.channels||bits!=16)throw new IOException("FLAC : format inattendu");
        h[4]=(byte)128;java.util.Arrays.fill(h,12,18,(byte)0);java.util.Arrays.fill(h,26,42,(byte)0);
        ByteBuffer.wrap(h,18,8).putLong((fields&~0xfffffffffL)|(pcm.bytes/pcm.align));
        return h;
    }
    private static void encodeFlac(File wav,File target,Pcm pcm,Guard guard)throws Exception{
        MediaCodec codec=null;
        try(RandomAccessFile in=new RandomAccessFile(wav,"r");FileOutputStream out=new FileOutputStream(target)){
            in.seek(44);MediaFormat fmt=MediaFormat.createAudioFormat("audio/flac",pcm.rate,pcm.channels);
            fmt.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
            fmt.setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL,5);
            String name=new MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(fmt);
            if(name==null)throw new IOException("Encodeur FLAC indisponible");
            codec=MediaCodec.createByCodecName(name);codec.configure(fmt,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();
            byte[] block=new byte[BLOCK];long read=0,written=0;boolean sent=false,done=false,header=false;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            while(!done){
                guard.check();
                if(!sent){int i=codec.dequeueInputBuffer(5000);if(i>=0){
                    ByteBuffer b=codec.getInputBuffer(i);if(b==null)throw new IOException("Buffer FLAC absent");b.clear();
                    long pts=read/pcm.align*1000000L/pcm.rate;
                    if(read==pcm.bytes){codec.queueInputBuffer(i,0,0,pts,MediaCodec.BUFFER_FLAG_END_OF_STREAM);sent=true;}
                    else{
                        int n=(int)Math.min(pcm.bytes-read,Math.min(block.length,b.remaining()));n-=n%pcm.align;
                        if(n<=0)throw new IOException("Buffer FLAC trop petit");
                        in.readFully(block,0,n);b.put(block,0,n);codec.queueInputBuffer(i,0,n,pts,0);read+=n;
                    }
                }}
                int i=codec.dequeueOutputBuffer(info,5000);
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    ByteBuffer csd=codec.getOutputFormat().getByteBuffer("csd-0");
                    if(!header&&csd!=null){out.write(streamInfo(csd,pcm));header=true;written=42;}
                }else if(i>=0){try{
                    if(info.size>0){
                        ByteBuffer b=output(codec,i,info);
                        if((info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0){
                            if(!header){out.write(streamInfo(b,pcm));header=true;written=42;}
                        }else{
                            if(!header)throw new IOException("En-tête FLAC manquant");
                            if(written+info.size>MAX_PCM+1024*1024)throw new IOException("FLAC trop volumineux");
                            while(b.hasRemaining()){int n=Math.min(block.length,b.remaining());b.get(block,0,n);out.write(block,0,n);written+=n;}
                        }
                    }
                    done=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                }finally{codec.releaseOutputBuffer(i,false);}}
            }
            if(!header||written<=42)throw new IOException("FLAC vide");
            out.getFD().sync();
        }finally{closeCodec(codec);}
    }
    // Internal temporary PCM output for Whisper. No second decode or full-track RAM buffer.
    static VoiceTimeline decodeForVoice(File source,File target,BooleanSupplier cancelled)throws Exception{
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        if(source.length()<=0||source.length()>MAX_INPUT)throw new IOException("Entrée média limitée à 64 Mio");
        if(target.getParentFile().getUsableSpace()<MAX_PCM+40L*1024*1024)throw new IOException("Espace disque insuffisant");
        if(cancelled.getAsBoolean())throw new IOException("Annulé");
        VoiceTimeline timeline=new VoiceTimeline();
        decode(source,target,new Guard(cancelled),timeline);
        if(cancelled.getAsBoolean())throw new IOException("Annulé");
        return timeline;
    }
    static void convert(File source,File target,String format,BooleanSupplier cancelled)throws Exception{
        if(!"wav".equals(format)&&!"flac".equals(format))throw new IllegalArgumentException("Format WAV ou FLAC requis");
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        if(source.length()<=0||source.length()>MAX_INPUT)throw new IOException("Entrée limitée à 64 Mio");
        if(target.getParentFile().getUsableSpace()<2*MAX_PCM+16L*1024*1024)throw new IOException("Espace disque insuffisant");
        Guard guard=new Guard(cancelled);File wav=null;
        try{
            wav=File.createTempFile("niko-pcm-",".wav",target.getParentFile());
            Pcm pcm=decode(source,wav,guard,null);
            if("flac".equals(format)){encodeFlac(wav,target,pcm,guard);}
            else{
                try(FileInputStream in=new FileInputStream(wav);FileOutputStream out=new FileOutputStream(target)){
                    byte[] b=new byte[BLOCK];int n;while((n=in.read(b))!=-1){guard.check();out.write(b,0,n);}out.getFD().sync();
                }
            }
        }finally{if(wav!=null)wav.delete();}
    }
}
