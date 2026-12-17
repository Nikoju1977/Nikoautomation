package fr.studioniko.automation;

import java.io.*;
import java.security.*;
import java.util.function.BooleanSupplier;

/** One authorized checkpoint, stored in the application's private directory. */
final class JepaModelStore {
    static final long BYTES=118829216L;
    static final String SHA="2c6fa6bed8349e06f8b2f63e0e7550791bea16971aba0f66493e4dbcca673d95";
    private final File root;
    JepaModelStore(File privateRoot) { root=new File(privateRoot,"jepa-model"); }
    File model(){return new File(root,"vision-q8.gguf");}
    static void check(BooleanSupplier cancelled) throws IOException {
        if(cancelled.getAsBoolean())throw new IOException("Annulé");
    }
    void install(InputStream source,BooleanSupplier cancelled) throws IOException {
        if(source==null)throw new IOException("Fichier inaccessible");
        check(cancelled);
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Stockage privé indisponible");
        File temp=File.createTempFile("import-", ".partial",root);
        try {
            MessageDigest md;
            try {md=MessageDigest.getInstance("SHA-256");}
            catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
            long total=0;
            try(FileOutputStream out=new FileOutputStream(temp)){
                byte[] buffer=new byte[65536];int n;
                while((n=source.read(buffer))!=-1){
                    check(cancelled);
                    if(n==0)continue;
                    total+=n;
                    if(total>BYTES)throw new IOException("Modèle trop volumineux");
                    md.update(buffer,0,n);out.write(buffer,0,n);
                }
                out.getFD().sync();
            }
            if(total!=BYTES||!SHA.equals(hex(md.digest())))throw new IOException("Modèle JEPA non autorisé (SHA-256)");
            check(cancelled);
            // Same-directory rename: never expose the partial file as a checkpoint.
            if(!temp.renameTo(model()))throw new IOException("Installation atomique impossible");
        } finally { if(temp.exists())temp.delete(); }
    }
    private static String hex(byte[] data){
        StringBuilder s=new StringBuilder(64);
        for(byte b:data){s.append(Character.forDigit((b>>>4)&15,16));s.append(Character.forDigit(b&15,16));}
        return s.toString();
    }
}
