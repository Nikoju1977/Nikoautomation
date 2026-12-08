package fr.studioniko.automation;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Private, bounded, streaming import. Original names are metadata only. */
final class FileInbox {
    static final long FILE_LIMIT=64L*1024*1024, TOTAL_LIMIT=256L*1024*1024;
    static final int COUNT_LIMIT=200;
    private final File root;
    FileInbox(File root) throws IOException { this.root=root.getCanonicalFile(); if(!this.root.isDirectory()&&!this.root.mkdirs())throw new IOException("Dossier privé inaccessible"); }
    private static String safeLabel(String value,String fallback){
        if(value==null)return fallback;
        value=value.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]"," ").trim();
        return value.isEmpty()?fallback:value.substring(0,Math.min(180,value.length()));
    }
    synchronized String deposit(InputStream input,String name,String mime,BooleanSupplier cancelled) throws Exception {
        if(input==null)throw new IOException("Fichier inaccessible");
        long used=0;int count=0;
        File[] entries=root.listFiles();if(entries==null)throw new IOException("Inventaire inaccessible");
        for(File d:entries){if(d.isDirectory()&&d.getName().matches("[0-9a-f]{32}")){count++;used+=new File(d,"payload").length();}}
        long budget=Math.min(FILE_LIMIT,TOTAL_LIMIT-used);
        if(count>=COUNT_LIMIT||budget<=0)throw new IOException("Limite du dépôt atteinte ; aucun fichier supprimé");
        if(root.getUsableSpace()<8L*1024*1024)throw new IOException("Espace disque insuffisant");
        String id=UUID.randomUUID().toString().replace("-","");File pending=new File(root,".pending-"+id), target=new File(root,id);
        if(!pending.mkdir())throw new IOException("Création impossible");
        File data=new File(pending,"payload"),meta=new File(pending,"meta");boolean committed=false;
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");long size=0;byte[] buffer=new byte[65536];
            try(FileOutputStream out=new FileOutputStream(data)){
                int n;while((n=input.read(buffer))!=-1){if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new IOException("Import annulé");if(n==0)continue;size+=n;if(size>budget)throw new IOException("Limite de taille du dépôt dépassée");if(root.getUsableSpace()<8L*1024*1024)throw new IOException("Espace disque insuffisant");out.write(buffer,0,n);digest.update(buffer,0,n);}out.getFD().sync();
            }
            StringBuilder hash=new StringBuilder();for(byte b:digest.digest())hash.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            String record=safeLabel(name,"document")+"\n"+safeLabel(mime,"application/octet-stream")+"\n"+size+"\n"+hash+"\n";
            try(FileOutputStream out=new FileOutputStream(meta)){out.write(record.getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
            if(cancelled.getAsBoolean())throw new IOException("Import annulé");
            if(!pending.renameTo(target))throw new IOException("Enregistrement impossible");committed=true;return id;
        }finally{if(!committed){data.delete();meta.delete();pending.delete();}}
    }
    File payload(String id) throws IOException {
        if(id==null||!id.matches("[0-9a-f]{32}"))throw new IOException("Identifiant invalide");
        File dir=new File(root,id),f=new File(dir,"payload");
        if(!dir.getCanonicalFile().equals(dir.getAbsoluteFile())||!f.getCanonicalFile().equals(f.getAbsoluteFile())||!f.isFile()||!new File(dir,"meta").isFile())throw new IOException("Document introuvable");
        return f;
    }
}
