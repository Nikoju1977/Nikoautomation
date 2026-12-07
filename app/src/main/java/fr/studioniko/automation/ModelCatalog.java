package fr.studioniko.automation;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

final class ModelCatalog {
    static final class Spec {
        final String id, sha, file;
        Spec(String id,String sha,String file){this.id=id;this.sha=sha;this.file=file;}
    }
    static final Spec[] MODELS={
        new Spec("Qwen Coder 1.5B Q4_K_M","cc324af070c2ecbfd324a30884d2f951a7ff756aba85cb811a6ec436933bb046","qwen-1.5b.gguf"),
        new Spec("Qwen Coder 0.5B Q4_K_M","1d9614638d18024d0fbb36575a15f1302a3adf044df10345688ec4f6e1c4ff32","qwen-0.5b.gguf")};
    static final long MAX_BYTES=1_300_000_000L;
    static Spec byId(String id){for(Spec s:MODELS)if(s.id.equals(id))return s;return null;}
    static Spec byHash(String hash){for(Spec s:MODELS)if(s.sha.equals(hash))return s;return null;}
    static String hex(byte[] data){StringBuilder b=new StringBuilder();for(byte x:data)b.append(String.format(Locale.ROOT,"%02x",x&255));return b.toString();}
    static String copyVerified(InputStream in,OutputStream out,long max,BooleanSupplier cancelled,LongConsumer progress) throws Exception {
        MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[1024*1024];long n=0;int k;
        while((k=in.read(buf))!=-1){if(cancelled.getAsBoolean())throw new IOException("Import annulé");if(k==0)continue;n+=k;if(n>max)throw new IOException("Fichier trop volumineux");md.update(buf,0,k);out.write(buf,0,k);progress.accept(n);}
        if(cancelled.getAsBoolean())throw new IOException("Import annulé");return hex(md.digest());
    }
}
