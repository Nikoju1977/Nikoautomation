package fr.studioniko.automation;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Versioned JNI packet: NVT1, count, then start/end in 10 ms units, byte length, UTF-8. */
final class VoiceSegments {
    static final class Cue {
        final int startMs,endMs;final String text;
        Cue(int start,int end,String text){startMs=start;endMs=end;this.text=text;}
    }
    final String text;final List<Cue> cues;final boolean timed;
    private VoiceSegments(String text,List<Cue> cues,boolean timed){this.text=text;this.cues=Collections.unmodifiableList(cues);this.timed=timed;}
    static VoiceSegments parse(byte[] packet,int samples)throws IOException{
        if(packet==null||packet.length<8||packet.length>70000||samples<1600||samples>9600000)throw new IOException("Paquet Whisper invalide");
        ByteBuffer b=ByteBuffer.wrap(packet);
        if(b.getInt()!=0x4e565431)throw new IOException("Version Whisper invalide");
        int count=b.getInt();if(count<0||count>200)throw new IOException("Nombre de segments invalide");
        StringBuilder text=new StringBuilder();List<Cue> cues=new ArrayList<>();boolean timed=true;int previous=0;
        for(int i=0;i<count;i++){
            if(b.remaining()<12)throw new IOException("Segment incomplet");
            int start=b.getInt(),end=b.getInt(),length=b.getInt();
            if(length<0||length>b.remaining())throw new IOException("Taille segment invalide");
            byte[] raw=new byte[length];b.get(raw);
            String value=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString();
            text.append(value);if(text.length()>32000)throw new IOException("Transcription trop longue");
            String plain=value.trim();if(plain.isEmpty())continue;
            if(start<previous||start<0||end<=start||end>samples/160||!validText(plain)){timed=false;continue;}
            previous=end;cues.add(new Cue(start*10,end*10,plain));
        }
        if(b.hasRemaining())throw new IOException("Données Whisper supplémentaires");
        if(!timed)cues.clear();
        return new VoiceSegments(text.toString().trim(),cues,timed&&!cues.isEmpty());
    }
    private static boolean validText(String s){
        if(s.codePointCount(0,s.length())>1000)return false;
        String[] lines=s.split("\n",-1);if(lines.length>4)return false;
        for(String line:lines){if(line.trim().isEmpty()||line.codePointCount(0,line.length())>250)return false;}
        return s.codePoints().noneMatch(c->(c<32&&c!=10)||(c>=127&&c<=159)||c=='<'||c=='>'||c=='&');
    }
}
