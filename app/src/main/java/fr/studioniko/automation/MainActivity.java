package fr.studioniko.automation;

import android.app.Activity;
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
    private boolean destroyed=false;
    private static final String CSP="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'";
    private static final Map<String,String> ASSETS=new HashMap<>();
    static { ASSETS.put("/","index.html"); ASSETS.put("/app.js","app.js"); ASSETS.put("/style.css","style.css"); ASSETS.put("/icon.svg","icon.svg"); ASSETS.put("/icon-192.png","icon-192.png"); ASSETS.put("/icon-512.png","icon-512.png"); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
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
    public final class LocalBridge {
        private final PyObject backend;
        LocalBridge(PyObject backend){this.backend=backend;}
        @JavascriptInterface public void preview(String html){
            if(html!=null && html.length()<=80000) runOnUiThread(()->previewHtml(html));
        }
        @JavascriptInterface public String request(String path,String body){
            if(path==null||body==null||body.length()>1200000)return "{\"status\":400,\"value\":{\"error\":\"Requête invalide\"}}";
            try { return backend.callAttr("request",path,body).toString(); }
            catch(Exception e){return "{\"status\":500,\"value\":{\"error\":\"Erreur Python locale\"}}";}
        }
    }
    @Override public void onDestroy(){destroyed=true;init.shutdownNow();if(web!=null){web.removeJavascriptInterface("NikoNative");web.destroy();web=null;}super.onDestroy();}
}
