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
    boolean forgetImage(String id,BooleanSupplier cancelled)throws IOException{
        background();return memory.remove(id,cancelled);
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
            original.recycle();
        }
    }
}
