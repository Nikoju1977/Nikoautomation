package fr.studioniko.automation;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;
public class ModelCatalogTest {
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    public static void main(String[] args)throws Exception{
        byte[] abc="abc".getBytes(StandardCharsets.UTF_8);ByteArrayOutputStream out=new ByteArrayOutputStream();AtomicLong n=new AtomicLong();
        String hash=ModelCatalog.copyVerified(new ByteArrayInputStream(abc),out,10,()->false,n::set);
        check(hash.equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),"SHA256");
        check(out.toString("UTF-8").equals("abc")&&n.get()==3,"copy and progress");
        check(ModelCatalog.byHash(hash)==null,"unknown digest refused");
        check(ModelCatalog.byHash(ModelCatalog.MODELS[0].sha)==ModelCatalog.MODELS[0],"official 1.5B digest");
        check(ModelCatalog.byId("Qwen Coder 0.5B Q4_K_M")==ModelCatalog.MODELS[1],"official 0.5B ID");
        try{ModelCatalog.copyVerified(new ByteArrayInputStream(abc),new ByteArrayOutputStream(),2,()->false,x->{});throw new AssertionError("size not refused");}catch(IOException expected){}
        try{ModelCatalog.copyVerified(new ByteArrayInputStream(abc),new ByteArrayOutputStream(),10,()->true,x->{});throw new AssertionError("cancel not refused");}catch(IOException expected){}
        System.out.println("7 Java checks passed: hash, copy/progress, unknown digest, 2 catalogue checks, size bound, cancellation");
    }
}
