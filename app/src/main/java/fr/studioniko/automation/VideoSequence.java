package fr.studioniko.automation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A bounded single-track edit plan, independent of codecs and Android UI. */
final class VideoSequence {
    static final long MAX_BYTES=64L*1024*1024;
    static final int MAX_CLIPS=4;
    static final class Segment {
        final int width,height,rotation,audioRate,audioChannels;
        final long bytes,sourceMs;
        final VideoClip clip;
        Segment(int w,int h,int rotation,int rate,int channels,long bytes,long sourceMs,long start,long end){
            if(w<2||h<2||Math.max(w,h)>4096||(long)w*h>9000000||rotation!=0||bytes<1||bytes>MAX_BYTES||
               !((rate==0&&channels==0)||(rate>=8000&&rate<=96000&&(channels==1||channels==2))))
                throw new IllegalArgumentException("Source de montage incompatible");
            this.width=w;this.height=h;this.rotation=rotation;audioRate=rate;audioChannels=channels;
            this.bytes=bytes;this.sourceMs=sourceMs;clip=VideoClip.of(sourceMs,start,end);
            if(clip.durationMs<500)throw new IllegalArgumentException("Chaque plan doit durer au moins 500 ms");
        }
    }
    final List<Segment> segments;
    final long durationMs,totalBytes;
    private VideoSequence(List<Segment> s,long d,long b){segments=Collections.unmodifiableList(new ArrayList<>(s));durationMs=d;totalBytes=b;}
    static VideoSequence of(List<Segment> input){
        if(input==null||input.size()<2||input.size()>MAX_CLIPS)throw new IllegalArgumentException("Montage : 2 à 4 plans requis");
        List<Segment> copy=new ArrayList<>(input);
        Segment first=copy.get(0);if(first==null)throw new IllegalArgumentException("Plan absent");
        long duration=0,bytes=0;
        for(Segment s:copy){
            if(s==null||s.width!=first.width||s.height!=first.height||s.audioRate!=first.audioRate||s.audioChannels!=first.audioChannels)
                throw new IllegalArgumentException("Montage : mêmes dimensions et caractéristiques audio requises");
            duration+=s.clip.durationMs;bytes+=s.bytes;
            if(duration>120000||bytes>MAX_BYTES)throw new IllegalArgumentException("Montage : 120 s et 64 Mio cumulés maximum");
        }
        return new VideoSequence(copy,duration,bytes);
    }
    boolean acceptsDuration(long actual){return actual>0&&actual<=121000&&Math.abs(actual-durationMs)<=Math.min(500,durationMs/5);}
}
