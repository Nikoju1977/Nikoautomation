package fr.studioniko.automation;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import org.json.JSONObject;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Relative 2.5D heightfield; no back surface, no metric depth or hidden geometry. */
final class ReliefEngine {
    static boolean valid(String from,String to,int grid,int height,int edge,int keep){
        return ("photo".equals(from)||"depth".equals(from))&&CraftMesh.output(to)
            &&(grid==96||grid==144||grid==224)&&(height==25||height==50||height==100)
            &&(edge==16||edge==32||edge==64||edge==255)&&(keep==100||keep==75||keep==50||keep==25);
    }
    private static void guard(BooleanSupplier stop)throws IOException{
        if(Thread.currentThread().isInterrupted()||stop.getAsBoolean())throw new IOException("Relief annulé ou ressources insuffisantes");
    }
    private static boolean continuous(int[] d,int a,int b,int c,int edge){
        int lo=Math.min(d[a],Math.min(d[b],d[c])),hi=Math.max(d[a],Math.max(d[b],d[c]));
        return hi-lo<=edge;
    }
    static int[] gridSize(int w,int h,int side)throws IOException{
        if(w<2||h<2||w>1024||h>1024||!(side==96||side==144||side==224))throw new IOException("Dimensions relief invalides");
        int x=Math.min(w,Math.max(2,(int)Math.round(w*(double)side/Math.max(w,h))));
        int y=Math.min(h,Math.max(2,(int)Math.round(h*(double)side/Math.max(w,h))));
        return new int[]{x,y};
    }
    static JSONObject export(Context ctx,File source,File target,String from,String to,int grid,int height,int edge,int keep,JSONObject resources,BooleanSupplier stop)throws Exception{
        if(Build.VERSION.SDK_INT<30)throw new IOException("Android 11 ou supérieur requis");
        if(!valid(from,to,grid,height,edge,keep))throw new IllegalArgumentException("Paramètres relief invalides");
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        if(resources.getInt("threads")<1||resources.getLong("availableMiB")<768||resources.getInt("thermal")>=4)throw new IOException("Ressources insuffisantes");
        if(!source.isFile()||source.length()<=0||source.length()>32L*1024*1024)throw new IOException("Source inaccessible ou trop volumineuse");
        if(target.getParentFile().getUsableSpace()<64L*1024*1024)throw new IOException("Espace disque insuffisant");
        guard(stop);
        int effective=resources.getInt("threads")==1?Math.min(144,grid):grid;
        // STL reader expands to three distinct vertices per triangle, so keep below its 150k cap.
        if("stl".equals(to))effective=Math.min(144,effective);
        File depth=null,ply=null;Bitmap bitmap=null;boolean success=false;
        try{
            File map=source;
            if("photo".equals(from)){
                depth=File.createTempFile("niko-relief-depth-",".png",ctx.getCacheDir());
                DepthEngine.export(ctx,source,depth,392,resources,stop);map=depth;
            }
            if(map.length()>8L*1024*1024||!"png".equals(CraftFormats.inspect(map).getString("extension")))throw new IOException("Carte PNG requise (8 Mio maximum)");
            bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(map),(decoder,header,s)->{
                int w=header.getSize().getWidth(),h=header.getSize().getHeight();
                if(header.isAnimated()||w<2||h<2||w>1024||h>1024)throw new IllegalArgumentException("Carte PNG fixe de 2 à 1024 px requise");
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
                decoder.setOnPartialImageListener(e->false);
            });
            int sw=bitmap.getWidth(),sh=bitmap.getHeight();
            int[] dsize=gridSize(sw,sh,effective);int w=dsize[0],h=dsize[1],n=w*h;
            int[] raw=new int[sw*sh];bitmap.getPixels(raw,0,sw,0,0,sw,sh);
            bitmap.recycle();bitmap=null;
            // Validate every source pixel before sampling, not only the selected vertices.
            for(int y=0;y<sh;y++){
                if(y%32==0)guard(stop);
                for(int x=0;x<sw;x++){int p=raw[y*sw+x],r=Color.red(p);
                    if(Color.alpha(p)!=255||r!=Color.green(p)||r!=Color.blue(p))throw new IOException("Carte opaque en niveaux de gris requise");
                }
            }
            int[] d=new int[n];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int sx=(int)Math.round(x*(sw-1.0)/(w-1)),sy=(int)Math.round(y*(sh-1.0)/(h-1));
                d[y*w+x]=Color.red(raw[sy*sw+sx]);
            }
            int possible=2*(w-1)*(h-1),count=0;
            int[] faces=new int[possible*3];boolean[] used=new boolean[n];
            for(int y=0;y<h-1;y++){
                if(y%16==0)guard(stop);
                for(int x=0;x<w-1;x++){
                    int a=y*w+x,b=a+1,c=a+w,e=c+1;
                    // Select diagonal with the smaller depth jump to avoid an arbitrary long bridge.
                    if(Math.abs(d[a]-d[e])<Math.abs(d[b]-d[c])){
                        if(continuous(d,a,c,e,edge)){faces[count++]=a;faces[count++]=c;faces[count++]=e;used[a]=used[c]=used[e]=true;}
                        if(continuous(d,a,e,b,edge)){faces[count++]=a;faces[count++]=e;faces[count++]=b;used[a]=used[e]=used[b]=true;}
                    }else{
                        if(continuous(d,a,c,b,edge)){faces[count++]=a;faces[count++]=c;faces[count++]=b;used[a]=used[c]=used[b]=true;}
                        if(continuous(d,b,c,e,edge)){faces[count++]=b;faces[count++]=c;faces[count++]=e;used[b]=used[c]=used[e]=true;}
                    }
                }
            }
            int triangles=count/3;
            if(triangles==0||triangles>100000)throw new IOException("Aucun relief continu exploitable ou limite dépassée");
            int[] index=new int[n];int vertices=0;for(int i=0;i<n;i++)if(used[i])index[i]=vertices++;
            // Longest source side spans one arbitrary unit; +Z means closer.
            float scale=1f/Math.max(sw-1,sh-1),spanX=(sw-1)*scale,spanY=(sh-1)*scale;
            String header="ply\nformat binary_little_endian 1.0\nelement vertex "+vertices+"\nproperty float x\nproperty float y\nproperty float z\nelement face "+triangles+"\nproperty list uchar int vertex_indices\nend_header\n";
            ByteBuffer body=ByteBuffer.allocate(vertices*12+triangles*13).order(ByteOrder.LITTLE_ENDIAN);
            for(int i=0;i<n;i++)if(used[i]){
                int x=i%w,y=i/w;
                body.putFloat((x/(float)(w-1)-.5f)*spanX).putFloat((.5f-y/(float)(h-1))*spanY).putFloat(d[i]/255f*height/100f);
            }
            for(int i=0;i<count;i+=3)body.put((byte)3).putInt(index[faces[i]]).putInt(index[faces[i+1]]).putInt(index[faces[i+2]]);
            guard(stop);ply=File.createTempFile("niko-relief-",".ply",ctx.getCacheDir());
            try(FileOutputStream out=new FileOutputStream(ply)){out.write(header.getBytes(StandardCharsets.US_ASCII));out.write(body.array());out.getFD().sync();}
            int after=triangles,error=0;
            if(keep==100)CraftMesh.convert(ply,target,"ply",to,stop);
            else{int[] lod=CraftMesh.optimize(ply,target,"ply",to,keep,5000,true,stop);
                if(lod[0]!=triangles)throw new IOException("Nombre de triangles inattendu");after=lod[1];error=lod[2];}
            guard(stop);
            if(!target.isFile()||target.length()<=0||target.length()>16L*1024*1024)throw new IOException("Export relief invalide");
            success=true;
            return new JSONObject().put("gridWidth",w).put("gridHeight",h).put("verticesBefore",vertices)
                .put("trianglesBefore",triangles).put("trianglesAfter",after).put("cutTriangles",possible-triangles)
                .put("spanX",spanX).put("spanY",spanY).put("lodErrorPpm",error).put("relative",true).put("openSurface",true).put("format",to);
        }finally{
            if(bitmap!=null)bitmap.recycle();if(depth!=null)depth.delete();if(ply!=null)ply.delete();if(!success)target.delete();
        }
    }
}
