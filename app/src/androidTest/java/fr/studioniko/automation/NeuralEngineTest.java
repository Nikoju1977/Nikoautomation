package fr.studioniko.automation;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONObject;
import ai.onnxruntime.OrtProvider;
import java.util.EnumSet;
import java.io.IOException;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class NeuralEngineTest{
    private JSONObject resources(int threads,long ram,int thermal)throws Exception{return new JSONObject().put("threads",threads).put("availableMiB",ram).put("thermal",thermal);}
    @Test public void actualCpuAndAuto()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        for(String provider:new String[]{"cpu","auto"}){
            JSONObject r=NeuralEngine.selfTest(ctx,provider,resources(2,2000,0),()->false);
            assertTrue(r.getBoolean("ok"));assertEquals("1.20.0",r.getString("version"));
            assertEquals(4.0,r.getJSONArray("floatOutput").getDouble(0),0.001);
            assertEquals(6.0,r.getJSONArray("quantOutput").getDouble(1),0.001);
            assertFalse(r.getBoolean("hardwareVerified"));
        }
    }
    @Test public void rejectedResourcesAndProviders()throws Exception{
        EnumSet<OrtProvider> cpu=EnumSet.of(OrtProvider.CPU);
        assertEquals("cpu",NeuralEngine.plan("auto",resources(1,800,0),cpu).provider);
        assertEquals("xnnpack",NeuralEngine.plan("auto",resources(3,2000,0),EnumSet.of(OrtProvider.CPU,OrtProvider.XNNPACK)).provider);
        try{NeuralEngine.plan("nnapi",resources(3,2000,0),cpu);fail("Unavailable provider");}catch(IOException expected){}
        try{NeuralEngine.plan("auto",resources(0,2000,0),cpu);fail("Critical resources");}catch(IOException expected){}
        try{NeuralEngine.plan("cpu",resources(2,700,0),cpu);fail("Low RAM");}catch(IOException expected){}
        try{NeuralEngine.selfTest(InstrumentationRegistry.getInstrumentation().getTargetContext(),"cpu",resources(2,2000,0),()->true);fail("Cancellation ignored");}catch(IOException expected){}
    }
}
