package fr.studioniko.automation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Original non-destructive timeline core; all ranges are half-open microseconds. */
final class CraftTimeline {
    static final int MAX_CLIPS=24, MAX_HISTORY=30;
    static final long MAX_DURATION_US=20L*60*1_000_000;
    static final class Clip {
        final String source;
        final long durationUs,inUs,outUs;
        Clip(String source,long durationUs,long inUs,long outUs){
            if(source==null||source.isEmpty()||source.length()>2048||durationUs<1||durationUs>MAX_DURATION_US
                    ||inUs<0||outUs<=inUs||outUs>durationUs)throw new IllegalArgumentException("Plage de clip invalide");
            this.source=source;this.durationUs=durationUs;this.inUs=inUs;this.outUs=outUs;
        }
        long lengthUs(){return outUs-inUs;}
    }
    private List<Clip> clips=Collections.emptyList();
    private final ArrayDeque<List<Clip>> past=new ArrayDeque<>(),future=new ArrayDeque<>();
    List<Clip> clips(){return clips;}
    long durationUs(){return total(clips);}
    static long total(List<Clip> list){
        if(list==null||list.size()>MAX_CLIPS)throw new IllegalArgumentException("Trop de clips");
        long total=0;
        for(Clip c:list){
            if(c==null||c.lengthUs()>MAX_DURATION_US-total)throw new IllegalArgumentException("Montage trop long");
            total+=c.lengthUs();
        }
        return total;
    }
    private void update(List<Clip> next){
        total(next); remember(past,clips); future.clear(); clips=snapshot(next);
    }
    private static List<Clip> snapshot(List<Clip> list){return Collections.unmodifiableList(new ArrayList<>(list));}
    private static void remember(ArrayDeque<List<Clip>> history,List<Clip> snapshot){
        if(history.size()>=MAX_HISTORY)history.removeFirst();history.addLast(snapshot);
    }
    void add(String source,long duration){
        ArrayList<Clip> next=new ArrayList<>(clips);next.add(new Clip(source,duration,0,duration));update(next);
    }
    void trim(int i,long start,long end){
        Clip original=clips.get(i);
        if(start==original.inUs&&end==original.outUs)return;
        ArrayList<Clip> next=new ArrayList<>(clips);
        next.set(i,new Clip(original.source,original.durationUs,start,end));update(next);
    }
    void split(int i,long at){
        Clip c=clips.get(i);
        if(at<=c.inUs||at>=c.outUs)throw new IllegalArgumentException("Coupe hors du clip");
        ArrayList<Clip> next=new ArrayList<>(clips);
        next.set(i,new Clip(c.source,c.durationUs,c.inUs,at));
        next.add(i+1,new Clip(c.source,c.durationUs,at,c.outUs));update(next);
    }
    void move(int from,int to){
        if(from==to)return;ArrayList<Clip> next=new ArrayList<>(clips);
        next.add(to,next.remove(from));update(next);
    }
    void remove(int i){ArrayList<Clip> next=new ArrayList<>(clips);next.remove(i);update(next);}
    boolean canUndo(){return !past.isEmpty();}
    boolean canRedo(){return !future.isEmpty();}
    void undo(){if(canUndo()){remember(future,clips);clips=past.removeLast();}}
    void redo(){if(canRedo()){remember(past,clips);clips=future.removeLast();}}
    void restore(List<Clip> saved){
        total(saved);clips=snapshot(saved);past.clear();future.clear();
    }
    static long rebase(long timelineStart,long actualStart,long sourcePts){
        if(timelineStart<0||actualStart<0||sourcePts<actualStart||sourcePts-actualStart>MAX_DURATION_US
                ||timelineStart>MAX_DURATION_US-(sourcePts-actualStart))throw new IllegalArgumentException("Horodatage invalide");
        return timelineStart+sourcePts-actualStart;
    }
    static long effectiveDuration(long requestedStart,long actualStart,long requestedEnd){
        if(requestedStart<0||actualStart<requestedStart||actualStart>=requestedEnd||requestedEnd>MAX_DURATION_US)
            throw new IllegalArgumentException("Pas d’image clé dans la plage demandée");
        return requestedEnd-actualStart;
    }
}
