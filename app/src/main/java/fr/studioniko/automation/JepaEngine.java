package fr.studioniko.automation;

import android.content.Context;
import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Looper;
import fr.studioniko.automation.jepalab.JepaLab;
import java.io.*;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Experimental backend; no activity/JS exposure until native coexistence is qualified. */
final class JepaEngine {
    private static final int SIDE=384, MAX_IMAGE_BYTES=16*1024*1024;
    private final JepaModelStore store;
    private final ResourceGuard resources;
    private final VisualMemory memory;
    JepaEngine(Context context){
        Context app=context.getApplicationContext();
        store=new JepaModelStore(app.getFilesDir());resources=new ResourceGuard(app);memory=new VisualMemory(app.getFilesDir());
    }
    private static void background(){
        if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("JEPA doit fonctionner hors du thread UI");
    }
    private static AiResourceLease.Token acquire(){
        AiResourceLease.Token lease=AiResourceLease.SHARED.tryAcquire(AiResourceLease.Engine.JEPA);
        if(lease==null)throw new IllegalStateException("Un moteur IA utilise déjà les ressources");
        return lease;
    }
    private int admit(long modelMiB) throws Exception {
        JSONObject r=resources.snapshot(modelMiB);
        int threads=r.getInt("threads");
        if(threads<=0||r.getInt("thermal")<0||r.getInt("battery")<0)
            throw new IllegalStateException("Ressources insuffisantes ou inconnues : "+r.optString("reason"));
        return Math.min(2,threads);
    }
    private static void document(Uri uri){
        if(uri==null||!"content".equals(uri.getScheme()))throw new IllegalArgumentException("Sélectionner un document Android");
    }
    void importModel(ContentResolver resolver,Uri uri,BooleanSupplier cancelled)throws Exception{
        background();document(uri);
        try(AiResourceLease.Token lease=acquire()){
            admit(0);JepaModelStore.check(cancelled);
            try(InputStream in=resolver.openInputStream(uri)){store.install(in,cancelled);}
        }
    }
    float[] encodeImage(ContentResolver resolver,Uri uri,BooleanSupplier cancelled)throws Exception{
        background();document(uri);
        try(AiResourceLease.Token lease=acquire()){
            JepaModelStore.check(cancelled);
            int threads=admit(114);
            if(!store.model().isFile())throw new IOException("Importer d'abord le GGUF JEPA autorisé");
            byte[] rgb=readImage(resolver,uri,cancelled);
            JepaModelStore.check(cancelled);
            threads=Math.min(threads,admit(114));
            // No interruption inside jepa_encode: retain the lease until native returns.
            float[] vector=JepaLab.encode(store.model(),rgb,1,threads);
            JepaModelStore.check(cancelled);admit(0);
            return vector;
        }
    }
    void rememberImage(ContentResolver resolver,Uri uri,String id,String label,BooleanSupplier cancelled)throws Exception{
        float[] vector=encodeImage(resolver,uri,cancelled);
        memory.put(id,label,vector,cancelled);
    }
    java.util.List<VisualMemory.Hit> findSimilar(ContentResolver resolver,Uri uri,int limit,BooleanSupplier cancelled)throws Exception{
        return memory.search(encodeImage(resolver,uri,cancelled),limit,cancelled);
    }
    VisualMemory.Results<VisualMemory.Hit> findSimilar(ContentResolver resolver,Uri uri,int limit,double minScore,String filter,BooleanSupplier cancelled)throws Exception{
        return memory.search(encodeImage(resolver,uri,cancelled),limit,minScore,filter,cancelled);
    }
    VisualMemory.Results<VisualMemory.Listing> listReferences(String filter,int limit,BooleanSupplier cancelled)throws IOException{
        background();return memory.list(filter,limit,cancelled);
    }
    boolean forgetImage(String id,BooleanSupplier cancelled)throws IOException{
        background();return memory.remove(id,cancelled);
    }
    // Android API 27+: scaled video sampling; no full-resolution frame allocation.
    // Timecodes are requested sample positions, not exact decoder presentation timestamps.
    java.util.List<CinemaAnalysis.Sample> analyzeVideo(ContentResolver resolver,Uri uri,int limit,BooleanSupplier cancelled)throws Exception{
        background();document(uri);
        if(android.os.Build.VERSION.SDK_INT<27)throw new IllegalStateException("Android 8.1 minimum pour le dérushage");
        try(AiResourceLease.Token lease=acquire()){
            JepaModelStore.check(cancelled);
            int threads=admit(114);
            if(!store.model().isFile())throw new IOException("Importer d'abord le GGUF JEPA autorisé");
            android.media.MediaMetadataRetriever retriever=new android.media.MediaMetadataRetriever();
            try(android.content.res.AssetFileDescriptor fd=resolver.openAssetFileDescriptor(uri,"r")){
                if(fd==null)throw new IOException("Vidéo inaccessible");
                if(fd.getDeclaredLength()<0){
                    if(fd.getStartOffset()!=0)throw new IOException("Source vidéo non compatible");
                    retriever.setDataSource(fd.getFileDescriptor());
                }else retriever.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getDeclaredLength());
                String duration=retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                long[] times=CinemaAnalysis.sampleTimes(Long.parseLong(duration),limit);
                java.util.List<float[]> vectors=new java.util.ArrayList<>();
                for(long time:times){
                    JepaModelStore.check(cancelled);threads=Math.min(threads,admit(114));
                    Bitmap frame=retriever.getScaledFrameAtTime(time*1000,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST,768,768);
                    if(frame==null)throw new IOException("Image vidéo indisponible à "+time+" ms");
                    byte[] rgb;
                    try{rgb=bitmapRgb(frame,cancelled);}finally{frame.recycle();}
                    JepaModelStore.check(cancelled);threads=Math.min(threads,admit(114));
                    vectors.add(JepaLab.encode(store.model(),rgb,1,threads));
                    JepaModelStore.check(cancelled);admit(0);
                }
                return CinemaAnalysis.analyze(times,vectors);
            }finally{retriever.release();}
        }
    }
    // Model-free scan: the same shared lease and resource admission protect decoding.
    // The provider-owned URI is read only; no local copy or original image is saved.
    String quickVideo(ContentResolver resolver,Uri uri,BooleanSupplier cancelled)throws Exception{
        background();document(uri);
        if(android.os.Build.VERSION.SDK_INT<27)throw new IllegalStateException("Android 8.1 minimum pour le dérushage");
        try(AiResourceLease.Token lease=acquire()){
            admit(0);JepaModelStore.check(cancelled);
            android.media.MediaMetadataRetriever retriever=new android.media.MediaMetadataRetriever();
            try(android.content.res.AssetFileDescriptor fd=resolver.openAssetFileDescriptor(uri,"r")){
                if(fd==null)throw new IOException("Vidéo inaccessible");
                if(fd.getDeclaredLength()<0){
                    if(fd.getStartOffset()!=0)throw new IOException("Source vidéo non compatible");
                    retriever.setDataSource(fd.getFileDescriptor());
                }else retriever.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getDeclaredLength());
                String durationText=retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                if(durationText==null)throw new IOException("Durée vidéo indisponible");
                long duration=Long.parseLong(durationText);
                long[] times=CinemaAnalysis.quickTimes(duration);
                int width=videoMetadata(retriever,android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
                int height=videoMetadata(retriever,android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                int rotation=videoMetadata(retriever,android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                if(width<=0||height<=0)throw new IOException("Piste vidéo introuvable");
                java.util.List<int[]> pixels=new java.util.ArrayList<>(times.length);
                for(long time:times){
                    JepaModelStore.check(cancelled);admit(0);
                    Bitmap frame=retriever.getScaledFrameAtTime(time*1000,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST,96,96);
                    if(frame==null)throw new IOException("Image vidéo indisponible à "+time+" ms");
                    Bitmap small=null;
                    try{
                        JepaModelStore.check(cancelled);
                        small=Bitmap.createScaledBitmap(frame,16,16,true);
                        int[] grid=new int[CinemaAnalysis.QUICK_PIXELS];
                        small.getPixels(grid,0,16,0,0,16,16);pixels.add(grid);
                    }finally{
                        if(small!=null&&small!=frame)small.recycle();
                        frame.recycle();
                    }
                }
                JepaModelStore.check(cancelled);
                return CinemaAnalysis.quickReport(duration,width,height,rotation,
                    Math.max(1,duration/times.length),CinemaAnalysis.quickShots(duration,times,pixels));
            }finally{retriever.release();}
        }
    }
    private static int videoMetadata(android.media.MediaMetadataRetriever retriever,int key){
        String value=retriever.extractMetadata(key);
        if(value==null)return 0;
        try{return Integer.parseInt(value);}catch(NumberFormatException e){return 0;}
    }
    private static byte[] readImage(ContentResolver resolver,Uri uri,BooleanSupplier cancelled)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        try(InputStream in=resolver.openInputStream(uri)){
            if(in==null)throw new IOException("Image inaccessible");
            byte[] buffer=new byte[65536];int n;
            while((n=in.read(buffer))!=-1){
                JepaModelStore.check(cancelled);
                if(n>MAX_IMAGE_BYTES-data.size())throw new IOException("Image trop volumineuse");
                data.write(buffer,0,n);
            }
        }
        byte[] encoded=data.toByteArray();
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(encoded,0,encoded.length,opts);
        int w=opts.outWidth,h=opts.outHeight;
        if(w<1||h<1||w>16384||h>16384||(long)w*h>100000000L)throw new IOException("Dimensions non prises en charge");
        // Preserve the short side where practical, while bounding decoded memory.
        int sample=1;while(Math.max(w,h)/sample>1536)sample*=2;
        opts.inJustDecodeBounds=false;opts.inSampleSize=sample;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap original=BitmapFactory.decodeByteArray(encoded,0,encoded.length,opts);
        if(original==null)throw new IOException("Décodage impossible");
        try{return bitmapRgb(original,cancelled);}finally{original.recycle();}
    }
    private static byte[] bitmapRgb(Bitmap original,BooleanSupplier cancelled)throws IOException{
        Bitmap crop=null,scaled=null;
        try{
            JepaModelStore.check(cancelled);
            int side=Math.min(original.getWidth(),original.getHeight());
            crop=Bitmap.createBitmap(original,(original.getWidth()-side)/2,(original.getHeight()-side)/2,side,side);
            scaled=Bitmap.createScaledBitmap(crop,SIDE,SIDE,true);
            int[] pixels=new int[SIDE*SIDE];scaled.getPixels(pixels,0,SIDE,0,0,SIDE,SIDE);
            byte[] rgb=new byte[SIDE*SIDE*3];
            for(int i=0;i<pixels.length;i++){int p=pixels[i];rgb[3*i]=(byte)(p>>16);rgb[3*i+1]=(byte)(p>>8);rgb[3*i+2]=(byte)p;}
            return rgb;
        }finally{
            if(scaled!=null&&scaled!=crop&&scaled!=original)scaled.recycle();
            if(crop!=null&&crop!=original)crop.recycle();
        }
    }
}

