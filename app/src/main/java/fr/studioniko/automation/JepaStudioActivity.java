package fr.studioniko.automation;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.graphics.Color;
import android.view.View;
import android.widget.*;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Experimental native UI. Not registered in the production manifest. */
public final class JepaStudioActivity extends Activity {
    private static final int MODEL=1, REMEMBER=2, SEARCH=3, CINEMA=4;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private boolean busy, destroyed;
    private int picking;
    private JepaEngine engine;
    private LinearLayout panel;
    private EditText id,label;
    private TextView status,result;
    private Button model,remember,search,cinema,forget,cancel;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        engine=new JepaEngine(getApplicationContext());
        if(state!=null)picking=state.getInt("picking",0);
        ScrollView scroll=new ScrollView(this);
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(16*getResources().getDisplayMetrics().density);
        panel.setPadding(p,p,p,p);panel.setBackgroundColor(Color.rgb(15,18,24));
        scroll.addView(panel);setContentView(scroll);
        TextView title=text("NIKO / VISION STUDIO",24);
        title.setTextColor(Color.rgb(118,222,193));
        text("LAB • Vision locale et dérushage",16);
        text("Aucune image originale enregistrée. Les scores représentent une ressemblance visuelle, pas une certitude.",14);
        model=button("Importer le GGUF autorisé",()->pick(MODEL,"*/*"));
        id=new EditText(this);id.setHint("Identifiant unique (ex. plan-001)");id.setSingleLine(true);panel.addView(id);
        label=new EditText(this);label.setHint("Libellé de la référence");label.setSingleLine(true);panel.addView(label);
        remember=button("Mémoriser une image",()->pick(REMEMBER,"image/*"));
        search=button("Trouver des références similaires",()->pick(SEARCH,"image/*"));
        forget=button("Supprimer la référence",()->{
            final String key=id.getText().toString().trim();
            new android.app.AlertDialog.Builder(this).setTitle("Supprimer la référence ?")
                .setMessage(key).setNegativeButton("Annuler",null)
                .setPositiveButton("Supprimer",(d,b)->runTask(()->engine.forgetImage(key,cancelled::get)?"Référence supprimée":"Référence introuvable")).show();
        });
        cinema=button("Analyser une vidéo (10 min max.)",()->pick(CINEMA,"video/*"));
        cancel=button("Annuler le traitement",()->{cancelled.set(true);status.setText("Annulation demandée ; attente de la fin de l'appel natif.");});
        status=text("Prêt. Importer le modèle Q8_0 avant toute analyse.",15);
        result=text("",14);result.setTextIsSelectable(true);
        controls();
    }
    private TextView text(String value,int sp){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(Color.rgb(232,237,245));panel.addView(t);return t;
    }
    private Button button(String title,Runnable run){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setOnClickListener(v->run.run());panel.addView(b);return b;
    }
    private void controls(){
        boolean enabled=!busy&&picking==0&&!destroyed;
        for(Button b:new Button[]{model,remember,search,cinema,forget})b.setEnabled(enabled);
        cinema.setEnabled(enabled&&Build.VERSION.SDK_INT>=27);
        id.setEnabled(enabled);label.setEnabled(enabled);cancel.setEnabled(busy&&!cancelled.get());
    }
    private void pick(int kind,String mime){
        if(busy||picking!=0)return;
        if(kind==REMEMBER&&!id.getText().toString().trim().matches("[A-Za-z0-9._-]{1,128}")){
            status.setText("Choisir un identifiant unique valide.");return;
        }
        picking=kind;controls();
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType(mime);intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(intent,kind);}catch(RuntimeException e){picking=0;controls();status.setText("Sélecteur indisponible.");}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("picking",picking);super.onSaveInstanceState(out);
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request!=picking)return;
        picking=0;controls();
        if(code!=RESULT_OK||data==null||data.getData()==null)return;
        final Uri uri=data.getData();
        final String key=id.getText().toString().trim(),name=label.getText().toString().trim();
        if(request==MODEL)runTask(()->{engine.importModel(getContentResolver(),uri,cancelled::get);return "Modèle vérifié et importé.";});
        else if(request==REMEMBER)runTask(()->{engine.rememberImage(getContentResolver(),uri,key,name,cancelled::get);return "Référence mémorisée : "+key;});
        else if(request==SEARCH)runTask(()->{
            StringBuilder s=new StringBuilder("Références similaires\n");
            for(VisualMemory.Hit hit:engine.findSimilar(getContentResolver(),uri,20,cancelled::get))
                s.append(String.format(Locale.FRANCE,"%s · %s · %.3f%n",hit.id,hit.label,hit.score));
            return s.toString();
        });
        else if(request==CINEMA)runTask(()->{
            StringBuilder s=new StringBuilder("Rapport indicatif — timecodes échantillonnés\n");
            for(CinemaAnalysis.Sample a:engine.analyzeVideo(getContentResolver(),uri,32,cancelled::get)){
                long ms=a.timeMs;
                s.append(String.format(Locale.FRANCE,"%02d:%02d.%03d · Groupe %d · %.3f%s%n",ms/60000,(ms/1000)%60,ms%1000,a.group,a.similarity,a.candidate?" · Rupture possible":""));
            }
            return s.toString();
        });
    }
    private interface Job{String call()throws Exception;}
    private void runTask(Job job){
        if(busy||destroyed)return;
        busy=true;cancelled.set(false);controls();result.setText("");status.setText("Traitement local en cours…");
        try{worker.execute(()->{
            String message;boolean ok;
            try{message=job.call();ok=true;}
            catch(Exception|LinkageError e){message=e.getMessage()==null?"Traitement impossible":e.getMessage();ok=false;}
            final String output=message;final boolean success=ok;
            runOnUiThread(()->{
                if(destroyed)return;
                busy=false;status.setText(success?"Terminé":cancelled.get()?"Annulé":"Échec");
                result.setText(output);controls();
            });
        });}catch(RejectedExecutionException e){busy=false;controls();status.setText("Moteur indisponible.");}
    }
    @Override protected void onDestroy(){destroyed=true;cancelled.set(true);worker.shutdown();super.onDestroy();}
}
