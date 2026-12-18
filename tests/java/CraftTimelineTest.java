package fr.studioniko.automation;
import java.util.*;
public final class CraftTimelineTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static void rejects(Runnable r){try{r.run();throw new AssertionError("Expected failure");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        CraftTimeline t=new CraftTimeline();
        t.add("a",10_000_000L);t.add("b",7_000_000L);
        check(t.durationUs()==17_000_000L);
        t.trim(0,1_000_000L,9_000_000L);
        check(t.durationUs()==15_000_000L);
        t.move(1,0);check(t.clips().get(0).source.equals("b"));
        t.split(1,5_000_000L);check(t.clips().size()==3&&t.durationUs()==15_000_000L);
        check(t.clips().get(1).outUs==5_000_000L&&t.clips().get(2).inUs==5_000_000L);
        t.remove(0);check(t.durationUs()==8_000_000L);
        t.undo();check(t.durationUs()==15_000_000L);
        t.redo();check(t.durationUs()==8_000_000L);
        rejects(()->t.trim(0,0,20_000_000L));
        rejects(()->t.split(0,t.clips().get(0).inUs));
        rejects(()->t.add("",1));
        rejects(()->t.add("x",CraftTimeline.MAX_DURATION_US+1));
        long base=2_000_000L;
        check(CraftTimeline.rebase(base,1_000_000L,1_250_000L)==2_250_000L);
        rejects(()->CraftTimeline.rebase(base,100,99));
        check(CraftTimeline.effectiveDuration(2_000_000L,2_500_000L,5_000_000L)==2_500_000L);
        rejects(()->CraftTimeline.effectiveDuration(2_000_000L,5_000_000L,5_000_000L));
        CraftTimeline limited=new CraftTimeline();
        for(int i=0;i<CraftTimeline.MAX_CLIPS;i++)limited.add("x"+i,1);
        rejects(()->limited.add("overflow",1));
        System.out.println("PASS: Craft timeline trim, reorder, split, undo/redo, bounded ranges, timestamp rebasing and capacity");
    }
}
