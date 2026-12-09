package fr.studioniko.automation;
import java.io.*;
import java.util.function.BooleanSupplier;
/** Geometry-only conversion. No sidecar files or network. */
final class CraftMesh{
    static{System.loadLibrary("niko_craft");}
    private static native byte[] convertNative(byte[] input,int from,int to);
    static int kind(String f){switch(f){case "obj":return 0;case "stl":return 1;case "ply":return 2;case "gltf":case "glb":return 3;default:throw new IllegalArgumentException("Format 3D inconnu");}}
    static boolean output(String f){return "obj".equals(f)||"stl".equals(f)||"glb".equals(f);}
    static void convert(File source,File target,String from,String to,BooleanSupplier cancelled)throws Exception{
        int input=kind(from),dest=kind(to);if(!output(to))throw new IllegalArgumentException("Sortie OBJ, STL ou GLB");
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        long size=source.length();if(size<=0||size>8388608)throw new IOException("Source 3D limitée à 8 Mio");
        if(target.getParentFile().getUsableSpace()<32L*1024*1024)throw new IOException("Espace disque insuffisant");
        if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new IOException("Conversion annulée");
        byte[] raw=new byte[(int)size];
        try(DataInputStream in=new DataInputStream(new FileInputStream(source))){in.readFully(raw);if(in.read()!=-1)throw new IOException("Source modifiée");}
        byte[] out=convertNative(raw,input,dest);
        if(out==null||out.length==0)throw new IOException("Maillage refusé : géométrie invalide, ressource externe, animation, nuage de points ou limite dépassée");
        if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new IOException("Conversion annulée");
        try(FileOutputStream file=new FileOutputStream(target)){file.write(out);file.getFD().sync();}
    }
}
