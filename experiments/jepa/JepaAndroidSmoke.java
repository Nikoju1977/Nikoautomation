package fr.studioniko.automation;

import android.app.Instrumentation;
import android.os.Bundle;
import java.io.*;
import java.util.Arrays;
import fr.studioniko.automation.jepalab.JepaLab;

/** Packaged only in the debug emulator qualification APK. */
public final class JepaAndroidSmoke extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            File root=getTargetContext().getFilesDir();
            File source=new File(root,"smoke-model.gguf");
            JepaModelStore store=new JepaModelStore(root);
            try(InputStream in=new FileInputStream(source)){store.install(in,()->false);}
            if(!source.delete())throw new IOException("Temporary fixture not deleted");
            byte[] rgb=new byte[384*384*3];
            try(DataInputStream in=new DataInputStream(new FileInputStream(new File(root,"smoke-frame.rgb")))){
                in.readFully(rgb);if(in.read()!=-1)throw new IOException("Frame too long");
            }
            float[] a=JepaLab.encode(store.model(),rgb,1,1);
            float[] b=JepaLab.encode(store.model(),rgb,1,1);
            VisualMemory memory=new VisualMemory(root);
            memory.put("smoke","Synthetic frame",a,()->false);
            var hits=memory.search(b,1,()->false);
            if(a.length!=768||hits.size()!=1||!hits.get(0).id.equals("smoke")||hits.get(0).score<0.999)
                throw new AssertionError("Retrieval failed");
            if(CinemaAnalysis.analyze(new long[]{0,1000},Arrays.asList(a,b)).get(1).candidate)
                throw new AssertionError("Unexpected discontinuity");
            result.putString("stream","\nJEPA_ANDROID_REAL_INFERENCE_PASS cosine="+hits.get(0).score+"\n");
            finish(android.app.Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("stream","\nJEPA_ANDROID_REAL_INFERENCE_FAIL "+failure+"\n");
            finish(android.app.Activity.RESULT_CANCELED,result);
        }
    }
}
