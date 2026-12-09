package fr.studioniko.automation;

import android.media.*;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import java.io.*;
import java.nio.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Local remux (no transcode), frame extraction and audio extraction. */
final class VideoPro{
    private static final long MAX_INPUT=64L*1024*1024,MAX_OUTPUT=72L*1024*1024,MAX_DURATION=600_000_000L;
    private static final int MAX_PACKET=8*1024*1024,MAX_SAMPLES=200_000;
    private static final class Guard{
        final long deadline=SystemClock.elapsedRealtime()+120000;
        final BooleanSupplier cancel;
        long checked=-1000;
        Guard(BooleanSupplier c){cancel=c;}
        void check()throws IOException{
            long now=SystemClock.elapsedRealtime();
            if(Thread.currentThread().isInterrupted()||now>deadline)throw new IOException("Traitement vidéo interrompu ou délai dépassé");
            if(now-checked>=1000){checked=now;if(cancel.getAsBoolean())throw new IOException("Ressources insuffisantes ou traitement annulé");}
        }
    }
    private static final class Tracks{
        int video=-1,audio=-1,rotation=0;
        MediaFormat v,a;
        long duration=0;
        Tracks(MediaExtractor ex,boolean remux)throws IOException{
            for(int i=0;i<ex.getTrackCount();i++){
                MediaFormat f=ex.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime==null)throw new IOException("Piste inconnue");
                if(mime.startsWith("video/")){
                    if(video>=0)throw new IOException("Plusieurs pistes vidéo non prises en charge");
                    video=i;v=f;
                }else if(mime.startsWith("audio/")){
                    if(audio>=0)throw new IOException("Plusieurs pistes audio non prises en charge");
                    audio=i;a=f;
                }else if(remux)throw new IOException("Piste supplémentaire : remux refusé pour éviter sa perte");
            }
            if(v==null)throw new IOException("Piste vidéo absente");
            if(remux&&!Arrays.asList("video/avc","video/hevc").contains(v.getString(MediaFormat.KEY_MIME)))throw new IOException("Remux H.264/H.265 uniquement");
            if(remux&&a!=null&&!"audio/mp4a-latm".equals(a.getString(MediaFormat.KEY_MIME)))throw new IOException("Remux audio AAC uniquement");
            int w=v.getInteger(MediaFormat.KEY_WIDTH),h=v.getInteger(MediaFormat.KEY_HEIGHT);
            if(w<1||h<1||Math.max(w,h)>4096||(long)w*h>9_000_000L)throw new IOException("Vidéo supérieure à la limite 4K");
            if(!v.containsKey(MediaFormat.KEY_DURATION))throw new IOException("Durée vidéo inconnue");
            duration=v.getLong(MediaFormat.KEY_DURATION);
            if(duration<=0||duration>MAX_DURATION)throw new IOException("Durée vidéo maximale : 10 minutes");
            if(v.containsKey(MediaFormat.KEY_ROTATION))rotation=v.getInteger(MediaFormat.KEY_ROTATION);
            if(!Arrays.asList(0,90,180,270).contains(rotation))throw new IOException("Rotation vidéo invalide");
        }
    }
    private static final class Fingerprint{
        final MessageDigest digest;
        int count=0;long bytes=0;
        Fingerprint()throws Exception{digest=MessageDigest.getInstance("SHA-256");}
        void append(ByteBuffer b,int n){
            // Include sample boundaries so a change of packet framing is detected.
            digest.update(ByteBuffer.allocate(4).putInt(n).array());
            digest.update(b.duplicate());count++;bytes+=n;
        }
        void verify(Fingerprint other)throws IOException{
            if(count==0||count!=other.count||bytes!=other.bytes||!MessageDigest.isEqual(digest.digest(),other.digest.digest()))throw new IOException("Les échantillons remuxés diffèrent de l'original");
        }
    }
    private static ByteBuffer read(MediaExtractor ex,ByteBuffer b)throws IOException{
        long n=ex.getSampleSize();
        if(n<=0||n>b.capacity())throw new IOException("Paquet vidéo/audio hors limites");
        int flags=ex.getSampleFlags();
        if((flags&(MediaExtractor.SAMPLE_FLAG_ENCRYPTED|MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME))!=0)throw new IOException("Paquet chiffré ou partiel non pris en charge");
        b.clear();int read=ex.readSampleData(b,0);
        if(read!=n)throw new IOException("Échantillon tronqué");
        b.position(0);b.limit(read);return b;
    }
    private static void remux(File source,File target,Guard guard)throws Exception{
        MediaExtractor ex=new MediaExtractor();MediaMuxer mux=null;boolean started=false;
        Fingerprint video=new Fingerprint(),audio=new Fingerprint();
        Tracks t;
        try{
            ex.setDataSource(source.getAbsolutePath());t=new Tracks(ex,true);
            mux=new MediaMuxer(target.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            mux.setOrientationHint(t.rotation);
            int vi=mux.addTrack(t.v),ai=t.a==null?-1:mux.addTrack(t.a);
            ex.selectTrack(t.video);if(t.audio>=0)ex.selectTrack(t.audio);
            mux.start();started=true;
            ByteBuffer b=ByteBuffer.allocateDirect(MAX_PACKET);
            long total=0;int samples=0;boolean firstVideo=true;
            while(ex.getSampleTrackIndex()>=0){
                guard.check();int track=ex.getSampleTrackIndex();
                if(track!=t.video&&track!=t.audio)throw new IOException("Piste inattendue");
                read(ex,b);int n=b.remaining();long pts=ex.getSampleTime();int flags=ex.getSampleFlags();
                if(pts<0||pts>MAX_DURATION||++samples>MAX_SAMPLES||total+n>MAX_INPUT)throw new IOException("Limite remux dépassée");
                if(track==t.video&&firstVideo){if((flags&MediaExtractor.SAMPLE_FLAG_SYNC)==0)throw new IOException("La vidéo ne débute pas sur une image clé");firstVideo=false;}
                Fingerprint fp=track==t.video?video:audio;fp.append(b,n);
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();info.set(0,n,pts,(flags&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0);
                mux.writeSampleData(track==t.video?vi:ai,b,info);total+=n;ex.advance();
            }
            if(video.count==0||(t.audio>=0&&audio.count==0))throw new IOException("Piste vide");
            mux.stop();started=false;
        }finally{
            ex.release();
            if(mux!=null){try{if(started)mux.stop();}finally{mux.release();}}
        }
        if(target.length()<=0||target.length()>MAX_OUTPUT)throw new IOException("Sortie MP4 hors limites");
        MediaExtractor check=new MediaExtractor();
        try{
            check.setDataSource(target.getAbsolutePath());Tracks out=new Tracks(check,true);
            if(!t.v.getString(MediaFormat.KEY_MIME).equals(out.v.getString(MediaFormat.KEY_MIME))||
                t.v.getInteger(MediaFormat.KEY_WIDTH)!=out.v.getInteger(MediaFormat.KEY_WIDTH)||
                t.v.getInteger(MediaFormat.KEY_HEIGHT)!=out.v.getInteger(MediaFormat.KEY_HEIGHT)||
                t.rotation!=out.rotation||(t.audio>=0)!=(out.audio>=0))throw new IOException("Format MP4 différent");
            if(t.audio>=0&&(t.a.getInteger(MediaFormat.KEY_SAMPLE_RATE)!=out.a.getInteger(MediaFormat.KEY_SAMPLE_RATE)||t.a.getInteger(MediaFormat.KEY_CHANNEL_COUNT)!=out.a.getInteger(MediaFormat.KEY_CHANNEL_COUNT)))throw new IOException("Format audio différent");
            check.selectTrack(out.video);if(out.audio>=0)check.selectTrack(out.audio);
            Fingerprint v=new Fingerprint(),a=new Fingerprint();ByteBuffer b=ByteBuffer.allocateDirect(MAX_PACKET);
            while(check.getSampleTrackIndex()>=0){
                guard.check();read(check,b);int n=b.remaining();Fingerprint fp=check.getSampleTrackIndex()==out.video?v:a;
                if(fp.count>=MAX_SAMPLES||fp.bytes+n>MAX_INPUT)throw new IOException("Sortie hors limites");
                fp.append(b,n);check.advance();
            }
            video.verify(v);if(t.audio>=0)audio.verify(a);
        }finally{check.release();}
    }
    private static void frame(File source,File target,long positionMs,Guard guard)throws Exception{
        if(Build.VERSION.SDK_INT<27)throw new IOException("Android 8.1 minimum");
        MediaMetadataRetriever r=new MediaMetadataRetriever();Bitmap b=null;
        try{
            r.setDataSource(source.getAbsolutePath());
            int w=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)),h=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            long duration=Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            if(w<=0||h<=0||Math.max(w,h)>4096||(long)w*h>9_000_000L||duration<=0||duration>600000||positionMs>=duration)throw new IOException("Dimensions, durée ou position hors limites");
            String rot=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if("90".equals(rot)||"270".equals(rot)){int x=w;w=h;h=x;}
            double factor=Math.min(1.0,1920.0/Math.max(w,h));
            guard.check();
            b=r.getScaledFrameAtTime(positionMs*1000,MediaMetadataRetriever.OPTION_CLOSEST,Math.max(1,(int)Math.round(w*factor)),Math.max(1,(int)Math.round(h*factor)));
            if(b==null||Math.max(b.getWidth(),b.getHeight())>1920)throw new IOException("Image vidéo indisponible");
            guard.check();
            try(FileOutputStream out=new FileOutputStream(target)){if(!b.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException("Export JPEG échoué");out.getFD().sync();}
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeFile(target.getAbsolutePath(),opts);
            if(opts.outWidth!=b.getWidth()||opts.outHeight!=b.getHeight())throw new IOException("JPEG de sortie invalide");
        }finally{if(b!=null)b.recycle();r.release();}
    }
    static void process(File source,File target,String format,long positionMs,BooleanSupplier cancelled)throws Exception{
        if(Build.VERSION.SDK_INT<28)throw new IOException("Android 9 minimum");
        if(!Arrays.asList("mp4","jpg","wav","flac").contains(format)||positionMs<0||positionMs>600000)throw new IllegalArgumentException("Paramètres vidéo invalides");
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        if(source.length()<=0||source.length()>MAX_INPUT)throw new IOException("Entrée limitée à 64 Mio");
        if(target.getParentFile().getUsableSpace()<MAX_OUTPUT+16L*1024*1024)throw new IOException("Espace disque insuffisant");
        Guard guard=new Guard(cancelled);guard.check();
        MediaExtractor ex=new MediaExtractor();
        try{ex.setDataSource(source.getAbsolutePath());new Tracks(ex,false);}finally{ex.release();}
        if("mp4".equals(format))remux(source,target,guard);
        else if("jpg".equals(format))frame(source,target,positionMs,guard);
        else StreamAudio.convert(source,target,format,cancelled);
        guard.check();
    }
}
