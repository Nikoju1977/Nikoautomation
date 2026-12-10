package fr.studioniko.automation;
public final class VideoClipTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static void reject(long duration,long start,long end){try{VideoClip.of(duration,start,end);throw new AssertionError("accepted invalid range");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        VideoClip full=VideoClip.of(120000,-1,-1);check(!full.trimmed&&full.durationMs==120000);
        check(!VideoClip.of(2000,0,2000).trimmed);
        VideoClip c=VideoClip.of(2000,1000,1800);check(c.trimmed&&c.startMs==1000&&c.endMs==1800&&c.durationMs==800);
        check(c.acceptsDuration(600)&&c.acceptsDuration(1000)&&!c.acceptsDuration(599)&&!c.acceptsDuration(1001));
        check(!c.acceptsDuration(0)&&!c.acceptsDuration(Long.MAX_VALUE));
        VideoClip min=VideoClip.of(500,0,500);check(!min.trimmed&&min.durationMs==500);
        reject(0,-1,-1);reject(120001,-1,-1);reject(2000,-1,1000);reject(2000,0,-1);reject(2000,1000,999);reject(2000,0,499);reject(2000,0,2001);reject(2000,Long.MIN_VALUE,Long.MAX_VALUE);
        System.out.println("VideoClip: all boundary and duration checks passed");
    }
}
