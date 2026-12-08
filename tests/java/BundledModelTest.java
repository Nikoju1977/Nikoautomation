package fr.studioniko.automation;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Arrays;
public class BundledModelTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception {
        File dir=Files.createTempDirectory("niko-bundle").toFile();
        byte[] data={71,71,85,70,1,2,3};
        ModelCatalog.Spec spec=new ModelCatalog.Spec("test",ModelCatalog.hex(MessageDigest.getInstance("SHA-256").digest(data)),"test.gguf");
        File target=new File(dir,spec.file);long[] n={0};
        try {
            BundledModel.install(dir,spec,()->new ByteArrayInputStream(data),()->false,v->n[0]=v);
            check(Arrays.equals(data,Files.readAllBytes(target.toPath()))&&n[0]==data.length);
            BundledModel.install(dir,spec,()->{throw new AssertionError("Existing model overwritten");},()->false,v->{});
            check(Arrays.equals(data,Files.readAllBytes(target.toPath())));
            target.delete();
            try {BundledModel.install(dir,spec,()->new ByteArrayInputStream(new byte[]{1}),()->false,v->{});throw new AssertionError();}catch(IOException expected){}
            check(!target.exists()&&dir.list().length==0);
            try {BundledModel.install(dir,spec,()->new ByteArrayInputStream(data),()->true,v->{});throw new AssertionError();}catch(IOException expected){}
            check(!target.exists()&&dir.list().length==0);
            try {BundledModel.install(dir,spec,()->{throw new IOException("read failed");},()->false,v->{});throw new AssertionError();}catch(IOException expected){}
            check(!target.exists()&&dir.list().length==0);
        } finally { for(File f:dir.listFiles())f.delete();dir.delete(); }
        System.out.println("PASS: bundled model install, reuse, digest rejection, cancellation, read failure");
    }
}
