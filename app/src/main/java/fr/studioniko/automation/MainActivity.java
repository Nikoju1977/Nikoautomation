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
    private static final int SAVE_HTML=503;
    private String pendingExport=null;
    private boolean destroyed=false;
    private static final String CSP="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'";
    private static final Map<String,String> ASSETS=new HashMap<>();
    static { ASSETS.put("/","index.html"); ASSETS.put("/app.js","app.js"); ASSETS.put("/style.css","style.css"); ASSETS.put("/icon.svg","icon.svg"); ASSETS.put("/icon-192.png","icon-192.png"); ASSETS.put("/icon-512.png","icon-512.png"); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ai=new LocalAi(getFilesDir());
        ai.prepareBundled(getAssets());
        TextView loading=new TextView(this); loading.setText("NIKOautomation — Initialisation Python locale…"); loading.setTextColor(Color.WHITE); loading.setBackgroundColor(Color.rgb(16,18,16)); loading.setPadding(24,48,24,24); setContentView(loading);
        init.execute(()->{
            try {
                synchronized(Python.class) { if(!Python.isStarted()) Python.start(new AndroidPlatform(getApplicationContext())); }
                PyObject backend=Python.getInstance().getModule("android_bridge").callAttr("Bridge",getFilesDir().getAbsolutePath());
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
        @JavascriptInterface public void preview(String html){
            if(html!=null && html.length()<=80000) runOnUiThread(()->previewHtml(html));
        }
        @JavascriptInterface public String request(String path,String body){
            if(path==null||body==null||body.length()>1200000)return "{\"status\":400,\"value\":{\"error\":\"Requête invalide\"}}";
            try {
                if(path.startsWith("/api/local-ai/")){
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
                        case "/api/local-ai/status": break;
                        default: throw new IllegalArgumentException("Route IA inconnue");
                    }
                    return new JSONObject().put("status",200).put("value",ai.snapshot()).toString();
                }
                return backend.callAttr("request",path,body).toString();
            } catch(IllegalArgumentException|IllegalStateException e){try{return new JSONObject().put("status",400).put("value",new JSONObject().put("error",e.getMessage())).toString();}catch(Exception ignored){return "{\"status\":400,\"value\":{\"error\":\"Requête invalide\"}}";}}
            catch(Exception e){return "{\"status\":500,\"value\":{\"error\":\"Erreur Python locale\"}}";}
        }
    }
    @Override public void onDestroy(){destroyed=true;if(ai!=null)ai.close();init.shutdownNow();if(web!=null){web.removeJavascriptInterface("NikoNative");web.destroy();web=null;}super.onDestroy();}
}
