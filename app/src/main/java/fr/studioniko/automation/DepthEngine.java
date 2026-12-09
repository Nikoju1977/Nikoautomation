package fr.studioniko.automation;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.security.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Pinned relative-depth model; no arbitrary model import or remote execution. */
final class DepthEngine {
    static final String HASH="fcf51f1b230362b28690bb9d1809bf0431f29cad20534e3f589bd7285547f20d";
    static final long MODEL_LIMIT=32L*1024*1024;
    private static void guard(BooleanSupplier stop)throws IOException{
        if(Thread.currentThread().isInterrupted()||stop.getAsBoolean())throw new IOException("Profondeur annulée ou ressources insuffisantes");
    }
    static int[] dimensions(int w,int h,int side)throws IOException{
        if(w<=0||h<=0||(long)w*h>24_000_000L||!(side==392||side==518))throw new IOException("Dimensions source invalides");
        double k=side/(double)Math.max(w,h);
        int a=14*(int)Math.round(w*k/14),b=14*(int)Math.round(h*k/14);
        if(Math.min(a,b)<112||Math.max(a,b)>side)throw new IOException("Rapport d'aspect trop extrême pour ce profil");
        return new int[]{a,b};
    }
    private static File model(Context context,BooleanSupplier stop)throws Exception{
        File dir=context.getCacheDir(),f=File.createTempFile("depth-model-",".onnx",dir);
        boolean ok=false;
        try{
            if(dir.getUsableSpace()<MODEL_LIMIT+16*1024*1024)throw new IOException("Espace disque insuffisant");
            MessageDigest digest=MessageDigest.getInstance("SHA-256");long n=0;
            try(InputStream in=context.getAssets().open("neural/depth-small.onnx");FileOutputStream out=new FileOutputStream(f)){
                byte[] b=new byte[65536];int k;
                while((k=in.read(b))!=-1){guard(stop);n+=k;if(n>MODEL_LIMIT)throw new IOException("Modèle trop volumineux");digest.update(b,0,k);out.write(b,0,k);}
                out.getFD().sync();
            }
            StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(n<1000000||!HASH.equals(hex.toString()))throw new IOException("Empreinte du modèle invalide");
            ok=true;return f;
        }finally{if(!ok)f.delete();}
    }
    private static TensorInfo info(NodeInfo n,int rank)throws IOException{
        if(n==null||!(n.getInfo() instanceof TensorInfo))throw new IOException("Signature du modèle invalide");
        TensorInfo t=(TensorInfo)n.getInfo();
        if(t.type!=OnnxJavaType.FLOAT||t.getShape().length!=rank)throw new IOException("Type de tenseur invalide");
        return t;
    }
    static JSONObject export(Context context,File source,File target,int side,JSONObject resources,BooleanSupplier stop)throws Exception{
        if(Build.VERSION.SDK_INT<30)throw new IOException("Android 11 ou supérieur requis");
        if(!(side==392||side==518))throw new IOException("Profil invalide");
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        if(!source.isFile()||source.length()<=0||source.length()>32L*1024*1024)throw new IOException("Image limitée à 32 Mio");
        if(resources.getInt("threads")<1||resources.getLong("availableMiB")<1200||resources.getInt("thermal")>=4)throw new IOException("Au moins 1200 Mio disponibles requis");
        // Force CPU for this model until real per-provider benchmarks are available.
        int effective=resources.getInt("threads")==1?392:side;
        NeuralEngine.Plan plan=NeuralEngine.plan("cpu",resources,EnumSet.of(OrtProvider.CPU));
        guard(stop);
        String ext=CraftFormats.inspect(source).getString("extension");
        if(!Arrays.asList("jpg","png","webp","bmp","heic","avif").contains(ext))throw new IOException("Photo non prise en charge");
        if("jpg".equals(ext)&&CraftImage.inspectJpeg(source).getInt("components")==4)throw new IOException("JPEG CMJN refusé");
        File weights=null;Bitmap decoded=null,flat=null,resultImage=null;
        long start=SystemClock.elapsedRealtime();
        boolean written=false;
        try{
            decoded=ImageDecoder.decodeBitmap(ImageDecoder.createSource(source),(decoder,header,src)->{
                if(header.isAnimated())throw new IllegalArgumentException("Image animée refusée");
                try{
                    int[] d=dimensions(header.getSize().getWidth(),header.getSize().getHeight(),effective);
                    decoder.setTargetSize(d[0],d[1]);
                }catch(IOException e){throw new IllegalArgumentException(e.getMessage(),e);}
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
                decoder.setOnPartialImageListener(e->false);
            });
            int w=decoded.getWidth(),h=decoded.getHeight(),n=w*h;
            if(w<112||h<112||w>effective||h>effective||w%14!=0||h%14!=0)throw new IOException("Dimensions décodées invalides");
            flat=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(flat);canvas.drawColor(Color.WHITE);canvas.drawBitmap(decoded,0,0,null);
            int[] pixels=new int[n];flat.getPixels(pixels,0,w,0,0,w,h);
            float[] mean={0.485f,0.456f,0.406f},std={0.229f,0.224f,0.225f};
            FloatBuffer input=ByteBuffer.allocateDirect(n*3*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            for(int channel=0;channel<3;channel++){
                int shift=16-8*channel;
                for(int p:pixels)input.put((((p>>>shift)&255)/255f-mean[channel])/std[channel]);
            }
            input.flip();flat.recycle();flat=null;decoded.recycle();decoded=null;
            guard(stop);weights=model(context,stop);
            float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
            float[] depth=new float[n];
            OrtEnvironment env=OrtEnvironment.getEnvironment();
            try(OrtSession.SessionOptions options=NeuralEngine.options(plan);
                OrtSession session=env.createSession(weights.getAbsolutePath(),options)){
                Map<String,NodeInfo> inputs=session.getInputInfo(),outputs=session.getOutputInfo();
                if(inputs.size()!=1||outputs.size()!=1)throw new IOException("Signature inattendue");
                long[] in=info(inputs.get("pixel_values"),4).getShape();
                info(outputs.get("predicted_depth"),3);
                long[] actual={1,3,h,w};
                for(int i=0;i<4;i++)if(in[i]>0&&in[i]!=actual[i])throw new IOException("Résolution non compatible avec le modèle");
                guard(stop);
                try(OnnxTensor tensor=OnnxTensor.createTensor(env,input,actual);
                    OrtSession.RunOptions run=new OrtSession.RunOptions()){
                    // Runtime cancellation: resource polling only while the native run is active.
                    final java.util.concurrent.atomic.AtomicBoolean done=new java.util.concurrent.atomic.AtomicBoolean(false);
                    final java.util.concurrent.atomic.AtomicBoolean interrupted=new java.util.concurrent.atomic.AtomicBoolean(false);
                    Thread watchdog=new Thread(()->{
                        long deadline=SystemClock.elapsedRealtime()+180000;
                        while(!done.get()){
                            try{Thread.sleep(1000);}catch(InterruptedException e){return;}
                            if(done.get())return;
                            boolean cancel;try{cancel=stop.getAsBoolean()||SystemClock.elapsedRealtime()>deadline;}catch(RuntimeException e){cancel=true;}
                            if(cancel){interrupted.set(true);try{run.setTerminate(true);}catch(OrtException|RuntimeException ignored){}return;}
                        }
                    },"niko-depth-watchdog");
                    watchdog.setDaemon(true);watchdog.start();
                    try(OrtSession.Result output=session.run(Collections.singletonMap("pixel_values",tensor),run)){
                        if(interrupted.get()||output.size()!=1||!(output.get(0) instanceof OnnxTensor))throw new IOException("Sortie profondeur invalide ou interrompue");
                        OnnxTensor y=(OnnxTensor)output.get(0);
                        if(!Arrays.equals(y.getInfo().getShape(),new long[]{1,h,w}))throw new IOException("Dimensions de profondeur inattendues");
                        FloatBuffer values=y.getFloatBuffer();
                        if(values==null||values.remaining()!=n)throw new IOException("Tenseur de profondeur invalide");
                        values.get(depth);
                    }finally{done.set(true);watchdog.interrupt();boolean wasInterrupted=false;for(;;){try{watchdog.join();break;}catch(InterruptedException e){wasInterrupted=true;}}if(wasInterrupted)Thread.currentThread().interrupt();}
                }
            }
            guard(stop);
            for(float d:depth){if(!Float.isFinite(d))throw new IOException("Profondeur non finie");min=Math.min(min,d);max=Math.max(max,d);}
            double range=(double)max-min;if(!Double.isFinite(range)||range<=1e-6)throw new IOException("Carte de profondeur sans contraste");
            for(int i=0;i<n;i++){int g=(int)Math.round(255*Math.max(0,Math.min(1,((double)depth[i]-min)/range)));pixels[i]=Color.rgb(g,g,g);}
            resultImage=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
            try(FileOutputStream out=new FileOutputStream(target)){if(!resultImage.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Export PNG échoué");out.getFD().sync();}
            guard(stop);
            BitmapFactory.Options check=new BitmapFactory.Options();check.inJustDecodeBounds=true;BitmapFactory.decodeFile(target.getAbsolutePath(),check);
            if(check.outWidth!=w||check.outHeight!=h||!"png".equals(CraftFormats.inspect(target).getString("extension"))||target.length()>4*1024*1024)throw new IOException("PNG non vérifié");
            written=true;
            return new JSONObject().put("width",w).put("height",h).put("min",min).put("max",max).put("elapsedMs",SystemClock.elapsedRealtime()-start).put("provider","cpu").put("threads",plan.threads).put("relative",true).put("nearIsWhite",true);
        }finally{
            if(weights!=null)weights.delete();if(decoded!=null)decoded.recycle();if(flat!=null)flat.recycle();if(resultImage!=null)resultImage.recycle();if(!written)target.delete();
        }
    }
}
