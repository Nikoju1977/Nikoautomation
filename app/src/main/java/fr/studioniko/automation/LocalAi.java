package fr.studioniko.automation;

import android.content.ContentResolver;
import android.content.res.AssetManager;
import android.os.SystemClock;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import com.chaquo.python.Python;

final class LocalAi {
    private static final String SYSTEM="You are a web developer. Return only a complete functional HTML document, including inline CSS and JavaScript. No external dependencies or network. Make a compact mobile-first app. For calculators implement all four operations, decimals and division by zero. No eval or Function. Do not output explanations.";
    private final File dir;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancel=new AtomicBoolean();
    private final boolean available;
    private volatile String state="idle",message="",html="",model="",testOutput="";
    private volatile boolean diagnostic=false, showPartial=false;
    private volatile long imported=0, startedAt=0, finishedAt=0;
    LocalAi(File root){dir=new File(root,"models");dir.mkdirs();boolean loaded=false;try{System.loadLibrary("niko_inference");loaded=nativeProbe()==6500;}catch(LinkageError e){message="Bibliothèque llama.cpp indisponible : "+e.getClass().getSimpleName();}available=loaded;}
    static native int nativeProbe();
    static native void nativeReset();
    static native void nativeCancel();
    static native int nativeProgress();
    static native int[] nativeMetrics();
    static native byte[] nativePartial();
    static native byte[] nativeGenerate(byte[] path,byte[] prompt,int threads,int maxTokens,int routeChoices);
    private synchronized boolean busy(){return state.equals("running")||state.equals("importing");}
    synchronized JSONObject snapshot() throws JSONException {
        JSONArray models=new JSONArray();for(ModelCatalog.Spec s:ModelCatalog.MODELS)if(new File(dir,s.file).isFile())models.put(s.id);
        int[] m=available?nativeMetrics():new int[5];
        long elapsed=startedAt==0?0:Math.max(0,((finishedAt==0?SystemClock.elapsedRealtime():finishedAt)-startedAt)/1000);
        Runtime rt=Runtime.getRuntime();
        byte[] partial=available&&showPartial?nativePartial():null;
        return new JSONObject().put("partial",partial==null?"":new String(partial,StandardCharsets.UTF_8)).put("diagnostic",diagnostic).put("testOutput",testOutput).put("cancelling",state.equals("running")&&cancel.get()).put("phase",m[0]).put("loadPercent",m[1]).put("promptDone",m[2]).put("promptTotal",m[3]).put("elapsed",elapsed).put("javaHeapUsedMiB",(rt.totalMemory()-rt.freeMemory())/1048576).put("available",available).put("models",models).put("state",state).put("error",message).put("html",html).put("model",model).put("bytes",imported).put("tokens",m[4]);
    }
    synchronized void prepareBundled(AssetManager assets){
        if(busy())return;
        ModelCatalog.Spec spec=ModelCatalog.MODELS[1];
        if(new File(dir,spec.file).isFile())return;
        cancel.set(false);state="importing";message="";html="";testOutput="";diagnostic=false;showPartial=false;imported=0;startedAt=0;finishedAt=0;
        worker.execute(()->{try{
            BundledModel.install(dir,spec,()->assets.open("qwen/qwen-0.5b.gguf",AssetManager.ACCESS_STREAMING),cancel::get,n->imported=n);
            synchronized(this){message="Qwen intégré prêt";state="ready";}
        }catch(Exception e){synchronized(this){message=cancel.get()?"Préparation annulée":("Préparation Qwen : "+e.getMessage());state=cancel.get()?"cancelled":"error";}}});
    }
    synchronized void importModel(ContentResolver resolver,Uri uri){
        if(busy())throw new IllegalStateException("Une tâche est déjà active");
        if(uri==null||!"content".equals(uri.getScheme()))throw new IllegalArgumentException("Sélectionner un document Android");
        cancel.set(false);state="importing";message="";html="";testOutput="";diagnostic=false;showPartial=false;imported=0;startedAt=0;finishedAt=0;
        worker.execute(()->{File temp=new File(dir,"import.partial");try{
            String hash;try(InputStream in=resolver.openInputStream(uri);FileOutputStream out=new FileOutputStream(temp)){
                if(in==null)throw new IOException("Fichier inaccessible");
                hash=ModelCatalog.copyVerified(in,out,ModelCatalog.MAX_BYTES,cancel::get,n->imported=n);out.getFD().sync();
            }
            ModelCatalog.Spec spec=ModelCatalog.byHash(hash);if(spec==null)throw new IOException("Empreinte SHA-256 inconnue : choisir un modèle Qwen officiel proposé");
            synchronized(this){if(cancel.get())throw new IOException("Import annulé");File target=new File(dir,spec.file);if(!temp.renameTo(target))throw new IOException("Impossible de sauvegarder le modèle");message="Modèle vérifié et importé";state="ready";}
        }catch(Exception e){synchronized(this){
            if(cancel.get()){message="Import annulé";state="cancelled";}
            else {message=e instanceof SecurityException ? "Accès au fichier refusé. Essaie Import alternatif ou déplace le GGUF dans Documents. " + e.getMessage() : (e.getMessage()==null?"Import impossible":e.getMessage());state="error";}
        }}finally{temp.delete();}});
    }
    synchronized void start(String id,String prompt) { startJob(id,prompt,0); }
    synchronized void selfTest(String id) { startJob(id,"Say hello in one short sentence.",1); }
    synchronized void plan(String id,String prompt) { startJob(id,prompt,2); }
    synchronized void planSkill(String id,String prompt) { startJob(id,prompt,3); }
    private synchronized void startJob(String id,String prompt,int mode) {
        final boolean test=mode==1, planning=mode==2, skillPlanning=mode==3;
        if(!available)throw new IllegalStateException("Moteur natif indisponible");
        if(busy())throw new IllegalStateException("Une tâche est déjà active");
        ModelCatalog.Spec s=ModelCatalog.byId(id);if(s==null||!new File(dir,s.file).isFile())throw new IllegalArgumentException("Importer un modèle officiel");
        if(prompt==null||prompt.trim().isEmpty()||prompt.length()>2000||prompt.contains("<|"))throw new IllegalArgumentException("Demande invalide (2000 caractères maximum)");
        if(skillPlanning&&prompt.length()>400)throw new IllegalArgumentException("Mission skill : 400 caractères maximum");
        cancel.set(false);nativeReset();startedAt=SystemClock.elapsedRealtime();finishedAt=0;state="running";model=id;html="";message="";testOutput="";diagnostic=test;showPartial=mode==0;
        worker.execute(()->{try{
            JSONObject route=skillPlanning?new JSONObject(Python.getInstance().getModule("native_worker").callAttr("skill_route",prompt).toString()):null;
            JSONArray choices=skillPlanning?route.getJSONArray("choices"):null;
            String skillSystem=skillPlanning?route.getString("system"):"";
            String formatted="<|im_start|>system\n"+(skillPlanning?skillSystem:planning?"Classify the request. Reply with exactly one word: calculator, portfolio, tasks, budget, or unsupported. No explanation.":test?"You are a helpful assistant. Answer briefly.":SYSTEM)+"<|im_end|>\n<|im_start|>user\n"+prompt.trim()+"<|im_end|>\n<|im_start|>assistant\n";
            int threads=Math.max(1,Math.min(2,Runtime.getRuntime().availableProcessors()-1));
            byte[] raw=nativeGenerate(new File(dir,s.file).getAbsolutePath().getBytes(StandardCharsets.UTF_8),formatted.getBytes(StandardCharsets.UTF_8),threads,skillPlanning?1:planning?12:test?32:1900,skillPlanning?choices.length():0);
            if(raw==null||cancel.get())throw new IllegalStateException("Génération annulée ou vide");
            String result=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
            if(skillPlanning){
                String choice=Python.getInstance().getModule("native_worker").callAttr("parse_route_choice",result,choices.toString()).toString();
                synchronized(this){if(cancel.get())throw new IllegalStateException("Annulé");testOutput=choice;finishedAt=SystemClock.elapsedRealtime();state="planned_skill";}return;
            }
            if(planning){
                String choice=Python.getInstance().getModule("agent_team").callAttr("parse_plan",result).toString();
                synchronized(this){if(cancel.get())throw new IllegalStateException("Annulé");testOutput=choice;finishedAt=SystemClock.elapsedRealtime();state="planned";}return;
            }
            if(test){synchronized(this){if(cancel.get())throw new IllegalStateException("Génération annulée");testOutput=result;finishedAt=SystemClock.elapsedRealtime();state="tested";}return;}
            String validated=Python.getInstance().getModule("local_document").callAttr("validate_html",result).toString();
            synchronized(this){if(cancel.get())throw new IllegalStateException("Génération annulée");html=validated;finishedAt=SystemClock.elapsedRealtime();state="done";}
        }catch(Exception|LinkageError e){synchronized(this){html="";finishedAt=SystemClock.elapsedRealtime();message=cancel.get()?"Génération annulée":(e.getMessage()==null?"Inférence échouée":e.getMessage());state=cancel.get()?"cancelled":"error";}}});
    }
    synchronized void stop(){if(!busy())return;cancel.set(true);if(available&&state.equals("running"))nativeCancel();}
    synchronized void close(){stop();worker.shutdown();}
}
