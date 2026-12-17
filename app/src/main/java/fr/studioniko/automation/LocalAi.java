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
    private ResourceGuard resources;
    private volatile long activeModelMiB=0;
    private volatile int activeThreads=0;
    private volatile String resourceStop="";
    private final ResourcePolicy.RuntimeGuard runtimeGuard=new ResourcePolicy.RuntimeGuard();
    synchronized void setResourceGuard(ResourceGuard guard){resources=guard;}
    synchronized boolean isBusy(){return busy();}
    synchronized void checkResources(){
        if(resources==null||!state.equals("running")||cancel.get())return;
        try{
            // The model is already mapped: do not reserve its full size a second time.
            JSONObject r=resources.snapshot(0);
            int permitted=r.getInt("threads");
            if(runtimeGuard.shouldStop(activeThreads,permitted)){
                resourceStop=permitted==0?r.getString("reason"):
                    "Budget CPU réduit durablement ("+r.getString("reason")+") : relancer en mode adapté";
                stop();
            }
        }catch(Exception e){resourceStop="Mesure des ressources indisponible";stop();}
    }
    synchronized void stopInference(){if(state.equals("running"))stop();}
    private synchronized int admitStage(ModelCatalog.Spec spec,int initial) throws JSONException {
        if(cancel.get())throw new IllegalStateException("Annulé");
        long size=ResourcePolicy.modelMiB(new File(dir,spec.file).length());
        int permitted=initial;
        if(resources!=null){
            JSONObject fresh=resources.snapshot(size);
            permitted=ResourcePolicy.stageThreads(initial,fresh.getInt("threads"));
            if(permitted==0)throw new IllegalStateException(fresh.getString("reason"));
        }
        runtimeGuard.reset();activeModelMiB=size;activeThreads=permitted;
        return permitted;
    }
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancel=new AtomicBoolean();
    private final boolean available;
    private volatile String state="idle",message="",html="",model="",testOutput="",teamEvidence="";
    private volatile boolean diagnostic=false, showPartial=false, exactRoute=false;
    private volatile long imported=0, startedAt=0, finishedAt=0;
    LocalAi(File root){dir=new File(root,"models");dir.mkdirs();boolean loaded=false;try{System.loadLibrary("niko_inference");loaded=nativeProbe()==6500;}catch(LinkageError e){message="Bibliothèque llama.cpp indisponible : "+e.getClass().getSimpleName();}available=loaded;}
    static native int nativeProbe();
    static native void nativeReset();
    static native void nativeCancel();
    static native int nativeProgress();
    static native int[] nativeMetrics();
    static native byte[] nativePartial();
    static native byte[] nativeGenerate(byte[] path,byte[] prompt,int threads,int maxTokens,int routeChoices);
    synchronized boolean busy(){return state.equals("running")||state.equals("importing");}
    synchronized JSONObject snapshot() throws JSONException {
        JSONArray models=new JSONArray();for(ModelCatalog.Spec s:ModelCatalog.MODELS)if(new File(dir,s.file).isFile())models.put(s.id);
        int[] m=available?nativeMetrics():new int[5];
        long elapsedMs=startedAt==0?0:Math.max(0,(finishedAt==0?SystemClock.elapsedRealtime():finishedAt)-startedAt);
        long elapsed=elapsedMs/1000;
        Runtime rt=Runtime.getRuntime();
        byte[] partial=available&&showPartial?nativePartial():null;
        return new JSONObject().put("resources",resources==null?new JSONObject():resources.snapshot(0)).put("activeModelMiB",state.equals("running")?activeModelMiB:0).put("activeThreads",state.equals("running")?activeThreads:0).put("teamReady",ModelCatalog.teamReady(dir)).put("teamEvidence",teamEvidence).put("routeMode",exactRoute?"exact":"model").put("partial",partial==null?"":new String(partial,StandardCharsets.UTF_8)).put("diagnostic",diagnostic).put("testOutput",testOutput).put("cancelling",state.equals("running")&&cancel.get()).put("phase",m[0]).put("loadPercent",m[1]).put("promptDone",m[2]).put("promptTotal",m[3]).put("elapsed",elapsed).put("elapsedMs",elapsedMs).put("javaHeapUsedMiB",(rt.totalMemory()-rt.freeMemory())/1048576).put("available",available).put("models",models).put("state",state).put("error",message).put("html",html).put("model",model).put("bytes",imported).put("tokens",m[4]);
    }
    synchronized void prepareBundled(AssetManager assets){prepareBundled(assets,ModelCatalog.CODER.id);}
    synchronized void prepareBundled(AssetManager assets,String id){
        if(busy())throw new IllegalStateException("Une tâche est déjà active");
        ModelCatalog.Spec spec=ModelCatalog.byId(id);
        if(spec==null||spec.asset==null)throw new IllegalArgumentException("Modèle intégré inconnu");
        if(new File(dir,spec.file).isFile())return;
        cancel.set(false);state="importing";model=spec.id;message="";html="";testOutput="";teamEvidence="";diagnostic=false;showPartial=false;exactRoute=false;imported=0;startedAt=0;finishedAt=0;
        worker.execute(()->{try{
            BundledModel.install(dir,spec,()->assets.open(spec.asset,AssetManager.ACCESS_STREAMING),cancel::get,n->imported=n);
            synchronized(this){message=spec.id+" prêt";state="ready";}
        }catch(Exception e){synchronized(this){message=cancel.get()?"Préparation annulée":("Préparation du modèle : "+e.getMessage());state=cancel.get()?"cancelled":"error";}}});
    }
    synchronized void importModel(ContentResolver resolver,Uri uri){
        if(busy())throw new IllegalStateException("Une tâche est déjà active");
        if(uri==null||!"content".equals(uri.getScheme()))throw new IllegalArgumentException("Sélectionner un document Android");
        cancel.set(false);state="importing";message="";html="";testOutput="";diagnostic=false;showPartial=false;exactRoute=false;imported=0;startedAt=0;finishedAt=0;
        worker.execute(()->{File temp=new File(dir,"import.partial");try{
            String hash;try(InputStream in=resolver.openInputStream(uri);FileOutputStream out=new FileOutputStream(temp)){
                if(in==null)throw new IOException("Fichier inaccessible");
                hash=ModelCatalog.copyVerified(in,out,ModelCatalog.MAX_BYTES,cancel::get,n->imported=n);out.getFD().sync();
            }
            ModelCatalog.Spec spec=ModelCatalog.byHash(hash);if(spec==null)throw new IOException("Empreinte SHA-256 inconnue : choisir un modèle autorisé par le catalogue");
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
    synchronized void planTeam(String prompt) {
        if(!ModelCatalog.teamReady(dir))throw new IllegalStateException("Préparer SmolLM2 et au moins un Qwen");
        startJob(ModelCatalog.primary(dir).id,prompt,4);
    }
    private synchronized void startJob(String id,String prompt,int mode) {
        final boolean test=mode==1, planning=mode==2, skillPlanning=mode==3||mode==4, team=mode==4;
        if(!available)throw new IllegalStateException("Moteur natif indisponible");
        if(busy())throw new IllegalStateException("Une tâche est déjà active");
        ModelCatalog.Spec s=ModelCatalog.byId(id);if(s==null||!new File(dir,s.file).isFile())throw new IllegalArgumentException("Importer un modèle officiel");
        if(prompt==null||prompt.trim().isEmpty()||prompt.length()>2000||prompt.contains("<|"))throw new IllegalArgumentException("Demande invalide (2000 caractères maximum)");
        if(skillPlanning&&prompt.length()>400)throw new IllegalArgumentException("Mission skill : 400 caractères maximum");
        activeModelMiB=ResourcePolicy.modelMiB(new File(dir,s.file).length());
        final int threadBudget;
        if(resources!=null){JSONObject r=resources.snapshot(activeModelMiB);threadBudget=r.optInt("threads",0);if(threadBudget==0)throw new IllegalStateException(r.optString("reason"));}else threadBudget=2;
        final AiResourceLease.Token lease=AiResourceLease.SHARED.tryAcquire(AiResourceLease.Engine.QWEN);
        if(lease==null)throw new IllegalStateException("Un moteur IA utilise déjà les ressources");
        try{
        runtimeGuard.reset();activeThreads=0;resourceStop="";cancel.set(false);nativeReset();startedAt=SystemClock.elapsedRealtime();finishedAt=0;state="running";model=id;html="";message="";testOutput="";teamEvidence="";diagnostic=test;showPartial=mode==0;exactRoute=false;
        worker.execute(()->{try{
            JSONObject route=skillPlanning?new JSONObject(Python.getInstance().getModule("native_worker").callAttr("skill_route",prompt).toString()):null;
            JSONArray choices=skillPlanning?route.getJSONArray("choices"):null;
            // Exact allowlisted ID: a proposal, never an execution. Team missions
            // always retain their two real model passes and consensus gate.
            if(mode==3&&route.optBoolean("exact",false)){
                if(choices.length()!=1)throw new IllegalStateException("Routage exact incohérent");
                String choice=Python.getInstance().getModule("native_worker").callAttr("parse_route_choice","1",choices.toString()).toString();
                synchronized(this){if(cancel.get())throw new IllegalStateException("Annulé");exactRoute=true;testOutput=choice;finishedAt=SystemClock.elapsedRealtime();state="planned_skill";}return;
            }
            String skillSystem=skillPlanning?route.getString("system"):"";
            String formatted="<|im_start|>system\n"+(skillPlanning?skillSystem:planning?"Classify the request. Reply with exactly one word: calculator, portfolio, tasks, budget, or unsupported. No explanation.":test?"You are a helpful assistant. Answer briefly.":SYSTEM)+"<|im_end|>\n<|im_start|>user\n"+prompt.trim()+"<|im_end|>\n<|im_start|>assistant\n";
            int threads=admitStage(s,threadBudget);
            byte[] raw=nativeGenerate(new File(dir,s.file).getAbsolutePath().getBytes(StandardCharsets.UTF_8),formatted.getBytes(StandardCharsets.UTF_8),threads,skillPlanning?1:planning?12:test?32:1900,skillPlanning?choices.length():0);
            if(raw==null||cancel.get())throw new IllegalStateException("Génération annulée ou vide");
            String result=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
            if(skillPlanning){
                String choice=Python.getInstance().getModule("native_worker").callAttr("parse_route_choice",result,choices.toString()).toString();
                if(team){
                    // nativeGenerate has returned: the first native model and context are freed.
                    int reviewThreads=admitStage(ModelCatalog.REVIEWER,threads);
                    synchronized(this){if(cancel.get())throw new IllegalStateException("Annulé");teamEvidence=s.id+" : "+choice;model=ModelCatalog.REVIEWER.id;nativeReset();}
                    byte[] review=nativeGenerate(new File(dir,ModelCatalog.REVIEWER.file).getAbsolutePath().getBytes(StandardCharsets.UTF_8),formatted.getBytes(StandardCharsets.UTF_8),reviewThreads,1,choices.length());
                    if(review==null||cancel.get())throw new IllegalStateException("Validation annulée ou vide");
                    String second=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(review)).toString();
                    String reviewed=Python.getInstance().getModule("native_worker").callAttr("parse_route_choice",second,choices.toString()).toString();
                    teamEvidence+=" · "+ModelCatalog.REVIEWER.id+" : "+reviewed;
                    choice=ModelCatalog.consensus(choice,reviewed);
                }
                synchronized(this){if(cancel.get())throw new IllegalStateException("Annulé");testOutput=choice;finishedAt=SystemClock.elapsedRealtime();state="planned_skill";}return;
            }
            if(planning){
                String choice=Python.getInstance().getModule("agent_team").callAttr("parse_plan",result).toString();
                synchronized(this){if(cancel.get())throw new IllegalStateException("Annulé");testOutput=choice;finishedAt=SystemClock.elapsedRealtime();state="planned";}return;
            }
            if(test){synchronized(this){if(cancel.get())throw new IllegalStateException("Génération annulée");testOutput=result;finishedAt=SystemClock.elapsedRealtime();state="tested";}return;}
            String validated=Python.getInstance().getModule("local_document").callAttr("validate_html",result).toString();
            synchronized(this){if(cancel.get())throw new IllegalStateException("Génération annulée");html=validated;finishedAt=SystemClock.elapsedRealtime();state="done";}
        }catch(Exception|LinkageError e){synchronized(this){html="";finishedAt=SystemClock.elapsedRealtime();message=cancel.get()?(resourceStop.isEmpty()?"Génération annulée":resourceStop):(e.getMessage()==null?"Inférence échouée":e.getMessage());state=cancel.get()?"cancelled":"error";}}
        finally{
            synchronized(this){
                if(state.equals("running")){
                    finishedAt=SystemClock.elapsedRealtime();html="";message="Inférence interrompue";state="error";
                }
                lease.close();
            }
        }});
        }catch(RuntimeException|Error e){
            lease.close();
            finishedAt=SystemClock.elapsedRealtime();html="";message="Démarrage de l'inférence impossible";state="error";
            throw e;
        }
    }
    synchronized void stop(){if(!busy())return;cancel.set(true);if(available&&state.equals("running"))nativeCancel();}
    synchronized void close(){stop();worker.shutdown();}
}
