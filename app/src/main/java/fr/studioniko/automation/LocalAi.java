package fr.studioniko.automation;

import android.content.ContentResolver;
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
    private volatile String state="idle",message="",html="",model="";
    private volatile long imported=0;
    LocalAi(File root){dir=new File(root,"models");dir.mkdirs();boolean loaded=false;try{System.loadLibrary("niko_inference");loaded=nativeProbe()==6500;}catch(LinkageError e){message="Bibliothèque llama.cpp indisponible : "+e.getClass().getSimpleName();}available=loaded;}
    static native int nativeProbe();
    static native void nativeReset();
    static native void nativeCancel();
    static native int nativeProgress();
    static native byte[] nativeGenerate(byte[] path,byte[] prompt,int threads,int maxTokens);
    private synchronized boolean busy(){return state.equals("running")||state.equals("importing");}
    synchronized JSONObject snapshot() throws JSONException {
        JSONArray models=new JSONArray();for(ModelCatalog.Spec s:ModelCatalog.MODELS)if(new File(dir,s.file).isFile())models.put(s.id);
        return new JSONObject().put("available",available).put("models",models).put("state",state).put("error",message).put("html",html).put("model",model).put("bytes",imported).put("tokens",available&&state.equals("running")?nativeProgress():0);
    }
    synchronized void importModel(ContentResolver resolver,Uri uri){
        if(busy())return;cancel.set(false);state="importing";message="";html="";imported=0;
        worker.execute(()->{File temp=new File(dir,"import.partial");try{
            String hash;try(InputStream in=resolver.openInputStream(uri);FileOutputStream out=new FileOutputStream(temp)){
                if(in==null)throw new IOException("Fichier inaccessible");
                hash=ModelCatalog.copyVerified(in,out,ModelCatalog.MAX_BYTES,cancel::get,n->imported=n);out.getFD().sync();
            }
            ModelCatalog.Spec spec=ModelCatalog.byHash(hash);if(spec==null)throw new IOException("Empreinte SHA-256 inconnue : choisir un modèle Qwen officiel proposé");
            synchronized(this){if(cancel.get())throw new IOException("Import annulé");File target=new File(dir,spec.file);if(!temp.renameTo(target))throw new IOException("Impossible de sauvegarder le modèle");message="Modèle vérifié et importé";state="ready";}
        }catch(Exception e){synchronized(this){message=e.getMessage()==null?"Import impossible":e.getMessage();state="error";}}finally{temp.delete();}});
    }
    synchronized void start(String id,String prompt) {
        if(!available)throw new IllegalStateException("Moteur natif indisponible");
        if(busy())throw new IllegalStateException("Une tâche est déjà active");
        ModelCatalog.Spec s=ModelCatalog.byId(id);if(s==null||!new File(dir,s.file).isFile())throw new IllegalArgumentException("Importer un modèle officiel");
        if(prompt==null||prompt.trim().isEmpty()||prompt.length()>2000||prompt.contains("<|"))throw new IllegalArgumentException("Demande invalide (2000 caractères maximum)");
        cancel.set(false);nativeReset();state="running";model=id;html="";message="";
        worker.execute(()->{try{
            String formatted="<|im_start|>system\n"+SYSTEM+"<|im_end|>\n<|im_start|>user\n"+prompt.trim()+"<|im_end|>\n<|im_start|>assistant\n";
            int threads=Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors()-1));
            byte[] raw=nativeGenerate(new File(dir,s.file).getAbsolutePath().getBytes(StandardCharsets.UTF_8),formatted.getBytes(StandardCharsets.UTF_8),threads,1900);
            if(raw==null||cancel.get())throw new IllegalStateException("Génération annulée ou vide");
            String result=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
            String validated=Python.getInstance().getModule("local_document").callAttr("validate_html",result).toString();
            synchronized(this){if(cancel.get())throw new IllegalStateException("Génération annulée");html=validated;state="done";}
        }catch(Exception|LinkageError e){synchronized(this){html="";message=e.getMessage()==null?"Inférence échouée":e.getMessage();state="error";}}});
    }
    synchronized void stop(){if(!busy())return;cancel.set(true);if(available&&state.equals("running"))nativeCancel();}
    synchronized void close(){stop();worker.shutdown();}
}
