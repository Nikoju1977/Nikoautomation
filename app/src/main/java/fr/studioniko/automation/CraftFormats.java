package fr.studioniko.automation;
import java.io.*;
import java.util.Arrays;
import org.json.JSONObject;
final class CraftFormats {
    static {System.loadLibrary("niko_craft");}
    private static native String identifyNative(byte[] head);
    static JSONObject inspect(File file)throws Exception{
        byte[] head=new byte[4096];int used=0;
        try(InputStream in=new FileInputStream(file)){
            while(used<head.length){int n=in.read(head,used,head.length-used);if(n<=0)break;used+=n;}
        }
        String report=identifyNative(Arrays.copyOf(head,used));
        if(report==null)throw new IOException("Analyse Craft indisponible");
        String[] parts=report.split("\t",-1);
        if(parts.length!=3)throw new IOException("Résultat Craft invalide");
        return new JSONObject().put("extension",parts[0]).put("mime",parts[1]).put("family",parts[2])
            .put("recognized",!parts[0].equals("unknown")).put("bytesExamined",used)
            .put("verification","signature-only").put("engine","craft-sniff");
    }
}
