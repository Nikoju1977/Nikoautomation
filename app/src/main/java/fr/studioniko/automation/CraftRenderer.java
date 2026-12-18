package fr.studioniko.automation;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Looper;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Original local lossless cut/append engine. No proprietary code, no shell, no network. */
final class CraftRenderer {
    private static final long MAX_BYTES=1024L*1024*1024, HEADROOM=32L*1024*1024;
    private static final int BUFFER_BYTES=8*1024*1024, MAX_SAMPLES=300_000;
    private final ContentResolver resolver;
    private final ResourceGuard guard;
    private final File cache;
    CraftRenderer(Context context){
        Context app=context.getApplicationContext();
        resolver=app.getContentResolver();guard=new ResourceGuard(app);cache=app.getCacheDir();
    }
    private static void background(){
        if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("Rendu hors thread UI requis");
    }
    private void admit()throws Exception{
        JSONObject state=guard.snapshot(0);
        if(state.getInt("threads")<=0||state.getInt("thermal")<0||state.getInt("battery")<0)
            throw new IOException("Ressources insuffisantes : "+state.optString("reason"));
    }
    private static void check(BooleanSupplier cancelled)throws IOException{
        if(cancelled.getAsBoolean())throw new IOException("Annulé");
    }
    private static final class Reader implements AutoCloseable {
        final MediaExtractor extractor=new MediaExtractor();
        final AssetFileDescriptor fd;
        Reader(ContentResolver resolver,String source)throws IOException{
            Uri uri=Uri.parse(source);
            if(!"content".equals(uri.getScheme())){extractor.release();throw new IOException("Sélection Android requise");}
            AssetFileDescriptor opened=null;
            try{
                opened=resolver.openAssetFileDescriptor(uri,"r");
                if(opened==null)throw new IOException("Média inaccessible");
                if(opened.getDeclaredLength()<0){
                    if(opened.getStartOffset()!=0)throw new IOException("Fichier non adressable");
                    extractor.setDataSource(opened.getFileDescriptor());
                }else extractor.setDataSource(opened.getFileDescriptor(),opened.getStartOffset(),opened.getDeclaredLength());
                fd=opened;
            }catch(IOException|RuntimeException e){
                try{extractor.release();}finally{if(opened!=null)opened.close();}
                throw e;
            }
        }
        @Override public void close()throws IOException{try{extractor.release();}finally{fd.close();}}
    }
    static final class Source {
        final MediaFormat video,audio;
        final int videoIndex,audioIndex,rotation;
        final long durationUs;
        Source(MediaExtractor extractor)throws IOException{
            MediaFormat v=null,a=null;int vi=-1,ai=-1;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime==null)continue;
                if(mime.startsWith("video/")){
                    if(v!=null)throw new IOException("Source multividéo non prise en charge");
                    v=f;vi=i;
                }else if(mime.startsWith("audio/")){
                    if(a!=null)throw new IOException("Source multiaudio non prise en charge");a=f;ai=i;
                }
            }
            if(v==null||!"video/avc".equals(v.getString(MediaFormat.KEY_MIME)))
                throw new IOException("Mode rapide : vidéo H.264 requise");
            if(a!=null&&!"audio/mp4a-latm".equals(a.getString(MediaFormat.KEY_MIME)))
                throw new IOException("Mode rapide : son AAC requis");
            long dur=v.containsKey(MediaFormat.KEY_DURATION)?v.getLong(MediaFormat.KEY_DURATION):0;
            if(dur<1||dur>CraftTimeline.MAX_DURATION_US)throw new IOException("Durée non prise en charge (20 min max.)");
            if(value(v,MediaFormat.KEY_WIDTH,0)<=0||value(v,MediaFormat.KEY_HEIGHT,0)<=0
                    ||data(v,"csd-0")==null||data(v,"csd-1")==null)
                throw new IOException("Configuration H.264 incomplète");
            if(a!=null&&(value(a,MediaFormat.KEY_SAMPLE_RATE,0)<=0||value(a,MediaFormat.KEY_CHANNEL_COUNT,0)<=0
                    ||data(a,"csd-0")==null))throw new IOException("Configuration AAC incomplète");
            int r=value(v,MediaFormat.KEY_ROTATION,0);
            if(r!=0&&r!=90&&r!=180&&r!=270)throw new IOException("Rotation non prise en charge");
            video=v;audio=a;videoIndex=vi;audioIndex=ai;rotation=r;durationUs=dur;
        }
    }
    private static int value(MediaFormat f,String key,int fallback){return f.containsKey(key)?f.getInteger(key):fallback;}
    private static ByteBuffer data(MediaFormat format,String key){
        return format.containsKey(key)?format.getByteBuffer(key):null;
    }
    private static boolean sameData(MediaFormat a,MediaFormat b,String key){
        ByteBuffer x=data(a,key),y=data(b,key);
        if(x==null||y==null)return x==y;
        ByteBuffer left=x.duplicate(),right=y.duplicate();left.rewind();right.rewind();
        return left.equals(right);
    }
    private static void requireCompatible(Source a,Source b)throws IOException{
        String[] vk={MediaFormat.KEY_WIDTH,MediaFormat.KEY_HEIGHT,MediaFormat.KEY_PROFILE,
                MediaFormat.KEY_LEVEL,MediaFormat.KEY_COLOR_STANDARD,MediaFormat.KEY_COLOR_RANGE,MediaFormat.KEY_COLOR_TRANSFER};
        for(String k:vk)if(value(a.video,k,-1)!=value(b.video,k,-1))throw new IOException("Vidéo incompatible : "+k);
        if(a.rotation!=b.rotation||!sameData(a.video,b.video,"csd-0")||!sameData(a.video,b.video,"csd-1"))
            throw new IOException("Configuration vidéo différente ; réencodage nécessaire");
        if((a.audio==null)!=(b.audio==null))throw new IOException("Les clips doivent tous contenir du son, ou tous être muets");
        if(a.audio!=null&&(!sameData(a.audio,b.audio,"csd-0")
                ||value(a.audio,MediaFormat.KEY_SAMPLE_RATE,-1)!=value(b.audio,MediaFormat.KEY_SAMPLE_RATE,-1)
                ||value(a.audio,MediaFormat.KEY_CHANNEL_COUNT,-1)!=value(b.audio,MediaFormat.KEY_CHANNEL_COUNT,-1)))
            throw new IOException("Configuration audio différente ; mixage/réencodage nécessaire");
    }
    Source probe(String source,BooleanSupplier cancelled)throws Exception{
        background();
        try(AiResourceLease.Token lease=AiResourceLease.SHARED.tryAcquire(AiResourceLease.Engine.CRAFT)){
            if(lease==null)throw new IOException("Moteur occupé");check(cancelled);admit();
            try(Reader reader=new Reader(resolver,source)){return new Source(reader.extractor);}
        }
    }
    static final class Rendered {
        final File file;final String report;
        Rendered(File file,String report){this.file=file;this.report=report;}
    }
    private static final class Counters {
        long bytes=0,lastVideo=-1,lastAudio=-1,video=0,audio=0;
        long checkedAt=0;
    }
    Rendered render(List<CraftTimeline.Clip> clips,BooleanSupplier cancelled,Consumer<String> progress)throws Exception{
        background();CraftTimeline.total(clips);
        if(clips.isEmpty())throw new IOException("Ajouter au moins une vidéo");
        try(AiResourceLease.Token lease=AiResourceLease.SHARED.tryAcquire(AiResourceLease.Engine.CRAFT)){
            if(lease==null)throw new IOException("Moteur occupé");admit();check(cancelled);
            List<Source> sources=new ArrayList<>(clips.size());
            for(CraftTimeline.Clip clip:clips){
                check(cancelled);
                try(Reader reader=new Reader(resolver,clip.source)){
                    Source source=new Source(reader.extractor);
                    if(clip.outUs>source.durationUs)throw new IOException("La source a changé depuis son import");
                    if(!sources.isEmpty())requireCompatible(sources.get(0),source);
                    sources.add(source);
                }
            }
            if(cache.getUsableSpace()<HEADROOM)throw new IOException("Stockage insuffisant");
            File output=File.createTempFile("niko-craft-",".mp4",cache);boolean verified=false;
            try{
                Counters counts=new Counters();long offset=0;
                StringBuilder report=new StringBuilder("CRAFT — montage rapide sans réencodage\n");
                MediaMuxer muxer=new MediaMuxer(output.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                boolean started=false;
                try{
                    Source first=sources.get(0);
                    muxer.setOrientationHint(first.rotation);
                    int videoTrack=muxer.addTrack(first.video);
                    int audioTrack=first.audio==null?-1:muxer.addTrack(first.audio);
                    muxer.start();started=true;
                    ByteBuffer buffer=ByteBuffer.allocateDirect(BUFFER_BYTES);
                    for(int i=0;i<clips.size();i++){
                        check(cancelled);admit();progress.accept("Rendu du clip "+(i+1)+" / "+clips.size());
                        CraftTimeline.Clip clip=clips.get(i);Source source=sources.get(i);long actualStart;
                        try(Reader videoReader=new Reader(resolver,clip.source);
                            Reader audioReader=audioTrack<0?null:new Reader(resolver,clip.source)){
                            Source reopened=new Source(videoReader.extractor);requireCompatible(source,reopened);
                            if(clip.outUs>reopened.durationUs)throw new IOException("La source a changé");
                            MediaExtractor video=videoReader.extractor;video.selectTrack(reopened.videoIndex);
                            video.seekTo(clip.inUs,MediaExtractor.SEEK_TO_NEXT_SYNC);
                            actualStart=video.getSampleTime();
                            if(actualStart<clip.inUs||actualStart>=clip.outUs
                                    ||(video.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)==0)
                                throw new IOException("Clip "+(i+1)+" : aucune image clé dans la plage");
                            MediaExtractor audio=null;
                            if(audioReader!=null){
                                Source audioSource=new Source(audioReader.extractor);requireCompatible(source,audioSource);
                                audio=audioReader.extractor;audio.selectTrack(audioSource.audioIndex);
                                audio.seekTo(actualStart,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                                while(audio.getSampleTime()>=0&&audio.getSampleTime()<actualStart){
                                    check(cancelled);if(!audio.advance())break;
                                }
                            }
                            long beforeVideo=counts.video,beforeAudio=counts.audio;
                            // Interleave encoded samples by timestamp, avoiding queues of an entire track.
                            for(;;){
                                check(cancelled);
                                long v=video.getSampleTime(),a=audio==null?-1:audio.getSampleTime();
                                boolean useVideo=v>=actualStart&&v<clip.outUs;
                                boolean useAudio=a>=actualStart&&a<clip.outUs;
                                if(!useVideo&&!useAudio)break;
                                if(useVideo&&(!useAudio||v<=a)){
                                    copySample(video,videoTrack,true,actualStart,offset,muxer,buffer,counts,cancelled);
                                    video.advance();
                                }else{
                                    copySample(audio,audioTrack,false,actualStart,offset,muxer,buffer,counts,cancelled);
                                    audio.advance();
                                }
                            }
                            if(counts.video==beforeVideo||(audioTrack>=0&&counts.audio==beforeAudio))
                                throw new IOException("Clip sans piste image/son exploitable");
                        }
                        long length=CraftTimeline.effectiveDuration(clip.inUs,actualStart,clip.outUs);
                        report.append(String.format(Locale.FRANCE,"Clip %d : début demandé %.3f s, réel %.3f s ; fin demandée %.3f s%n",
                                i+1,clip.inUs/1e6,actualStart/1e6,clip.outUs/1e6));
                        offset+=length;
                    }
                    check(cancelled);
                    muxer.stop();started=false;
                }finally{
                    // stop() may fail on incomplete output. Never publish that file.
                    try{if(started)muxer.stop();}catch(RuntimeException ignored){}finally{muxer.release();}
                }
                check(cancelled);progress.accept("Vérification des pistes MP4");
                verify(output,sources.get(0),counts,cancelled);
                verified=true;
                report.append(String.format(Locale.FRANCE,
                        "Durée cible après alignement : %.3f s\nÉchantillons vidéo : %d ; audio : %d\nFichier contrôlé : %d octets. Vérifier la lecture et les raccords.",
                        offset/1e6,counts.video,counts.audio,output.length()));
                return new Rendered(output,report.toString());
            }finally{if(!verified)output.delete();}
        }
    }
    private void copySample(MediaExtractor x,int track,boolean video,long in,long offset,
                           MediaMuxer muxer,ByteBuffer buffer,Counters counts,BooleanSupplier cancelled)throws Exception{
        check(cancelled);
        long pts=x.getSampleTime(),size=x.getSampleSize();
        if(size<=0||size>BUFFER_BYTES||counts.bytes>MAX_BYTES-size||counts.video+counts.audio>=MAX_SAMPLES)
            throw new IOException("Échantillon ou fichier hors budget");
        if((x.getSampleFlags()&(MediaExtractor.SAMPLE_FLAG_ENCRYPTED|MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME))!=0)
            throw new IOException("Échantillon chiffré ou fragmenté non pris en charge");
        long time=CraftTimeline.rebase(offset,in,pts);
        long last=video?counts.lastVideo:counts.lastAudio;
        if(time<=last)throw new IOException("Cadence non monotone : réencodage nécessaire");
        if(counts.bytes-counts.checkedAt>=8*1024*1024){
            admit();if(cache.getUsableSpace()<HEADROOM)throw new IOException("Stockage insuffisant");
            counts.checkedAt=counts.bytes;
        }
        buffer.clear();int read=x.readSampleData(buffer,0);
        if(read!=size)throw new IOException("Échantillon tronqué");
        buffer.position(0);buffer.limit(read);
        int flags=(x.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0;
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();info.set(0,read,time,flags);
        muxer.writeSampleData(track,buffer,info);counts.bytes+=read;
        if(video){counts.video++;counts.lastVideo=time;}else{counts.audio++;counts.lastAudio=time;}
    }
    private static void verify(File file,Source expected,Counters counts,BooleanSupplier cancelled)throws Exception{
        if(file.length()<=0||file.length()>MAX_BYTES+HEADROOM)throw new IOException("MP4 vide ou hors budget");
        MediaExtractor x=new MediaExtractor();
        try{
            x.setDataSource(file.getAbsolutePath());Source result=new Source(x);
            int tracks=expected.audio==null?1:2;
            if(x.getTrackCount()!=tracks||(result.audio==null)!=(expected.audio==null)
                    ||value(result.video,MediaFormat.KEY_WIDTH,-1)!=value(expected.video,MediaFormat.KEY_WIDTH,-1)
                    ||value(result.video,MediaFormat.KEY_HEIGHT,-1)!=value(expected.video,MediaFormat.KEY_HEIGHT,-1)
                    ||result.rotation!=expected.rotation
                    ||(result.audio!=null&&(value(result.audio,MediaFormat.KEY_SAMPLE_RATE,-1)!=value(expected.audio,MediaFormat.KEY_SAMPLE_RATE,-1)
                        ||value(result.audio,MediaFormat.KEY_CHANNEL_COUNT,-1)!=value(expected.audio,MediaFormat.KEY_CHANNEL_COUNT,-1))))
                throw new IOException("Structure du MP4 différente de la demande");
            for(int i=0;i<x.getTrackCount();i++){
                check(cancelled);x.selectTrack(i);
                x.seekTo(0,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                long n=0,last=-1;boolean video=i==result.videoIndex;
                while(x.getSampleTrackIndex()>=0){
                    check(cancelled);long t=x.getSampleTime();
                    if(t<=last||x.getSampleSize()<=0)throw new IOException("Horodatage ou échantillon de sortie invalide");
                    if(n==0&&video&&(x.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)==0)
                        throw new IOException("Première image non clé");
                    n++;if(n>MAX_SAMPLES)throw new IOException("Trop d’échantillons");last=t;
                    if(!x.advance())break;
                }
                if(n!=(video?counts.video:counts.audio))throw new IOException("Nombre d’échantillons différent après muxage");
                x.unselectTrack(i);
            }
        }finally{x.release();}
    }
}
