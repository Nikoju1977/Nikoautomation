package fr.studioniko.automation;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
public final class NetpbmImageTest {
    static File f;
    static byte[] input(String h, int... data)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(h.getBytes(StandardCharsets.US_ASCII));for(int x:data)out.write(x);return out.toByteArray();
    }
    static NetpbmImage.Raster decode(String header,int... data)throws IOException{Files.write(f.toPath(),input(header,data));return NetpbmImage.decode(f,()->false);}
    static void expect(String header,int[] expected,int...data)throws IOException{NetpbmImage.Raster r=decode(header,data);if(!Arrays.equals(r.argb,expected))throw new AssertionError(header);}
    static void reject(String header,int...data)throws IOException{try{decode(header,data);throw new AssertionError("Accepted: "+header);}catch(IOException expected){}}
    public static void main(String[] args)throws Exception{
        f=File.createTempFile("netpbm-test-",".pnm");try{
            expect("P4\n3 2\n",new int[]{0xff000000,0xffffffff,0xff000000,0xffffffff,0xff000000,0xffffffff},160,64);
            expect("P5\n# test\n2 1\n15\n",new int[]{0xffaaaaaa,0xffffffff},10,15);
            expect("P6\n2 1\n255\n",new int[]{0xff0a2320,0xffff0000},10,35,32,255,0,0);
            expect("P5\n1 1\n255\n",new int[]{0xff232323},35);
            expect("P6\n1# comment\n1\n255\n",new int[]{0xff010203},1,2,3);
            reject("P6\n4096 4096\n255\n",1,2,3);reject("P5\n1 1\n256\n",1);reject("P5\n1 1\n10\n",11);reject("P6\n1 1\n255\n",1,2);reject("P4\n1 1\n",0,0);reject("P3\n1 1\n255\n",1,2,3);reject("P5\n0 1\n255\n",1);reject("P6\n1 1\n255# no\n",1,2,3);
            Files.write(f.toPath(),input("P5\n1 1\n255\n",7));if(!NetpbmImage.matches(f))throw new AssertionError("magic");
            try{NetpbmImage.decode(f,()->true);throw new AssertionError("cancel");}catch(IOException expected){}
            System.out.println("NetpbmImage: 15 cases PASS");
        }finally{f.delete();}
    }
}
