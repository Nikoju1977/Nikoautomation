package fr.studioniko.automation;

import android.graphics.*;
import android.os.Build;
import java.io.*;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

/** Bounded, single-frame sRGB conversion, no original modification. */
final class CraftImage {
    static {System.loadLibrary("niko_craft");}
    static final long INPUT_LIMIT=32L*1024*1024, OUTPUT_LIMIT=48L*1024*1024, PIXEL_LIMIT=24_000_000L, DECODE_LIMIT=12_000_000L;
    private static native String probeJpegNative(byte[] head);
    static JSONObject inspectJpeg(File source)throws Exception{
        byte[] head=new byte[(int)Math.min(source.length(),2L*1024*1024)];int n=0;
        try(InputStream in=new FileInputStream(source)){while(n<head.length){int k=in.read(head,n,head.length-n);if(k<=0)break;n+=k;}}
        String s=probeJpegNative(Arrays.copyOf(head,n));
        if(s==null)throw new IOException("En-tête JPEG invalide ou trop volumineux");
        String[] p=s.split("\t",-1);if(p.length!=5)throw new IOException("Rapport JPEG invalide");
        return new JSONObject().put("width",Integer.parseInt(p[0])).put("height",Integer.parseInt(p[1]))
            .put("components",Integer.parseInt(p[2])).put("orientation",Integer.parseInt(p[3])).put("icc",Boolean.parseBoolean(p[4]));
    }
    private static void guard(BooleanSupplier cancelled)throws IOException{
        if(Thread.currentThread().isInterrupted()||cancelled.getAsBoolean())throw new IOException("Conversion image interrompue");
    }
    private static boolean allowed(String ext){return Arrays.asList("jpg","png","webp","bmp","heic","avif","gif").contains(ext);}
    private static final class Bounded extends FilterOutputStream{
        long written=0;
        Bounded(OutputStream out){super(out);}
        private void charge(int n)throws IOException{if(n<0||written+n>OUTPUT_LIMIT)throw new IOException("Image de sortie trop volumineuse");written+=n;}
        @Override public void write(int v)throws IOException{charge(1);out.write(v);}
        @Override public void write(byte[] b,int off,int n)throws IOException{charge(n);out.write(b,off,n);}
    }
    static void convert(File source,File target,String format,int side,int quality,BooleanSupplier cancelled)throws Exception{
        if(Build.VERSION.SDK_INT<30)throw new IOException("Android 11 ou supérieur requis");
        if(!Arrays.asList("jpg","png","webp").contains(format)||!(side==1024||side==2048||side==4096)||quality<50||quality>100)throw new IllegalArgumentException("Paramètres image invalides");
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        if(source.length()<=0||source.length()>INPUT_LIMIT)throw new IOException("Image source limitée à 32 Mio");
        if(target.getParentFile().getUsableSpace()<OUTPUT_LIMIT+16L*1024*1024)throw new IOException("Espace disque insuffisant");
        guard(cancelled);
        boolean netpbm=NetpbmImage.matches(source);
        String ext=netpbm?"netpbm":CraftFormats.inspect(source).getString("extension");
        if("unknown".equals(ext)&&ExtendedRaster.matchesTga(source))ext="tga";
        boolean extended=Arrays.asList("tga","tif","qoi").contains(ext);
        if(!netpbm&&!extended&&!allowed(ext))throw new IOException("Format image non pris en charge : "+ext);
        if("jpg".equals(ext)){
            JSONObject j=inspectJpeg(source);
            if(j.getInt("components")==4)throw new IOException("JPEG CMJN non pris en charge dans ce mode sRGB");
            if((long)j.getInt("width")*j.getInt("height")>PIXEL_LIMIT)throw new IOException("Image source supérieure à 24 MP");
        }
        Bitmap decoded=null,flattened=null;
        try{
            if(netpbm||extended){
                int width,height;
                if(netpbm){NetpbmImage.Raster raster=NetpbmImage.decode(source,cancelled);width=raster.width;height=raster.height;decoded=Bitmap.createBitmap(raster.argb,width,height,Bitmap.Config.ARGB_8888);}
                else{ExtendedRaster.Raster raster=ExtendedRaster.decode(source,ext,cancelled);width=raster.width;height=raster.height;decoded=Bitmap.createBitmap(raster.argb,width,height,Bitmap.Config.ARGB_8888);}
                decoded.setHasAlpha(false);
                double factor=Math.min(1.0,side/(double)Math.max(width,height));
                if(factor<1.0){
                    Bitmap scaled=Bitmap.createScaledBitmap(decoded,Math.max(1,(int)Math.floor(width*factor)),Math.max(1,(int)Math.floor(height*factor)),true);
                    if(scaled!=decoded){decoded.recycle();decoded=scaled;}
                }
            }else decoded=ImageDecoder.decodeBitmap(ImageDecoder.createSource(source),(decoder,info,src)->{
                if(info.isAnimated())throw new IllegalArgumentException("Image animée : conversion refusée");
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                if(w<=0||h<=0||(long)w*h>PIXEL_LIMIT)throw new IllegalArgumentException("Image source supérieure à 24 MP");
                double factor=Math.min(1.0,Math.min(side/(double)Math.max(w,h),Math.sqrt(DECODE_LIMIT/((double)w*h))));
                decoder.setTargetSize(Math.max(1,(int)Math.floor(w*factor)),Math.max(1,(int)Math.floor(h*factor)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
                decoder.setOnPartialImageListener(error->false);
            });
            guard(cancelled);
            if(decoded==null||(long)decoded.getWidth()*decoded.getHeight()>DECODE_LIMIT)throw new IOException("Dimensions décodées invalides");
            Bitmap image=decoded;
            if("jpg".equals(format)&&decoded.hasAlpha()){
                flattened=Bitmap.createBitmap(decoded.getWidth(),decoded.getHeight(),Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(flattened);c.drawColor(Color.WHITE);c.drawBitmap(decoded,0,0,null);image=flattened;
            }
            // WebP always uses lossless compression; JPEG quality applies only to JPEG.
            Bitmap.CompressFormat f="jpg".equals(format)?Bitmap.CompressFormat.JPEG:"png".equals(format)?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.WEBP_LOSSLESS;
            try(FileOutputStream file=new FileOutputStream(target);Bounded out=new Bounded(file)){
                if(!image.compress(f,"jpg".equals(format)?quality:100,out))throw new IOException("Encodeur image indisponible");
                out.flush();file.getFD().sync();
            }
            guard(cancelled);
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeFile(target.getAbsolutePath(),opts);
            if(opts.outWidth!=image.getWidth()||opts.outHeight!=image.getHeight()||!format.equals(CraftFormats.inspect(target).getString("extension")))throw new IOException("Vérification de la sortie image échouée");
        }finally{if(flattened!=null)flattened.recycle();if(decoded!=null)decoded.recycle();}
    }
}
