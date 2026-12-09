package fr.studioniko.automation;
import android.content.Context;
import android.graphics.BitmapFactory;
import org.json.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import java.util.Arrays;

/** Projects the original photo onto an internally generated relief GLB. */
final class MaterialEngine {
    static final int LIMIT=16*1024*1024;
    private static void guard(BooleanSupplier stop)throws IOException{
        if(Thread.currentThread().isInterrupted()||stop.getAsBoolean())throw new IOException("Matériau annulé");
    }
    static boolean valid(int grid,int height,int edge,int keep,int texture,int rough,int metal,String mode){
        return ReliefEngine.valid("photo","glb",grid,height,edge,keep)&&(texture==1024||texture==2048)
            &&(rough==25||rough==50||rough==80||rough==100)&&(metal==0||metal==25||metal==50)
            &&("photo".equals(mode)||"pbr".equals(mode));
    }
    static final class Glb{
        final JSONObject json;final byte[] bin;
        Glb(JSONObject json,byte[] bin){this.json=json;this.bin=bin;}
    }
    private static byte[] read(File file,int limit)throws IOException{
        long n=file.length();if(n<1||n>limit)throw new IOException("Fichier hors limites");
        byte[] raw=new byte[(int)n];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(raw);if(in.read()!=-1)throw new IOException("Fichier modifié");}return raw;
    }
    static Glb load(File file)throws Exception{
        byte[] raw=read(file,LIMIT);if(raw.length<28)throw new IOException("GLB incomplet");
        ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        if(b.getInt()!=0x46546c67||b.getInt()!=2||b.getInt()!=raw.length)throw new IOException("En-tête GLB invalide");
        int j=b.getInt();if(j<=0||j>65536||j%4!=0||b.getInt()!=0x4e4f534a||j>b.remaining()-8)throw new IOException("JSON GLB invalide");
        byte[] text=new byte[j];b.get(text);JSONObject root=new JSONObject(new String(text,StandardCharsets.UTF_8));
        int n=b.getInt();if(n<1||n%4!=0||b.getInt()!=0x004e4942||n!=b.remaining())throw new IOException("BIN GLB invalide");
        byte[] data=new byte[n];b.get(data);JSONArray buffers=root.getJSONArray("buffers");JSONObject buffer=buffers.getJSONObject(0);
        if(buffers.length()!=1||buffer.has("uri")||buffer.getInt("byteLength")>n||buffer.getInt("byteLength")<n-3)throw new IOException("Buffer GLB invalide");
        return new Glb(root,data);
    }
    private static JSONObject only(JSONArray a)throws Exception{if(a.length()!=1)throw new IOException("Scène interne inattendue");return a.getJSONObject(0);}
    private static JSONObject primitive(Glb g)throws Exception{return only(only(g.json.getJSONArray("meshes")).getJSONArray("primitives"));}
    private static ByteBuffer accessor(Glb g,int id,String type,int component,int size,int limit)throws Exception{
        JSONObject a=g.json.getJSONArray("accessors").getJSONObject(id);
        int n=a.getInt("count");
        if(n<1||n>limit||a.getInt("componentType")!=component||!type.equals(a.getString("type"))||a.has("sparse")||a.optBoolean("normalized"))throw new IOException("Accesseur interne invalide");
        JSONObject v=g.json.getJSONArray("bufferViews").getJSONObject(a.getInt("bufferView"));
        long start=v.optInt("byteOffset",0),offset=a.optInt("byteOffset",0),bytes=(long)n*size;
        if(v.getInt("buffer")!=0||v.optInt("byteStride",size)!=size||start<0||offset<0||start+offset+bytes>g.bin.length||offset+bytes>v.getInt("byteLength")||(start+offset)%4!=0)throw new IOException("Bornes accesseur invalides");
        return ByteBuffer.wrap(g.bin,(int)(start+offset),(int)bytes).slice().order(ByteOrder.LITTLE_ENDIAN);
    }
    private static JSONObject view(int offset,int size,int target)throws Exception{
        JSONObject v=new JSONObject().put("buffer",0).put("byteOffset",offset).put("byteLength",size);if(target!=0)v.put("target",target);return v;
    }
    private static JSONObject acc(int v,int type,int n,String name)throws Exception{return new JSONObject().put("bufferView",v).put("componentType",type).put("count",n).put("type",name);}
    private static JSONArray arr(float[] v)throws Exception{JSONArray a=new JSONArray();for(float x:v)a.put((double)x);return a;}
    private static int align4(int n){return (n+3)&~3;}
    private static void write(File target,JSONObject j,byte[] bin)throws Exception{
        byte[] json=j.toString().getBytes(StandardCharsets.UTF_8);int padded=align4(json.length),total=28+padded+bin.length;
        if(total>LIMIT||bin.length%4!=0)throw new IOException("GLB texturé hors limites");
        ByteBuffer h=ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).putInt(0x46546c67).putInt(2).putInt(total).putInt(padded).putInt(0x4e4f534a);
        ByteBuffer b=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(bin.length).putInt(0x004e4942);
        try(FileOutputStream out=new FileOutputStream(target)){out.write(h.array());out.write(json);for(int i=json.length;i<padded;i++)out.write(32);out.write(b.array());out.write(bin);out.getFD().sync();}
    }
    /** Internal only: geometry input comes from ReliefEngine, never a user-supplied GLB. */
    static JSONObject decorate(File geometry,File jpeg,File target,float spanX,float spanY,int rough,int metal,String mode,BooleanSupplier stop)throws Exception{
        if(!Float.isFinite(spanX)||!Float.isFinite(spanY)||spanX<=0||spanY<=0||spanX>1.001||spanY>1.001
            ||!(rough==25||rough==50||rough==80||rough==100)||!(metal==0||metal==25||metal==50)||!("photo".equals(mode)||"pbr".equals(mode)))throw new IOException("Matériau invalide");
        if(target.getCanonicalFile().equals(geometry.getCanonicalFile())||target.getCanonicalFile().equals(jpeg.getCanonicalFile()))throw new IOException("Original protégé");
        guard(stop);
        Glb g=load(geometry);JSONObject p=primitive(g),attrs=p.getJSONObject("attributes");
        if(p.optInt("mode",4)!=4||attrs.length()!=1||!attrs.has("POSITION"))throw new IOException("Géométrie interne inattendue");
        ByteBuffer pos=accessor(g,attrs.getInt("POSITION"),"VEC3",5126,12,50176),idx=accessor(g,p.getInt("indices"),"SCALAR",5125,4,300000);
        int nv=pos.remaining()/12,ni=idx.remaining()/4;if(ni%3!=0)throw new IOException("Triangles incomplets");
        byte[] image=read(jpeg,4*1024*1024);
        BitmapFactory.Options dimensions=new BitmapFactory.Options();dimensions.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(image,0,image.length,dimensions);
        if(!"image/jpeg".equals(dimensions.outMimeType)||dimensions.outWidth<1||dimensions.outHeight<1||Math.max(dimensions.outWidth,dimensions.outHeight)>2048)throw new IOException("Texture JPEG invalide");
        float[] xyz=new float[nv*3],normal=new float[nv*3],uv=new float[nv*2];
        float[] low={Float.POSITIVE_INFINITY,Float.POSITIVE_INFINITY,Float.POSITIVE_INFINITY},high={Float.NEGATIVE_INFINITY,Float.NEGATIVE_INFINITY,Float.NEGATIVE_INFINITY};
        for(int i=0;i<nv;i++){
            for(int k=0;k<3;k++){float x=pos.getFloat();if(!Float.isFinite(x)||Math.abs(x)>1.01f)throw new IOException("Coordonnée inattendue");xyz[i*3+k]=x;low[k]=Math.min(low[k],x);high[k]=Math.max(high[k],x);}
            float u=.5f+xyz[i*3]/spanX,v=.5f-xyz[i*3+1]/spanY;
            if(u<-.001f||u>1.001f||v<-.001f||v>1.001f)throw new IOException("UV hors projection");
            uv[i*2]=Math.max(0,Math.min(1,u));uv[i*2+1]=Math.max(0,Math.min(1,v));
        }
        int[] indices=new int[ni];for(int i=0;i<ni;i++){int x=idx.getInt();if(x<0||x>=nv)throw new IOException("Indice invalide");indices[i]=x;}
        for(int i=0;i<ni;i+=3){
            if(i%12288==0)guard(stop);
            int a=indices[i]*3,b=indices[i+1]*3,c=indices[i+2]*3;
            float ax=xyz[b]-xyz[a],ay=xyz[b+1]-xyz[a+1],az=xyz[b+2]-xyz[a+2];
            float bx=xyz[c]-xyz[a],by=xyz[c+1]-xyz[a+1],bz=xyz[c+2]-xyz[a+2];
            float x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx;
            for(int k=0;k<3;k++){int q=indices[i+k]*3;normal[q]+=x;normal[q+1]+=y;normal[q+2]+=z;}
        }
        for(int i=0;i<nv;i++){
            int q=i*3;double length=Math.sqrt((double)normal[q]*normal[q]+(double)normal[q+1]*normal[q+1]+(double)normal[q+2]*normal[q+2]);
            if(!Double.isFinite(length)||length<=1e-12)throw new IOException("Normale non définie");
            for(int k=0;k<3;k++)normal[q+k]/=length;
        }
        int no=xyz.length*4,uo=no+normal.length*4,io=uo+uv.length*4,im=io+indices.length*4,end=im+image.length;
        if(end>LIMIT-65536)throw new IOException("Budget GLB dépassé");
        ByteBuffer bin=ByteBuffer.allocate(align4(end)).order(ByteOrder.LITTLE_ENDIAN);
        for(float x:xyz)bin.putFloat(x);for(float x:normal)bin.putFloat(x);for(float x:uv)bin.putFloat(x);for(int x:indices)bin.putInt(x);bin.put(image);
        JSONObject material=new JSONObject().put("name","NIKO Photo").put("doubleSided",true).put("pbrMetallicRoughness",new JSONObject()
            .put("baseColorTexture",new JSONObject().put("index",0)).put("roughnessFactor",rough/100.0).put("metallicFactor",metal/100.0));
        JSONObject root=new JSONObject().put("asset",new JSONObject().put("version","2.0").put("generator","Studio Niko Material Engine"))
            .put("scene",0).put("scenes",new JSONArray().put(new JSONObject().put("nodes",new JSONArray().put(0))))
            .put("nodes",new JSONArray().put(new JSONObject().put("mesh",0)))
            .put("meshes",new JSONArray().put(new JSONObject().put("primitives",new JSONArray().put(new JSONObject().put("attributes",new JSONObject().put("POSITION",0).put("NORMAL",1).put("TEXCOORD_0",2)).put("indices",3).put("material",0).put("mode",4)))))
            .put("buffers",new JSONArray().put(new JSONObject().put("byteLength",end)))
            .put("bufferViews",new JSONArray().put(view(0,no,34962)).put(view(no,uo-no,34962)).put(view(uo,io-uo,34962)).put(view(io,im-io,34963)).put(view(im,image.length,0)))
            .put("accessors",new JSONArray().put(acc(0,5126,nv,"VEC3").put("min",arr(low)).put("max",arr(high))).put(acc(1,5126,nv,"VEC3")).put(acc(2,5126,nv,"VEC2")).put(acc(3,5125,ni,"SCALAR")))
            .put("images",new JSONArray().put(new JSONObject().put("bufferView",4).put("mimeType","image/jpeg")))
            .put("samplers",new JSONArray().put(new JSONObject().put("magFilter",9729).put("minFilter",9987).put("wrapS",33071).put("wrapT",33071)))
            .put("textures",new JSONArray().put(new JSONObject().put("sampler",0).put("source",0)))
            .put("materials",new JSONArray().put(material));
        if("photo".equals(mode)){root.put("extensionsUsed",new JSONArray().put("KHR_materials_unlit"));material.put("extensions",new JSONObject().put("KHR_materials_unlit",new JSONObject()));}
        guard(stop);write(target,root,bin.array());guard(stop);
        // Verify bytes and schema of all generated data, independent of the file writer.
        Glb reopened=load(target);JSONObject rp=primitive(reopened),ra=rp.getJSONObject("attributes");
        ByteBuffer rpos=accessor(reopened,ra.getInt("POSITION"),"VEC3",5126,12,50176),rnorm=accessor(reopened,ra.getInt("NORMAL"),"VEC3",5126,12,50176),ruv=accessor(reopened,ra.getInt("TEXCOORD_0"),"VEC2",5126,8,50176),ri=accessor(reopened,rp.getInt("indices"),"SCALAR",5125,4,300000);
        if(rpos.remaining()!=no||rnorm.remaining()!=uo-no||ruv.remaining()!=io-uo||ri.remaining()!=im-io)throw new IOException("Accesseurs exportés invalides");
        for(float x:xyz)if(rpos.getFloat()!=x)throw new IOException("Position altérée");
        for(float x:normal)if(rnorm.getFloat()!=x)throw new IOException("Normale altérée");
        for(float x:uv)if(ruv.getFloat()!=x)throw new IOException("UV altéré");
        for(int x:indices)if(ri.getInt()!=x)throw new IOException("Indice altéré");
        if(!Arrays.equals(image,Arrays.copyOfRange(reopened.bin,im,end)))throw new IOException("Texture altérée");
        return new JSONObject().put("vertices",nv).put("triangles",ni/3).put("textureWidth",dimensions.outWidth).put("textureHeight",dimensions.outHeight).put("mode",mode);
    }
    static JSONObject export(Context ctx,File source,File target,int grid,int height,int edge,int keep,int texture,int rough,int metal,String mode,JSONObject resources,BooleanSupplier stop)throws Exception{
        if(!valid(grid,height,edge,keep,texture,rough,metal,mode))throw new IOException("Paramètres matériau invalides");
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        if(resources.getInt("threads")<1||resources.getLong("availableMiB")<1200||resources.getInt("thermal")>=4)throw new IOException("Ressources insuffisantes");
        if(target.getParentFile().getUsableSpace()<96L*1024*1024)throw new IOException("Espace disque insuffisant");
        File mesh=null,jpeg=null;boolean success=false;
        try{
            mesh=File.createTempFile("niko-material-",".glb",ctx.getCacheDir());
            jpeg=File.createTempFile("niko-material-",".jpg",ctx.getCacheDir());
            JSONObject relief=ReliefEngine.export(ctx,source,mesh,"photo","glb",grid,height,edge,keep,resources,stop);
            guard(stop);CraftImage.convert(source,jpeg,"jpg",resources.getInt("threads")==1?1024:texture,90,stop);
            JSONObject r=decorate(mesh,jpeg,target,(float)relief.getDouble("spanX"),(float)relief.getDouble("spanY"),rough,metal,mode,stop);
            if(r.getInt("triangles")!=relief.getInt("trianglesAfter"))throw new IOException("Triangles modifiés");
            guard(stop);success=true;return r;
        }finally{if(mesh!=null)mesh.delete();if(jpeg!=null)jpeg.delete();if(!success)target.delete();}
    }
}
