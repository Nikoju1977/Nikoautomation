package fr.studioniko.automation;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

final class ModelCatalog {
    static final class Spec {
        final String id, sha, file, asset;
        Spec(String id,String sha,String file){this(id,sha,file,null);}
        Spec(String id,String sha,String file,String asset){this.id=id;this.sha=sha;this.file=file;this.asset=asset;}
    }
    static final Spec[] MODELS={
        new Spec("Qwen Coder 1.5B Q4_K_M","cc324af070c2ecbfd324a30884d2f951a7ff756aba85cb811a6ec436933bb046","qwen-1.5b.gguf"),
        new Spec("Qwen Coder 0.5B Q4_K_M","1d9614638d18024d0fbb36575a15f1302a3adf044df10345688ec4f6e1c4ff32","qwen-0.5b.gguf","qwen/qwen-0.5b.gguf"),
        new Spec("Qwen Instruct 0.5B Q4_K_M","74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db","qwen-instruct-0.5b.gguf","qwen/qwen-instruct-0.5b.gguf"),
        new Spec("SmolLM2 360M Q4_K_M","2fa3f013dcdd7b99f9b237717fa0b12d75bbb89984cc1274be1471a465bac9c2","smollm2-360m.gguf","qwen/smollm2-360m.gguf"),
        new Spec("Qwen3 0.6B Q8_0","9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031","qwen3-0.6b-q8.gguf")};
    static final Spec CODER=MODELS[1], PLANNER=MODELS[2], REVIEWER=MODELS[3], QWEN3=MODELS[4];
    // Qwen3 non-thinking chat template; preserve legacy formatting for existing models.
    static String formatPrompt(Spec spec,String system,String user){
        String base="<|im_start|>system\n"+system+"<|im_end|>\n<|im_start|>user\n"+user+"<|im_end|>\n<|im_start|>assistant\n";
        return spec==QWEN3?base+"<think>\n\n</think>\n\n":base;
    }
    static boolean installed(File dir,Spec s){return new File(dir,s.file).isFile();}
    static Spec primary(File dir){return installed(dir,PLANNER)?PLANNER:CODER;}
    static boolean teamReady(File dir){return installed(dir,primary(dir))&&installed(dir,REVIEWER);}
    static String consensus(String a,String b){if(a==null||!a.matches("[a-z][a-z0-9_]{0,63}")||!a.equals(b))throw new IllegalStateException("Désaccord des modèles : choisir la compétence manuellement");return a;}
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
