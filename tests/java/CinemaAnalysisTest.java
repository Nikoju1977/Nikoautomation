package fr.studioniko.automation;
import java.util.*;
import java.nio.file.*;
public final class CinemaAnalysisTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    private static float[] v(int i){float[] a=new float[768];a[i]=1;return a;}
    private static float[] json(String path)throws Exception{
        String s=Files.readString(Paths.get(path)).trim();
        if(!s.startsWith("[")||!s.endsWith("]"))throw new IllegalArgumentException();
        String[] parts=s.substring(1,s.length()-1).split(",");
        check(parts.length==768);float[] a=new float[768];
        for(int i=0;i<a.length;i++)a[i]=Float.parseFloat(parts[i]);return a;
    }
    public static void main(String[] args)throws Exception{
        long[] t=CinemaAnalysis.sampleTimes(600000,32);
        check(t.length==32&&t[0]==0&&t[31]<600000);
        check(CinemaAnalysis.sampleTimes(999,32).length==1);
        check(CinemaAnalysis.sampleTimes(2500,32).length==3);
        var r=CinemaAnalysis.analyze(new long[]{0,1000,2000,3000},Arrays.asList(v(0),v(0),v(1),v(0)));
        check(!r.get(0).candidate&&!r.get(1).candidate&&r.get(2).candidate&&r.get(3).candidate);
        check(r.get(0).group==r.get(1).group&&r.get(2).group!=r.get(0).group&&r.get(3).group==r.get(0).group);
        try{CinemaAnalysis.analyze(new long[]{0,0},Arrays.asList(v(0),v(1)));throw new AssertionError();}catch(IllegalArgumentException expected){}
        try{CinemaAnalysis.sampleTimes(600001,32);throw new AssertionError();}catch(IllegalArgumentException expected){}
        try{CinemaAnalysis.analyze(new long[]{0},Collections.singletonList(new float[768]));throw new AssertionError();}catch(IllegalArgumentException expected){}
        float[] bad=v(0);bad[0]=Float.NaN;
        try{CinemaAnalysis.analyze(new long[]{0},Collections.singletonList(bad));throw new AssertionError();}catch(IllegalArgumentException expected){}
        if(args.length==2){
            var real=CinemaAnalysis.analyze(new long[]{0,1000},Arrays.asList(json(args[0]),json(args[1])));
            check(!real.get(1).candidate&&real.get(0).group==real.get(1).group);
            System.out.println("Real repeated-image embeddings: cosine="+real.get(1).similarity);
        }
        System.out.println("PASS: sample bounds, timecodes, synthetic visual transitions, stable grouping, invalid vectors");
    }
}
