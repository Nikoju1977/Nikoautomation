package fr.studioniko.automation;
import java.io.*;
import java.nio.file.*;
public final class JepaModelStoreTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("jepa-store").toFile();
        JepaModelStore store=new JepaModelStore(root);
        try{
            try{store.install(new ByteArrayInputStream(new byte[8]),()->false);throw new AssertionError("Invalid model accepted");}catch(IOException expected){}
            check(!store.model().exists());
            try{store.install(new ByteArrayInputStream(new byte[8]),()->true);throw new AssertionError("Cancelled accepted");}catch(IOException expected){}
            check(!store.model().exists());
            try(InputStream in=new FileInputStream(args[0])){store.install(in,()->false);}
            check(store.model().length()==JepaModelStore.BYTES);
            try{store.install(new ByteArrayInputStream(new byte[8]),()->false);throw new AssertionError("Invalid replacement accepted");}catch(IOException expected){}
            check(store.model().length()==JepaModelStore.BYTES);
            check(store.model().getParentFile().list().length==1);
            System.out.println("PASS: verified real model import, invalid replacement, cancellation, partial cleanup");
        }finally{store.model().delete();store.model().getParentFile().delete();root.delete();}
    }
}
