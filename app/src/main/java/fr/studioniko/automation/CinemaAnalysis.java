package fr.studioniko.automation;

import java.util.*;

/** Sampled visual discontinuities, not frame-accurate edit decisions. */
final class CinemaAnalysis {
    static final int MAX_SAMPLES=32, DIM=768;
    static final long MAX_DURATION_MS=600_000L;
    static final double CUT_THRESHOLD=0.75, GROUP_THRESHOLD=0.90;
    static final class Sample {
        final long timeMs;
        final double similarity;
        final boolean candidate;
        final int group;
        Sample(long t,double s,boolean c,int g){timeMs=t;similarity=s;candidate=c;group=g;}
    }
    static long[] sampleTimes(long duration,int limit){
        if(duration<1||duration>MAX_DURATION_MS||limit<2||limit>MAX_SAMPLES)
            throw new IllegalArgumentException("Invalid sampling bounds");
        int count=(int)Math.min(limit,Math.max(1,(duration+999)/1000));
        long[] times=new long[count];
        for(int i=0;i<count;i++)times[i]=duration*i/count;
        return times;
    }
    private static double[] normalize(float[] vector){
        if(vector==null||vector.length!=DIM)throw new IllegalArgumentException("Invalid embedding");
        double sum=0;
        for(float x:vector){if(!Float.isFinite(x))throw new IllegalArgumentException("Nonfinite embedding");sum+=(double)x*x;}
        if(!Double.isFinite(sum)||sum<=0)throw new IllegalArgumentException("Zero embedding");
        double[] unit=new double[DIM];double norm=Math.sqrt(sum);
        for(int i=0;i<DIM;i++)unit[i]=vector[i]/norm;
        return unit;
    }
    private static double cosine(double[] a,double[] b){
        double sum=0;for(int i=0;i<DIM;i++)sum+=a[i]*b[i];
        return Math.max(-1,Math.min(1,sum));
    }
    static List<Sample> analyze(long[] times,List<float[]> vectors){
        if(times==null||vectors==null||times.length!=vectors.size()||times.length<1||times.length>MAX_SAMPLES)
            throw new IllegalArgumentException("Invalid samples");
        List<Sample> report=new ArrayList<>();
        List<double[]> representatives=new ArrayList<>();
        double[] previous=null;
        for(int i=0;i<times.length;i++){
            if(times[i]<0||times[i]>=MAX_DURATION_MS||(i>0&&times[i]<=times[i-1]))
                throw new IllegalArgumentException("Invalid timecodes");
            double[] current=normalize(vectors.get(i));
            double adjacent=previous==null?1:cosine(previous,current);
            int best=-1;double bestScore=GROUP_THRESHOLD;
            for(int j=0;j<representatives.size();j++){
                double score=cosine(current,representatives.get(j));
                if(score>=GROUP_THRESHOLD&&(best<0||score>bestScore)){best=j;bestScore=score;}
            }
            if(best<0){best=representatives.size();representatives.add(current);}
            report.add(new Sample(times[i],adjacent,i>0&&adjacent<CUT_THRESHOLD,best+1));
            previous=current;
        }
        return Collections.unmodifiableList(report);
    }

    // Original lightweight Android-friendly analysis: 16x16 RGB samples only.
    // These are visual measurements, never semantic content or exact cut decisions.
    static final int QUICK_MAX_SAMPLES=120, QUICK_PIXELS=256;
    private static final double QUICK_CUT=0.24;
    static long[] quickTimes(long duration){
        if(duration<1||duration>MAX_DURATION_MS)throw new IllegalArgumentException("Durée hors limites (10 min)");
        int count=(int)Math.min(QUICK_MAX_SAMPLES,Math.max(1,(duration+499)/500));
        long[] times=new long[count];
        for(int i=0;i<count;i++)times[i]=duration*i/count;
        return times;
    }
    static final class QuickShot {
        final long startMs,endMs;
        final double luma,variation;
        final int samples;
        QuickShot(long start,long end,double luma,double variation,int samples){
            this.startMs=start;this.endMs=end;this.luma=luma;this.variation=variation;this.samples=samples;
        }
    }
    private static double luma(int[] frame){
        double sum=0;
        for(int p:frame)sum+=0.2126*((p>>>16)&255)+0.7152*((p>>>8)&255)+0.0722*(p&255);
        return sum/(255.0*QUICK_PIXELS);
    }
    private static double difference(int[] a,int[] b){
        long sum=0;
        for(int i=0;i<QUICK_PIXELS;i++){
            int p=a[i],q=b[i];
            sum+=Math.abs(((p>>>16)&255)-((q>>>16)&255))
                +Math.abs(((p>>>8)&255)-((q>>>8)&255))+Math.abs((p&255)-(q&255));
        }
        return sum/(255.0*3*QUICK_PIXELS);
    }
    static List<QuickShot> quickShots(long duration,long[] times,List<int[]> frames){
        if(duration<1||duration>MAX_DURATION_MS||times==null||frames==null||times.length!=frames.size()
                ||times.length<1||times.length>QUICK_MAX_SAMPLES||times[0]!=0)
            throw new IllegalArgumentException("Échantillonnage invalide");
        List<QuickShot> shots=new ArrayList<>();
        long start=0;int samples=0;double brightness=0,variation=0;
        int[] previous=null;
        for(int i=0;i<times.length;i++){
            int[] frame=frames.get(i);
            if(frame==null||frame.length!=QUICK_PIXELS||times[i]<0||times[i]>=duration
                    ||(i>0&&times[i]<=times[i-1]))throw new IllegalArgumentException("Image ou timecode invalide");
            double delta=previous==null?0:difference(previous,frame);
            if(samples>0&&delta>=QUICK_CUT){
                shots.add(new QuickShot(start,times[i],brightness/samples,variation/Math.max(1,samples-1),samples));
                start=times[i];samples=0;brightness=0;variation=0;delta=0;
            }
            brightness+=luma(frame);variation+=delta;samples++;previous=frame;
        }
        shots.add(new QuickShot(start,duration,brightness/samples,variation/Math.max(1,samples-1),samples));
        return Collections.unmodifiableList(shots);
    }
    private static String timestamp(long ms){
        return String.format(Locale.ROOT,"%02d:%02d.%03d",ms/60000,(ms/1000)%60,ms%1000);
    }
    private static double priority(QuickShot shot){
        // Heuristic only: prefer usable duration and mid-range exposure, plus variation.
        return Math.min(1,(shot.endMs-shot.startMs)/5000.0)*0.45
            +(1-Math.abs(2*shot.luma-1))*0.35+Math.min(1,shot.variation/0.24)*0.20;
    }
    static String quickReport(long duration,int width,int height,int rotation,long step,List<QuickShot> shots){
        StringBuilder s=new StringBuilder("# Vision LAB — dérushage sans modèle\n\n");
        s.append("Durée : ").append(timestamp(duration)).append("\nDimensions encodées : ")
            .append(width).append(" × ").append(height).append(" · rotation ").append(rotation).append("°\n")
            .append("Pas moyen de sondage : ").append(step).append(" ms\n")
            .append(shots.size()).append(" segment(s) candidat(s). Timecodes approximatifs ; ")
            .append("un flash ou un mouvement peut être pris pour une coupe ; les coupes brèves peuvent être manquées.\n")
            .append("Mesures RGB, sans transcription, identification ou interprétation IA.\n\n## Timeline\n");
        int n=0;
        for(QuickShot shot:shots){
            s.append(String.format(Locale.FRANCE,"%02d. %s — %s | luminance %.0f %% | variation %.0f %% | %d échantillon(s)%n",
                    ++n,timestamp(shot.startMs),timestamp(shot.endMs),shot.luma*100,shot.variation*100,shot.samples));
        }
        s.append("\n## Extraits à examiner en priorité (heuristique)\n");
        List<QuickShot> ranked=new ArrayList<>(shots);
        ranked.sort(Comparator.comparingDouble(CinemaAnalysis::priority).reversed().thenComparingLong(x->x.startMs));
        for(int i=0;i<Math.min(5,ranked.size());i++){
            QuickShot shot=ranked.get(i);
            s.append("- ").append(timestamp(shot.startMs)).append(" — ").append(timestamp(shot.endMs)).append("\n");
        }
        s.append("\nVérifier les coupes à l'image et le son dans un logiciel de montage. Aucun média n'a été modifié.\n");
        return s.toString();
    }
}
