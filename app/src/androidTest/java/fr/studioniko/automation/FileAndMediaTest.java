package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import com.chaquo.python.Python;
import com.chaquo.python.PyObject;
import com.chaquo.python.android.AndroidPlatform;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class FileAndMediaTest {
    private static Context context(){return InstrumentationRegistry.getInstrumentation().getTargetContext();}
    @Test public void actualPrivateFileAndPythonBridge()throws Exception{
        Context c=context();File root=new File(c.getCacheDir(),"inbox-test-"+java.util.UUID.randomUUID());assertTrue(root.mkdirs());
        FileInbox inbox=new FileInbox(new File(root,"inbox"));
        String id=inbox.deposit(new ByteArrayInputStream("Bonjour Niko".getBytes(StandardCharsets.UTF_8)),"note.txt","text/plain",()->false);
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(c));}
        PyObject bridge=Python.getInstance().getModule("android_bridge").callAttr("Bridge",root.getAbsolutePath());
        JSONObject read=new JSONObject(bridge.callAttr("request","/api/inbox/read",new JSONObject().put("id",id).toString()).toString());
        assertEquals(200,read.getInt("status"));assertEquals("Bonjour Niko",read.getJSONObject("value").getString("text"));
        File zip=new File(root,"snapshot.zip");
        try{
            bridge.callAttr("export_snapshot",zip.getAbsolutePath());
            assertTrue(zip.length()>0);
            JSONObject verified=new JSONObject(bridge.callAttr("verify_snapshot",zip.getAbsolutePath()).toString());
            assertEquals(1,verified.getInt("documents"));assertFalse(verified.getBoolean("activated"));
            assertEquals("Bonjour Niko",new JSONObject(bridge.callAttr("request","/api/inbox/read",new JSONObject().put("id",id).toString()).toString()).getJSONObject("value").getString("text"));
        }finally{zip.delete();}
        byte[] raw=bridge.callAttr("create_file","wav","{\"hz\":440,\"seconds\":0.1}").toJava(byte[].class);
        assertEquals("RIFF",new String(raw,0,4,StandardCharsets.US_ASCII));
        JSONObject mcp=new JSONObject(bridge.callAttr("request","/api/mcp/call","{\"name\":\"uppercase\",\"input\":\"Niko\"}").toString());
        assertEquals("NIKO",mcp.getJSONObject("value").getJSONArray("content").getJSONObject(0).getString("text"));
    }
    @Test public void actualPdf()throws Exception{
        File f=File.createTempFile("niko-test-",".pdf",context().getCacheDir());try{MediaFiles.pdf(f,"Studio Niko\nDeuxième ligne");try(FileInputStream in=new FileInputStream(f)){byte[] prefix=new byte[5];assertEquals(5,in.read(prefix));assertEquals("%PDF-",new String(prefix,StandardCharsets.US_ASCII));}}finally{f.delete();}
    }
    private static void verifyMedia(File f,String mime)throws Exception{
        assertTrue(f.length()>0);MediaExtractor e=new MediaExtractor();try{e.setDataSource(f.getAbsolutePath());assertEquals(1,e.getTrackCount());assertEquals(mime,e.getTrackFormat(0).getString(MediaFormat.KEY_MIME));e.selectTrack(0);assertTrue(e.getSampleTime()>=0);}finally{e.release();}
    }
    @Test public void actualAudioAAC()throws Exception{
        File f=File.createTempFile("niko-test-",".m4a",context().getCacheDir());try{MediaFiles.audio(f,"{\"hz\":440,\"seconds\":0.1}");verifyMedia(f,MediaFormat.MIMETYPE_AUDIO_AAC);}finally{f.delete();}
    }
    @Test public void actualVideoH264()throws Exception{
        File f=File.createTempFile("niko-test-",".mp4",context().getCacheDir());try{MediaFiles.video(f,"Studio Niko");verifyMedia(f,MediaFormat.MIMETYPE_VIDEO_AVC);}finally{f.delete();}
    }
}
