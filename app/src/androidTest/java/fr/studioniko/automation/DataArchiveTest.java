package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import android.content.Context;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import org.json.JSONObject;
import com.chaquo.python.Python;
import com.chaquo.python.PyObject;
import com.chaquo.python.android.AndroidPlatform;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class DataArchiveTest {
    private JSONObject read(FileInbox inbox,PyObject bridge,byte[] raw,String fmt)throws Exception{
        String id=inbox.deposit(new ByteArrayInputStream(raw),"fixture."+fmt,"application/octet-stream",()->false);
        JSONObject report=new JSONObject(bridge.callAttr("extract_document",id,fmt).toString());
        assertTrue(report.getBoolean("originalPreserved"));assertFalse(report.getBoolean("truncated"));
        return new JSONObject(report.getString("text"));
    }
    @Test public void actualAndroidDataAndArchives()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File root=new File(c.getCacheDir(),"data-test-"+java.util.UUID.randomUUID());assertTrue(root.mkdirs());
        FileInbox inbox=new FileInbox(new File(root,"inbox"));
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(c));}
        PyObject bridge=Python.getInstance().getModule("android_bridge").callAttr("Bridge",root.getAbsolutePath());
        assertEquals(2,read(inbox,bridge,"a,b\nx,1\ny,2\n".getBytes(StandardCharsets.UTF_8),"csv").getInt("rows"));
        assertEquals(2,read(inbox,bridge,"{}\n{}\n".getBytes(StandardCharsets.UTF_8),"jsonl").getInt("records"));
        ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] raw="Niko archive\n".getBytes(StandardCharsets.UTF_8);
        try(ZipOutputStream z=new ZipOutputStream(b)){z.putNextEntry(new ZipEntry("file.txt"));z.write(raw);z.closeEntry();}
        assertEquals(1,read(inbox,bridge,b.toByteArray(),"zip").getInt("filesVerified"));
        b.reset();try(GZIPOutputStream g=new GZIPOutputStream(b)){g.write(raw);}
        assertEquals(raw.length,read(inbox,bridge,b.toByteArray(),"gz").getInt("uncompressedBytes"));
        assertEquals(raw.length,read(inbox,bridge,Base64.decode("QlpoOTFBWSZTWQUU8ogAAAFVgAAQQAAAASpokQAgADEDQNAgAMlc8A7nAl/F3JFOFCQBRTyiAA==",Base64.DEFAULT),"bz2").getInt("uncompressedBytes"));
        assertEquals(raw.length,read(inbox,bridge,Base64.decode("/Td6WFoAAATm1rRGAgAhARYAAAB0L+WjAQAMTmlrbyBhcmNoaXZlCgAAAABCwrgNlbYdmgABJQ1xGcS2H7bzfQEAAAAABFla",Base64.DEFAULT),"xz").getInt("uncompressedBytes"));
    }
    @Test public void actualAndroidRegistryAndNewWriters()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File root=new File(c.getCacheDir(),"registry-test-"+java.util.UUID.randomUUID());assertTrue(root.mkdirs());
        FileInbox inbox=new FileInbox(new File(root,"inbox"));
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(c));}
        PyObject bridge=Python.getInstance().getModule("android_bridge").callAttr("Bridge",root.getAbsolutePath());
        JSONObject envelope=new JSONObject(bridge.callAttr("request","/api/files/registry","").toString());
        assertEquals(200,envelope.getInt("status"));
        JSONObject summary=envelope.getJSONObject("value").getJSONObject("summary");
        assertEquals(85,summary.getInt("registered"));assertEquals(55,summary.getInt("operational"));
        assertEquals(58,summary.getInt("signatureKinds"));assertEquals(56,summary.getInt("signatureExtensions"));assertEquals(34,summary.getInt("creation"));
        for(String fmt:new String[]{"tar","tar.xz","tar.bz2"}){
            byte[] data=bridge.callAttr("create_file",fmt,"{\"note.txt\":\"Studio Niko\"}").toJava(byte[].class);
            assertEquals(1,read(inbox,bridge,data,fmt).getInt("filesVerified"));
        }
        for(String fmt:new String[]{"xz","bz2"}){
            byte[] data=bridge.callAttr("create_file",fmt,"Studio Niko").toJava(byte[].class);
            assertEquals(11,read(inbox,bridge,data,fmt).getInt("uncompressedBytes"));
        }
        byte[] lines=bridge.callAttr("create_file","jsonl","[{\"a\":1},{\"a\":2}]").toJava(byte[].class);
        assertEquals(2,read(inbox,bridge,lines,"jsonl").getInt("records"));
    }
}
