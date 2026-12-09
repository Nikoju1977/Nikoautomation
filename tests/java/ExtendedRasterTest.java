package fr.studioniko.automation;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
public final class ExtendedRasterTest {
    static void same(File file,String fmt,int w,int h,int[] pixels)throws Exception{
        ExtendedRaster.Raster r=ExtendedRaster.decode(file,fmt,()->false);
        if(r.width!=w||r.height!=h||!Arrays.equals(r.argb,pixels))throw new AssertionError(fmt+" pixel mismatch");
    }
    static void reject(File file,String fmt,byte[] data)throws Exception{
        Files.write(file.toPath(),data);try{ExtendedRaster.decode(file,fmt,()->false);throw new AssertionError("Accepted "+fmt);}catch(IOException expected){}
    }
    static void fixtures(File dir)throws IOException{
        Files.write(new File(dir,"big.tif").toPath(),java.util.Base64.getDecoder().decode("TU0AKgAAAAgACwEAAAQAAAABAAAAAwEBAAQAAAABAAAAAgECAAMAAAADAAAAkgEDAAMAAAABAAEAAAEGAAMAAAABAAIAAAERAAQAAAABAAAAmAESAAMAAAABAAEAAAEVAAMAAAABAAMAAAEWAAQAAAABAAAAAgEXAAQAAAABAAAAEgEcAAMAAAABAAEAAAAAAAAACAAIAAj/AAAA/wAAAP////8BAgMBAgM="));
        Files.write(new File(dir,"ops.qoi").toPath(),java.util.Base64.getDecoder().decode("cW9pZgAAAAYAAAABAwD+ChQef6WJwQkAAAAAAAAAAQ=="));
        Files.write(new File(dir,"sample.qoi").toPath(),java.util.Base64.getDecoder().decode("cW9pZgAAAAMAAAACAwBadm1Wo3nAAAAAAAAAAAE="));
        Files.write(new File(dir,"sample.tga").toPath(),java.util.Base64.getDecoder().decode("AAACAAAAAAAAAAAAAwACABgA////AwIBAwIBAAD/AP8A/wAAAAAAAAAAAABUUlVFVklTSU9OLVhGSUxFLgA="));
        Files.write(new File(dir,"sample.tif").toPath(),java.util.Base64.getDecoder().decode("SUkqAAgAAAAKAAABBAABAAAAAwAAAAEBBAABAAAAAgAAAAIBAwADAAAAhgAAAAMBAwABAAAAAQAAAAYBAwABAAAAAgAAABEBBAABAAAAjAAAABUBAwABAAAAAwAAABYBBAABAAAAAgAAABcBBAABAAAAEgAAABwBAwABAAAAAQAAAAAAAAAIAAgACAD/AAAA/wAAAP////8BAgMBAgM="));
        Files.write(new File(dir,"top.tga").toPath(),java.util.Base64.getDecoder().decode("AAACAAAAAAAAAAAAAwACABggAAD/AP8A/wAA////AwIBAwIBAAAAAAAAAABUUlVFVklTSU9OLVhGSUxFLgA="));
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("extended-fixtures-").toFile(),tmp=File.createTempFile("extended-raster-",".bin");
        int[] pixels={0xffff0000,0xff00ff00,0xff0000ff,0xffffffff,0xff010203,0xff010203};
        try{
            fixtures(dir);
            for(String fmt:new String[]{"tga","tif","qoi"}){
                File f=new File(dir,"sample."+fmt);same(f,fmt,3,2,pixels);byte[] raw=Files.readAllBytes(f.toPath());
                reject(tmp,fmt,Arrays.copyOf(raw,10));
                try{ExtendedRaster.decode(f,fmt,()->true);throw new AssertionError("cancel");}catch(IOException expected){}
            }
            File tga=new File(dir,"sample.tga");if(!ExtendedRaster.matchesTga(tga))throw new AssertionError("TGA header");
            same(new File(dir,"top.tga"),"tga",3,2,pixels);
            same(new File(dir,"big.tif"),"tif",3,2,pixels);
            same(new File(dir,"ops.qoi"),"qoi",6,1,new int[]{0xff0a141e,0xff0b151f,0xff101a25,0xff101a25,0xff101a25,0xff0a141e});
            byte[] q=Files.readAllBytes(new File(dir,"sample.qoi").toPath());q[12]=4;reject(tmp,"qoi",q);q[12]=3;q[4]=127;reject(tmp,"qoi",q);
            q=Files.readAllBytes(new File(dir,"sample.qoi").toPath());q[q.length-1]=0;reject(tmp,"qoi",q);
            byte[] t=Files.readAllBytes(tga.toPath());t[2]=10;reject(tmp,"tga",t);
            byte[] tif=Files.readAllBytes(new File(dir,"sample.tif").toPath());tif[4]=(byte)255;tif[5]=(byte)255;tif[6]=(byte)255;tif[7]=(byte)255;reject(tmp,"tif",tif);
            System.out.println("ExtendedRaster: 18 checks PASS");
        }finally{tmp.delete();for(File f:dir.listFiles())f.delete();dir.delete();}
    }
}
