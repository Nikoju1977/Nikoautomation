package fr.studioniko.automation;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import android.graphics.Color;
import com.google.android.filament.*;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.utils.ModelViewer;
import com.google.android.filament.utils.Utils;
import java.io.*;
import java.nio.ByteBuffer;

/** Private, temporary geometry viewer. Filament ModelViewer owns its engine and frees it on detach. */
public final class MeshViewerActivity extends Activity {
    private ModelViewer viewer;
    private SurfaceView surface;
    private TextView status;
    private File copy;
    private ResourceGuard resources;
    private boolean running=false,paused=false;
    private long lastFrame=0,lastCheck=0;
    private volatile int renderableCount=0;
    private volatile int readyFrames=0;
    private String failure="";
    private final Choreographer.FrameCallback frame=new Choreographer.FrameCallback(){
        @Override public void doFrame(long now){
            if(!running||viewer==null)return;
            try{
                long ms=SystemClock.elapsedRealtime();
                if(ms-lastCheck>=1000){lastCheck=ms;org.json.JSONObject r=resources.snapshot(0);
                    if(r.getInt("threads")<1||r.getLong("availableMiB")<512)throw new IOException("Ressources critiques : aperçu arrêté");
                }
                // Cap at approximately 30 fps (lower in 60Hz callbacks due to frame alignment).
                if(now-lastFrame>=32000000L){lastFrame=now;viewer.render(now);
                    renderableCount=viewer.getScene().getRenderableCount();
                    if(renderableCount>0){readyFrames++;if(readyFrames==1)status.setText("Filament · "+renderableCount+" entité(s) · rotation / pincement / déplacement");}
                }
                Choreographer.getInstance().postFrameCallback(this);
            }catch(Exception|LinkageError e){fail(e);}
        }
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.rgb(16,18,20));
        Button close=new Button(this);close.setText("Fermer l’aperçu");close.setOnClickListener(v->finish());root.addView(close);
        status=new TextView(this);status.setPadding(16,8,16,8);status.setTextColor(Color.WHITE);status.setText("Chargement 3D local");root.addView(status);
        surface=new SurfaceView(this);root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        resources=new ResourceGuard(this);
        try{
            String name=getIntent().getStringExtra("mesh");
            if(name==null||!name.matches("niko-preview-[0-9]+\\.glb"))throw new IOException("Copie temporaire invalide");
            File dir=getCacheDir().getCanonicalFile();File f=new File(dir,name).getCanonicalFile();
            if(!dir.equals(f.getParentFile())||!f.isFile()||f.length()<12||f.length()>16777216)throw new IOException("Copie GLB indisponible");
            copy=f;
            org.json.JSONObject r=resources.snapshot(0);
            if(r.getInt("threads")<1||r.getLong("availableMiB")<768)throw new IOException("Mémoire insuffisante");
            byte[] raw=new byte[(int)copy.length()];
            try(DataInputStream in=new DataInputStream(new FileInputStream(copy))){in.readFully(raw);if(in.read()!=-1)throw new IOException("Copie modifiée");}
            if(raw[0]!='g'||raw[1]!='l'||raw[2]!='T'||raw[3]!='F')throw new IOException("Signature GLB invalide");
            Utils.INSTANCE.init();
            Engine engine=Engine.create();
            viewer=new ModelViewer(surface,engine,new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK),null);
            viewer.getView().setShadowingEnabled(false);
            if(getIntent().getBooleanExtra("materialPreview",false)){
                LightManager lm=engine.getLightManager();
                int light=lm.getInstance(viewer.getLight());
                lm.setDirection(light,-0.25f,-0.4f,-0.88f);
                lm.setIntensity(light,80000f);
            }
            Renderer.ClearOptions clear=new Renderer.ClearOptions();clear.clear=true;clear.clearColor=new float[]{0.035f,0.045f,0.06f,1f};viewer.getRenderer().setClearOptions(clear);
            viewer.loadModelGlb(ByteBuffer.wrap(raw));
            if(viewer.getAsset()==null)throw new IOException("Filament a refusé le modèle");
            if(viewer.getAsset().getResourceUris().length!=0)throw new IOException("Ressource externe interdite");
            // Frame geometry at the default orbit target (0,0,-4), without modifying the GLB.
            float[] c=viewer.getAsset().getBoundingBox().getCenter(),h=viewer.getAsset().getBoundingBox().getHalfExtent();
            float extent=Math.max(h[0],Math.max(h[1],h[2]));
            if(!Float.isFinite(extent)||extent<=0)throw new IOException("Bornes du modèle invalides");
            float scale=1f/extent;
            if(!Float.isFinite(scale))throw new IOException("Échelle invalide");
            float tx=-scale*c[0],ty=-scale*c[1],tz=-4f-scale*c[2];
            if(!Float.isFinite(tx)||!Float.isFinite(ty)||!Float.isFinite(tz))throw new IOException("Centre du modèle invalide");
            TransformManager tm=engine.getTransformManager();
            tm.setTransform(tm.getInstance(viewer.getAsset().getRoot()),new float[]{scale,0,0,0,0,scale,0,0,0,0,scale,0,tx,ty,tz,1});
            surface.setOnTouchListener(viewer);
        }catch(Exception|LinkageError e){fail(e);}
    }
    private void fail(Throwable e){running=false;failure=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();if(status!=null)status.setText("Aperçu indisponible : "+failure);Choreographer.getInstance().removeFrameCallback(frame);}
    @Override protected void onResume(){super.onResume();paused=false;if(viewer!=null&&failure.isEmpty()&&!running){running=true;Choreographer.getInstance().postFrameCallback(frame);}}
    @Override protected void onPause(){paused=true;running=false;Choreographer.getInstance().removeFrameCallback(frame);super.onPause();}
    @Override protected void onStop(){super.onStop();if(!isChangingConfigurations())finish();}
    @Override protected void onDestroy(){running=false;Choreographer.getInstance().removeFrameCallback(frame);if(copy!=null)copy.delete();super.onDestroy();}
    int renderedEntities(){return renderableCount;}
    int renderedFrames(){return readyFrames;}
    String error(){return failure;}
}
