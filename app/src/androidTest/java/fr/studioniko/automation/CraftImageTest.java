package fr.studioniko.automation;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import android.graphics.*;
import java.io.*;
import java.nio.file.Files;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class CraftImageTest{
    private File temp(String ext)throws Exception{return File.createTempFile("image-test-","."+ext,InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());}
    @Test public void actualTransparencyAndResize()throws Exception{
        File src=temp("png"),webp=temp("webp"),jpg=temp("jpg"),png=temp("png");
        Bitmap b=Bitmap.createBitmap(1200,600,Bitmap.Config.ARGB_8888);b.eraseColor(Color.TRANSPARENT);b.setPixel(600,300,Color.RED);
        try{
            try(FileOutputStream out=new FileOutputStream(src)){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}
            byte[] original=Files.readAllBytes(src.toPath());
            CraftImage.convert(src,webp,"webp",1024,95,()->false);
            Bitmap w=BitmapFactory.decodeFile(webp.getAbsolutePath());assertNotNull(w);assertEquals(1024,w.getWidth());assertEquals(512,w.getHeight());assertEquals(0,Color.alpha(w.getPixel(0,0)));w.recycle();
            CraftImage.convert(webp,png,"png",2048,95,()->false);
            Bitmap p=BitmapFactory.decodeFile(png.getAbsolutePath());assertEquals(1024,p.getWidth());assertEquals(0,Color.alpha(p.getPixel(0,0)));p.recycle();
            CraftImage.convert(src,jpg,"jpg",1024,95,()->false);
            Bitmap j=BitmapFactory.decodeFile(jpg.getAbsolutePath());assertEquals(1024,j.getWidth());assertTrue(Color.red(j.getPixel(0,0))>245);assertTrue(Color.green(j.getPixel(0,0))>245);j.recycle();
            assertEquals(3,CraftImage.inspectJpeg(jpg).getInt("components"));
            assertArrayEquals(original,Files.readAllBytes(src.toPath()));
            try{CraftImage.convert(src,src,"png",1024,95,()->false);fail("Original modified");}catch(IOException expected){}
            try{CraftImage.convert(src,png,"png",1024,95,()->true);fail("Cancellation ignored");}catch(IOException expected){}
        }finally{b.recycle();src.delete();webp.delete();jpg.delete();png.delete();}
    }
    @Test public void exifOrientationAndMalformed()throws Exception{
        File jpeg=temp("jpg"),rotated=temp("jpg"),out=temp("png");Bitmap b=Bitmap.createBitmap(40,20,Bitmap.Config.ARGB_8888);b.eraseColor(Color.BLUE);
        try{
            try(FileOutputStream f=new FileOutputStream(jpeg)){assertTrue(b.compress(Bitmap.CompressFormat.JPEG,95,f));}
            byte[] base=Files.readAllBytes(jpeg.toPath());
            byte[] app1={(byte)0xff,(byte)0xe1,0,34,69,120,105,102,0,0,73,73,42,0,8,0,0,0,1,0,18,1,3,0,1,0,0,0,6,0,0,0,0,0,0,0};
            try(FileOutputStream f=new FileOutputStream(rotated)){f.write(base,0,2);f.write(app1);f.write(base,2,base.length-2);}
            assertEquals(6,CraftImage.inspectJpeg(rotated).getInt("orientation"));
            CraftImage.convert(rotated,out,"png",1024,95,()->false);
            Bitmap p=BitmapFactory.decodeFile(out.getAbsolutePath());assertEquals(20,p.getWidth());assertEquals(40,p.getHeight());p.recycle();
            try(FileOutputStream f=new FileOutputStream(jpeg)){f.write(new byte[]{(byte)255,(byte)216,(byte)255,0,0});}
            try{CraftImage.convert(jpeg,out,"png",1024,95,()->false);fail("Malformed JPEG accepted");}catch(IOException expected){}
        }finally{b.recycle();jpeg.delete();rotated.delete();out.delete();}
    }

    @Test public void actualNetpbmConversion()throws Exception{
        File src=temp("pnm"),out=temp("png"),webp=temp("webp"),jpg=temp("jpg");
        try{
            String[] headers={"P4\n3 1\n","P5\n3 1\n255\n","P6\n3 1\n255\n"};
            byte[][] payloads={{(byte)160},{0,64,(byte)255},{(byte)255,0,0,0,(byte)255,0,0,0,(byte)255}};
            int[][] colors={{Color.BLACK,Color.WHITE,Color.BLACK},{Color.BLACK,Color.rgb(64,64,64),Color.WHITE},{Color.RED,Color.GREEN,Color.BLUE}};
            for(int i=0;i<headers.length;i++){
                try(FileOutputStream f=new FileOutputStream(src)){f.write(headers[i].getBytes(java.nio.charset.StandardCharsets.US_ASCII));f.write(payloads[i]);}
                byte[] original=Files.readAllBytes(src.toPath());
                CraftImage.convert(src,out,"png",1024,95,()->false);
                CraftImage.convert(src,webp,"webp",1024,95,()->false);
                CraftImage.convert(src,jpg,"jpg",1024,95,()->false);
                for(File file:new File[]{out,webp,jpg}){
                    Bitmap b=BitmapFactory.decodeFile(file.getAbsolutePath());assertNotNull(b);
                    try{assertEquals(3,b.getWidth());assertEquals(1,b.getHeight());if(file!=jpg)for(int x=0;x<3;x++)assertEquals(colors[i][x],b.getPixel(x,0));}
                    finally{b.recycle();}
                }
                assertArrayEquals(original,Files.readAllBytes(src.toPath()));
            }
            try(FileOutputStream f=new FileOutputStream(src)){f.write("P6\n4096 4096\n255\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
            try{CraftImage.convert(src,out,"png",1024,95,()->false);fail("Oversized raster accepted");}catch(IOException expected){}
        }finally{src.delete();out.delete();webp.delete();jpg.delete();}
    }

    @Test public void actualExtendedRasterConversion()throws Exception{
        File src=temp("bin"),png=temp("png"),webp=temp("webp"),jpg=temp("jpg");
        String[] fixtures={
            "AAACAAAAAAAAAAAAAwACABgA////AwIBAwIBAAD/AP8A/wAAAAAAAAAAAABUUlVFVklTSU9OLVhGSUxFLgA=",
            "SUkqAAgAAAAKAAABBAABAAAAAwAAAAEBBAABAAAAAgAAAAIBAwADAAAAhgAAAAMBAwABAAAAAQAAAAYBAwABAAAAAgAAABEBBAABAAAAjAAAABUBAwABAAAAAwAAABYBBAABAAAAAgAAABcBBAABAAAAEgAAABwBAwABAAAAAQAAAAAAAAAIAAgACAD/AAAA/wAAAP////8BAgMBAgM=",
            "cW9pZgAAAAMAAAACAwBadm1Wo3nAAAAAAAAAAAE="
        };
        int[] pixels={0xffff0000,0xff00ff00,0xff0000ff,0xffffffff,0xff010203,0xff010203};
        try{
            for(String fixture:fixtures){
                byte[] original=android.util.Base64.decode(fixture,android.util.Base64.DEFAULT);
                Files.write(src.toPath(),original);
                CraftImage.convert(src,png,"png",1024,95,()->false);
                CraftImage.convert(src,webp,"webp",1024,95,()->false);
                CraftImage.convert(src,jpg,"jpg",1024,95,()->false);
                for(File file:new File[]{png,webp,jpg}){
                    Bitmap b=BitmapFactory.decodeFile(file.getAbsolutePath());assertNotNull(b);
                    try{assertEquals(3,b.getWidth());assertEquals(2,b.getHeight());if(file!=jpg){int[] actual=new int[6];b.getPixels(actual,0,3,0,0,3,2);assertArrayEquals(pixels,actual);}}
                    finally{b.recycle();}
                }
                assertArrayEquals(original,Files.readAllBytes(src.toPath()));
            }
        }finally{src.delete();png.delete();webp.delete();jpg.delete();}
    }
}
