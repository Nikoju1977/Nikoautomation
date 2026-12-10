package fr.studioniko.automation;

import android.app.Activity;
import android.content.Intent;
import org.json.JSONObject;
import android.app.AlertDialog;
import java.nio.charset.StandardCharsets;
import android.os.Bundle;
import android.graphics.Color;
import android.net.Uri;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import com.chaquo.python.Python;
import com.chaquo.python.PyObject;
import com.chaquo.python.android.AndroidPlatform;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String HOST="nikoautomation.invalid";
    private static final String BASE="https://"+HOST;
    private final ExecutorService init=Executors.newSingleThreadExecutor();
    private WebView web;
    private LocalAi ai;
    private static final int PICK_MODEL=501;
    private static final int PICK_ALTERNATIVE=502;
    private static final int SAVE_HTML=503, PICK_FILES=504, SAVE_FILE=505, VERIFY_BACKUP=506, VIEW_MESH=507;
    private PyObject pendingVerificationBridge;
    private static final int RECOVER_BACKUP=508;
    private volatile boolean switchingWorkspace=false;
    private PyObject recoveryModule;
    private volatile String recoveryState="";
    private FileInbox inbox;
    private volatile boolean filesBusy=false;
    private volatile String neuralReport="";
    private volatile String documentReport="";
    private volatile String voiceResult="",voiceState="idle";
    private final java.util.concurrent.atomic.AtomicBoolean voiceCancel=new java.util.concurrent.atomic.AtomicBoolean();
    private void startVoice(java.io.File model,java.io.File audio,String modelId,String audioId,boolean translate)throws Exception{
        synchronized(ai){
            if(destroyed||switchingWorkspace||filesBusy||filePickerOpen||functionalDialog!=null||pendingExport!=null||ai.busy())throw new IllegalStateException("Opération incompatible en cours");
            if(!VoiceEngine.available())throw new IOException("Whisper natif indisponible");
            ResourceGuard guard=new ResourceGuard(this);
            // Tiny model file size is not the whole footprint: reserve 512 MiB estimated engine working set.
            int threads=guard.snapshot(512).getInt("threads");
            if(threads<1)throw new IOException("Ressources insuffisantes");
            filesBusy=true;voiceCancel.set(false);voiceResult="";voiceState="running";filesMessage="Transcription Whisper locale";
            try{init.execute(()->{
                final long start=android.os.SystemClock.elapsedRealtime();
                java.util.function.BooleanSupplier stop=new java.util.function.BooleanSupplier(){
                    private long last=-1000;
                    public synchronized boolean getAsBoolean(){
                        long now=android.os.SystemClock.elapsedRealtime();
                        if(destroyed||voiceCancel.get()||now-start>900000){voiceCancel.set(true);return true;}
                        if(now-last>=1000){last=now;try{if(guard.snapshot(0).getInt("threads")<threads)voiceCancel.set(true);}catch(Exception e){voiceCancel.set(true);}}
                        return voiceCancel.get();
                    }
                };
                try{VoiceEngine.MediaResult media=VoiceEngine.runMediaWithTiming(model,audio,getCacheDir(),threads,translate,stop);
                    VoiceSegments result=media.segments;
                    if(stop.getAsBoolean())throw new IOException("Transcription annulée");
                    org.json.JSONArray cues=new org.json.JSONArray();
                    for(VoiceSegments.Cue cue:result.cues)cues.put(new JSONObject().put("start_ms",cue.startMs).put("end_ms",cue.endMs).put("text",cue.text));
                    VoiceTimeline timeline=media.timeline;
                    JSONObject timing=new JSONObject().put("clock",timeline==null?"wav-pcm":"decoded-pcm").put("avSyncVerified",false);
                    if(timeline!=null){timing.put("measured",timeline.measured()).put("blocks",timeline.blocks()).put("toleranceUs",VoiceTimeline.TOLERANCE_US);
                        if(timeline.measured())timing.put("firstPtsUs",timeline.firstPtsUs()).put("maxDeviationUs",timeline.maxDeviationUs()).put("discontinuities",timeline.discontinuities());}
                    voiceResult=new JSONObject().put("text",result.text).put("timed",result.timed).put("cues",cues).put("audio",audioId).put("model",modelId).put("translate",translate).put("timing",timing).toString();
                    voiceState="done";filesMessage="Transcription terminée";
                }catch(Exception|LinkageError e){voiceResult="";voiceState=voiceCancel.get()?"cancelled":"error";filesMessage="Whisper : "+e.getMessage();}
                finally{filesBusy=false;}
            });}catch(RuntimeException e){filesBusy=false;voiceState="error";throw e;}
        }
    }
    private void extractDocument(PyObject backend,String id,String format){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        documentReport="";
        ResourceGuard guard=new ResourceGuard(this);
        filesBusy=true;filesMessage="Analyse locale du fichier";
        init.execute(()->{try{
            JSONObject r=guard.snapshot(0);if(r.getInt("threads")<1||r.getLong("availableMiB")<768)throw new IOException("Ressources insuffisantes");
            String report=backend.callAttr("extract_document",id,format).toString();
            if(destroyed||Thread.currentThread().isInterrupted()||guard.snapshot(0).getInt("threads")<1)throw new IOException("Extraction annulée");
            JSONObject value=new JSONObject(report);
            if(value.getString("text").length()>32000)throw new IOException("Rapport trop volumineux");
            documentReport=value.put("id",id).toString();filesMessage="Extraction documentaire terminée"+(value.getBoolean("truncated")?" (aperçu tronqué)":"");
        }catch(Exception e){documentReport="";filesMessage="Extraction échouée : "+e.getMessage();}finally{filesBusy=false;}});
    }
    private void material(java.io.File source,int grid,int height,int edge,int keep,int texture,int rough,int metal,String mode,boolean preview){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard guard=new ResourceGuard(this);
        filesBusy=true;filesMessage="Projection photographique locale";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile(preview?"niko-preview-":"niko-material-",".glb",getCacheDir());
            JSONObject report=MaterialEngine.export(this,source,f,grid,height,edge,keep,texture,rough,metal,mode,guard.snapshot(32),()->{try{JSONObject r=guard.snapshot(32);return destroyed||r.getInt("threads")<1||r.getLong("availableMiB")<1000;}catch(Exception e){return true;}});
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Matériau annulé");
            final java.io.File result=f;filesMessage="GLB texturé · "+report.getInt("triangles")+" triangles · "+report.getInt("textureWidth")+" × "+report.getInt("textureHeight");
            runOnUiThread(()->{
                if(destroyed||isFinishing()){result.delete();filesBusy=false;return;}
                if(preview){
                    try{startActivityForResult(new Intent(this,MeshViewerActivity.class).putExtra("mesh",result.getName()).putExtra("materialPreview",true),VIEW_MESH);}
                    catch(Exception e){result.delete();filesBusy=false;filesMessage="Aperçu indisponible : "+e.getMessage();}
                }else{chooseDestination(result,"niko-material.glb","model/gltf-binary",true);}
            });
        }catch(Exception|LinkageError e){if(f!=null)f.delete();filesMessage="Matériau échoué : "+e.getMessage();filesBusy=false;}});
    }
    private void relief(java.io.File source,String from,String to,int grid,int height,int edge,int keep,boolean preview){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard guard=new ResourceGuard(this);
        long modelMiB="photo".equals(from)?32:0;
        filesBusy=true;filesMessage="Construction du relief local";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile(preview?"niko-preview-":"niko-relief-","."+to,getCacheDir());
            JSONObject report=ReliefEngine.export(this,source,f,from,to,grid,height,edge,keep,guard.snapshot(modelMiB),()->{try{JSONObject r=guard.snapshot(modelMiB);return destroyed||r.getInt("threads")<1||("photo".equals(from)&&r.getLong("availableMiB")<1000);}catch(Exception e){return true;}});
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Relief annulé");
            final java.io.File result=f;
            filesMessage="Relief "+report.getInt("trianglesAfter")+" triangles · "+report.getInt("cutTriangles")+" triangles coupés aux discontinuités";
            runOnUiThread(()->{
                if(destroyed||isFinishing()){result.delete();filesBusy=false;return;}
                if(preview){
                    try{startActivityForResult(new Intent(this,MeshViewerActivity.class).putExtra("mesh",result.getName()),VIEW_MESH);}
                    catch(Exception e){result.delete();filesBusy=false;filesMessage="Aperçu indisponible : "+e.getMessage();}
                }else{String mime="glb".equals(to)?"model/gltf-binary":"stl".equals(to)?"model/stl":"model/obj";chooseDestination(result,"niko-relief."+to,mime,true);}
            });
        }catch(Exception|LinkageError e){if(f!=null)f.delete();filesMessage="Relief échoué : "+e.getMessage();filesBusy=false;}});
    }
    private void depthMap(java.io.File source,int side){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard guard=new ResourceGuard(this);
        filesBusy=true;filesMessage="Estimation locale de profondeur";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-depth-",".png",getCacheDir());
            JSONObject report=DepthEngine.export(this,source,f,side,guard.snapshot(32),()->{try{JSONObject r=guard.snapshot(32);return destroyed||r.getInt("threads")<1||r.getLong("availableMiB")<1000;}catch(Exception e){return true;}});
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Profondeur annulée");
            final java.io.File result=f;filesMessage="Profondeur relative "+report.getInt("width")+" × "+report.getInt("height")+" · choisir la destination";
            runOnUiThread(()->chooseDestination(result,"niko-depth.png","image/png",true));
        }catch(Exception|LinkageError e){if(f!=null)f.delete();filesMessage="Profondeur échouée : "+e.getMessage();filesBusy=false;}});
    }
    private void neuralTest(String provider){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard guard=new ResourceGuard(this);
        filesBusy=true;filesMessage="Diagnostic ONNX local en cours";neuralReport="";
        init.execute(()->{try{
            JSONObject report=NeuralEngine.selfTest(this,provider,guard.snapshot(0),()->{try{return destroyed||guard.snapshot(0).getInt("threads")<1;}catch(Exception e){return true;}});
            neuralReport=report.toString();filesMessage="Diagnostic ONNX réussi (FP32 et UINT8)";
        }catch(Exception|LinkageError e){neuralReport="";filesMessage="Diagnostic ONNX échoué : "+e.getMessage();}
        finally{filesBusy=false;}});
    }
    private volatile String filesMessage="";
    private java.io.File pendingFile;
    private boolean pendingTemporary=false;
    private boolean filePickerOpen=false;
    private final android.os.Handler resourceHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable resourceTick=new Runnable(){public void run(){if(destroyed)return;if(ai!=null)ai.checkResources();resourceHandler.postDelayed(this,5000);}};
    private String pendingExport=null;
    private volatile boolean destroyed=false;
    private static final String CSP="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'";
    private static final Map<String,String> ASSETS=new HashMap<>();
    static { ASSETS.put("/","index.html"); ASSETS.put("/app.js","app.js"); ASSETS.put("/cinema.js","cinema.js"); ASSETS.put("/style.css","style.css"); ASSETS.put("/icon.svg","icon.svg"); ASSETS.put("/icon-192.png","icon-192.png"); ASSETS.put("/icon-512.png","icon-512.png"); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ai=new LocalAi(getFilesDir());
        ai.setResourceGuard(new ResourceGuard(this));
        ai.prepareBundled(getAssets());
        TextView loading=new TextView(this); loading.setText("NIKOautomation — Initialisation Python locale…"); loading.setTextColor(Color.WHITE); loading.setBackgroundColor(Color.rgb(16,18,16)); loading.setPadding(24,48,24,24); setContentView(loading);
        init.execute(()->{
            try {
                synchronized(Python.class) { if(!Python.isStarted()) Python.start(new AndroidPlatform(getApplicationContext())); }
                recoveryModule=Python.getInstance().getModule("recovery");
                String root=recoveryModule.callAttr("active_workspace",getFilesDir().getAbsolutePath()).toString();
                inbox=new FileInbox(new java.io.File(root,"inbox"));
                PyObject backend=Python.getInstance().getModule("android_bridge").callAttr("Bridge",root);
                refreshRecoveryState();
                runOnUiThread(()->{if(!destroyed) configure(backend);});
            } catch(Exception error) { runOnUiThread(()->{if(!destroyed) loading.setText("Échec de démarrage Python : "+error.getClass().getSimpleName());}); }
        });
    }
    private static boolean local(Uri u){return "https".equals(u.getScheme())&&HOST.equals(u.getHost())&&u.getPort()==-1&&u.getUserInfo()==null;}
    private WebResourceResponse denied(){return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",new HashMap<>(),new ByteArrayInputStream(new byte[0]));}
    private void configure(PyObject backend){
        web=new WebView(this); web.setBackgroundColor(Color.rgb(16,18,16));
        web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(false);
        web.getSettings().setAllowFileAccess(false); web.getSettings().setAllowContentAccess(false);
        web.getSettings().setBlockNetworkLoads(true); web.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setJavaScriptCanOpenWindowsAutomatically(false); web.getSettings().setSupportMultipleWindows(false);
        web.addJavascriptInterface(new LocalBridge(backend),"NikoNative");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !local(r.getUrl())||!"/".equals(r.getUrl().getPath());}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                Uri u=r.getUrl(); if(!local(u)||!"GET".equals(r.getMethod()))return denied();
                String p=u.getPath(), name=ASSETS.get(p); if(name==null)return denied();
                String mime=name.endsWith(".html")?"text/html":name.endsWith(".js")?"application/javascript":name.endsWith(".css")?"text/css":name.endsWith(".svg")?"image/svg+xml":"image/png";
                try { Map<String,String> headers=new HashMap<>();headers.put("Content-Security-Policy",CSP);headers.put("X-Content-Type-Options","nosniff");return new WebResourceResponse(mime,mime.equals("image/png")?null:"UTF-8",200,"OK",headers,getAssets().open(name)); }
                catch(IOException e){return denied();}
            }
        });
        setContentView(web); web.loadUrl(BASE+"/");
    }
    private AlertDialog functionalDialog;
    private void functionalTest(PyObject backend,String id){
        if(destroyed||functionalDialog!=null)return;
        if(ai.busy()||filesBusy||filePickerOpen){new AlertDialog.Builder(this).setMessage("Opération incompatible en cours").setPositiveButton("OK",null).show();return;}
        try{
            JSONObject response=new JSONObject(backend.callAttr("request","/api/team/functional-plan",new JSONObject().put("id",id).toString()).toString());
            if(response.getInt("status")!=200)throw new IllegalArgumentException(response.getJSONObject("value").getString("error"));
            JSONObject plan=response.getJSONObject("value");
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Test fonctionnel · version "+plan.getInt("revision")).setMessage("Tests locaux en cours…").setPositiveButton("Fermer",null).create();
            FunctionalRunner runner=new FunctionalRunner(this);
            functionalDialog=dialog;
            dialog.setOnDismissListener(d->{runner.cancel();if(functionalDialog==dialog)functionalDialog=null;});
            dialog.show();
            runner.start(plan,report->{
                if(!dialog.isShowing()||destroyed)return;
                StringBuilder summary=new StringBuilder();
                summary.append(report.optBoolean("ok")?"Tests réussis":"Test non validé");
                summary.append(" — ").append(report.optInt("passed")).append(" / ").append(report.optInt("expected")).append("\n");
                if(report.has("error"))summary.append(report.optString("error")).append("\n");
                org.json.JSONArray checks=report.optJSONArray("checks");
                if(checks!=null)for(int i=0;i<checks.length();i++){
                    JSONObject check=checks.optJSONObject(i);if(check!=null)summary.append(check.optBoolean("ok")?"✓ ":"✗ ").append(check.optString("name")).append("\n");
                }
                summary.append("Document non modifié. Résultat limité aux scénarios intégrés.");
                dialog.setMessage(summary.toString());
            });
        }catch(Exception e){if(functionalDialog!=null)functionalDialog.dismiss();new AlertDialog.Builder(this).setTitle("Test indisponible").setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
    }
    private void previewHtml(String html) {
        if (destroyed || html == null || html.length() > 80000) return;
        WebView preview = new WebView(this);
        preview.getSettings().setJavaScriptEnabled(true);
        preview.getSettings().setDomStorageEnabled(false);
        preview.getSettings().setAllowFileAccess(false);
        preview.getSettings().setAllowContentAccess(false);
        preview.getSettings().setBlockNetworkLoads(true);
        preview.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        preview.getSettings().setSupportMultipleWindows(false);
        preview.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        // A separate WebView with NO JavascriptInterface. All resources other than its document are denied.
        final String document = "https://preview.nikoautomation.invalid/";
        final byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        preview.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame() || !document.equals(r.getUrl().toString()) || !"GET".equals(r.getMethod())) return denied();
                Map<String,String> headers = new HashMap<>();
                headers.put("Content-Security-Policy", "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data:; connect-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'; worker-src 'none'; sandbox allow-scripts");
                headers.put("X-Content-Type-Options", "nosniff");
                return new WebResourceResponse("text/html", "UTF-8", 200, "OK", headers, new ByteArrayInputStream(bytes));
            }
        });
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Aperçu local — code IA non vérifié").setView(preview).setPositiveButton("Fermer", null).create();
        dialog.setOnDismissListener(d -> { preview.stopLoading(); preview.destroy(); });
        dialog.show();
        preview.loadUrl(document);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==VIEW_MESH){filesBusy=false;filesMessage="Aperçu 3D fermé";return;}
        if(requestCode==PICK_FILES){
            filePickerOpen=false;
            if(resultCode!=RESULT_OK||data==null||inbox==null)return;
            java.util.LinkedHashSet<Uri> uris=new java.util.LinkedHashSet<>();
            if(data.getClipData()!=null)for(int n=0;n<Math.min(12,data.getClipData().getItemCount());n++)uris.add(data.getClipData().getItemAt(n).getUri());
            else if(data.getData()!=null)uris.add(data.getData());
            if(uris.isEmpty())return;
            filesBusy=true;filesMessage="Import en cours";
            init.execute(()->{int done=0;try{for(Uri uri:uris){
                if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Document Android requis");
                String name="document";
                try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(c!=null&&c.moveToFirst())name=c.getString(0);
                }
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){inbox.deposit(in,name,getContentResolver().getType(uri),()->destroyed);}
                done++;filesMessage=done+" / "+uris.size()+" fichier(s) déposé(s)";
            }}catch(Exception e){filesMessage=done+" fichier(s) déposé(s). Import interrompu : "+e.getMessage();}finally{filesBusy=false;}});
            return;
        }
        if(requestCode==VERIFY_BACKUP||requestCode==RECOVER_BACKUP){
            final boolean recover=requestCode==RECOVER_BACKUP;
            filePickerOpen=false;PyObject backend=pendingVerificationBridge;pendingVerificationBridge=null;
            if(resultCode!=RESULT_OK||data==null||data.getData()==null||backend==null){filesBusy=false;filesMessage="Vérification annulée";return;}
            Uri uri=data.getData();filesMessage=recover?"Préparation de la restauration isolée":"Vérification privée en cours";
            init.execute(()->{java.io.File f=null;try{
                if(!"content".equals(uri.getScheme()))throw new IOException("Document Android requis");
                f=java.io.File.createTempFile("niko-verify-",".zip",getCacheDir());
                try(java.io.InputStream in=getContentResolver().openInputStream(uri);java.io.OutputStream out=new java.io.FileOutputStream(f)){
                    if(in==null)throw new IOException("Archive inaccessible");
                    long total=0;byte[] b=new byte[65536];int n;
                    while((n=in.read(b))!=-1){if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Vérification interrompue");total+=n;if(total>513L*1024*1024)throw new IOException("Archive trop volumineuse");out.write(b,0,n);}
                }
                JSONObject report;
                if(recover){
                    JSONObject resources=new ResourceGuard(this).snapshot(0);
                    if(resources.getInt("threads")<1||resources.getLong("availableMiB")<1200)throw new IOException("Mémoire insuffisante pour restaurer");
                    report=new JSONObject(backend.callAttr("prepare_recovery",getFilesDir().getAbsolutePath(),f.getAbsolutePath()).toString());
                    refreshRecoveryState();
                    filesMessage="Restauration préparée : "+report.getInt("projects")+" projet(s), "+report.getInt("documents")+" document(s), "+report.getInt("notes")+" note(s). Original intact ; activation séparée.";
                }else{
                    report=new JSONObject(backend.callAttr("verify_snapshot",f.getAbsolutePath()).toString());
                    filesMessage="ZIP vérifié : "+report.getInt("documents")+" document(s). Aucune donnée active modifiée.";
                }
            }catch(Exception e){filesMessage=(recover?"Restauration":"Vérification")+" échouée : archive incompatible, ressources ou espace insuffisants";}finally{if(f!=null)f.delete();filesBusy=false;}});
            return;
        }
        if(requestCode==SAVE_FILE){
            filePickerOpen=false;java.io.File file=pendingFile;boolean temporary=pendingTemporary;pendingFile=null;pendingTemporary=false;
            if(file==null)return;
            if(resultCode!=RESULT_OK||data==null||data.getData()==null){if(temporary)file.delete();filesBusy=false;filesMessage="Export annulé";return;}
            Uri uri=data.getData();init.execute(()->{try(java.io.InputStream in=new java.io.FileInputStream(file);java.io.OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                if(out==null)throw new IOException("Destination inaccessible");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);filesMessage="Fichier exporté";
            }catch(Exception e){filesMessage="Export échoué : "+e.getMessage();}finally{if(temporary)file.delete();filesBusy=false;}});return;
        }
        if(requestCode==SAVE_HTML){
            String content=pendingExport;pendingExport=null;
            if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null&&content!=null){
                Uri uri=data.getData();
                init.execute(()->{try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                    if(out==null)throw new IOException("Destination inaccessible");out.write(content.getBytes(StandardCharsets.UTF_8));
                    runOnUiThread(()->android.widget.Toast.makeText(this,"HTML exporté",android.widget.Toast.LENGTH_SHORT).show());
                }catch(Exception e){runOnUiThread(()->android.widget.Toast.makeText(this,"Export échoué : "+e.getMessage(),android.widget.Toast.LENGTH_LONG).show());}});
            }return;
        }
        if((requestCode==PICK_MODEL || requestCode==PICK_ALTERNATIVE) && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            Uri uri=data.getData();
            if((data.getFlags() & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)!=0 && (data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0) {
                try { getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                catch(SecurityException ignored) { /* Temporary grant may still work. */ }
            }
            ai.importModel(getContentResolver(),uri);
        }
    }
    private void chooseFiles(){
        if(destroyed||filesBusy||filePickerOpen||inbox==null||ai.busy()){filesMessage="Une opération est déjà active ou le dépôt est indisponible";return;}
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{filePickerOpen=true;startActivityForResult(i,PICK_FILES);}catch(android.content.ActivityNotFoundException e){filePickerOpen=false;filesMessage="Sélecteur indisponible";}
    }
    private void chooseDestination(java.io.File file,String name,String mime,boolean temporary){
        if(destroyed){if(temporary)file.delete();filesBusy=false;return;}
        pendingFile=file;pendingTemporary=temporary;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType(mime);i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,name);
        try{filePickerOpen=true;startActivityForResult(i,SAVE_FILE);}catch(android.content.ActivityNotFoundException e){filePickerOpen=false;pendingFile=null;if(temporary)file.delete();filesBusy=false;filesMessage="Sélecteur indisponible";}
    }
    private void verifyBackup(PyObject backend,boolean recover){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        filesBusy=true;pendingVerificationBridge=backend;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/zip");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{filePickerOpen=true;startActivityForResult(i,recover?RECOVER_BACKUP:VERIFY_BACKUP);}catch(android.content.ActivityNotFoundException e){filePickerOpen=false;pendingVerificationBridge=null;filesBusy=false;filesMessage="Sélecteur indisponible";}
    }
    private void refreshRecoveryState(){
        recoveryState=Python.getInstance().getModule("json").callAttr("dumps",recoveryModule.callAttr("status",getFilesDir().getAbsolutePath())).toString();
    }
    private void switchWorkspace(PyObject backend,String choice){
        if(destroyed||switchingWorkspace||filesBusy||filePickerOpen||ai.busy()||functionalDialog!=null||pendingExport!=null){filesMessage="Une opération est déjà active";return;}
        new AlertDialog.Builder(this).setTitle("Changer d’espace local")
            .setMessage(("recovered".equals(choice)?"Ouvrir les projets et documents restaurés.":"Revenir à l’espace original.")+" Les deux espaces restent conservés. L’application recharge son interface ; exporte d’abord tout projet en cours de modification.")
            .setNegativeButton("Annuler",null).setPositiveButton("Changer d’espace",(dialog,which)->{
                if(destroyed||filesBusy||filePickerOpen||ai.busy()||functionalDialog!=null||pendingExport!=null)return;
                filesBusy=true;switchingWorkspace=true;voiceState="idle";voiceResult="";
                init.execute(()->{try{
                    backend.callAttr("select_recovery",getFilesDir().getAbsolutePath(),choice);
                    runOnUiThread(()->{if(!destroyed)recreate();});
                }catch(Exception e){filesMessage="Changement d’espace refusé";switchingWorkspace=false;filesBusy=false;}});
            }).show();
    }
    private void exportSnapshot(PyObject backend){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        filesBusy=true;filesMessage="Sauvegarde des données locales en cours";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-snapshot-",".zip",getCacheDir());
            backend.callAttr("export_snapshot",f.getAbsolutePath());
            if(f.length()==0)throw new IOException("Sauvegarde vide");
            final java.io.File result=f;runOnUiThread(()->chooseDestination(result,"niko-sauvegarde.zip","application/zip",true));
        }catch(Exception e){if(f!=null)f.delete();filesMessage="Sauvegarde échouée : "+e.getMessage();filesBusy=false;}});
    }
    private void previewMesh(java.io.File source,String from){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard resources=new ResourceGuard(this);
        try{JSONObject r=resources.snapshot(0);if(r.getInt("threads")<1||r.getLong("availableMiB")<768){filesMessage="Mémoire insuffisante pour l'aperçu 3D";return;}}
        catch(Exception e){filesMessage="Mesure des ressources indisponible";return;}
        filesBusy=true;filesMessage="Préparation d'une copie GLB géométrique";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-preview-",".glb",getCacheDir());
            CraftMesh.convert(source,f,from,"glb",()->{try{return destroyed||resources.snapshot(0).getInt("threads")<1;}catch(Exception e){return true;}});
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Aperçu annulé");
            final java.io.File result=f;
            runOnUiThread(()->{
                if(destroyed||isFinishing()){result.delete();filesBusy=false;return;}
                try{startActivityForResult(new Intent(this,MeshViewerActivity.class).putExtra("mesh",result.getName()),VIEW_MESH);}
                catch(Exception e){result.delete();filesBusy=false;filesMessage="Aperçu indisponible : "+e.getMessage();}
            });
        }catch(Exception e){if(f!=null)f.delete();filesBusy=false;filesMessage="Préparation 3D échouée : "+e.getMessage();}});
    }
    private void convertMesh(java.io.File source,String from,String to,int keep,int ppm,boolean lock){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard resources=new ResourceGuard(this);
        try{if(resources.snapshot(0).getInt("threads")<1){filesMessage="Ressources insuffisantes";return;}}
        catch(Exception e){filesMessage="Mesure des ressources indisponible";return;}
        filesBusy=true;filesMessage=keep==0?"Conversion géométrique Craft Mesh":"Optimisation polygonale Meshoptimizer";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-mesh-","."+to,getCacheDir());
            java.util.function.BooleanSupplier cancelled=()->{try{return destroyed||resources.snapshot(0).getInt("threads")<1;}catch(Exception e){return true;}};
            int[] report=null;
            if(keep==0)CraftMesh.convert(source,f,from,to,cancelled);
            else report=CraftMesh.optimize(source,f,from,to,keep,ppm,lock,cancelled);
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Conversion annulée");
            final java.io.File result=f;filesMessage=report==null?"Maillage vérifié ; choisir la destination":report[0]+" → "+report[1]+" triangles · erreur estimée "+(report[2]/10000.0)+" % ; choisir la destination";
            String mime="glb".equals(to)?"model/gltf-binary":"stl".equals(to)?"model/stl":"model/obj";
            runOnUiThread(()->chooseDestination(result,"niko-mesh."+to,mime,true));
        }catch(Exception e){if(f!=null)f.delete();filesMessage="Conversion 3D échouée : "+e.getMessage();filesBusy=false;}});
    }
    private void transcodeVideo(java.io.File source,String codec,int profile,int quality,VideoLook look,long startMs,long endMs){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard resources=new ResourceGuard(this);
        filesBusy=true;filesMessage="Planification adaptative du transcodage";
        init.execute(()->{java.io.File f=null;try{
            VideoTranscode.Prepared prepared=VideoTranscode.prepare(source,codec,profile,quality,resources.snapshot(0),look,startMs,endMs);
            filesMessage="Transcodage "+prepared.plan.width+"×"+prepared.plan.height+" · "+prepared.plan.reason;
            f=java.io.File.createTempFile("niko-transcode-",".mp4",getCacheDir());
            JSONObject report=VideoTranscode.export(this,source,f,prepared,()->{try{return destroyed||resources.snapshot(0).getInt("threads")<1;}catch(Exception e){return true;}});
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Transcodage annulé");
            final java.io.File result=f;filesMessage="MP4 vérifié "+report.getInt("width")+"×"+report.getInt("height")+" · "+report.getString("encoder")+" ; choisir la destination";
            runOnUiThread(()->chooseDestination(result,"niko-transcode.mp4","video/mp4",true));
        }catch(Exception e){if(f!=null)f.delete();filesMessage="Transcodage échoué : "+e.getMessage();filesBusy=false;}});
    }
    private void assembleVideo(FileInbox workspace,VideoAssemblyRequest request){
        synchronized(ai){
            if(destroyed||switchingWorkspace||workspace!=inbox||filesBusy||filePickerOpen||functionalDialog!=null||pendingExport!=null||ai.busy()){
                filesMessage="Montage : une opération incompatible est active";return;
            }
            ResourceGuard guard=new ResourceGuard(this);
            filesBusy=true;filesMessage="Vérification du montage";
            try{init.execute(()->{
                java.io.File f=null;
                try{
                    VideoTranscode.Prepared prepared=request.prepare(workspace,guard.snapshot(0));
                    filesMessage="Assemblage de "+request.size()+" plans · "+prepared.plan.width+"×"+prepared.plan.height;
                    f=java.io.File.createTempFile("niko-montage-",".mp4",getCacheDir());
                    JSONObject report=VideoTranscode.exportAssembly(this,f,prepared,()->{
                        try{return destroyed||switchingWorkspace||Thread.currentThread().isInterrupted()||guard.snapshot(0).getInt("threads")<1;}
                        catch(Exception e){return true;}
                    });
                    if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Montage annulé");
                    final java.io.File result=f;
                    filesMessage="Montage MP4 vérifié · "+report.getLong("actualDurationMs")+" ms ; choisir la destination";
                    runOnUiThread(()->chooseDestination(result,"niko-montage.mp4","video/mp4",true));
                }catch(Exception|LinkageError e){if(f!=null)f.delete();filesMessage="Montage échoué : "+e.getMessage();filesBusy=false;}
            });}catch(java.util.concurrent.RejectedExecutionException e){filesBusy=false;filesMessage="Montage indisponible";}
        }
    }
    private void processVideo(java.io.File source,String fmt,long positionMs){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard resources=new ResourceGuard(this);
        try{if(resources.snapshot(0).getInt("threads")<1){filesMessage="Ressources insuffisantes";return;}}
        catch(Exception e){filesMessage="Mesure des ressources indisponible";return;}
        filesBusy=true;filesMessage="Traitement vidéo local en cours";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-video-","."+fmt,getCacheDir());
            VideoPro.process(source,f,fmt,positionMs,()->{try{return destroyed||resources.snapshot(0).getInt("threads")<1;}catch(Exception e){return true;}});
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Traitement annulé");
            final java.io.File result=f;filesMessage="Traitement terminé ; choisir la destination";
            String mime="mp4".equals(fmt)?"video/mp4":"jpg".equals(fmt)?"image/jpeg":"audio/"+fmt;
            runOnUiThread(()->chooseDestination(result,"niko-video."+fmt,mime,true));
        }catch(Exception e){if(f!=null)f.delete();filesMessage="Traitement vidéo échoué : "+e.getMessage();filesBusy=false;}});
    }
    private void convertCraftImage(java.io.File source,String fmt,int side,int quality){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard resources=new ResourceGuard(this);
        try{if(resources.snapshot(0).getInt("threads")<1){filesMessage="Ressources insuffisantes";return;}}
        catch(Exception e){filesMessage="Mesure des ressources indisponible";return;}
        filesBusy=true;filesMessage="Conversion image Craft en cours";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-image-","."+fmt,getCacheDir());
            CraftImage.convert(source,f,fmt,side,quality,()->{try{return destroyed||resources.snapshot(0).getInt("threads")<1;}catch(Exception e){return true;}});
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Conversion annulée");
            final java.io.File result=f;filesMessage="Conversion terminée ; choisir la destination";
            runOnUiThread(()->chooseDestination(result,"niko-image."+fmt,"jpg".equals(fmt)?"image/jpeg":"image/"+fmt,true));
        }catch(Exception e){if(f!=null)f.delete();filesMessage="Conversion image échouée : "+e.getMessage();filesBusy=false;}});
    }
    private void convertStreamAudio(java.io.File source,String fmt){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        ResourceGuard resources=new ResourceGuard(this);
        try{if(resources.snapshot(0).getInt("threads")<1){filesMessage="Ressources insuffisantes";return;}}
        catch(Exception e){filesMessage="Mesure des ressources indisponible";return;}
        filesBusy=true;filesMessage="Décodage audio par blocs en cours";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-stream-","."+fmt,getCacheDir());
            StreamAudio.convert(source,f,fmt,()->{try{return destroyed||resources.snapshot(0).getInt("threads")<1;}catch(Exception e){return true;}});
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Conversion annulée");
            final java.io.File result=f;filesMessage="Conversion terminée ; choisir la destination";
            runOnUiThread(()->chooseDestination(result,"niko-audio."+fmt,"flac".equals(fmt)?"audio/flac":"audio/wav",true));
        }catch(Exception e){if(f!=null)f.delete();filesMessage="Conversion échouée : "+e.getMessage();filesBusy=false;}});
    }
    private void convertAudio(java.io.File source,String fmt,int rate,boolean normalize){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        try{if(new ResourceGuard(this).snapshot(0).getInt("threads")<1){filesMessage="Ressources insuffisantes pour la conversion";return;}}
        catch(Exception e){filesMessage="Mesure des ressources indisponible";return;}
        filesBusy=true;filesMessage="Conversion Craft PCM en cours";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-audio-","."+fmt,getCacheDir());
            CraftAudio.convert(source,f,fmt,rate,normalize);
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("Conversion annulée");
            final java.io.File result=f;filesMessage="Conversion terminée ; choisir la destination";
            runOnUiThread(()->chooseDestination(result,"niko-audio."+fmt,"wav".equals(fmt)?"audio/wav":"audio/aiff",true));
        }catch(Exception e){if(f!=null)f.delete();filesMessage="Conversion échouée : "+e.getMessage();filesBusy=false;}});
    }
    private void createFile(PyObject backend,String fmt,String text,String mime){
        if(destroyed||filesBusy||filePickerOpen||ai.busy()){filesMessage="Une opération est déjà active";return;}
        if(!fmt.matches("[a-z0-9.]{1,10}")||text.length()>80000)return;
        filesBusy=true;filesMessage="Création en cours";
        init.execute(()->{java.io.File f=null;try{
            f=java.io.File.createTempFile("niko-export-","."+fmt,getCacheDir());
            if("pdf".equals(fmt))MediaFiles.pdf(f,text);
            else if("mp4".equals(fmt))MediaFiles.video(f,text);
            else if("m4a".equals(fmt))MediaFiles.audio(f,text);
            else {byte[] bytes=backend.callAttr("create_file",fmt,text).toJava(byte[].class);try(java.io.FileOutputStream out=new java.io.FileOutputStream(f)){out.write(bytes);}}
            if(f.length()==0)throw new IOException("Fichier vide");
            final java.io.File result=f;runOnUiThread(()->chooseDestination(result,"niko-document."+fmt,mime,true));
        }catch(Exception e){if(f!=null)f.delete();filesMessage="Création échouée : "+e.getMessage();filesBusy=false;}});
    }
    private void pickModel(boolean alternative) {
        Intent i=new Intent(alternative?Intent.ACTION_GET_CONTENT:Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if(!alternative)i.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(alternative?Intent.createChooser(i,"Choisir un fichier GGUF"):i,alternative?PICK_ALTERNATIVE:PICK_MODEL); }
        catch(android.content.ActivityNotFoundException e) { new AlertDialog.Builder(this).setMessage("Aucun sélecteur de fichiers disponible").setPositiveButton("OK",null).show(); }
    }
    public final class LocalBridge {
        private final PyObject backend;
        LocalBridge(PyObject backend){this.backend=backend;}
        @JavascriptInterface public void exportHtml(String html){
            if(html==null||html.length()>80000)return;
            runOnUiThread(()->{if(destroyed||pendingExport!=null)return;pendingExport=html;
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("text/html");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"niko-projet.html");
                try{startActivityForResult(i,SAVE_HTML);}catch(android.content.ActivityNotFoundException e){pendingExport=null;android.widget.Toast.makeText(MainActivity.this,"Sélecteur indisponible",android.widget.Toast.LENGTH_SHORT).show();}
            });
        }
        @JavascriptInterface public void functionalTest(String id){
            if(id!=null&&id.matches("[a-f0-9]{32}"))runOnUiThread(()->MainActivity.this.functionalTest(backend,id));
        }
        @JavascriptInterface public void preview(String html){
            if(html!=null && html.length()<=80000) runOnUiThread(()->previewHtml(html));
        }
        @JavascriptInterface public String request(String path,String body){
            if(switchingWorkspace)return "{\"status\":409,\"value\":{\"error\":\"Changement d’espace en cours\"}}";
            if(path==null||body==null||body.length()>1200000)return "{\"status\":400,\"value\":{\"error\":\"Requête invalide\"}}";
            try {
                if(path.equals("/api/voice/status")){
                    String state=voiceState,result=voiceResult;
                    JSONObject value="done".equals(state)&&!result.isEmpty()?new JSONObject(result):new JSONObject().put("text","").put("timed",false).put("cues",new org.json.JSONArray());
                    return new JSONObject().put("status",200).put("value",value.put("available",VoiceEngine.available()).put("state",state)).toString();
                }
                if(path.equals("/api/voice/cancel")){
                    voiceCancel.set(true);
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/voice/transcribe")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    JSONObject a=new JSONObject(body);
                    if(a.length()!=3||!(a.opt("translate") instanceof Boolean))throw new IllegalArgumentException("Paramètres vocaux invalides");
                    String model=a.getString("model"),audio=a.getString("audio");
                    if(!model.matches("[a-f0-9]{32}")||!audio.matches("[a-f0-9]{32}")||model.equals(audio))throw new IllegalArgumentException("Choisir deux fichiers distincts");
                    boolean translate=a.getBoolean("translate");
                    runOnUiThread(()->{try{if(inbox==null)throw new IllegalStateException("Dépôt indisponible");startVoice(inbox.payload(model),inbox.payload(audio),model,audio,translate);}catch(Exception|LinkageError e){filesMessage="Whisper : "+e.getMessage();if(!"running".equals(voiceState)){voiceResult="";voiceState="error";}}});
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/document-report")){
                    if(body!=null&&!body.isEmpty())throw new IllegalArgumentException("Rapport sans paramètres");
                    String report=documentReport;
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("report",report.isEmpty()?JSONObject.NULL:new JSONObject(report))).toString();
                }
                if(path.equals("/api/inbox/document-extract")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject a=new JSONObject(body);String id=a.getString("id"),format=a.getString("format");
                    if(a.length()!=2||!id.matches("[a-f0-9]{32}")||!java.util.Arrays.asList("docx","odt","pptx","odp","xlsx","ods","csv","tsv","json","jsonl","zip","tar","tar.gz","tar.xz","tar.bz2","gz","xz","bz2","srt","vtt").contains(format))throw new IllegalArgumentException("Paramètres documentaires invalides");
                    inbox.payload(id);
                    runOnUiThread(()->extractDocument(backend,id,format));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/material")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject a=new JSONObject(body);String mode=a.getString("mode");
                    if(a.length()!=10||!(a.opt("preview") instanceof Boolean))throw new IllegalArgumentException("Requête matériau invalide");
                    for(String key:new String[]{"grid","height","edge","keep","texture","rough","metal"})if(!(a.opt(key) instanceof Number)||a.getDouble(key)!=a.getInt(key))throw new IllegalArgumentException("Paramètre matériau non entier");
                    int grid=a.getInt("grid"),height=a.getInt("height"),edge=a.getInt("edge"),keep=a.getInt("keep"),texture=a.getInt("texture"),rough=a.getInt("rough"),metal=a.getInt("metal");
                    boolean preview=a.getBoolean("preview");
                    if(!MaterialEngine.valid(grid,height,edge,keep,texture,rough,metal,mode))throw new IllegalArgumentException("Paramètres matériau invalides");
                    java.io.File source=inbox.payload(a.getString("id"));
                    runOnUiThread(()->material(source,grid,height,edge,keep,texture,rough,metal,mode,preview));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/relief")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject a=new JSONObject(body);String from=a.getString("from"),to=a.getString("to");
                    if(a.length()!=8||!(a.opt("preview") instanceof Boolean))throw new IllegalArgumentException("Requête relief invalide");
                    for(String key:new String[]{"grid","height","edge","keep"})if(!(a.opt(key) instanceof Number)||a.getDouble(key)!=a.getInt(key))throw new IllegalArgumentException("Paramètre relief non entier");
                    int grid=a.getInt("grid"),height=a.getInt("height"),edge=a.getInt("edge"),keep=a.getInt("keep");
                    boolean preview=a.getBoolean("preview");
                    if(!ReliefEngine.valid(from,to,grid,height,edge,keep)||(preview&&!"glb".equals(to)))throw new IllegalArgumentException("Paramètres relief invalides");
                    java.io.File source=inbox.payload(a.getString("id"));
                    runOnUiThread(()->relief(source,from,to,grid,height,edge,keep,preview));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/depth-map")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);int side=args.getInt("side");
                    if(args.length()!=2||!(args.opt("side") instanceof Number)||args.getDouble("side")!=side||!(side==392||side==518))throw new IllegalArgumentException("Profil profondeur invalide");
                    java.io.File source=inbox.payload(args.getString("id"));
                    runOnUiThread(()->depthMap(source,side));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/neural/report")){
                    String report=neuralReport;
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("report",report.isEmpty()?JSONObject.NULL:new JSONObject(report))).toString();
                }
                if(path.equals("/api/neural/test")){
                    JSONObject args=new JSONObject(body);String provider=args.getString("provider");
                    if(args.length()!=1||!java.util.Arrays.asList("auto","cpu","xnnpack","nnapi").contains(provider))throw new IllegalArgumentException("Fournisseur ONNX invalide");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    runOnUiThread(()->neuralTest(provider));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/preview-mesh")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);String from=args.getString("from");if(args.length()!=2)throw new IllegalArgumentException("Paramètres aperçu invalides");
                    CraftMesh.kind(from);java.io.File source=inbox.payload(args.getString("id"));
                    runOnUiThread(()->previewMesh(source,from));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/optimize-mesh")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);String from=args.getString("from"),to=args.getString("to");
                    int keep=args.getInt("keep"),ppm=args.getInt("ppm");
                    if(args.length()!=6||!CraftMesh.output(to)||!(args.opt("keep") instanceof Number)||!(args.opt("ppm") instanceof Number)||args.getDouble("keep")!=keep||args.getDouble("ppm")!=ppm||!(args.opt("lock") instanceof Boolean)||!(keep==25||keep==50||keep==75)||!(ppm==5000||ppm==20000||ppm==50000))throw new IllegalArgumentException("Paramètres LOD invalides");
                    boolean lock=args.getBoolean("lock");CraftMesh.kind(from);java.io.File source=inbox.payload(args.getString("id"));
                    runOnUiThread(()->convertMesh(source,from,to,keep,ppm,lock));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/convert-mesh")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);String from=args.getString("from"),to=args.getString("to");
                    if(args.length()!=3||!CraftMesh.output(to))throw new IllegalArgumentException("Paramètres 3D invalides");
                    CraftMesh.kind(from);
                    java.io.File source=inbox.payload(args.getString("id"));
                    runOnUiThread(()->convertMesh(source,from,to,0,0,false));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/assembly-plan")||path.equals("/api/inbox/assemble-video")){
                    FileInbox workspace=inbox;
                    if(workspace==null)throw new IllegalStateException("Dépôt indisponible");
                    VideoAssemblyRequest req=VideoAssemblyRequest.parse(body);
                    synchronized(ai){
                        if(destroyed||switchingWorkspace||workspace!=inbox||ai.busy()||filesBusy)
                            return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                        if(path.equals("/api/inbox/assembly-plan")){
                            try{
                                JSONObject report=req.prepare(workspace,new ResourceGuard(MainActivity.this).snapshot(0)).report();
                                return new JSONObject().put("status",200).put("value",report).toString();
                            }catch(Exception e){return new JSONObject().put("status",400).put("value",new JSONObject().put("error",e.getMessage()==null?"Plan de montage indisponible":e.getMessage())).toString();}
                        }
                        // Resolve IDs again under native export admission; no path is accepted from the UI.
                        req.resolve(workspace);
                    }
                    runOnUiThread(()->assembleVideo(workspace,req));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/video-plan")||path.equals("/api/inbox/transcode-video")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);String codec=args.getString("codec");int profile=args.getInt("profile"),quality=args.getInt("quality");
                    if(args.length()!=4+(args.has("look")?1:0)+(args.has("startMs")?1:0)+(args.has("endMs")?1:0)||!(args.opt("profile") instanceof Number)||!(args.opt("quality") instanceof Number)||args.getDouble("profile")!=profile||args.getDouble("quality")!=quality||!(profile==480||profile==720||profile==1080)||quality<1||quality>3||!("avc".equals(codec)||"hevc".equals(codec)))throw new IllegalArgumentException("Paramètres transcodage invalides");
                    java.io.File source=inbox.payload(args.getString("id"));
                    VideoLook look=VideoLook.NEUTRAL;
                    if(args.has("look")){
                        if(!(args.opt("look") instanceof String))throw new IllegalArgumentException("Look vidéo invalide");
                        look=VideoLook.parse(args.getString("look"));
                    }
                    final VideoLook selectedLook=look;
                    if(args.has("startMs")!=args.has("endMs"))throw new IllegalArgumentException("Début et fin requis ensemble");
                    final long startMs=args.has("startMs")?args.getLong("startMs"):-1;
                    final long endMs=args.has("endMs")?args.getLong("endMs"):-1;
                    if(args.has("startMs")&&(!(args.opt("startMs") instanceof Number)||!(args.opt("endMs") instanceof Number)||args.getDouble("startMs")!=startMs||args.getDouble("endMs")!=endMs||startMs<0||endMs>120000||endMs<=startMs||endMs-startMs<500))throw new IllegalArgumentException("Plage de découpage invalide");
                    if(path.equals("/api/inbox/video-plan")){
                        JSONObject report=VideoTranscode.prepare(source,codec,profile,quality,new ResourceGuard(MainActivity.this).snapshot(0),selectedLook,startMs,endMs).report();
                        return new JSONObject().put("status",200).put("value",report).toString();
                    }
                    runOnUiThread(()->transcodeVideo(source,codec,profile,quality,selectedLook,startMs,endMs));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/process-video")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);String fmt=args.getString("format");long position=args.getLong("positionMs");
                    if(args.length()!=3||!(args.opt("positionMs") instanceof Number)||args.getDouble("positionMs")!=position||position<0||position>600000||!java.util.Arrays.asList("mp4","jpg","wav","flac").contains(fmt))throw new IllegalArgumentException("Paramètres vidéo invalides");
                    java.io.File source=inbox.payload(args.getString("id"));
                    runOnUiThread(()->processVideo(source,fmt,position));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/convert-image")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);String fmt=args.getString("format");int side=args.getInt("side"),quality=args.getInt("quality");
                    if(args.length()!=4||!(args.opt("side") instanceof Number)||!(args.opt("quality") instanceof Number)||args.getDouble("side")!=side||args.getDouble("quality")!=quality||!(side==1024||side==2048||side==4096)||quality<50||quality>100||!java.util.Arrays.asList("jpg","png","webp").contains(fmt))throw new IllegalArgumentException("Paramètres image invalides");
                    java.io.File source=inbox.payload(args.getString("id"));
                    runOnUiThread(()->convertCraftImage(source,fmt,side,quality));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/stream-audio")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);String fmt=args.getString("format");
                    if(args.length()!=2||!("wav".equals(fmt)||"flac".equals(fmt)))throw new IllegalArgumentException("Sortie WAV ou FLAC requise");
                    java.io.File source=inbox.payload(args.getString("id"));
                    runOnUiThread(()->convertStreamAudio(source,fmt));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/convert-audio")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);
                    if(args.length()!=4||!(args.opt("normalize") instanceof Boolean)||!(args.opt("rate") instanceof Number))throw new IllegalArgumentException("Paramètres audio invalides");
                    String fmt=args.getString("format");int rate=args.getInt("rate");boolean normalize=args.getBoolean("normalize");
                    if(!("wav".equals(fmt)||"aiff".equals(fmt))||!(rate==44100||rate==48000)||args.getDouble("rate")!=rate)throw new IllegalArgumentException("Format ou fréquence invalide");
                    java.io.File source=inbox.payload(args.getString("id"));
                    runOnUiThread(()->convertAudio(source,fmt,rate,normalize));
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/inbox/inspect")){
                    if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                    if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Opération incompatible en cours")).toString();
                    JSONObject args=new JSONObject(body);
                    if(args.length()!=1||!args.has("id"))throw new IllegalArgumentException("Format analyse invalide");
                    JSONObject report=CraftFormats.inspect(inbox.payload(args.getString("id")));
                    return new JSONObject().put("status",200).put("value",report).toString();
                }
                if(path.equals("/api/recovery/status")){
                    if(!body.isEmpty())throw new IllegalArgumentException("Requête sans paramètres");
                    return new JSONObject().put("status",200).put("value",new JSONObject(recoveryState)).toString();
                }
                if(path.equals("/api/recovery/prepare")||path.equals("/api/recovery/switch")){
                    if(filesBusy||ai.busy())throw new IllegalStateException("Opération incompatible en cours");
                    if(path.endsWith("/prepare")){
                        if(!body.isEmpty())throw new IllegalArgumentException("Requête sans paramètres");
                        if(new JSONObject(recoveryState).getBoolean("recoveryAvailable"))throw new IllegalStateException("Workspace restauré déjà conservé");
                        runOnUiThread(()->verifyBackup(backend,true));
                    }else{
                        JSONObject args=new JSONObject(body);String choice=args.getString("choice");
                        if(args.length()!=1||!("original".equals(choice)||"recovered".equals(choice)))throw new IllegalArgumentException("Workspace inconnu");
                        runOnUiThread(()->switchWorkspace(backend,choice));
                    }
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("requested",true)).toString();
                }
                if(path.equals("/api/backup/verify")||path.equals("/api/backup/export")||path.equals("/api/inbox/pick")||path.equals("/api/inbox/status")||path.equals("/api/inbox/export")||path.equals("/api/files/create")){
                    if(path.equals("/api/inbox/pick"))runOnUiThread(()->chooseFiles());
                    if(path.equals("/api/backup/export"))runOnUiThread(()->exportSnapshot(backend));
                    if(path.equals("/api/backup/verify"))runOnUiThread(()->verifyBackup(backend,false));
                    if(path.equals("/api/inbox/export")){
                        if(inbox==null)throw new IllegalStateException("Dépôt indisponible");
                        String id=new JSONObject(body).getString("id");java.io.File source=inbox.payload(id);
                        JSONObject doc=new JSONObject(backend.callAttr("request","/api/inbox/list","").toString());org.json.JSONArray all=doc.getJSONArray("value");JSONObject selected=null;
                        for(int n=0;n<all.length();n++)if(id.equals(all.getJSONObject(n).getString("id")))selected=all.getJSONObject(n);
                        if(selected==null)throw new IllegalArgumentException("Document introuvable");
                        final String name=selected.getString("name").replace('/','_').replace('\\','_'),mime=selected.getString("mime");
                        runOnUiThread(()->{if(!filesBusy&&!filePickerOpen&&!destroyed&&!ai.busy()){filesBusy=true;chooseDestination(source,name,mime,false);}});
                    }
                    if(path.equals("/api/files/create")){
                        JSONObject args=new JSONObject(body);String fmt=args.getString("format"),text=args.getString("text");
                        org.json.JSONArray all=new JSONObject(backend.callAttr("request","/api/files/formats","").toString()).getJSONArray("value");String mime=null;
                        for(int n=0;n<all.length();n++)if(fmt.equals(all.getJSONObject(n).getString("id")))mime=all.getJSONObject(n).getString("mime");
                        if(mime==null)throw new IllegalArgumentException("Format inconnu");final String type=mime;
                        runOnUiThread(()->createFile(backend,fmt,text,type));
                    }
                    return new JSONObject().put("status",200).put("value",new JSONObject().put("busy",filesBusy).put("message",filesMessage)).toString();
                }
                if(path.startsWith("/api/local-ai/")){
                    if(filesBusy&&!path.endsWith("/status")&&!path.endsWith("/cancel"))throw new IllegalStateException("Traitement de fichier actif");
                    switch(path){
                        case "/api/local-ai/download15":
                        case "/api/local-ai/download05":
                            String size=path.endsWith("15")?"1.5":"0.5";
                            String url="https://huggingface.co/Qwen/Qwen2.5-Coder-"+size+"B-Instruct-GGUF/resolve/main/qwen2.5-coder-"+size+"b-instruct-q4_k_m.gguf?download=true";
                            runOnUiThread(()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(android.content.ActivityNotFoundException e){new AlertDialog.Builder(MainActivity.this).setMessage("Aucun navigateur disponible").setPositiveButton("OK",null).show();}});break;
                        case "/api/local-ai/pick":
                            runOnUiThread(()->pickModel(false));break;
                        case "/api/local-ai/pick-alt":
                            runOnUiThread(()->pickModel(true));break;
                        case "/api/local-ai/generate": JSONObject args=new JSONObject(body);ai.start(args.getString("model"),args.getString("prompt"));break;
                        case "/api/local-ai/plan": JSONObject planArgs=new JSONObject(body);ai.plan(planArgs.getString("model"),planArgs.getString("prompt"));break;
                        case "/api/local-ai/plan-skill": JSONObject skillArgs=new JSONObject(body);ai.planSkill(skillArgs.getString("model"),skillArgs.getString("prompt"));break;
                        case "/api/local-ai/self-test": ai.selfTest(new JSONObject(body).getString("model"));break;
                        case "/api/local-ai/cancel": ai.stop();break;
                        case "/api/local-ai/prepare-bundled": ai.prepareBundled(getAssets());break;
                        case "/api/local-ai/prepare-model": ai.prepareBundled(getAssets(),new JSONObject(body).getString("model"));break;
                        case "/api/local-ai/plan-team": ai.planTeam(new JSONObject(body).getString("prompt"));break;
                        case "/api/local-ai/status": break;
                        default: throw new IllegalArgumentException("Route IA inconnue");
                    }
                    return new JSONObject().put("status",200).put("value",ai.snapshot()).toString();
                }
                // Model admission and local agent execution use the same monitor.
                // Keep lightweight status/history reads available while inference runs.
                boolean agentWork=path.equals("/api/run")||path.equals("/api/mcp/call")||
                    (path.equals("/api/workflow")&&!body.isEmpty())||
                    path.equals("/api/team/run")||path.equals("/api/team/save")||
                    path.equals("/api/team/adopt")||path.equals("/api/team/repair")||path.equals("/api/team/debug");
                if(agentWork){
                    synchronized(ai){
                        if(ai.busy()||filesBusy)return new JSONObject().put("status",409).put("value",new JSONObject().put("error","Mission incompatible : une opération IA ou fichier est active")).toString();
                        return backend.callAttr("request",path,body).toString();
                    }
                }
                return backend.callAttr("request",path,body).toString();
            } catch(IllegalArgumentException|IllegalStateException e){try{return new JSONObject().put("status",400).put("value",new JSONObject().put("error",e.getMessage())).toString();}catch(Exception ignored){return "{\"status\":400,\"value\":{\"error\":\"Requête invalide\"}}";}}
            catch(Exception e){return "{\"status\":500,\"value\":{\"error\":\"Erreur Python locale\"}}";}
        }
    }
    @Override protected void onStart(){super.onStart();resourceHandler.removeCallbacks(resourceTick);resourceHandler.postDelayed(resourceTick,5000);}
    @Override protected void onStop(){voiceCancel.set(true);if(functionalDialog!=null)functionalDialog.dismiss();resourceHandler.removeCallbacks(resourceTick);if(ai!=null)ai.stopInference();super.onStop();}
    @Override public void onDestroy(){voiceCancel.set(true);destroyed=true;resourceHandler.removeCallbacks(resourceTick);if(ai!=null)ai.close();init.shutdownNow();if(web!=null){web.removeJavascriptInterface("NikoNative");web.destroy();web=null;}super.onDestroy();}
}
