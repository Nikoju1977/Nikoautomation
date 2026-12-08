package fr.studioniko.automation;
import java.io.*;
/** PCM16-only offline converter. Output is always a new app-owned temporary file. */
final class CraftAudio {
    static {System.loadLibrary("niko_craft");}
    private static native byte[] convertNative(byte[] input,int format,int rate,boolean normalize);
    static void convert(File source,File target,String format,int rate,boolean normalize)throws Exception{
        if(!"wav".equals(format)&&!"aiff".equals(format))throw new IllegalArgumentException("Format WAV ou AIFF requis");
        if(rate!=44100&&rate!=48000)throw new IllegalArgumentException("Fréquence 44100 ou 48000 requise");
        if(source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Original protégé");
        long size=source.length();
        if(size<12||size>12000000)throw new IOException("Taille audio hors limites (12 Mo)");
        byte[] raw=new byte[(int)size];
        try(DataInputStream in=new DataInputStream(new FileInputStream(source))){in.readFully(raw);if(in.read()!=-1)throw new IOException("Fichier modifié pendant la lecture");}
        byte[] out=convertNative(raw,"wav".equals(format)?0:1,rate,normalize);
        if(out==null||out.length==0)throw new IOException("PCM 16 bits WAV/AIFF mono ou stéréo uniquement, 30 s maximum ; vérifier le fichier");
        try(FileOutputStream file=new FileOutputStream(target)){file.write(out);file.getFD().sync();}
    }
}
