package fr.studioniko.automation;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public class FileInboxTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("niko-inbox").toFile();try{
            FileInbox inbox=new FileInbox(dir);
            String id=inbox.deposit(new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)),"../note\n.txt","text/plain",()->false);
            check(id.matches("[a-f0-9]{32}"));check(new String(Files.readAllBytes(inbox.payload(id).toPath()),StandardCharsets.UTF_8).equals("abc"));
            String meta=new String(Files.readAllBytes(new File(dir,id+"/meta").toPath()),StandardCharsets.UTF_8);check(meta.contains("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));check(meta.split("\n").length==4);
            try{inbox.payload("../note");throw new AssertionError();}catch(IOException expected){}
            try{inbox.deposit(new ByteArrayInputStream(new byte[100]),"x","x",()->true);throw new AssertionError();}catch(IOException expected){}
            check(dir.list().length==1);
            InputStream oversized=new InputStream(){long remaining=FileInbox.FILE_LIMIT+1;public int read(){return remaining-->0?1:-1;}public int read(byte[] b,int off,int len){if(remaining<=0)return -1;int n=(int)Math.min(remaining,len);remaining-=n;return n;}};
            try{inbox.deposit(oversized,"big","application/octet-stream",()->false);throw new AssertionError();}catch(IOException expected){}
            check(dir.list().length==1);check(inbox.payload(id).length()==3);
            System.out.println("FileInbox: 8 checks PASS (stream, SHA-256, metadata, traversal, cancel, size limit, cleanup, preservation)");
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(dir.toPath())){paths.sorted(java.util.Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException e){throw new RuntimeException(e);}});}}
    }
}
