package fr.studioniko.automation;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Original mobile editing workspace; real export is the bounded lossless craft backend. */
public final class CraftStudioActivity extends Activity {
    private static final int PICK=20,SAVE=21;
    private final CraftTimeline timeline=new CraftTimeline();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private CraftRenderer renderer;
    private boolean busy,destroyed;
    private int picking;
    private CraftRenderer.Rendered rendered;
    private LinearLayout panel;
    private Spinner selector;
    private EditText in,out,splitAt;
    private TextView total,status,result;
    private Button gallery,files,up,down,trim,split,remove,undo,redo,render,save,cancel;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);renderer=new CraftRenderer(getApplicationContext());
        if(state!=null){
            try{
                ArrayList<String> sources=state.getStringArrayList("sources");
                long[] ranges=state.getLongArray("ranges");
                if(sources!=null&&ranges!=null&&ranges.length==sources.size()*3){
                    List<CraftTimeline.Clip> clips=new ArrayList<>();
                    for(int i=0;i<sources.size();i++)clips.add(new CraftTimeline.Clip(sources.get(i),ranges[3*i],ranges[3*i+1],ranges[3*i+2]));
                    timeline.restore(clips);
                }
                picking=state.getInt("picking",0);
            }catch(RuntimeException ignored){picking=0;}
        }
        ScrollView scroll=new ScrollView(this);panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);panel.setBackgroundColor(Color.rgb(15,18,24));
        int p=(int)(16*getResources().getDisplayMetrics().density);panel.setPadding(p,p,p,p);
        scroll.addView(panel);setContentView(scroll);
        TextView title=text("NIKO / CRAFT ENGINE",24);title.setTextColor(Color.rgb(118,222,193));
        text("Montage local • insertion, découpe, ordre et export MP4",16);
        text("Mode rapide : clips H.264 + AAC compatibles (ou tous sans audio). Découpes alignées sur les images clés. Aucun réencodage, fondu ou mixage dans ce mode.",14);
        gallery=button("Ajouter une vidéo depuis Galerie",()->pick(false));
        files=button("Ajouter une vidéo depuis Fichiers",()->pick(true));
        total=text("",16);
        selector=new Spinner(this);panel.addView(selector);
        selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){showRange();controls();}
            @Override public void onNothingSelected(AdapterView<?> parent){controls();}
        });
        in=numberField("Début source (secondes)");out=numberField("Fin source (secondes)");
        trim=button("Appliquer la plage",()->edit(()->timeline.trim(selected(),seconds(in),seconds(out)),selected()));
        splitAt=numberField("Couper à (seconde source)");
        split=button("Scinder le clip",()->edit(()->timeline.split(selected(),seconds(splitAt)),selected()));
        up=button("Monter le clip",()->{int i=selected();if(i>0)edit(()->timeline.move(i,i-1),i-1);});
        down=button("Descendre le clip",()->{int i=selected();if(i>=0&&i+1<timeline.clips().size())edit(()->timeline.move(i,i+1),i+1);});
        remove=button("Retirer de la timeline",()->edit(()->timeline.remove(selected()),selected()));
        undo=button("Annuler la modification",()->edit(()->timeline.undo(),selected()));
        redo=button("Rétablir la modification",()->edit(()->timeline.redo(),selected()));
        render=button("Produire le MP4 local",()->{
            final List<CraftTimeline.Clip> clips=timeline.clips();
            run(()->renderer.render(clips,cancelled::get,s->runOnUiThread(()->{
                if(!destroyed)status.setText(s);
            })),output->{
                discard();rendered=output;result.setText(output.report);
                status.setText("MP4 contrôlé. Enregistre-le avec le bouton suivant.");
            });
        });
        save=button("Enregistrer le MP4 sur le téléphone",this::pickSave);
        cancel=button("Annuler le traitement",()->{cancelled.set(true);status.setText("Annulation demandée ; nettoyage en cours…");});
        status=text("Prêt. Les originaux ne sont pas modifiés.",15);
        result=text("",14);result.setTextIsSelectable(true);
        refresh(state==null?0:state.getInt("selected",0));
    }
    private TextView text(String value,int sp){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(Color.rgb(232,237,245));panel.addView(t);return t;
    }
    private Button button(String title,Runnable run){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setOnClickListener(v->run.run());panel.addView(b);return b;
    }
    private EditText numberField(String hint){
        EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});panel.addView(e);return e;
    }
    private int selected(){return selector.getSelectedItemPosition();}
    private static long seconds(EditText input){
        try{return new BigDecimal(input.getText().toString().trim().replace(',','.')).movePointRight(6).longValueExact();}
        catch(ArithmeticException|NumberFormatException e){throw new IllegalArgumentException("Timecode invalide");}
    }
    private static String secondsText(long us){return BigDecimal.valueOf(us,6).stripTrailingZeros().toPlainString();}
    private void showRange(){
        if(in==null||out==null||splitAt==null)return;
        int i=selected();List<CraftTimeline.Clip> clips=timeline.clips();
        if(i<0||i>=clips.size()){in.setText("");out.setText("");splitAt.setText("");return;}
        CraftTimeline.Clip c=clips.get(i);
        in.setText(secondsText(c.inUs));out.setText(secondsText(c.outUs));
        splitAt.setText(secondsText(c.inUs+c.lengthUs()/2));
    }
    private void refresh(int position){
        ArrayList<String> labels=new ArrayList<>();
        int count=0;for(CraftTimeline.Clip c:timeline.clips())labels.add(String.format(Locale.FRANCE,
                "Clip %02d · %.3f — %.3f s",++count,c.inUs/1e6,c.outUs/1e6));
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);selector.setAdapter(adapter);
        if(!labels.isEmpty())selector.setSelection(Math.max(0,Math.min(position,labels.size()-1)));
        total.setText(String.format(Locale.FRANCE,"%d clip(s) · durée cible %.3f s",count,timeline.durationUs()/1e6));
        showRange();controls();
    }
    private void controls(){
        if(status==null)return;
        boolean ready=!busy&&!destroyed&&picking==0;
        int i=selected(),n=timeline.clips().size();boolean has=ready&&i>=0&&i<n;
        gallery.setEnabled(ready&&n<CraftTimeline.MAX_CLIPS);files.setEnabled(gallery.isEnabled());
        selector.setEnabled(has);in.setEnabled(has);out.setEnabled(has);splitAt.setEnabled(has);
        trim.setEnabled(has);split.setEnabled(has&&n<CraftTimeline.MAX_CLIPS);remove.setEnabled(has);
        up.setEnabled(has&&i>0);down.setEnabled(has&&i+1<n);
        undo.setEnabled(ready&&timeline.canUndo());redo.setEnabled(ready&&timeline.canRedo());
        render.setEnabled(ready&&n>0);save.setEnabled(ready&&rendered!=null);
        cancel.setEnabled(busy&&!cancelled.get());
    }
    private void discard(){
        if(rendered!=null){rendered.file.delete();rendered=null;}
    }
    private void edit(Runnable change,int next){
        if(busy||destroyed||picking!=0)return;
        try{change.run();discard();refresh(next);result.setText("");status.setText("Timeline mise à jour.");}
        catch(RuntimeException e){status.setText(e.getMessage()==null?"Modification refusée":e.getMessage());}
    }
    private void pick(boolean documents){
        if(busy||picking!=0)return;
        picking=PICK;controls();
        if(!documents&&Build.VERSION.SDK_INT>=33){
            Intent picker=new Intent(MediaStore.ACTION_PICK_IMAGES);picker.setType("video/*");
            picker.putExtra(Intent.EXTRA_LOCAL_ONLY,true);picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivityForResult(picker,PICK);return;}
            catch(android.content.ActivityNotFoundException|SecurityException ignored){}
        }
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);picker.setType("video/*");
        picker.addCategory(Intent.CATEGORY_OPENABLE);picker.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(picker,PICK);}catch(RuntimeException e){picking=0;controls();status.setText("Sélecteur indisponible");}
    }
    private void pickSave(){
        if(busy||picking!=0||rendered==null)return;
        picking=SAVE;controls();
        Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT);save.setType("video/mp4");
        save.addCategory(Intent.CATEGORY_OPENABLE);save.putExtra(Intent.EXTRA_TITLE,"NIKO-Craft-montage.mp4");
        save.putExtra(Intent.EXTRA_LOCAL_ONLY,true);save.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try{startActivityForResult(save,SAVE);}catch(RuntimeException e){picking=0;controls();status.setText("Destination indisponible");}
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request!=picking)return;picking=0;controls();
        if(code!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){status.setText("URI Android requise");return;}
        if(request==PICK){
            final String source=uri.toString();
            run(()->renderer.probe(source,cancelled::get),info->{
                timeline.add(source,info.durationUs);discard();refresh(timeline.clips().size()-1);
                result.setText("");status.setText("Vidéo ajoutée ; compatibilité entre clips contrôlée au rendu.");
            });
        }else if(request==SAVE&&rendered!=null){
            for(CraftTimeline.Clip clip:timeline.clips())if(clip.source.equals(uri.toString())){
                status.setText("Choisir un nouveau fichier, jamais un original.");return;
            }
            final File source=rendered.file;
            run(()->{
                long expected=source.length(),written=0;
                try(InputStream input=new FileInputStream(source);OutputStream output=getContentResolver().openOutputStream(uri,"wt")){
                    if(output==null)throw new IOException("Destination inaccessible");
                    byte[] bytes=new byte[64*1024];int n;
                    while((n=input.read(bytes))!=-1){
                        if(cancelled.get())throw new IOException("Export interrompu : le fichier de destination peut être incomplet");
                        output.write(bytes,0,n);written+=n;
                    }
                    output.flush();
                }catch(IOException|RuntimeException e){
                    throw new IOException("Copie échouée ou interrompue ; la destination peut être incomplète. "+e.getMessage(),e);
                }
                if(written!=expected)throw new IOException("Copie incomplète");
                return written;
            },bytes->status.setText("MP4 enregistré : "+bytes+" octets."));
        }else if(request==SAVE){
            status.setText("Rendu temporaire indisponible : produire le MP4 à nouveau.");
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){
        ArrayList<String> sources=new ArrayList<>();List<CraftTimeline.Clip> clips=timeline.clips();
        long[] ranges=new long[clips.size()*3];
        for(int i=0;i<clips.size();i++){
            CraftTimeline.Clip c=clips.get(i);sources.add(c.source);
            ranges[3*i]=c.durationUs;ranges[3*i+1]=c.inUs;ranges[3*i+2]=c.outUs;
        }
        state.putStringArrayList("sources",sources);state.putLongArray("ranges",ranges);
        state.putInt("picking",picking);state.putInt("selected",selected());super.onSaveInstanceState(state);
    }
    private interface Job<T>{T call()throws Exception;}
    private <T> void run(Job<T> job,Consumer<T> success){
        if(busy||destroyed)return;
        busy=true;cancelled.set(false);controls();status.setText("Traitement local…");
        try{worker.execute(()->{
            try{
                T value=job.call();runOnUiThread(()->{
                    if(destroyed){if(value instanceof CraftRenderer.Rendered)((CraftRenderer.Rendered)value).file.delete();return;}
                    busy=false;
                    try{success.accept(value);}
                    catch(RuntimeException e){if(value instanceof CraftRenderer.Rendered)((CraftRenderer.Rendered)value).file.delete();status.setText("Résultat refusé : "+e.getMessage());}
                    controls();
                });
            }catch(Exception|LinkageError e){runOnUiThread(()->{
                if(destroyed)return;busy=false;
                status.setText((cancelled.get()?"Annulé : ":"Échec : ")+(e.getMessage()==null?"traitement impossible":e.getMessage()));controls();
            });}
        });}catch(RejectedExecutionException e){busy=false;controls();status.setText("Moteur indisponible");}
    }
    @Override protected void onDestroy(){
        destroyed=true;cancelled.set(true);final CraftRenderer.Rendered out=rendered;rendered=null;
        if(out!=null){try{worker.execute(()->out.file.delete());}catch(RejectedExecutionException e){out.file.delete();}}
        worker.shutdown();super.onDestroy();
    }
}
