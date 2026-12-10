package fr.studioniko.automation;

import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.CharacterCodingException;
import java.util.regex.Pattern;

/** Bounded normalized SDR .cube reader. File rows: red fastest; Media3 axes: [R][G][B]. */
final class VideoLut {
    static final int MAX_BYTES=2*1024*1024,MAX_SIZE=33;
    private static final Pattern DECIMAL=Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    final int size;
    private final int[] colors;
    private VideoLut(int size,int[] colors){this.size=size;this.colors=colors;}
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("LUT 3D SDR normalisée invalide ou non prise en charge");}
    private static void require(boolean ok){if(!ok)throw invalid();}
    private static double number(String s){
        require(s.length()<=32&&DECIMAL.matcher(s).matches());
        double v=Double.parseDouble(s);require(Double.isFinite(v));return v;
    }
    private static int channel(String s){double v=number(s);require(v>=0&&v<=1);return (int)Math.round(v*255);}
    static VideoLut read(File source)throws IOException{
        if(source==null||!source.isFile()||source.length()<1||source.length()>MAX_BYTES)throw new IOException("Fichier LUT limité à 2 Mio");
        try(FileInputStream in=new FileInputStream(source);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] block=new byte[8192];int count;
            while((count=in.read(block))!=-1){
                if(count>MAX_BYTES-out.size())throw new IOException("Fichier LUT trop volumineux");
                out.write(block,0,count);
            }
            return parse(out.toByteArray());
        }
    }
    static VideoLut parse(byte[] raw){
        require(raw!=null&&raw.length>0&&raw.length<=MAX_BYTES);
        String text;
        try{text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();}
        catch(CharacterCodingException e){throw invalid();}
        if(text.startsWith("\ufeff"))text=text.substring(1);
        int n=0,count=0;int[] values=null;
        boolean title=false,min=false,max=false,range=false;
        for(String line:text.split("\r?\n",-1)){
            require(line.length()<=512);
            for(int i=0;i<line.length();i++){char c=line.charAt(i);require(c=='\t'||c>=32&&c!=127&&!(c>=128&&c<=159));}
            int comment=line.indexOf('#');if(comment>=0)line=line.substring(0,comment);
            line=line.trim();if(line.isEmpty())continue;
            String[] p=line.split("[ \\t]+");
            switch(p[0]){
                case "TITLE":
                    require(count==0&&!title&&line.matches("TITLE[ \\t]+\"[^\"]{0,200}\""));title=true;break;
                case "LUT_3D_SIZE":
                    require(count==0&&n==0&&p.length==2&&p[1].matches("[0-9]{1,2}"));n=Integer.parseInt(p[1]);require(n>=2&&n<=MAX_SIZE);values=new int[n*n*n];break;
                case "DOMAIN_MIN":
                    require(count==0&&!min&&!range&&p.length==4&&number(p[1])==0&&number(p[2])==0&&number(p[3])==0);min=true;break;
                case "DOMAIN_MAX":
                    require(count==0&&!max&&!range&&p.length==4&&number(p[1])==1&&number(p[2])==1&&number(p[3])==1);max=true;break;
                case "LUT_3D_INPUT_RANGE":
                    require(count==0&&!range&&!min&&!max&&p.length==3&&number(p[1])==0&&number(p[2])==1);range=true;break;
                default:
                    require(values!=null&&count<values.length&&p.length==3);
                    values[count++]=0xff000000|(channel(p[0])<<16)|(channel(p[1])<<8)|channel(p[2]);
            }
        }
        require(values!=null&&count==values.length);
        return new VideoLut(n,values);
    }
    int[][][] cube(){
        int[][][] out=new int[size][size][size];
        for(int b=0;b<size;b++)for(int g=0;g<size;g++)for(int r=0;r<size;r++)out[r][g][b]=colors[r+size*(g+size*b)];
        return out;
    }
}
