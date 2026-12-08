package fr.studioniko.automation;

import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.media.*;
import android.os.SystemClock;
import org.json.JSONObject;
import java.io.*;
import java.nio.*;

/** Offline document / synthetic media writer. All paths supplied by the app, not by user or LLM. */
final class MediaFiles {
    private static final long TIME_LIMIT_MS=45000;
    static void pdf(File file,String text) throws IOException {
        if(text==null||text.isEmpty()||text.length()>12000)throw new IllegalArgumentException("PDF : 1 à 12000 caractères");
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setTextSize(13);paint.setColor(Color.BLACK);
        PdfDocument doc=new PdfDocument();
        PdfDocument.Page page=null;
        try(FileOutputStream out=new FileOutputStream(file)){
            int pageNumber=1,y=45;page=doc.startPage(new PdfDocument.PageInfo.Builder(595,842,pageNumber).create());
            for(String line:text.split("\n",-1)) {
                String rest=line;
                do {
                    if(y>795){doc.finishPage(page);page=null;page=doc.startPage(new PdfDocument.PageInfo.Builder(595,842,++pageNumber).create());y=45;}
                    int count=rest.isEmpty()?0:paint.breakText(rest,true,515,null);
                    if(count==0&&!rest.isEmpty())count=Character.charCount(rest.codePointAt(0));
                    if(count<rest.length()&&count>0&&Character.isHighSurrogate(rest.charAt(count-1)))count++;
                    page.getCanvas().drawText(rest.substring(0,count),40,y,paint);rest=rest.substring(count);y+=19;
                }while(!rest.isEmpty());
            }
            doc.finishPage(page);page=null;doc.writeTo(out);
        }finally{
            try{if(page!=null)doc.finishPage(page);}finally{doc.close();}
        }
    }
    private interface Source { byte[] frame(int i); long pts(int i); }
    private static void encode(File file,MediaFormat format,String codecName,int count,Source source) throws Exception {
        MediaCodec codec=MediaCodec.createByCodecName(codecName);MediaMuxer muxer=null;boolean started=false;int track=-1,frames=0,samples=0;boolean inputEnded=false,outputEnded=false;
        long deadline=SystemClock.elapsedRealtime()+TIME_LIMIT_MS;
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        try {
            codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();muxer=new MediaMuxer(file.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            while(!outputEnded){
                if(SystemClock.elapsedRealtime()>deadline)throw new IOException("Encodeur : délai dépassé");
                if(!inputEnded){int idx=codec.dequeueInputBuffer(5000);if(idx>=0){ByteBuffer in=codec.getInputBuffer(idx);if(in==null)throw new IOException("Buffer absent");in.clear();if(frames==count){codec.queueInputBuffer(idx,0,0,source.pts(frames),MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnded=true;}else{byte[] bytes=source.frame(frames);if(in.remaining()<bytes.length)throw new IOException("Buffer encodeur trop petit");in.put(bytes);codec.queueInputBuffer(idx,0,bytes.length,source.pts(frames),0);frames++;}}}
                int idx=codec.dequeueOutputBuffer(info,5000);
                if(idx==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){if(started)throw new IOException("Changement de format inattendu");track=muxer.addTrack(codec.getOutputFormat());muxer.start();started=true;}
                else if(idx>=0){ByteBuffer out=codec.getOutputBuffer(idx);if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){if(!started||out==null)throw new IOException("Sortie encodeur invalide");out.position(info.offset);out.limit(info.offset+info.size);muxer.writeSampleData(track,out,info);samples++;}outputEnded=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(idx,false);}
            }
            if(samples==0)throw new IOException("Aucun échantillon encodé");
        }finally{try{codec.stop();}catch(Exception ignored){}codec.release();if(muxer!=null){try{if(started)muxer.stop();}finally{muxer.release();}}}
        MediaExtractor extractor=new MediaExtractor();try{extractor.setDataSource(file.getAbsolutePath());if(extractor.getTrackCount()!=1)throw new IOException("Piste média absente");extractor.selectTrack(0);if(extractor.getSampleTime()<0)throw new IOException("Média vide");}finally{extractor.release();}
    }
    static void audio(File file,String input) throws Exception {
        JSONObject d=new JSONObject(input);if(d.length()!=2||!(d.opt("hz") instanceof Number)||!(d.opt("seconds") instanceof Number))throw new IllegalArgumentException("hz et seconds requis");double hz=d.getDouble("hz"),seconds=d.getDouble("seconds");if(!Double.isFinite(hz)||!Double.isFinite(seconds)||hz<20||hz>15000||seconds<.1||seconds>10)throw new IllegalArgumentException("hz 20–15000, seconds 0.1–10");
        final int rate=44100,n=(int)(seconds*rate),block=1024;
        MediaFormat f=MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC,rate,1);f.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);f.setInteger(MediaFormat.KEY_BIT_RATE,96000);f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,block*2);
        String name=new MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(f);if(name==null)throw new IOException("Encodeur AAC indisponible");
        encode(file,f,name,(n+block-1)/block,new Source(){public long pts(int i){return (long)i*block*1000000/rate;}public byte[] frame(int i){int start=i*block,k=Math.min(block,n-start);ByteBuffer b=ByteBuffer.allocate(k*2).order(ByteOrder.LITTLE_ENDIAN);for(int j=0;j<k;j++){int t=start+j;b.putShort((short)(8000*Math.sin(2*Math.PI*hz*t/rate)*Math.min(1,Math.min(t/220.0,(n-1-t)/220.0))));}return b.array();}});
    }
    static void video(File file,String title) throws Exception {
        if(title==null||title.trim().isEmpty()||title.length()>80)throw new IllegalArgumentException("Titre vidéo : 1 à 80 caractères");
        final int w=320,h=240,fps=10,count=30;String selected=null;int color=0;
        for(MediaCodecInfo c:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){
            if(!c.isEncoder())continue;try{MediaCodecInfo.CodecCapabilities cap=c.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC);if(!cap.getVideoCapabilities().areSizeAndRateSupported(w,h,fps))continue;
                for(int v:cap.colorFormats)if(v==MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar||v==MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar){selected=c.getName();color=v;break;}
                if(selected!=null)break;
            }catch(IllegalArgumentException ignored){}
        }
        if(selected==null)throw new IOException("Encodeur H.264 YUV420 compatible indisponible");
        final boolean semi=color==MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar;
        MediaFormat f=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,w,h);f.setInteger(MediaFormat.KEY_COLOR_FORMAT,color);f.setInteger(MediaFormat.KEY_BIT_RATE,350000);f.setInteger(MediaFormat.KEY_FRAME_RATE,fps);f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
        final Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);final Canvas canvas=new Canvas(bitmap);final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final int[] pixels=new int[w*h];
        try{encode(file,f,selected,count,new Source(){public long pts(int i){return (long)i*1000000/fps;}public byte[] frame(int i){canvas.drawColor(Color.rgb(12,21,30));p.setColor(Color.rgb(70,210,180));canvas.drawCircle(30+i*8,75,18,p);p.setColor(Color.WHITE);p.setTextSize(17);String shown=title;int n=p.breakText(shown,true,w-24,null);if(n<shown.length()&&n>0&&Character.isHighSurrogate(shown.charAt(n-1)))n--;canvas.drawText(shown.substring(0,n),12,145,p);p.setTextSize(12);canvas.drawText("STUDIO NIKO • "+(i+1)+" / "+count,12,200,p);bitmap.getPixels(pixels,0,w,0,0,w,h);byte[] yuv=new byte[w*h*3/2];int ySize=w*h;for(int y=0;y<h;y++)for(int x=0;x<w;x++){int rgb=pixels[y*w+x],r=(rgb>>16)&255,g=(rgb>>8)&255,b=rgb&255;yuv[y*w+x]=(byte)clamp(((66*r+129*g+25*b+128)>>8)+16);if((x&1)==0&&(y&1)==0){int u=clamp(((-38*r-74*g+112*b+128)>>8)+128),v=clamp(((112*r-94*g-18*b+128)>>8)+128),j=(y/2)*(w/2)+x/2;if(semi){yuv[ySize+2*j]=(byte)u;yuv[ySize+2*j+1]=(byte)v;}else{yuv[ySize+j]=(byte)u;yuv[ySize+ySize/4+j]=(byte)v;}}}return yuv;}});}finally{bitmap.recycle();}
    }
    private static int clamp(int x){return Math.max(0,Math.min(255,x));}
}
