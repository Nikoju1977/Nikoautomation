package fr.studioniko.automation;

import java.io.*;
import java.util.*;
import java.security.*;
import java.text.Normalizer;
import java.util.function.BooleanSupplier;

/** Bounded, local, model-versioned visual embeddings. No images or URIs are stored. */
final class VisualMemory {
    static final int DIM=768, LIMIT=2048, MAX_RESULTS=50;
    private static final String SCHEMA="NIKO-VISION-1:center-crop384-rgb8:"+JepaModelStore.SHA;
    private static final int MAX_FILE=9*1024*1024;
    private final File file;
    VisualMemory(File root){file=new File(root,"jepa-visual-memory.bin");}
    static final class Hit {
        final String id,label;
        final double score;
        Hit(String id,String label,double score){this.id=id;this.label=label;this.score=score;}
    }
    private static final class Entry {
        final String id,label;
        final float[] vector;
        Entry(String id,String label,float[] vector){this.id=id;this.label=label;this.vector=vector;}
    }
    private static void validate(String id,String label){
        if(id==null||!id.matches("[A-Za-z0-9._-]{1,128}")||label==null||label.length()>256)
            throw new IllegalArgumentException("Identifiant ou libellé invalide");
    }
    private static float[] unit(float[] a){
        if(a==null||a.length!=DIM)throw new IllegalArgumentException("Embedding incompatible");
        double sum=0;
        for(float x:a){if(!Float.isFinite(x))throw new IllegalArgumentException("Valeur non finie");sum+=(double)x*x;}
        if(!Double.isFinite(sum)||sum<=0)throw new IllegalArgumentException("Vecteur nul ou invalide");
        double norm=Math.sqrt(sum);
        float[] out=new float[DIM];
        for(int i=0;i<DIM;i++)out[i]=(float)(a[i]/norm);
        return out;
    }
    private static MessageDigest digest(){
        try{return MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private Map<String,Entry> read()throws IOException{
        Map<String,Entry> entries=new TreeMap<>();
        if(!file.exists())return entries;
        if(!file.isFile()||file.length()<32||file.length()>MAX_FILE)throw new IOException("Index invalide");
        byte[] all;
        try(InputStream in=new FileInputStream(file); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[65536];int n;
            while((n=in.read(buf))!=-1){if(n>MAX_FILE-out.size())throw new IOException("Index trop grand");out.write(buf,0,n);}
            all=out.toByteArray();
        }
        if(all.length<32)throw new IOException("Index tronqué");
        int length=all.length-32;
        MessageDigest md=digest();md.update(all,0,length);
        if(!MessageDigest.isEqual(md.digest(),Arrays.copyOfRange(all,length,all.length)))
            throw new IOException("Intégrité de l'index invalide");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(all,0,length))){
            if(!SCHEMA.equals(in.readUTF()))throw new IOException("Version de l'index incompatible");
            int count=in.readInt();
            if(count<0||count>LIMIT)throw new IOException("Taille de l'index invalide");
            for(int i=0;i<count;i++){
                String id=in.readUTF(),label=in.readUTF();
                validate(id,label);
                float[] vector=new float[DIM];
                for(int k=0;k<DIM;k++)vector[k]=in.readFloat();
                if(entries.put(id,new Entry(id,label,unit(vector)))!=null)throw new IOException("Identifiant dupliqué");
            }
            if(in.read()!=-1)throw new IOException("Données supplémentaires");
        }catch(IllegalArgumentException e){throw new IOException("Index corrompu",e);}
        return entries;
    }
    private void write(Map<String,Entry> entries,BooleanSupplier cancelled)throws IOException{
        JepaModelStore.check(cancelled);
        File temp=File.createTempFile("visual-", ".partial",file.getParentFile());
        try {
            MessageDigest md=digest();
            try(FileOutputStream raw=new FileOutputStream(temp);
                DataOutputStream out=new DataOutputStream(new DigestOutputStream(raw,md))){
                out.writeUTF(SCHEMA);out.writeInt(entries.size());
                for(Entry entry:entries.values()){
                    JepaModelStore.check(cancelled);
                    out.writeUTF(entry.id);out.writeUTF(entry.label);
                    for(float v:entry.vector)out.writeFloat(v);
                }
                out.flush();
                raw.write(md.digest());raw.getFD().sync();
            }
            JepaModelStore.check(cancelled);
            if(!temp.renameTo(file))throw new IOException("Écriture atomique impossible");
        }finally{if(temp.exists())temp.delete();}
    }
    // Serialize across instances in this process, read current file on each transaction.
    void put(String id,String label,float[] vector,BooleanSupplier cancelled)throws IOException{
        validate(id,label);float[] normalized=unit(vector);
        synchronized(VisualMemory.class){
            Map<String,Entry> entries=read();
            if(!entries.containsKey(id)&&entries.size()>=LIMIT)throw new IOException("Mémoire visuelle pleine");
            entries.put(id,new Entry(id,label,normalized));write(entries,cancelled);
        }
    }
    boolean remove(String id,BooleanSupplier cancelled)throws IOException{
        validate(id,"");
        synchronized(VisualMemory.class){
            Map<String,Entry> entries=read();
            if(entries.remove(id)==null)return false;
            write(entries,cancelled);return true;
        }
    }
    private static String normalizeText(String value){
        return Normalizer.normalize(value,Normalizer.Form.NFD)
            .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim();
    }
    private static String[] tokens(String query){
        if(query==null||query.length()>256)throw new IllegalArgumentException("Recherche invalide");
        String q=normalizeText(query);
        return q.isEmpty()?new String[0]:q.split("\\s+");
    }
    private static boolean matches(Entry entry,String[] terms){
        String haystack=normalizeText(entry.id+" "+entry.label);
        for(String term:terms)if(!haystack.contains(term))return false;
        return true;
    }
    static final class Listing {
        final String id,label;
        Listing(String id,String label){this.id=id;this.label=label;}
    }
    static final class Results<T> {
        final List<T> items;
        final int indexed,matched;
        Results(List<T> items,int indexed,int matched){
            this.items=Collections.unmodifiableList(items);this.indexed=indexed;this.matched=matched;
        }
    }
    Results<Listing> list(String filter,int max,BooleanSupplier cancelled)throws IOException{
        if(max<1||max>MAX_RESULTS)throw new IllegalArgumentException("Nombre de résultats invalide");
        String[] terms=tokens(filter);
        synchronized(VisualMemory.class){
            Map<String,Entry> entries=read();
            List<Listing> hits=new ArrayList<>();
            int matched=0;
            for(Entry entry:entries.values()){
                JepaModelStore.check(cancelled);
                if(matches(entry,terms)){
                    matched++;
                    if(hits.size()<max)hits.add(new Listing(entry.id,entry.label));
                }
            }
            JepaModelStore.check(cancelled);
            return new Results<>(hits,entries.size(),matched);
        }
    }
    List<Hit> search(float[] query,int max,BooleanSupplier cancelled)throws IOException{
        return search(query,max,-1.0,"",cancelled).items;
    }
    Results<Hit> search(float[] query,int max,double minScore,String filter,BooleanSupplier cancelled)throws IOException{
        if(max<1||max>MAX_RESULTS)throw new IllegalArgumentException("Nombre de résultats invalide");
        if(!Double.isFinite(minScore)||minScore< -1.0||minScore>1.0)throw new IllegalArgumentException("Seuil invalide");
        String[] terms=tokens(filter);
        float[] v=unit(query);
        synchronized(VisualMemory.class){
            List<Hit> hits=new ArrayList<>();
            Map<String,Entry> entries=read();
            for(Entry entry:entries.values()){
                JepaModelStore.check(cancelled);
                if(!matches(entry,terms))continue;
                double score=0;
                for(int i=0;i<DIM;i++)score+=(double)v[i]*entry.vector[i];
                score=Math.max(-1,Math.min(1,score));
                if(score>=minScore)hits.add(new Hit(entry.id,entry.label,score));
            }
            hits.sort(Comparator.comparingDouble((Hit h)->h.score).reversed().thenComparing(h->h.id));
            JepaModelStore.check(cancelled);
            return new Results<>(new ArrayList<>(hits.subList(0,Math.min(max,hits.size()))),entries.size(),hits.size());
        }
    }
}
