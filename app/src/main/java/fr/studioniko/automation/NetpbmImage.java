package fr.studioniko.automation;
import java.io.*;
import java.util.function.BooleanSupplier;

/** Strict binary P4/P5/P6 reader. No paths or allocation from unchecked headers. */
final class NetpbmImage {
    static final int MAX_PIXELS=4_000_000, MAX_DIM=4096;
    static final class Raster {
        final int width,height; final int[] argb;
        Raster(int w,int h,int[] pixels){width=w;height=h;argb=pixels;}
    }
    private static void guard(BooleanSupplier cancel)throws IOException{
        if(Thread.currentThread().isInterrupted()||cancel.getAsBoolean())throw new IOException("Conversion annulée");
    }
    static boolean matches(File file)throws IOException{
        try(InputStream in=new FileInputStream(file)){int p=in.read(),n=in.read(),s=in.read();return p=='P'&&n>='4'&&n<='6'&&white(s);}
    }
    private static boolean white(int b){return b==32||b==9||b==10||b==13||b==12||b==11;}
    private static final class Header {
        final PushbackInputStream in; int count;
        Header(PushbackInputStream i){in=i;}
        int read()throws IOException{if(++count>8192)throw new IOException("En-tête Netpbm trop long");return in.read();}
        String token(boolean last)throws IOException{
            int c=read();
            while(white(c)||c=='#'){
                if(c=='#'){do{c=read();}while(c>=0&&c!=10&&c!=13);}
                else c=read();
            }
            StringBuilder t=new StringBuilder();
            while(c>=0&&!white(c)&&c!='#'){
                if(c<33||c>126||t.length()>=12)throw new IOException("Champ Netpbm invalide");
                t.append((char)c);c=read();
            }
            if(t.length()==0||c<0)throw new IOException("En-tête Netpbm incomplet");
            if(last){
                if(!white(c))throw new IOException("Séparateur raster invalide");
                // Binary raster begins immediately after the single whitespace byte.
            }else if(c=='#'){
                in.unread(c);count--;
            }
            return t.toString();
        }
        int number(boolean last,int max)throws IOException{
            String s=token(last);if(!s.matches("[0-9]{1,5}"))throw new IOException("Nombre Netpbm invalide");
            int n=Integer.parseInt(s);if(n<1||n>max)throw new IOException("Dimensions ou profondeur hors limites");return n;
        }
    }
    static Raster decode(File file,BooleanSupplier cancel)throws IOException{
        if(file.length()<1||file.length()>13_000_000L)throw new IOException("Netpbm limité à 13 Mo");
        guard(cancel);
        try(PushbackInputStream in=new PushbackInputStream(new BufferedInputStream(new FileInputStream(file)),1)){
            Header h=new Header(in);String magic=h.token(false);
            if(!magic.equals("P4")&&!magic.equals("P5")&&!magic.equals("P6"))throw new IOException("Netpbm binaire P4/P5/P6 requis");
            int w=h.number(false,MAX_DIM),height=h.number(magic.equals("P4"),MAX_DIM);
            if((long)w*height>MAX_PIXELS)throw new IOException("Netpbm limité à 4 MP");
            int max=magic.equals("P4")?1:h.number(true,255);
            int stride=magic.equals("P4")?(w+7)/8:magic.equals("P5")?w:w*3;
            if(file.length()!=(long)h.count+(long)stride*height)throw new IOException("Taille raster incohérente");
            guard(cancel);int[] pixels=new int[w*height];byte[] row=new byte[stride];DataInputStream data=new DataInputStream(in);
            for(int y=0;y<height;y++){
                guard(cancel);data.readFully(row);
                for(int x=0;x<w;x++){
                    int r,g,b;
                    if(magic.equals("P4")){r=g=b=((row[x/8]>>(7-x%8))&1)==0?255:0;}
                    else if(magic.equals("P5")){r=g=b=scale(row[x]&255,max);}
                    else{r=scale(row[3*x]&255,max);g=scale(row[3*x+1]&255,max);b=scale(row[3*x+2]&255,max);}
                    pixels[y*w+x]=0xff000000|(r<<16)|(g<<8)|b;
                }
            }
            if(in.read()!=-1)throw new IOException("Données supplémentaires interdites");guard(cancel);
            return new Raster(w,height,pixels);
        }
    }
    private static int scale(int n,int max)throws IOException{if(n>max)throw new IOException("Échantillon hors plage");return (n*255+max/2)/max;}
}
