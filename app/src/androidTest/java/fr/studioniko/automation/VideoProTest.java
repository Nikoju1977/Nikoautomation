package fr.studioniko.automation;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import android.graphics.*;
import android.media.*;
import java.io.*;
import java.nio.file.Files;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class VideoProTest{
    private File temp(String ext)throws Exception{return File.createTempFile("video-test-","."+ext,InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());}
    private File fixture(String name)throws Exception{
        File f=temp("bin");
        try(InputStream in=InstrumentationRegistry.getInstrumentation().getContext().getAssets().open("video-pro/"+name);FileOutputStream out=new FileOutputStream(f)){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
        }return f;
    }
    private void tracks(File f,String video,boolean audio)throws Exception{
        MediaExtractor ex=new MediaExtractor();
        try{ex.setDataSource(f.getAbsolutePath());assertEquals(audio?2:1,ex.getTrackCount());
            boolean v=false,a=false;for(int i=0;i<ex.getTrackCount();i++){
                MediaFormat fmt=ex.getTrackFormat(i);String mime=fmt.getString(MediaFormat.KEY_MIME);
                if(video.equals(mime)){v=true;assertEquals(320,fmt.getInteger(MediaFormat.KEY_WIDTH));assertEquals(240,fmt.getInteger(MediaFormat.KEY_HEIGHT));}
                if("audio/mp4a-latm".equals(mime))a=true;
            }assertTrue(v);assertEquals(audio,a);
        }finally{ex.release();}
    }
    @Test public void actualAvcAndExtraction()throws Exception{
        File src=fixture("avc.mkv"),mp4=temp("mp4"),jpg=temp("jpg"),wav=temp("wav"),flac=temp("flac");
        try{
            byte[] original=Files.readAllBytes(src.toPath());
            VideoPro.process(src,mp4,"mp4",0,()->false);tracks(mp4,"video/avc",true);
            VideoPro.process(mp4,jpg,"jpg",500,()->false);
            Bitmap b=BitmapFactory.decodeFile(jpg.getAbsolutePath());assertNotNull(b);assertEquals(320,b.getWidth());assertEquals(240,b.getHeight());b.recycle();
            VideoPro.process(mp4,wav,"wav",0,()->false);assertEquals("wav",CraftFormats.inspect(wav).getString("extension"));assertTrue(wav.length()>100000);
            VideoPro.process(mp4,flac,"flac",0,()->false);assertEquals("flac",CraftFormats.inspect(flac).getString("extension"));
            assertArrayEquals(original,Files.readAllBytes(src.toPath()));
            try{VideoPro.process(src,src,"mp4",0,()->false);fail("Original modified");}catch(IOException expected){}
            try{VideoPro.process(src,mp4,"mp4",0,()->true);fail("Cancellation ignored");}catch(IOException expected){}
            try{VideoPro.process(mp4,jpg,"jpg",600000,()->false);fail("Invalid position");}catch(IOException expected){}
        }finally{src.delete();mp4.delete();jpg.delete();wav.delete();flac.delete();}
    }
    @Test public void actualHevcRemux()throws Exception{
        File src=fixture("hevc.mp4"),out=temp("mp4");
        try{VideoPro.process(src,out,"mp4",0,()->false);tracks(out,"video/hevc",false);}
        finally{src.delete();out.delete();}
    }
}
