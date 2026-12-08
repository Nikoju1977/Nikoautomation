package fr.studioniko.automation;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebResourceError;
import org.json.JSONObject;
import org.json.JSONArray;
import org.json.JSONTokener;
import java.io.ByteArrayInputStream;

/** Executes fixed test plans for exact built-in documents in a disposable WebView.
 * No JavascriptInterface, no access to files, content, storage or network. Main thread only.
 */
final class FunctionalRunner {
    interface Callback { void complete(JSONObject report); }
    private final Context context;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WebView view;
    private Callback callback;
    private int expected;
    private boolean started;
    private final Runnable timeout=()->fail("Délai de test dépassé");
    FunctionalRunner(Context context){this.context=context;}
    void start(JSONObject plan,Callback done)throws Exception{
        if(started)throw new IllegalStateException("Test déjà lancé");
        started=true;
        final String html=plan.getString("html"), script=plan.getString("script");
        expected=plan.getInt("expected");
        if(html.length()>80000||script.length()>16000||expected<1||expected>20)throw new IllegalArgumentException("Plan hors limites");
        callback=done;
        view=new WebView(context);
        view.getSettings().setJavaScriptEnabled(true);
        view.getSettings().setDomStorageEnabled(false);
        view.getSettings().setAllowFileAccess(false);
        view.getSettings().setAllowContentAccess(false);
        view.getSettings().setBlockNetworkLoads(true);
        view.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        view.getSettings().setSupportMultipleWindows(false);
        view.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        view.setWebViewClient(new WebViewClient(){
            boolean evaluated=false;
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame())fail("Chargement de test échoué");}
            @Override public void onPageFinished(WebView v,String url){
                if(evaluated||view!=v)return;
                evaluated=true;
                v.evaluateJavascript(script,raw->{
                    if(view!=v)return;
                    try{
                        Object value=new JSONTokener(raw).nextValue();
                        if(!(value instanceof String))throw new IllegalArgumentException("Réponse de test invalide");
                        JSONObject output=new JSONObject((String)value);
                        JSONArray checks=output.getJSONArray("checks");
                        int count=checks.length(),passed=0;
                        if(count!=expected||output.getInt("total")!=expected)throw new IllegalArgumentException("Nombre de tests incohérent");
                        for(int i=0;i<count;i++)if(checks.getJSONObject(i).getBoolean("ok"))passed++;
                        if(passed!=output.getInt("passed"))throw new IllegalArgumentException("Résultat incohérent");
                        output.put("expected",expected).put("ok",passed==expected);
                        finish(output);
                    }catch(Exception e){fail("Résultat de test invalide");}
                });
            }
        });
        handler.postDelayed(timeout,12000);
        // Only exact built-in source supplied by the Python planner. Data document has no local origin.
        view.loadDataWithBaseURL(null,html,"text/html","UTF-8",null);
    }
    private void fail(String reason){
        try{finish(new JSONObject().put("ok",false).put("passed",0).put("expected",expected).put("error",reason));}
        catch(org.json.JSONException impossible){cancel();}
    }
    private void finish(JSONObject report){
        Callback cb=callback;cancel();if(cb!=null)cb.complete(report);
    }
    void cancel(){
        callback=null;handler.removeCallbacks(timeout);
        if(view!=null){WebView v=view;view=null;v.stopLoading();v.destroy();}
    }
}
