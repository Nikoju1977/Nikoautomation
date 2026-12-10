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
        assertEquals(114,summary.getInt("registered"));assertEquals(92,summary.getInt("operational"));
        assertEquals(58,summary.getInt("signatureKinds"));assertEquals(56,summary.getInt("signatureExtensions"));assertEquals(71,summary.getInt("creation"));
        String cfg="{\"studio\":{\"name\":\"Niko\"}}";
        assertEquals("[studio]\nname = Niko\n\n",new String(bridge.callAttr("create_file","ini",cfg).toJava(byte[].class),StandardCharsets.UTF_8));
        assertEquals("[studio]\nname = \"Niko\"\n\n",new String(bridge.callAttr("create_file","toml",cfg).toJava(byte[].class),StandardCharsets.UTF_8));
        byte[] plist=bridge.callAttr("create_file","plist",cfg).toJava(byte[].class);
        assertEquals("bplist00",new String(plist,0,8,StandardCharsets.US_ASCII));
        String track="{\"name\":\"Niko\",\"points\":[[0,1],[2,3]]}";
        assertTrue(new String(bridge.callAttr("create_file","gpx",track).toJava(byte[].class),StandardCharsets.UTF_8).contains("lat=\"1.00000000\" lon=\"0.00000000\""));
        assertTrue(new String(bridge.callAttr("create_file","kml",track).toJava(byte[].class),StandardCharsets.UTF_8).contains("0.00000000,1.00000000 2.00000000,3.00000000"));
        assertEquals("LineString",new JSONObject(new String(bridge.callAttr("create_file","geojson",track).toJava(byte[].class),StandardCharsets.UTF_8)).getJSONObject("geometry").getString("type"));
        assertTrue(new String(bridge.callAttr("create_file","cube","{\"size\":2,\"gamma\":[1,1,1]}").toJava(byte[].class),StandardCharsets.US_ASCII).startsWith("LUT_3D_SIZE 2\n"));
        assertTrue(new String(bridge.callAttr("create_file","edl","{\"fps\":24,\"record_start\":0,\"shots\":[{\"reel\":\"A\",\"start\":0,\"end\":24}]}").toJava(byte[].class),StandardCharsets.US_ASCII).contains("00:00:00:00 00:00:01:00 00:00:00:00 00:00:01:00"));
        assertEquals("OFF\n3 1 0\n0 0 0\n1 0 0\n0 1 0\n3 0 1 2\n",new String(bridge.callAttr("create_file","off","{\"vertices\":[[0,0,0],[1,0,0],[0,1,0]],\"faces\":[[0,1,2]]}").toJava(byte[].class),StandardCharsets.US_ASCII));
        assertTrue(new String(bridge.callAttr("create_file","mtl","{\"name\":\"Niko\",\"diffuse\":[1,0,0],\"specular\":[0,0,0],\"shininess\":32,\"opacity\":1}").toJava(byte[].class),StandardCharsets.US_ASCII).startsWith("newmtl Niko\n"));
        for(String fmt:new String[]{"ass","lrc","au","caf","pam","xpm","ics","vcf","hdr","ora","fits","icns","xml","rtf","xmp","dxf","exr","avi"}){
            org.json.JSONArray catalog=new JSONObject(bridge.callAttr("request","/api/files/formats","").toString()).getJSONArray("value");
            String example=null;for(int n=0;n<catalog.length();n++){JSONObject item=catalog.getJSONObject(n);if(fmt.equals(item.getString("id")))example=item.getString("example");}
            assertNotNull(fmt,example);assertTrue(fmt,bridge.callAttr("create_file",fmt,example).toJava(byte[].class).length>0);
        }
        String cues="[{\"start_ms\":0,\"end_ms\":1500,\"text\":\"Bonjour Niko\"}]";
        assertEquals("1\n00:00:00,000 --> 00:00:01,500\nBonjour Niko\n\n",new String(bridge.callAttr("create_file","srt",cues).toJava(byte[].class),StandardCharsets.UTF_8));
        assertEquals("WEBVTT\n\n00:00:00.000 --> 00:00:01.500\nBonjour Niko\n\n",new String(bridge.callAttr("create_file","vtt",cues).toJava(byte[].class),StandardCharsets.UTF_8));
        assertArrayEquals(new byte[]{80,52,10,51,32,49,10,(byte)160},bridge.callAttr("create_file","pbm","{\"width\":3,\"height\":1,\"samples\":[1,0,1]}").toJava(byte[].class));
        assertArrayEquals(new byte[]{80,53,10,49,32,49,10,50,53,53,10,(byte)200},bridge.callAttr("create_file","pgm","{\"width\":1,\"height\":1,\"samples\":[200]}").toJava(byte[].class));
        assertArrayEquals(new byte[]{80,54,10,49,32,49,10,50,53,53,10,(byte)255,0,0},bridge.callAttr("create_file","ppm","{\"width\":1,\"height\":1,\"samples\":[255,0,0]}").toJava(byte[].class));
        String rgb="{\"width\":1,\"height\":1,\"samples\":[12,34,56]}";
        byte[] psd=bridge.callAttr("create_file","psd",rgb).toJava(byte[].class);
        assertEquals(43,psd.length);
        assertArrayEquals(new byte[]{56,66,80,83,0,1},java.util.Arrays.copyOf(psd,6));
        assertArrayEquals(new byte[]{12,34,56},java.util.Arrays.copyOfRange(psd,40,43));
        byte[] pcx=bridge.callAttr("create_file","pcx",rgb).toJava(byte[].class);
        assertEquals(134,pcx.length);
        assertArrayEquals(new byte[]{10,5,1,8},java.util.Arrays.copyOf(pcx,4));
        assertArrayEquals(new byte[]{12,0,34,0,56,0},java.util.Arrays.copyOfRange(pcx,128,134));
        byte[] sgi=bridge.callAttr("create_file","sgi",rgb).toJava(byte[].class);
        assertEquals(515,sgi.length);
        assertArrayEquals(new byte[]{1,(byte)218,0,1,0,3},java.util.Arrays.copyOf(sgi,6));
        assertArrayEquals(new byte[]{12,34,56},java.util.Arrays.copyOfRange(sgi,512,515));
        byte[] dds=bridge.callAttr("create_file","dds",rgb).toJava(byte[].class);
        assertEquals(131,dds.length);
        assertArrayEquals(new byte[]{68,68,83,32,124,0,0,0},java.util.Arrays.copyOf(dds,8));
        assertArrayEquals(new byte[]{56,34,12},java.util.Arrays.copyOfRange(dds,128,131));
        byte[] tga=bridge.callAttr("create_file","tga",rgb).toJava(byte[].class);
        assertEquals(21,tga.length);assertEquals(56,tga[18]);assertEquals(34,tga[19]);assertEquals(12,tga[20]);
        byte[] tif=bridge.callAttr("create_file","tif",rgb).toJava(byte[].class);
        assertEquals(155,tif.length);assertEquals(73,tif[0]);assertArrayEquals(new byte[]{12,34,56},java.util.Arrays.copyOfRange(tif,tif.length-3,tif.length));
        byte[] qoi=bridge.callAttr("create_file","qoi",rgb).toJava(byte[].class);
        assertArrayEquals(new byte[]{113,111,105,102,0,0,0,1,0,0,0,1,3,0,(byte)254,12,34,56,0,0,0,0,0,0,0,1},qoi);
        byte[] ico=bridge.callAttr("create_file","ico",rgb).toJava(byte[].class);
        assertArrayEquals(new byte[]{0,0,1,0,1,0,1,1},java.util.Arrays.copyOf(ico,8));
        assertArrayEquals(new byte[]{(byte)137,80,78,71,13,10,26,10},java.util.Arrays.copyOfRange(ico,22,30));
        byte[] xbm=bridge.callAttr("create_file","xbm","{\"width\":3,\"height\":1,\"samples\":[1,0,1]}").toJava(byte[].class);
        assertEquals("#define niko_width 3\n#define niko_height 1\nstatic unsigned char niko_bits[] = { 0x05 };\n",new String(xbm,StandardCharsets.US_ASCII));
        String subtitle="1\n00:00:00,000 --> 00:00:01,500\nBonjour Niko\n\n";
        String subId=inbox.deposit(new ByteArrayInputStream(subtitle.getBytes(StandardCharsets.UTF_8)),"fixture.srt","application/x-subrip",()->false);
        JSONObject subReport=new JSONObject(bridge.callAttr("extract_document",subId,"srt").toString());
        assertEquals("subtitle-cues",subReport.getString("extraction"));assertEquals(1,subReport.getInt("cueCount"));
        assertTrue(subReport.getBoolean("originalPreserved"));
        org.json.JSONArray cueList=new org.json.JSONArray(subReport.getString("text"));JSONObject cue=cueList.getJSONObject(0);
        cue.put("start_ms",500);cue.put("end_ms",2000);
        assertEquals("WEBVTT\n\n00:00:00.500 --> 00:00:02.000\nBonjour Niko\n\n",new String(bridge.callAttr("create_file","vtt",cueList.toString()).toJava(byte[].class),StandardCharsets.UTF_8));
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
