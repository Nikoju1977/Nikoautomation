package fr.studioniko.automation;
import ai.onnxruntime.*;
import ai.onnxruntime.providers.NNAPIFlags;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.function.BooleanSupplier;
/** Local, allowlisted ONNX runtime. No arbitrary downloaded graphs or custom operators. */
final class NeuralEngine {
    static final class Plan{
        final String provider;final int threads;
        Plan(String provider,int threads){this.provider=provider;this.threads=threads;}
    }
    static Plan plan(String request,JSONObject resources,Set<OrtProvider> available)throws Exception{
        if(!Arrays.asList("auto","cpu","xnnpack","nnapi").contains(request))throw new IllegalArgumentException("Fournisseur inconnu");
        int threads=resources.getInt("threads");
        if(threads<1||resources.getLong("availableMiB")<768||resources.getInt("thermal")>=4)throw new IOException("Ressources insuffisantes");
        String chosen=request;
        if("auto".equals(request))chosen=threads>1&&available.contains(OrtProvider.XNNPACK)?"xnnpack":"cpu";
        if("xnnpack".equals(chosen)&&!available.contains(OrtProvider.XNNPACK))throw new IOException("XNNPACK indisponible");
        if("nnapi".equals(chosen)&&(Build.VERSION.SDK_INT<29||!available.contains(OrtProvider.NNAPI)))throw new IOException("NNAPI indisponible");
        return new Plan(chosen,Math.min(3,threads));
    }
    static OrtSession.SessionOptions options(Plan p)throws OrtException{
        OrtSession.SessionOptions o=new OrtSession.SessionOptions();
        try{
            o.setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL);
            o.setInterOpNumThreads(1);
            o.setIntraOpNumThreads("xnnpack".equals(p.provider)?1:p.threads);
            o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.EXTENDED_OPT);
            if("xnnpack".equals(p.provider)){
                o.addConfigEntry("session.intra_op.allow_spinning","0");
                o.addXnnpack(Collections.singletonMap("intra_op_num_threads",Integer.toString(p.threads)));
            }else if("nnapi".equals(p.provider))o.addNnapi(EnumSet.of(NNAPIFlags.CPU_DISABLED));
            return o;
        }catch(OrtException|RuntimeException e){o.close();throw e;}
    }
    private static byte[] probe(Context context,String name)throws IOException{
        if(!"float.onnx".equals(name)&&!"quant.onnx".equals(name))throw new IllegalArgumentException("Modèle non autorisé");
        try(InputStream in=context.getAssets().open("neural/"+name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[1024];int n;while((n=in.read(buf))!=-1){if(out.size()+n>4096)throw new IOException("Graphe trop volumineux");out.write(buf,0,n);}
            if(out.size()==0)throw new IOException("Graphe absent");return out.toByteArray();
        }
    }
    private static void shape(NodeInfo info,long... expected)throws Exception{
        if(info==null||!(info.getInfo() instanceof TensorInfo))throw new IOException("Signature du tenseur invalide");
        TensorInfo t=(TensorInfo)info.getInfo();
        if(t.type!=OnnxJavaType.FLOAT||!Arrays.equals(t.getShape(),expected))throw new IOException("Dimensions du tenseur invalides");
    }
    private static float[] runProbe(Context context,OrtEnvironment env,Plan p,String name,BooleanSupplier cancelled)throws Exception{
        if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new IOException("Inférence annulée");
        try(OrtSession.SessionOptions opt=options(p);OrtSession session=env.createSession(probe(context,name),opt)){
            Map<String,NodeInfo> inputs=session.getInputInfo(),outputs=session.getOutputInfo();
            if(inputs.size()!=1||outputs.size()!=1)throw new IOException("Signature du modèle inattendue");
            shape(inputs.get("x"),1,4);shape(outputs.get("y"),1,2);
            try(OnnxTensor x=OnnxTensor.createTensor(env,FloatBuffer.wrap(new float[]{1,2,3,4}),new long[]{1,4});
                OrtSession.Result result=session.run(Collections.singletonMap("x",x))){
                if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new IOException("Inférence annulée");
                if(result.size()!=1||!(result.get(0) instanceof OnnxTensor))throw new IOException("Sortie ONNX invalide");
                FloatBuffer b=((OnnxTensor)result.get(0)).getFloatBuffer();
                if(b==null||b.remaining()!=2)throw new IOException("Tenseur de sortie invalide");
                float a=b.get(),c=b.get();
                if(!Float.isFinite(a)||!Float.isFinite(c)||Math.abs(a-4)>0.001f||Math.abs(c-6)>0.001f)throw new IOException("Résultat numérique incorrect");
                return new float[]{a,c};
            }
        }
    }
    static JSONObject selfTest(Context context,String requested,JSONObject resources,BooleanSupplier cancelled)throws Exception{
        if(cancelled.getAsBoolean())throw new IOException("Inférence annulée");
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        Set<OrtProvider> available=OrtEnvironment.getAvailableProviders();
        Plan p=plan(requested,resources,available);
        long start=SystemClock.elapsedRealtime();
        float[] f=runProbe(context,env,p,"float.onnx",cancelled),q=runProbe(context,env,p,"quant.onnx",cancelled);
        JSONArray providers=new JSONArray();for(OrtProvider provider:available)providers.put(provider.name());
        return new JSONObject().put("ok",true).put("version",env.getVersion()).put("configuredProvider",p.provider)
            .put("availableProviders",providers).put("threads",p.threads).put("elapsedMs",SystemClock.elapsedRealtime()-start)
            .put("floatOutput",new JSONArray().put(f[0]).put(f[1])).put("quantOutput",new JSONArray().put(q[0]).put(q[1]))
            .put("hardwareVerified",false).put("cpuFallbackPossible",true);
    }
}
