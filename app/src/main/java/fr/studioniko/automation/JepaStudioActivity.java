package fr.studioniko.automation;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import android.text.InputFilter;
import android.graphics.Color;
import android.view.View;
import android.widget.*;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Experimental native UI. Not registered in the production manifest. */
public final class JepaStudioActivity extends Activity {
    private static final int MODEL=1, REMEMBER=2, SEARCH=3, CINEMA=4, QUICK=5, EXPORT=6;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private boolean busy, destroyed;
    private int picking;
    private String lastReport="";
    private JepaEngine engine;
    private LinearLayout panel;
    private EditText id,label,filter;
    private Spinner threshold;
    private CheckBox alternativeGallery;
    private TextView status,result;
    private Button model,modelAlternate,remember,search,browse,cinema,quick,export,forget,craft,cancel;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        engine=new JepaEngine(getApplicationContext());
        if(state!=null){
            picking=state.getInt("picking",0);
            lastReport=state.getString("lastReport","");
        }
        ScrollView scroll=new ScrollView(this);
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(16*getResources().getDisplayMetrics().density);
        panel.setPadding(p,p,p,p);panel.setBackgroundColor(Color.rgb(15,18,24));
        scroll.addView(panel);setContentView(scroll);
        TextView title=text("NIKO / VISION STUDIO",24);
        title.setTextColor(Color.rgb(118,222,193));
        text("LAB • Vision locale et dérushage",16);
        text("Galerie locale : choisissez vos photos et vidéos. Aucun original n’est copié. Les scores visuels ne sont pas des certitudes.",14);
        craft=button("Ouvrir NIKO CRAFT — montage MP4",()->startActivity(new Intent(this,CraftStudioActivity.class)));
        model=button("Importer le GGUF autorisé",()->pick(MODEL,"*/*"));
        modelAlternate=button("Autre sélecteur de fichiers (GGUF)",()->pick(MODEL,"*/*",true));
        id=new EditText(this);id.setHint("Identifiant unique (ex. plan-001)");id.setSingleLine(true);id.setFilters(new InputFilter[]{new InputFilter.LengthFilter(128)});panel.addView(id);
        label=new EditText(this);label.setHint("Libellé de la référence");label.setSingleLine(true);label.setFilters(new InputFilter[]{new InputFilter.LengthFilter(256)});panel.addView(label);
        alternativeGallery=new CheckBox(this);
        alternativeGallery.setText("Utiliser Fichiers au lieu de Galerie");
        alternativeGallery.setTextColor(Color.rgb(232,237,245));panel.addView(alternativeGallery);
        remember=button("Galerie • Mémoriser une photo (JEPA)",()->pick(REMEMBER,"image/*"));
        remember.setOnLongClickListener(v->{pick(REMEMBER,"image/*",true);return true;});
        TextView searchHeading=text("RECHERCHE LOCALE",18);searchHeading.setTextColor(Color.rgb(118,222,193));
        filter=new EditText(this);filter.setHint("Mots-clés : identifiant ou libellé");
        filter.setSingleLine(true);filter.setFilters(new InputFilter[]{new InputFilter.LengthFilter(256)});
        panel.addView(filter);
        text("Seuil cosinus (indicatif, pas une probabilité)",14);
        threshold=new Spinner(this);
        ArrayAdapter<String> options=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
            new String[]{"Tous les scores","≥ 0,50","≥ 0,75","≥ 0,90"});
        options.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        threshold.setAdapter(options);panel.addView(threshold);
        browse=button("Rechercher par mots-clés / voir les références",()->{
            final String q=filter.getText().toString();
            runTask(()->{
                VisualMemory.Results<VisualMemory.Listing> found=engine.listReferences(q,50,cancelled::get);
                StringBuilder s=new StringBuilder(summary(found.indexed,found.matched,found.items.size()));
                for(VisualMemory.Listing hit:found.items)s.append(hit.id).append(" · ").append(hit.label).append('\n');
                return s.toString();
            });
        });
        search=button("Galerie • Chercher des photos similaires (JEPA)",()->pick(SEARCH,"image/*"));
        search.setOnLongClickListener(v->{pick(SEARCH,"image/*",true);return true;});
        forget=button("Supprimer la référence",()->{
            final String key=id.getText().toString().trim();
            new android.app.AlertDialog.Builder(this).setTitle("Supprimer la référence ?")
                .setMessage(key).setNegativeButton("Annuler",null)
                .setPositiveButton("Supprimer",(d,b)->runTask(()->engine.forgetImage(key,cancelled::get)?"Référence supprimée":"Référence introuvable")).show();
        });
        TextView cineHeading=text("DÉRUSHAGE VIDÉO",18);cineHeading.setTextColor(Color.rgb(118,222,193));
        quick=button("Galerie • Dérushage rapide sans GGUF (10 min max.)",()->pick(QUICK,"video/*"));
        quick.setOnLongClickListener(v->{pick(QUICK,"video/*",true);return true;});
        cinema=button("Galerie • Analyse visuelle JEPA (10 min max.)",()->pick(CINEMA,"video/*"));
        cinema.setOnLongClickListener(v->{pick(CINEMA,"video/*",true);return true;});
        export=button("Enregistrer le dernier rapport (.md)",()->pickExport());
        cancel=button("Annuler le traitement",()->{cancelled.set(true);status.setText("Annulation demandée ; attente de la fin de l'appel natif.");});
        status=text("Prêt. Le dérushage rapide ne nécessite pas de GGUF. JEPA nécessite le modèle Q8_0.",15);
        result=text(lastReport,14);result.setTextIsSelectable(true);
        if(state!=null){
            id.setText(state.getString("id",""));
            label.setText(state.getString("label",""));
            filter.setText(state.getString("filter",""));
            threshold.setSelection(Math.max(0,Math.min(3,state.getInt("threshold",0))));
            alternativeGallery.setChecked(state.getBoolean("alternativeGallery",false));
        }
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
        for(Button b:new Button[]{model,modelAlternate,remember,search,browse,cinema,quick,export,forget,craft})b.setEnabled(enabled);
        filter.setEnabled(enabled);threshold.setEnabled(enabled);alternativeGallery.setEnabled(enabled);
        cinema.setEnabled(enabled&&Build.VERSION.SDK_INT>=27);
        quick.setEnabled(enabled&&Build.VERSION.SDK_INT>=27);
        export.setEnabled(enabled&&!lastReport.isEmpty());
        id.setEnabled(enabled);label.setEnabled(enabled);cancel.setEnabled(busy&&!cancelled.get());
    }
    private void pick(int kind,String mime){pick(kind,mime,kind!=MODEL&&alternativeGallery.isChecked());}
    private void pick(int kind,String mime,boolean alternate){
        if(busy||picking!=0)return;
        if(kind==REMEMBER&&!id.getText().toString().trim().matches("[A-Za-z0-9._-]{1,128}")){
            status.setText("Choisir un identifiant unique valide.");return;
        }
        picking=kind;controls();
        boolean gallery=kind!=MODEL&&!alternate&&Build.VERSION.SDK_INT>=33;
        if(gallery){
            Intent photoPicker=new Intent(MediaStore.ACTION_PICK_IMAGES);
            photoPicker.setType(mime);
            photoPicker.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
            photoPicker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivityForResult(photoPicker,kind);return;}
            catch(android.content.ActivityNotFoundException|SecurityException ignored){
                // Fallback to the document provider, still scoped to the chosen URI.
            }
        }
        Intent intent=new Intent(alternate?Intent.ACTION_GET_CONTENT:Intent.ACTION_OPEN_DOCUMENT);
        intent.setType(mime);intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if(kind==MODEL&&!alternate&&Build.VERSION.SDK_INT>=26)
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Documents"));
        try{startActivityForResult(intent,kind);}catch(RuntimeException e){picking=0;controls();status.setText("Sélecteur indisponible.");}
    }
    private void pickExport(){
        if(busy||picking!=0||lastReport.isEmpty())return;
        picking=EXPORT;controls();
        Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        save.setType("text/markdown");save.addCategory(Intent.CATEGORY_OPENABLE);
        save.putExtra(Intent.EXTRA_TITLE,"NIKO-Vision-rapport.md");
        save.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        save.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try{startActivityForResult(save,EXPORT);}
        catch(RuntimeException e){picking=0;controls();status.setText("Sélecteur d’export indisponible.");}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("picking",picking);out.putString("lastReport",lastReport);
        out.putString("id",id.getText().toString());out.putString("label",label.getText().toString());
        out.putString("filter",filter.getText().toString());out.putInt("threshold",threshold.getSelectedItemPosition());
        out.putBoolean("alternativeGallery",alternativeGallery.isChecked());
        super.onSaveInstanceState(out);
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request!=picking)return;
        picking=0;controls();
        if(code!=RESULT_OK||data==null||data.getData()==null)return;
        final Uri uri=data.getData();
        final String key=id.getText().toString().trim(),name=label.getText().toString().trim();
        if(!"content".equals(uri.getScheme())){status.setText("Sélection non prise en charge.");return;}
        if(request==EXPORT){
            final String content=lastReport;
            if(content.isEmpty()){status.setText("Aucun rapport à exporter.");return;}
            runTask(()->{
                JepaModelStore.check(cancelled::get);
                try(OutputStream output=getContentResolver().openOutputStream(uri,"wt")){
                    if(output==null)throw new IOException("Destination inaccessible");
                    output.write(content.getBytes(StandardCharsets.UTF_8));output.flush();
                }
                return "Rapport enregistré.\n"+content;
            });
        }
        else if(request==QUICK)runTask(()->engine.quickVideo(getContentResolver(),uri,cancelled::get),true);
        else if(request==MODEL)runTask(()->{engine.importModel(getContentResolver(),uri,cancelled::get);return "Modèle vérifié et importé.";});
        else if(request==REMEMBER)runTask(()->{engine.rememberImage(getContentResolver(),uri,key,name,cancelled::get);return "Référence mémorisée : "+key;});
        else if(request==SEARCH){
            final String q=filter.getText().toString();
            final double min=new double[]{-1.0,0.50,0.75,0.90}[Math.max(0,threshold.getSelectedItemPosition())];
            runTask(()->{
                VisualMemory.Results<VisualMemory.Hit> found=engine.findSimilar(getContentResolver(),uri,50,min,q,cancelled::get);
                StringBuilder s=new StringBuilder("Références similaires\n").append(summary(found.indexed,found.matched,found.items.size()));
                int rank=0;
                for(VisualMemory.Hit hit:found.items)
                    s.append(String.format(Locale.FRANCE,"%d. %s · %s · cosinus %.3f%n",++rank,hit.id,hit.label,hit.score));
                return s.toString();
            });
        }
        else if(request==CINEMA)runTask(()->{
            StringBuilder s=new StringBuilder("# Vision LAB — JEPA\n\nRapport indicatif — timecodes échantillonnés\n");
            for(CinemaAnalysis.Sample a:engine.analyzeVideo(getContentResolver(),uri,32,cancelled::get)){
                long ms=a.timeMs;
                s.append(String.format(Locale.FRANCE,"%02d:%02d.%03d · Groupe %d · %.3f%s%n",ms/60000,(ms/1000)%60,ms%1000,a.group,a.similarity,a.candidate?" · Rupture possible":""));
            }
            return s.toString();
        },true);
    }
    private static String summary(int indexed,int matched,int shown){
        if(indexed==0)return "Mémoire vide : mémoriser une première image.\n";
        if(matched==0)return "Aucune référence correspondante sur "+indexed+". Modifier les mots-clés ou le seuil.\n";
        return shown+" affichée(s) sur "+matched+" correspondance(s) ; "+indexed+" référence(s) enregistrée(s).\n";
    }
    private static String explain(Throwable e){
        String message=e.getMessage()==null?"Traitement impossible":e.getMessage();
        if(e instanceof SecurityException||message.contains("has no access")||message.contains("Permission Denial"))
            return "Accès refusé par Android. Pour une photo ou vidéo, réessayez via Galerie ou cochez Utiliser Fichiers. Pour un GGUF, copiez-le dans Documents et essayez l’autre sélecteur. Aucun accès global n’est requis.";
        return message;
    }
    private interface Job{String call()throws Exception;}
    private void runTask(Job job){runTask(job,false);}
    private void runTask(Job job,boolean report){
        if(busy||destroyed)return;
        busy=true;cancelled.set(false);controls();result.setText("");status.setText("Traitement local en cours…");
        try{worker.execute(()->{
            String message;boolean ok;
            try{message=job.call();if(report)JepaModelStore.check(cancelled::get);ok=true;}
            catch(Exception|LinkageError e){message=explain(e);ok=false;}
            final String output=message;final boolean success=ok;
            runOnUiThread(()->{
                if(destroyed)return;
                busy=false;status.setText(success?"Terminé":cancelled.get()?"Annulé":"Échec");
                if(success&&report)lastReport=output;
                result.setText(output);controls();
            });
        });}catch(RejectedExecutionException e){busy=false;controls();status.setText("Moteur indisponible.");}
    }
    @Override protected void onDestroy(){destroyed=true;cancelled.set(true);worker.shutdown();super.onDestroy();}
}


