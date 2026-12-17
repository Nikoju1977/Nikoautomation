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
}
