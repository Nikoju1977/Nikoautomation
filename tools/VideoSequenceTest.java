package fr.studioniko.automation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
public final class VideoSequenceTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static VideoSequence.Segment s(int w,int h,int rot,int rate,int channels,long bytes,long duration,long start,long end){return new VideoSequence.Segment(w,h,rot,rate,channels,bytes,duration,start,end);}
    private static VideoSequence.Segment good(long bytes,long duration,long start,long end){return s(960,720,0,44100,2,bytes,duration,start,end);}
    private static void reject(Runnable r){try{r.run();throw new AssertionError("accepted invalid montage");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        VideoSequence.Segment a=good(1024,2000,0,800),b=good(2048,2000,1100,1900);
        List<VideoSequence.Segment> source=new ArrayList<>(Arrays.asList(a,b));
        VideoSequence plan=VideoSequence.of(source);source.clear();
        check(plan.segments.size()==2&&plan.segments.get(0)==a&&plan.segments.get(1)==b&&plan.durationMs==1600&&plan.totalBytes==3072);
        check(plan.acceptsDuration(1280)&&plan.acceptsDuration(1920)&&!plan.acceptsDuration(1279)&&!plan.acceptsDuration(1921)&&!plan.acceptsDuration(0));
        try{plan.segments.clear();throw new AssertionError("mutable plan");}catch(UnsupportedOperationException expected){}
        check(VideoSequence.of(Arrays.asList(good(33554432,60000,-1,-1),good(33554432,60000,-1,-1))).durationMs==120000);
        reject(()->VideoSequence.of(null));reject(()->VideoSequence.of(Collections.singletonList(a)));reject(()->VideoSequence.of(Arrays.asList(a,a,a,a,a)));
        reject(()->VideoSequence.of(Arrays.asList(a,null)));reject(()->VideoSequence.of(Arrays.asList(null,b)));
        reject(()->VideoSequence.of(Arrays.asList(a,s(720,960,0,44100,2,1,1000,-1,-1))));
        reject(()->VideoSequence.of(Arrays.asList(a,s(960,720,0,48000,2,1,1000,-1,-1))));
        reject(()->VideoSequence.of(Arrays.asList(a,s(960,720,0,44100,1,1,1000,-1,-1))));
        reject(()->VideoSequence.of(Arrays.asList(a,s(960,720,0,0,0,1,1000,-1,-1))));
        reject(()->s(960,720,90,44100,2,1,1000,-1,-1));reject(()->good(0,1000,-1,-1));reject(()->good(1,499,-1,-1));
        reject(()->VideoSequence.of(Arrays.asList(good(33554432,1000,-1,-1),good(33554433,1000,-1,-1))));
        reject(()->VideoSequence.of(Arrays.asList(good(1,60000,-1,-1),good(1,60001,-1,-1))));
        check(VideoSequence.of(Arrays.asList(s(960,720,0,0,0,1,1000,-1,-1),s(960,720,0,0,0,1,1000,-1,-1))).durationMs==2000);
        System.out.println("VideoSequence: all checks passed (14 rejected cases; ordered immutable plan, silent clips, exact limits)");
    }
}
