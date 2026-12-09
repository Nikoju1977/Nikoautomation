package fr.studioniko.automation;
import java.io.*;
import java.nio.*;
import java.util.function.BooleanSupplier;

/** Restricted RGB image decoder: no external codecs, metadata or network. */
final class ExtendedRaster {
    static final int MAX_PIXELS=4_000_000, MAX_DIM=4096, MAX_BYTES=21_000_000;
    static final class Raster {
        final int width,height; final int[] argb;
        Raster(int w,int h){width=w;height=h;argb=new int[w*h];}
    }
    private static void require(boolean ok,String message)throws IOException{if(!ok)throw new IOException(message);}
    private static void guard(BooleanSupplier cancel)throws IOException{require(!Thread.currentThread().isInterrupted()&&!cancel.getAsBoolean(),"Conversion annulée");}
    private static int u(byte[] b,int i){return b[i]&255;}
    private static int le16(byte[] b,int i){return u(b,i)|(u(b,i+1)<<8);}
    private static int pixel(int r,int g,int b){return 0xff000000|(r<<16)|(g<<8)|b;}
    private static Raster raster(long w,long h)throws IOException{
        require(w>=1&&h>=1&&w<=MAX_DIM&&h<=MAX_DIM&&w*h<=MAX_PIXELS,"Dimensions hors limites");return new Raster((int)w,(int)h);
    }
    static boolean matchesTga(File file)throws IOException{
        if(file.length()<21||file.length()>MAX_BYTES)return false;
        byte[] h=new byte[18];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(h);}
        return tgaHeader(h,file.length());
    }
    private static boolean tgaHeader(byte[] b,long size){
        if(b.length<18)return false;
        for(int i=0;i<12;i++)if(i!=2&&b[i]!=0)return false;
        if(u(b,2)!=2||u(b,16)!=24||(u(b,17)&~48)!=0)return false;
        long w=le16(b,12),h=le16(b,14),end=18+3*w*h;
        return w>0&&h>0&&w<=MAX_DIM&&h<=MAX_DIM&&w*h<=MAX_PIXELS&&(size==end||size==end+26);
    }
    static Raster decode(File file,String format,BooleanSupplier cancel)throws IOException{
        long n=file.length();require(n>=1&&n<=MAX_BYTES,"Fichier image hors limites");guard(cancel);
        byte[] b=new byte[(int)n];try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){in.readFully(b);require(in.read()==-1,"Taille modifiée");}
        guard(cancel);switch(format){case "tga":return tga(b,cancel);case "tif":return tiff(b,cancel);case "qoi":return qoi(b,cancel);default:throw new IOException("Format non pris en charge");}
    }
    private static Raster tga(byte[] b,BooleanSupplier cancel)throws IOException{
        require(tgaHeader(b,b.length),"TGA RGB24 non compressé requis");int w=le16(b,12),h=le16(b,14),end=18+3*w*h;
        if(b.length!=end){byte[] footer="TRUEVISION-XFILE.\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII);for(int i=0;i<8;i++)require(b[end+i]==0,"Extensions TGA non prises en charge");for(int i=0;i<footer.length;i++)require(b[end+8+i]==footer[i],"Pied TGA invalide");}
        guard(cancel);Raster r=raster(w,h);int flags=u(b,17),p=18;
        for(int y=0;y<h;y++){guard(cancel);int row=(flags&32)!=0?y:h-1-y;for(int x=0;x<w;x++){int col=(flags&16)!=0?w-1-x:x;r.argb[row*w+col]=pixel(u(b,p+2),u(b,p+1),u(b,p));p+=3;}}return r;
    }
    private static long uint(ByteBuffer b,int p){return b.getInt(p)&0xffffffffL;}
    private static int ushort(ByteBuffer b,int p){return b.getShort(p)&65535;}
    private static int pos(long p,long n,int limit)throws IOException{require(p>=0&&n>=0&&p<=limit&&n<=limit-p,"Offset TIFF invalide");return (int)p;}
    private static boolean overlaps(long a,long an,long b,long bn){return a<b+bn&&b<a+an;}
    private static Raster tiff(byte[] raw,BooleanSupplier cancel)throws IOException{
        require(raw.length>=14,"TIFF tronqué");boolean little=raw[0]=='I'&&raw[1]=='I',big=raw[0]=='M'&&raw[1]=='M';require(little||big,"Ordre TIFF invalide");
        ByteBuffer b=ByteBuffer.wrap(raw).order(little?ByteOrder.LITTLE_ENDIAN:ByteOrder.BIG_ENDIAN);require(ushort(b,2)==42,"TIFF classique requis");
        int d=pos(uint(b,4),2,raw.length);require(d>=8,"IFD TIFF invalide");int count=ushort(b,d);require(count>=10&&count<=11,"TIFF RGB simple requis");int size=2+12*count+4;pos(d,size,raw.length);require(uint(b,d+size-4)==0,"TIFF multipage refusé");
        long[] tags=new long[285];java.util.Arrays.fill(tags,-1);int bits=-1,previous=0;
        for(int i=0;i<count;i++){int p=d+2+i*12,tag=ushort(b,p),type=ushort(b,p+2);long n=uint(b,p+4);require(tag>previous,"Tags TIFF non triés ou dupliqués");previous=tag;
            if(tag==258){require(type==3&&n==3,"Profondeur TIFF invalide");bits=pos(uint(b,p+8),6,raw.length);require(bits>=8&&!overlaps(bits,6,d,size),"Bits TIFF superposés");for(int j=0;j<3;j++)require(ushort(b,bits+2*j)==8,"TIFF RGB8 requis");continue;}
            require(tag==256||tag==257||tag==259||tag==262||tag==273||tag==274||tag==277||tag==278||tag==279||tag==284,"Tag TIFF non pris en charge");require(n==1&&(type==3||type==4),"Champ TIFF non pris en charge");tags[tag]=type==3?ushort(b,p+8):uint(b,p+8);
        }
        long w=tags[256],h=tags[257];require(w>=1&&h>=1&&w<=MAX_DIM&&h<=MAX_DIM&&w*h<=MAX_PIXELS,"Dimensions TIFF hors limites");
        require(bits>=0&&tags[259]==1&&tags[262]==2&&(tags[274]==-1||tags[274]==1)&&tags[277]==3&&tags[278]>=h&&tags[279]==3*w*h&&tags[284]==1,"TIFF RGB8 une bande non compressée requis");
        int p=pos(tags[273],tags[279],raw.length);require(p>=8&&!overlaps(p,tags[279],d,size)&&!overlaps(p,tags[279],bits,6),"Raster TIFF superposé");guard(cancel);Raster r=raster(w,h);
        for(int y=0;y<r.height;y++){guard(cancel);for(int x=0;x<r.width;x++){r.argb[y*r.width+x]=pixel(u(raw,p),u(raw,p+1),u(raw,p+2));p+=3;}}return r;
    }
    private static int hash(int p){return ((((p>>>16)&255)*3+((p>>>8)&255)*5+(p&255)*7+(p>>>24)*11)&63);}
    private static Raster qoi(byte[] b,BooleanSupplier cancel)throws IOException{
        require(b.length>=22&&b[0]=='q'&&b[1]=='o'&&b[2]=='i'&&b[3]=='f',"QOI invalide");ByteBuffer buf=ByteBuffer.wrap(b);long w=uint(buf,4),h=uint(buf,8);
        require(u(b,12)==3&&u(b,13)==0,"QOI RGB sRGB requis");int end=b.length-8;for(int i=0;i<7;i++)require(b[end+i]==0,"Fin QOI invalide");require(b[b.length-1]==1,"Fin QOI invalide");
        guard(cancel);Raster r=raster(w,h);int[] index=new int[64];int px=0xff000000,p=14,run=0;
        for(int i=0;i<r.argb.length;i++){
            if(i%r.width==0)guard(cancel);
            if(run>0)run--;else{
                require(p<end,"QOI tronqué");int op=u(b,p++),red=(px>>>16)&255,green=(px>>>8)&255,blue=px&255;
                if(op==254||op==255){int need=op==254?3:4;require(end-p>=need,"QOI tronqué");px=pixel(u(b,p),u(b,p+1),u(b,p+2));if(need==4)require(u(b,p+3)==255,"QOI alpha non pris en charge");p+=need;}
                else switch(op&192){
                    case 0:px=index[op&63];break;
                    case 64:px=pixel((red+((op>>>4)&3)-2)&255,(green+((op>>>2)&3)-2)&255,(blue+(op&3)-2)&255);break;
                    case 128:require(p<end,"QOI luma tronqué");int dg=(op&63)-32,v=u(b,p++);px=pixel((red+dg+(v>>>4)-8)&255,(green+dg)&255,(blue+dg+(v&15)-8)&255);break;
                    default:run=op&63;require(run<r.argb.length-i,"Run QOI dépasse le raster");
                }
            }
            require((px>>>24)==255,"QOI alpha non pris en charge");index[hash(px)]=px;r.argb[i]=px;
        }
        require(run==0&&p==end,"Données QOI supplémentaires");guard(cancel);return r;
    }
}
