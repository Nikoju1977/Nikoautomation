package fr.studioniko.automation;

/** Explicit bounded trim range in milliseconds. -1/-1 means full source. */
final class VideoClip {
    final long startMs,endMs,durationMs;
    final boolean trimmed;
    private VideoClip(long start,long end,boolean trim){startMs=start;endMs=end;durationMs=end-start;trimmed=trim;}
    static VideoClip of(long sourceMs,long start,long end){
        if(sourceMs<=0||sourceMs>120000)throw new IllegalArgumentException("Source vidéo limitée à 120 secondes");
        if(start==-1&&end==-1)return new VideoClip(0,sourceMs,false);
        if(start<0||end>sourceMs||end<=start||end-start<500)throw new IllegalArgumentException("Découpage : 500 ms minimum, dans la durée source");
        return new VideoClip(start,end,start!=0||end!=sourceMs);
    }
    boolean acceptsDuration(long actual){
        if(actual<=0||actual>121000)return false;
        long tolerance=trimmed?Math.min(250,durationMs/4):Math.max(500,Math.min(1000,durationMs/10));
        return Math.abs(actual-durationMs)<=tolerance;
    }
}
