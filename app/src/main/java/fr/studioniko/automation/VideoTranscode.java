package fr.studioniko.automation;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import android.os.*;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Effect;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.Brightness;
import androidx.media3.effect.Contrast;
import androidx.media3.effect.RgbFilter;
import androidx.media3.effect.RgbAdjustment;
import androidx.media3.effect.SingleColorLut;
import androidx.media3.effect.RgbMatrix;
import androidx.media3.transformer.*;
import org.json.JSONObject;
import java.io.*;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Actual offline Transformer export. Separate looper; serialized by MainActivity file admission. */
@UnstableApi
final class VideoTranscode{
    private static final long INPUT_LIMIT=64L*1024*1024,OUTPUT_LIMIT=96L*1024*1024;
    private static final class Source{
        int width,height,rotation,audioRate,audioChannels;
        long duration;
        boolean audio;
        String mime;
        Source(File file)throws Exception{
            MediaExtractor ex=new MediaExtractor();
            try{
                ex.setDataSource(file.getAbsolutePath());MediaFormat video=null,a=null;
                for(int i=0;i<ex.getTrackCount();i++){
                    MediaFormat f=ex.getTrackFormat(i);String type=f.getString(MediaFormat.KEY_MIME);
                    if(type!=null&&type.startsWith("video/")){if(video!=null)throw new IOException("Plusieurs pistes vidéo");video=f;}
                    else if(type!=null&&type.startsWith("audio/")){if(a!=null)throw new IOException("Plusieurs pistes audio");a=f;}
                    else throw new IOException("Piste supplémentaire non prise en charge");
                }
                if(video==null)throw new IOException("Piste vidéo absente");
                mime=video.getString(MediaFormat.KEY_MIME);width=video.getInteger(MediaFormat.KEY_WIDTH);height=video.getInteger(MediaFormat.KEY_HEIGHT);
                rotation=video.containsKey(MediaFormat.KEY_ROTATION)?video.getInteger(MediaFormat.KEY_ROTATION):0;
                if(!Arrays.asList(0,90,180,270).contains(rotation))throw new IOException("Rotation invalide");
                if(rotation==90||rotation==270){int x=width;width=height;height=x;}
                duration=video.getLong(MediaFormat.KEY_DURATION)/1000;
                if(video.containsKey(MediaFormat.KEY_COLOR_TRANSFER)){
                    int transfer=video.getInteger(MediaFormat.KEY_COLOR_TRANSFER);
                    if(transfer==MediaFormat.COLOR_TRANSFER_ST2084||transfer==MediaFormat.COLOR_TRANSFER_HLG)throw new IOException("HDR signalé : transcodage SDR uniquement");
                }
                audio=a!=null;
                if(audio){audioRate=a.getInteger(MediaFormat.KEY_SAMPLE_RATE);audioChannels=a.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if(audioChannels<1||audioChannels>2||audioRate<8000||audioRate>96000)throw new IOException("Audio mono/stéréo uniquement");}
            }finally{ex.release();}
        }
    }
    static final class Prepared{
        final VideoPlan plan;final Source source;final String mime;final VideoLook look;final VideoClip clip;
        final List<File> files;final VideoSequence sequence;final VideoLut lut;final int lutStrength;final VideoFade fade;final boolean audioFades;
        private Prepared(VideoPlan p,Source s,String m,VideoLook l,VideoClip c,List<File> f,VideoSequence seq){
            this(p,s,m,l,c,f,seq,null,0,null,false);
        }
        private Prepared(VideoPlan p,Source s,String m,VideoLook l,VideoClip c,List<File> f,VideoSequence seq,VideoLut lut,int lutStrength,VideoFade fade,boolean audioFades){
            plan=p;source=s;mime=m;look=l;clip=c;files=Collections.unmodifiableList(new ArrayList<>(f));sequence=seq;this.lut=lut;this.lutStrength=lutStrength;this.fade=fade;this.audioFades=audioFades;
        }
        Prepared withLut(VideoLut lut){return withLut(lut,100);}
        Prepared withLut(VideoLut lut,int strength){
            if(lut==null||strength<0||strength>100)throw new IllegalArgumentException("LUT ou intensité invalide");
            return new Prepared(plan,source,mime,look,clip,files,sequence,lut,strength,fade,audioFades);
        }
        Prepared withFade(long inMs,long outMs){
            return withFade(inMs,outMs,false);
        }
        Prepared withFade(long inMs,long outMs,boolean audioFades){
            if(sequence==null)throw new IllegalArgumentException("Fondus : montage séquentiel requis");
            VideoFade f=VideoFade.of(sequence.durationMs,inMs,outMs);
            if(audioFades&&(!source.audio||!f.enabled()))throw new IllegalArgumentException("Fondus audio : piste et durée requises");
            return new Prepared(plan,source,mime,look,clip,files,sequence,lut,lutStrength,f.enabled()?f:null,audioFades);
        }
        JSONObject report()throws Exception{
            JSONObject report=new JSONObject().put("width",plan.width).put("height",plan.height).put("profile",plan.profile).put("bitrate",plan.bitrate)
                .put("estimatedBytes",plan.estimatedBytes).put("reason",plan.reason).put("look",look.id).put("mime",mime).put("audio",source.audio).put("lutSize",lut==null?0:lut.size).put("lutStrength",lutStrength).put("fadeInMs",fade==null?0:fade.inMs).put("fadeOutMs",fade==null?0:fade.outMs).put("audioFades",audioFades);
            if(sequence==null)return report.put("durationMs",clip.durationMs).put("sourceDurationMs",source.duration).put("startMs",clip.startMs).put("endMs",clip.endMs).put("trimmed",clip.trimmed);
            org.json.JSONArray segments=new org.json.JSONArray();
            for(VideoSequence.Segment s:sequence.segments)segments.put(new JSONObject().put("startMs",s.clip.startMs).put("endMs",s.clip.endMs).put("durationMs",s.clip.durationMs));
            return report.put("durationMs",sequence.durationMs).put("clipCount",sequence.segments.size()).put("segments",segments).put("inputBytes",sequence.totalBytes);
        }
        boolean acceptsDuration(long actual){return sequence==null?clip.acceptsDuration(actual):sequence.acceptsDuration(actual);}
    }
    static Prepared prepare(File source,String format,int profile,int quality,JSONObject resources)throws Exception{
        return prepare(source,format,profile,quality,resources,VideoLook.NEUTRAL);
    }
    static Prepared prepare(File source,String format,int profile,int quality,JSONObject resources,VideoLook look)throws Exception{
        return prepare(source,format,profile,quality,resources,look,-1,-1);
    }
    static Prepared prepare(File source,String format,int profile,int quality,JSONObject resources,VideoLook look,long startMs,long endMs)throws Exception{
        if(look==null)throw new IllegalArgumentException("Look vidéo absent");
        if(Build.VERSION.SDK_INT<28)throw new IOException("Android 9 minimum");
        if(!"avc".equals(format)&&!"hevc".equals(format))throw new IllegalArgumentException("Codec vidéo invalide");
        if(source.length()<=0||source.length()>INPUT_LIMIT)throw new IOException("Source limitée à 64 Mio");
        Source s=new Source(source);
        VideoClip clip=VideoClip.of(s.duration,startMs,endMs);
        VideoPlan p=VideoPlan.compute(s.width,s.height,clip.durationMs,profile,quality,resources.getLong("availableMiB"),resources.getInt("threads"),resources.getInt("thermal"),resources.getBoolean("powerSave"));
        String mime=checkEncoder(format,p);
        return new Prepared(p,s,mime,look,clip,Collections.singletonList(source.getCanonicalFile()),null);
    }
    private static String checkEncoder(String format,VideoPlan p)throws IOException{
        if(!"avc".equals(format)&&!"hevc".equals(format))throw new IllegalArgumentException("Codec vidéo invalide");
        String mime="avc".equals(format)?"video/avc":"video/hevc";
        // Transformer uses landscape encoding with rotation metadata for portrait sources.
        MediaFormat check=MediaFormat.createVideoFormat(mime,Math.max(p.width,p.height),Math.min(p.width,p.height));
        check.setInteger(MediaFormat.KEY_BIT_RATE,p.bitrate);check.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        if(new MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(check)==null)throw new IOException("Encodeur "+format+" indisponible pour le profil calculé");
        return mime;
    }
    static Prepared prepareAssembly(List<File> input,long[] starts,long[] ends,String format,int profile,int quality,JSONObject resources,VideoLook look)throws Exception{
        if(Build.VERSION.SDK_INT<28)throw new IOException("Android 9 minimum");
        if(look==null||input==null||starts==null||ends==null||input.size()<2||input.size()>VideoSequence.MAX_CLIPS||starts.length!=input.size()||ends.length!=input.size())
            throw new IllegalArgumentException("Montage : 2 à 4 plans et leurs plages requis");
        List<File> files=new ArrayList<>(input);
        List<VideoSequence.Segment> segments=new ArrayList<>();
        long bytes=0;Source first=null;
        for(int i=0;i<files.size();i++){
            File f=files.get(i);if(f==null)throw new IllegalArgumentException("Source absente");
            f=f.getCanonicalFile();files.set(i,f);
            long length=f.length();
            if(!f.isFile()||length<=0||length>INPUT_LIMIT||bytes+length>INPUT_LIMIT)throw new IOException("Sources cumulées limitées à 64 Mio");
            bytes+=length;
            Source s=new Source(f);if(first==null)first=s;
            segments.add(new VideoSequence.Segment(s.width,s.height,s.rotation,s.audioRate,s.audioChannels,length,s.duration,starts[i],ends[i]));
        }
        VideoSequence sequence=VideoSequence.of(segments);
        VideoPlan p=VideoPlan.compute(first.width,first.height,sequence.durationMs,profile,quality,resources.getLong("availableMiB"),resources.getInt("threads"),resources.getInt("thermal"),resources.getBoolean("powerSave"));
        return new Prepared(p,first,checkEncoder(format,p),look,null,files,sequence);
    }
    static JSONObject export(Context context,File source,File target,Prepared prepared,BooleanSupplier cancelled)throws Exception{
        if(prepared.sequence!=null||!prepared.files.get(0).equals(source.getCanonicalFile()))throw new IOException("Source différente du plan");
        return exportPrepared(context,target,prepared,cancelled);
    }
    static JSONObject exportAssembly(Context context,File target,Prepared prepared,BooleanSupplier cancelled)throws Exception{
        if(prepared.sequence==null)throw new IllegalArgumentException("Plan de montage requis");
        return exportPrepared(context,target,prepared,cancelled);
    }
    private static EditedMediaItem buildItem(File source,VideoClip clip,VideoPlan p,VideoLook look,VideoLut lut,int strength){
        List<Effect> filters=new ArrayList<>();
        filters.add(Presentation.createForWidthAndHeight(p.width,p.height,Presentation.LAYOUT_SCALE_TO_FIT));
        if(look.grayscale)filters.add(RgbFilter.createGrayscaleFilter());
        if(look.hasColorScale())filters.add(new RgbAdjustment.Builder().setRedScale(look.red).setGreenScale(look.green).setBlueScale(look.blue).build());
        if(look.brightness!=0f)filters.add(new Brightness(look.brightness));
        if(look.contrast!=0f)filters.add(new Contrast(look.contrast));
        if(lut!=null&&strength>0)filters.add(SingleColorLut.createFromCube(strength==100?lut.cube():VideoLutMix.apply(lut.cube(),strength)));
        MediaItem.Builder media=new MediaItem.Builder().setUri(Uri.fromFile(source));
        if(clip.trimmed)media.setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(clip.startMs).setEndPositionMs(clip.endMs).setStartsAtKeyFrame(false).build());
        return new EditedMediaItem.Builder(media.build()).setEffects(new Effects(Collections.emptyList(),filters)).build();
    }
    private static JSONObject exportPrepared(Context context,File target,Prepared prepared,BooleanSupplier cancelled)throws Exception{
        File canonicalTarget=target.getCanonicalFile();
        for(int i=0;i<prepared.files.size();i++){
            File source=prepared.files.get(i);
            if(source.equals(canonicalTarget))throw new IOException("Original protégé");
            if(prepared.sequence!=null&&(!source.isFile()||source.length()!=prepared.sequence.segments.get(i).bytes))throw new IOException("Source de montage modifiée");
        }
        if(target.exists()&&target.length()!=0)throw new IOException("La destination temporaire doit être vide");
        if(target.getParentFile().getUsableSpace()<OUTPUT_LIMIT+32L*1024*1024)throw new IOException("Espace disque insuffisant");
        if(cancelled.getAsBoolean())throw new IOException("Conversion annulée avant démarrage");
        VideoPlan p=prepared.plan;Source s=prepared.source;
        HandlerThread thread=new HandlerThread("niko-video-transformer");thread.start();
        Handler handler=new Handler(thread.getLooper());CountDownLatch done=new CountDownLatch(1);
        AtomicReference<Transformer> active=new AtomicReference<>();AtomicReference<Throwable> error=new AtomicReference<>();AtomicReference<ExportResult> result=new AtomicReference<>();
        handler.post(()->{try{
            DefaultEncoderFactory encoders=new DefaultEncoderFactory.Builder(context.getApplicationContext())
                .setEnableFallback(false).setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(p.bitrate).build()).build();
            List<EditedMediaItem> items=new ArrayList<>();
            for(int i=0;i<prepared.files.size();i++){
                VideoClip clip=prepared.sequence==null?prepared.clip:prepared.sequence.segments.get(i).clip;
                items.add(buildItem(prepared.files.get(i),clip,p,prepared.look,prepared.lut,prepared.lutStrength));
            }
            Transformer t=new Transformer.Builder(context.getApplicationContext()).setLooper(thread.getLooper()).setEncoderFactory(encoders)
                .setVideoMimeType(prepared.mime).setAudioMimeType("audio/mp4a-latm")
                .addListener(new Transformer.Listener(){
                    @Override public void onCompleted(Composition composition,ExportResult r){result.set(r);done.countDown();}
                    @Override public void onError(Composition composition,ExportResult r,ExportException e){error.set(e);done.countDown();}
                }).build();
            active.set(t);
            if(prepared.sequence==null)t.start(items.get(0),target.getAbsolutePath());
            else{
                Composition.Builder composition=new Composition.Builder(new EditedMediaItemSequence.Builder(items).build())
                    .setTransmuxVideo(false).setTransmuxAudio(false);
                if(prepared.fade!=null){
                    RgbMatrix fade=(timeUs,useHdr)->{
                        if(useHdr)throw new IllegalArgumentException("Fondu SDR uniquement");
                        return prepared.fade.matrix(timeUs);
                    };
                    composition.setEffects(new Effects(prepared.audioFades?Collections.singletonList(new AudioFadeProcessor(prepared.fade)):Collections.emptyList(),Collections.singletonList(fade)));
                }
                t.start(composition.build(),target.getAbsolutePath());
            }
        }catch(Exception e){error.set(e);done.countDown();}});
        boolean completed=false;
        try{
            long deadline=SystemClock.elapsedRealtime()+180000,last=-1000;
            while(!done.await(250,TimeUnit.MILLISECONDS)){
                long now=SystemClock.elapsedRealtime();
                if(now>deadline||target.length()>OUTPUT_LIMIT)throw new IOException("Délai ou taille du transcodage dépassé");
                if(now-last>=1000){last=now;if(cancelled.getAsBoolean())throw new IOException("Transcodage arrêté : ressources insuffisantes ou activité fermée");}
            }
            if(error.get()!=null)throw new IOException("Encodeur Android : "+error.get().getMessage(),error.get());
            if(result.get()==null||result.get().videoFrameCount<=0||cancelled.getAsBoolean())throw new IOException("Export incomplet ou annulé");
            if((prepared.sequence!=null||prepared.look!=VideoLook.NEUTRAL||(prepared.lut!=null&&prepared.lutStrength>0))&&result.get().videoEncoderName==null)throw new IOException("Rendu vidéo non effectué : transcodage requis");
            if(prepared.audioFades&&result.get().audioEncoderName==null)throw new IOException("Rendu audio non effectué");
            if(target.length()<=0||target.length()>OUTPUT_LIMIT)throw new IOException("MP4 de sortie hors limites");
            Source out=new Source(target);
            if(!prepared.mime.equals(out.mime)||out.width!=p.width||out.height!=p.height||out.audio!=s.audio||
                !prepared.acceptsDuration(out.duration))throw new IOException("Contrôle du format, dimensions, durée ou piste audio échoué");
            if(s.audio&&out.audioChannels!=s.audioChannels)throw new IOException("Nombre de canaux audio modifié");
            JSONObject report=prepared.report().put("encoder",result.get().videoEncoderName==null?"remux":result.get().videoEncoderName)
                .put("actualBytes",target.length()).put("actualVideoBitrate",result.get().averageVideoBitrate).put("actualDurationMs",out.duration);
            completed=true;return report;
        }finally{
            if(!completed){
                CountDownLatch stopped=new CountDownLatch(1);
                handler.post(()->{try{Transformer t=active.get();if(t!=null)t.cancel();}finally{stopped.countDown();}});
                boolean interrupted=false;
                try{stopped.await(10,TimeUnit.SECONDS);}catch(InterruptedException e){interrupted=true;}
                finally{thread.quitSafely();if(interrupted)Thread.currentThread().interrupt();}
            }else thread.quitSafely();
        }
    }
}
