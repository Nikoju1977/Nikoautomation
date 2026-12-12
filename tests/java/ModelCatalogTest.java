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
        check(ModelCatalog.MODELS.length==5,"5 approved models");
        check(ModelCatalog.byId("Qwen3 0.6B Q8_0")==ModelCatalog.QWEN3,"Qwen3 ID");
        check(ModelCatalog.byHash("9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031")==ModelCatalog.QWEN3,"official Qwen3 digest");
        check(ModelCatalog.QWEN3.asset==null,"optional import only");
        check(ModelCatalog.formatPrompt(ModelCatalog.QWEN3,"system","question").endsWith("<|im_start|>assistant\n<think>\n\n</think>\n\n"),"Qwen3 no-thinking template");
        check(ModelCatalog.formatPrompt(ModelCatalog.CODER,"system","question").equals("<|im_start|>system\nsystem<|im_end|>\n<|im_start|>user\nquestion<|im_end|>\n<|im_start|>assistant\n"),"legacy template unchanged");
        check(ModelCatalog.byHash(ModelCatalog.PLANNER.sha)==ModelCatalog.PLANNER,"planner digest");
        check(ModelCatalog.byHash(ModelCatalog.REVIEWER.sha)==ModelCatalog.REVIEWER,"reviewer digest");
        check(ModelCatalog.PLANNER.asset.endsWith("qwen-instruct-0.5b.gguf")&&ModelCatalog.REVIEWER.asset.endsWith("smollm2-360m.gguf"),"bundled assets");
        File dir=java.nio.file.Files.createTempDirectory("model-team").toFile();
        try {
            check(!ModelCatalog.teamReady(dir),"empty team");
            new File(dir,ModelCatalog.CODER.file).createNewFile();
            check(!ModelCatalog.teamReady(dir),"reviewer absent");
            new File(dir,ModelCatalog.REVIEWER.file).createNewFile();
            check(ModelCatalog.teamReady(dir)&&ModelCatalog.primary(dir)==ModelCatalog.CODER,"coder fallback");
            new File(dir,ModelCatalog.PLANNER.file).createNewFile();
            check(ModelCatalog.primary(dir)==ModelCatalog.PLANNER,"prefer instruct");
            check(ModelCatalog.consensus("stats","stats").equals("stats"),"agreement");
            for(String[] pair:new String[][]{{"stats","sha256"},{null,null},{"",""},{"stats",null},{"stats ","stats "},{"stats;exec","stats;exec"}}){
                try{ModelCatalog.consensus(pair[0],pair[1]);throw new AssertionError("invalid consensus accepted");}catch(IllegalStateException expected){}
            }
        }finally{for(File f:dir.listFiles())f.delete();dir.delete();}
        System.out.println("Java checks passed: verified imports, multi-model catalog, selection, consensus and disagreement");
    }
}
