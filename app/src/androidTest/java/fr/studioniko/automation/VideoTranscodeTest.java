package fr.studioniko.automation;
import android.content.Context;
import androidx.media3.common.util.UnstableApi;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONObject;
import java.io.*;
import java.nio.file.Files;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import static org.junit.Assert.*;
@UnstableApi
@RunWith(AndroidJUnit4.class)
public class VideoTranscodeTest{
    Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private File temp(String ext)throws Exception{return File.createTempFile("transcode-test-","."+ext,context.getCacheDir());}
    private File fixture(String name)throws Exception{
        File f=temp("mp4");
        try(InputStream in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("video-pro/"+name);FileOutputStream out=new FileOutputStream(f)){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
        }return f;
    }
    private JSONObject resources(boolean eco)throws Exception{return new JSONObject().put("availableMiB",2400).put("threads",3).put("thermal",0).put("powerSave",eco);}
    @Test public void actualResizeAndAudio()throws Exception{
        File src=fixture("resize.mp4"),out=temp("mp4"),wav=temp("wav");
        try{
            byte[] before=Files.readAllBytes(src.toPath());
            VideoTranscode.Prepared p=VideoTranscode.prepare(src,"avc",1080,2,resources(true));
            assertEquals(640,p.plan.width);assertEquals(480,p.plan.height);assertEquals(480,p.plan.profile);
            JSONObject report=VideoTranscode.export(context,src,out,p,()->false);
            assertEquals(640,report.getInt("width"));assertEquals(480,report.getInt("height"));
            assertNotEquals("remux",report.getString("encoder"));
            assertTrue(report.getLong("actualDurationMs")>=1500);
            StreamAudio.convert(out,wav,"wav",()->false);assertTrue(wav.length()>100000);
            assertArrayEquals(before,Files.readAllBytes(src.toPath()));
            try{VideoTranscode.export(context,src,src,p,()->false);fail("Original modified");}catch(IOException expected){}
            try{VideoTranscode.export(context,src,temp("mp4"),p,()->true);fail("Cancellation ignored");}catch(IOException expected){}
        }finally{src.delete();out.delete();wav.delete();}
    }
    private double chroma(File f)throws Exception{
        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();android.graphics.Bitmap b=null;
        try{
            r.setDataSource(f.getAbsolutePath());b=r.getFrameAtTime(500000L,android.media.MediaMetadataRetriever.OPTION_CLOSEST);
            assertNotNull(b);double sum=0;int count=0;
            for(int y=1;y<20;y++)for(int x=1;x<20;x++){
                int p=b.getPixel(x*b.getWidth()/20,y*b.getHeight()/20);
                int a=android.graphics.Color.red(p),g=android.graphics.Color.green(p),c=android.graphics.Color.blue(p);
                sum+=Math.max(a,Math.max(g,c))-Math.min(a,Math.min(g,c));count++;
            }
            return sum/count;
        }finally{if(b!=null)b.recycle();r.release();}
    }
    @Test public void actualMonochromeLook()throws Exception{
        File src=fixture("resize.mp4"),out=temp("mp4");
        try{
            byte[] before=Files.readAllBytes(src.toPath());
            assertTrue("source must contain color",chroma(src)>25);
            VideoTranscode.Prepared p=VideoTranscode.prepare(src,"avc",480,2,resources(true),VideoLook.MONO);
            assertEquals("mono",p.report().getString("look"));
            JSONObject report=VideoTranscode.export(context,src,out,p,()->false);
            assertEquals("mono",report.getString("look"));assertNotEquals("remux",report.getString("encoder"));
            assertTrue("rendered frame must be grayscale",chroma(out)<12);
            assertArrayEquals(before,Files.readAllBytes(src.toPath()));
        }finally{src.delete();out.delete();}
    }
    private int centerColor(File file,long atUs)throws Exception{
        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();android.graphics.Bitmap b=null;
        try{r.setDataSource(file.getAbsolutePath());b=r.getFrameAtTime(atUs,android.media.MediaMetadataRetriever.OPTION_CLOSEST);assertNotNull(b);return b.getPixel(b.getWidth()/2,b.getHeight()/2);}
        finally{if(b!=null)b.recycle();r.release();}
    }
    @Test public void actualTrimSecondScene()throws Exception{
        File src=fixture("trim.mp4"),out=temp("mp4");
        try{
            byte[] before=Files.readAllBytes(src.toPath());
            int a=centerColor(src,200000),b=centerColor(src,1400000);
            assertTrue(android.graphics.Color.red(a)>180&&android.graphics.Color.blue(a)<60);
            assertTrue(android.graphics.Color.blue(b)>180&&android.graphics.Color.red(b)<60);
            VideoTranscode.Prepared p=VideoTranscode.prepare(src,"avc",480,2,resources(true),VideoLook.NEUTRAL,1100,1900);
            assertTrue(p.report().getBoolean("trimmed"));assertEquals(800,p.report().getLong("durationMs"));
            JSONObject report=VideoTranscode.export(context,src,out,p,()->false);
            assertTrue(report.getBoolean("audio"));assertTrue(Math.abs(report.getLong("actualDurationMs")-800)<=200);
            int color=centerColor(out,200000);
            assertTrue("second scene must be blue",android.graphics.Color.blue(color)>180&&android.graphics.Color.red(color)<60);
            assertArrayEquals(before,Files.readAllBytes(src.toPath()));
            try{VideoTranscode.prepare(src,"avc",480,2,resources(true),VideoLook.NEUTRAL,1900,1100);fail("Invalid range accepted");}catch(IllegalArgumentException expected){}
        }finally{src.delete();out.delete();}
    }
    @Test public void actualAssemblyInRequestedOrder()throws Exception{
        File a=fixture("trim.mp4"),b=fixture("trim.mp4"),out=temp("mp4");
        try{
            byte[] beforeA=Files.readAllBytes(a.toPath()),beforeB=Files.readAllBytes(b.toPath());
            VideoTranscode.Prepared p=VideoTranscode.prepareAssembly(java.util.Arrays.asList(a,b),new long[]{1100,0},new long[]{1900,800},"avc",480,2,resources(true),VideoLook.NEUTRAL);
            assertEquals(2,p.report().getInt("clipCount"));assertEquals(1600,p.report().getLong("durationMs"));
            try{VideoTranscode.exportAssembly(context,a,p,()->false);fail("Original modified");}catch(IOException expected){}
            try{VideoTranscode.exportAssembly(context,out,p,()->true);fail("Cancellation ignored");}catch(IOException expected){}
            JSONObject report=VideoTranscode.exportAssembly(context,out,p,()->false);
            assertTrue(report.getBoolean("audio"));assertEquals(2,report.getInt("clipCount"));
            assertTrue(Math.abs(report.getLong("actualDurationMs")-1600)<=320);
            int blue=centerColor(out,200000),red=centerColor(out,1200000);
            assertTrue("first requested clip must be blue",android.graphics.Color.blue(blue)>180&&android.graphics.Color.red(blue)<60);
            assertTrue("second requested clip must be red",android.graphics.Color.red(red)>180&&android.graphics.Color.blue(red)<60);
            assertArrayEquals(beforeA,Files.readAllBytes(a.toPath()));assertArrayEquals(beforeB,Files.readAllBytes(b.toPath()));
        }finally{a.delete();b.delete();out.delete();}
    }
    @Test public void strictAssemblyBridgeRequest()throws Exception{
        String id="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String clip="{\"id\":\""+id+"\"}";
        String cut="{\"id\":\""+id+"\",\"startMs\":1100,\"endMs\":1900}";
        String prefix="{\"codec\":\"avc\",\"profile\":480,\"quality\":2,\"look\":\"neutral\",\"clips\":";
        VideoAssemblyRequest req=VideoAssemblyRequest.parse(prefix+"["+clip+","+cut+"]}");
        assertEquals(2,req.size());assertEquals("avc",req.codec);assertEquals(480,req.profile);
        assertEquals(VideoLook.NEUTRAL,req.look);assertNull(req.lutId);assertEquals(0,req.lutStrength);assertEquals(0,req.fadeInMs);assertEquals(0,req.fadeOutMs);
        String lut="bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
        String valid=prefix+"["+clip+","+cut+"]}";
        assertEquals(lut,VideoAssemblyRequest.parse(valid.substring(0,valid.length()-1)+",\"lutId\":\""+lut+"\"}").lutId);
        String withLut=valid.substring(0,valid.length()-1)+",\"lutId\":\""+lut+"\"";
        assertEquals(100,VideoAssemblyRequest.parse(withLut+"}").lutStrength);
        for(int p:new int[]{0,50,100})assertEquals(p,VideoAssemblyRequest.parse(withLut+",\"lutStrength\":"+p+"}").lutStrength);
        for(String bad:new String[]{"-1","101","0.5","\"50\"","true","null"}){
            try{VideoAssemblyRequest.parse(withLut+",\"lutStrength\":"+bad+"}");fail("Invalid LUT strength accepted");}catch(IllegalArgumentException expected){}
        }
        try{VideoAssemblyRequest.parse(valid.substring(0,valid.length()-1)+",\"lutStrength\":50}");fail("Strength without LUT accepted");}catch(IllegalArgumentException expected){}
        String fadePrefix=valid.substring(0,valid.length()-1);
        VideoAssemblyRequest faded=VideoAssemblyRequest.parse(fadePrefix+",\"fadeInMs\":600,\"fadeOutMs\":0}");
        assertEquals(600,faded.fadeInMs);assertEquals(0,faded.fadeOutMs);assertFalse(faded.audioFades);
        assertTrue(VideoAssemblyRequest.parse(fadePrefix+",\"fadeInMs\":600,\"fadeOutMs\":0,\"audioFades\":true}").audioFades);
        for(String bad:new String[]{"1","\"true\"","null"}){
            try{VideoAssemblyRequest.parse(fadePrefix+",\"fadeInMs\":600,\"fadeOutMs\":0,\"audioFades\":"+bad+"}");fail("Invalid audio option accepted");}catch(IllegalArgumentException expected){}
        }
        try{VideoAssemblyRequest.parse(fadePrefix+",\"audioFades\":true}");fail("Audio fade without duration");}catch(IllegalArgumentException expected){}
        for(String bad:new String[]{"-1","5001","0.5","\"50\"","true","null"}){
            try{VideoAssemblyRequest.parse(fadePrefix+",\"fadeInMs\":"+bad+",\"fadeOutMs\":0}");fail("Invalid fade accepted");}catch(IllegalArgumentException expected){}
        }
        try{VideoAssemblyRequest.parse(fadePrefix+",\"fadeInMs\":500}");fail("Unpaired fade accepted");}catch(IllegalArgumentException expected){}
        try{VideoAssemblyRequest.parse(prefix+"["+cut+","+cut+"],\"fadeInMs\":900,\"fadeOutMs\":900}");fail("Overlapping fades accepted");}catch(IllegalArgumentException expected){}
        for(String bad:new String[]{"../outside",id,""}){
            try{VideoAssemblyRequest.parse(valid.substring(0,valid.length()-1)+",\"lutId\":\""+bad+"\"}");fail("Invalid LUT ID accepted");}catch(IllegalArgumentException expected){}
        }
        for(String bad:new String[]{
            prefix+"["+clip+"]}",
            prefix+"["+clip+","+clip+","+clip+","+clip+","+clip+"]}",
            prefix+"["+clip+",{\"id\":\"../outside\"}]}",
            prefix+"["+clip+",{\"id\":\""+id+"\",\"startMs\":0}]}",
            prefix+"["+clip+",{\"id\":\""+id+"\",\"startMs\":\"0\",\"endMs\":800}]}",
            prefix+"["+clip+",{\"id\":\""+id+"\",\"startMs\":0,\"endMs\":499}]}",
            prefix+"["+clip+",{\"id\":\""+id+"\",\"startMs\":1.5,\"endMs\":800}]}",
            (prefix+"["+clip+","+clip+"]}").replace("\"neutral\"","\"unknown\""),
            (prefix+"["+clip+","+clip+"]}").replace("\"profile\":480","\"profile\":480,\"path\":\"/tmp/other\"")
        }){
            try{VideoAssemblyRequest.parse(bad);fail("Invalid bridge request accepted: "+bad);}catch(IllegalArgumentException expected){}
        }
    }
    @Test public void actualCubeChannelSwap()throws Exception{
        File src=fixture("trim.mp4"),out=temp("mp4");
        try{
            byte[] original=Files.readAllBytes(src.toPath());
            int first=centerColor(src,200000),second=centerColor(src,1400000);
            assertTrue(android.graphics.Color.red(first)>180&&android.graphics.Color.blue(first)<60);
            assertTrue(android.graphics.Color.blue(second)>180&&android.graphics.Color.red(second)<60);
            StringBuilder cube=new StringBuilder("LUT_3D_SIZE 2\n");
            for(int b=0;b<2;b++)for(int g=0;g<2;g++)for(int r=0;r<2;r++)cube.append(b).append(' ').append(g).append(' ').append(r).append('\n');
            VideoLut lut=VideoLut.parse(cube.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            VideoTranscode.Prepared plain=VideoTranscode.prepare(src,"avc",480,2,resources(true),VideoLook.NEUTRAL);
            VideoTranscode.Prepared graded=plain.withLut(lut);
            assertEquals(0,plain.report().getInt("lutSize"));assertEquals(2,graded.report().getInt("lutSize"));
            JSONObject report=VideoTranscode.export(context,src,out,graded,()->false);
            assertEquals(2,report.getInt("lutSize"));assertNotEquals("remux",report.getString("encoder"));assertTrue(report.getBoolean("audio"));
            int blue=centerColor(out,200000),red=centerColor(out,1400000);
            assertTrue("red source becomes blue",android.graphics.Color.blue(blue)>180&&android.graphics.Color.red(blue)<60);
            assertTrue("blue source becomes red",android.graphics.Color.red(red)>180&&android.graphics.Color.blue(red)<60);
            assertArrayEquals(original,Files.readAllBytes(src.toPath()));
        }finally{src.delete();out.delete();}
    }
    @Test public void actualCubeHalfMix()throws Exception{
        File src=fixture("trim.mp4"),out=temp("mp4");
        try{
            byte[] original=Files.readAllBytes(src.toPath());
            StringBuilder cube=new StringBuilder("LUT_3D_SIZE 2\n");
            for(int b=0;b<2;b++)for(int g=0;g<2;g++)for(int r=0;r<2;r++)cube.append(b).append(' ').append(g).append(' ').append(r).append('\n');
            VideoLut lut=VideoLut.parse(cube.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            VideoTranscode.Prepared plain=VideoTranscode.prepare(src,"avc",480,2,resources(true),VideoLook.NEUTRAL);
            assertEquals(0,plain.report().getInt("lutStrength"));
            assertEquals(0,plain.withLut(lut,0).report().getInt("lutStrength"));
            assertEquals(100,plain.withLut(lut).report().getInt("lutStrength"));
            JSONObject report=VideoTranscode.export(context,src,out,plain.withLut(lut,50),()->false);
            assertEquals(50,report.getInt("lutStrength"));assertNotEquals("remux",report.getString("encoder"));
            int pixel=centerColor(out,200000),r=android.graphics.Color.red(pixel),g=android.graphics.Color.green(pixel),b=android.graphics.Color.blue(pixel);
            assertTrue("50 percent LUT should mix red and blue",r>80&&b>80&&Math.abs(r-b)<45&&g<70);
            assertArrayEquals(original,Files.readAllBytes(src.toPath()));
        }finally{src.delete();out.delete();}
    }
    @Test public void actualAssemblyOpeningClosingFade()throws Exception{
        File a=fixture("trim.mp4"),b=fixture("trim.mp4"),out=temp("mp4");
        try{
            byte[] beforeA=Files.readAllBytes(a.toPath()),beforeB=Files.readAllBytes(b.toPath());
            VideoTranscode.Prepared plain=VideoTranscode.prepareAssembly(java.util.Arrays.asList(a,b),new long[]{0,1100},new long[]{800,1900},"avc",480,2,resources(true),VideoLook.NEUTRAL);
            VideoTranscode.Prepared graded=plain.withFade(600,600,true);
            assertEquals(0,plain.report().getLong("fadeInMs"));assertEquals(600,graded.report().getLong("fadeOutMs"));
            try{plain.withFade(900,900);fail("Overlapping fades accepted");}catch(IllegalArgumentException expected){}
            JSONObject report=VideoTranscode.exportAssembly(context,out,graded,()->false);
            assertTrue(report.getBoolean("audioFades"));assertEquals(600,report.getLong("fadeInMs"));assertEquals(600,report.getLong("fadeOutMs"));assertTrue(report.getBoolean("audio"));
            int start=centerColor(out,0),red=centerColor(out,700000),blue=centerColor(out,900000),end=centerColor(out,1500000);
            assertTrue("opening fades from black",Math.max(android.graphics.Color.red(start),Math.max(android.graphics.Color.green(start),android.graphics.Color.blue(start)))<75);
            assertTrue("middle red scene remains visible",android.graphics.Color.red(red)>160&&android.graphics.Color.blue(red)<80);
            assertTrue("middle blue scene remains visible",android.graphics.Color.blue(blue)>160&&android.graphics.Color.red(blue)<80);
            assertTrue("closing fades toward black",android.graphics.Color.blue(end)<android.graphics.Color.blue(blue)*0.7);
            assertArrayEquals(beforeA,Files.readAllBytes(a.toPath()));assertArrayEquals(beforeB,Files.readAllBytes(b.toPath()));
        }finally{a.delete();b.delete();out.delete();}
    }
    /** Read only the fixed PCM16 WAV layout produced by StreamAudio, not arbitrary WAV files. */
    private static final class DecodedPcm{
        final int rate,channels;final long frames;final byte[] pcm;
        DecodedPcm(File wav)throws Exception{
            byte[] data=Files.readAllBytes(wav.toPath());
            assertTrue("WAV header",data.length>=44);
            java.nio.ByteBuffer h=java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            assertEquals("RIFF",new String(data,0,4,java.nio.charset.StandardCharsets.US_ASCII));
            assertEquals("WAVEfmt ",new String(data,8,8,java.nio.charset.StandardCharsets.US_ASCII));
            assertEquals(16,h.getInt(16));assertEquals(1,h.getShort(20));assertEquals(16,h.getShort(34));
            assertEquals("data",new String(data,36,4,java.nio.charset.StandardCharsets.US_ASCII));
            channels=h.getShort(22);rate=h.getInt(24);
            assertTrue(channels==1||channels==2);assertTrue(rate>=8000&&rate<=96000);
            assertEquals(channels*2,h.getShort(32));assertEquals(data.length-44,h.getInt(40));
            assertEquals(0,(data.length-44)%(channels*2));frames=(data.length-44)/(channels*2);
            pcm=data;
        }
        long durationMs(){return frames*1000/rate;}
        double rms(int startMs,int endMs){
            long start=(long)startMs*rate/1000,end=(long)endMs*rate/1000;
            assertTrue("Complete measurement window",start>=0&&end>start&&end<=frames);
            java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(pcm).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            b.position(44+(int)(start*channels*2));
            double squares=0;
            for(long i=start;i<end;i++)for(int c=0;c<channels;c++){double x=b.getShort()/32768.0;squares+=x*x;}
            return Math.sqrt(squares/((end-start)*channels));
        }
    }
    private static void assertFadeWindow(DecodedPcm reference,DecodedPcm actual,int start,int end,double min,double max){
        double baseline=reference.rms(start,end);
        assertTrue("Reference tone must be audible",baseline>0.02);
        double ratio=actual.rms(start,end)/baseline;
        assertTrue("Audio RMS ratio "+start+"-"+end+" ms: "+ratio,ratio>=min&&ratio<=max);
    }
    @Test public void actualAssemblyDecodedAudioFadeEnvelope()throws Exception{
        File a=fixture("trim.mp4"),b=fixture("trim.mp4"),plainMp4=temp("mp4"),fadeMp4=temp("mp4"),plainWav=temp("wav"),fadeWav=temp("wav");
        try{
            VideoTranscode.Prepared plain=VideoTranscode.prepareAssembly(java.util.Arrays.asList(a,b),new long[]{0,1100},new long[]{800,1900},"avc",480,2,resources(true),VideoLook.NEUTRAL);
            JSONObject reference=VideoTranscode.exportAssembly(context,plainMp4,plain.withFade(600,600),()->false);
            JSONObject actual=VideoTranscode.exportAssembly(context,fadeMp4,plain.withFade(600,600,true),()->false);
            assertFalse(reference.getBoolean("audioFades"));assertTrue(actual.getBoolean("audioFades"));
            StreamAudio.convert(plainMp4,plainWav,"wav",()->false);
            StreamAudio.convert(fadeMp4,fadeWav,"wav",()->false);
            DecodedPcm ref=new DecodedPcm(plainWav),fade=new DecodedPcm(fadeWav);
            assertEquals(ref.channels,fade.channels);assertEquals(ref.rate,fade.rate);
            assertTrue("Audio duration preserved",Math.abs(ref.durationMs()-fade.durationMs())<=100);
            assertTrue("Decoded audio within 100 ms of planned timeline",Math.abs(fade.durationMs()-1600)<=100);
            assertTrue("Audio/video duration difference",Math.abs(fade.durationMs()-actual.getLong("actualDurationMs"))<=100);
            assertFadeWindow(ref,fade,80,160,0,0.45);
            assertFadeWindow(ref,fade,280,360,0.25,0.80);
            assertFadeWindow(ref,fade,650,750,0.75,1.25);
            assertFadeWindow(ref,fade,850,950,0.75,1.25);
            assertFadeWindow(ref,fade,1240,1320,0.25,0.80);
            assertFadeWindow(ref,fade,1440,1520,0,0.45);
        }finally{a.delete();b.delete();plainMp4.delete();fadeMp4.delete();plainWav.delete();fadeWav.delete();}
    }
    @Test public void actualHevcToAvc()throws Exception{
        File src=fixture("hevc.mp4"),out=temp("mp4");
        try{
            VideoTranscode.Prepared p=VideoTranscode.prepare(src,"avc",480,2,resources(false));
            JSONObject report=VideoTranscode.export(context,src,out,p,()->false);
            assertEquals("video/avc",report.getString("mime"));assertNotEquals("remux",report.getString("encoder"));
            MediaExtractor ex=new MediaExtractor();
            try{ex.setDataSource(out.getAbsolutePath());assertEquals(1,ex.getTrackCount());assertEquals("video/avc",ex.getTrackFormat(0).getString(MediaFormat.KEY_MIME));}
            finally{ex.release();}
        }finally{src.delete();out.delete();}
    }
}
