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
        // A quick, model-free visual scan must keep contiguous ranges, bound work,
        // reject invalid inputs and report approximate (not exact) cut positions.
        long[] quick=CinemaAnalysis.quickTimes(600_000L);
        check(quick.length==120&&quick[0]==0&&quick[119]<600_000L);
        check(CinemaAnalysis.quickTimes(499).length==1);
        int[] dark=new int[256], light=new int[256], grey=new int[256];
        Arrays.fill(light,0xffffff);Arrays.fill(grey,0x808080);
        List<CinemaAnalysis.QuickShot> shots=CinemaAnalysis.quickShots(
                3000,new long[]{0,500,1000,1500,2000,2500},
                Arrays.asList(dark,dark,light,light,grey,grey));
        check(shots.size()==3&&shots.get(0).startMs==0&&shots.get(0).endMs==1000
                &&shots.get(1).startMs==1000&&shots.get(2).endMs==3000);
        check(shots.get(0).luma==0&&Math.abs(shots.get(1).luma-1)<1e-9);
        check(CinemaAnalysis.quickShots(400,new long[]{0},Collections.singletonList(grey)).size()==1);
        String report=CinemaAnalysis.quickReport(3000,1920,1080,0,500,shots);
        check(report.contains("00:01.000")&&report.contains("approximatifs")
                &&report.contains("1920 × 1080")&&report.contains("sans modèle"));
        try{CinemaAnalysis.quickShots(3000,new long[]{0,0},Arrays.asList(dark,light));throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        try{CinemaAnalysis.quickShots(3000,new long[]{0},Collections.singletonList(new int[1]));throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        try{CinemaAnalysis.quickTimes(600001);throw new AssertionError();}
        catch(IllegalArgumentException expected){}
        if(args.length==2&&"--rgb-fixture".equals(args[0])){
            byte[] raw=Files.readAllBytes(Paths.get(args[1]));
            check(raw.length==6*256*3);
            List<int[]> decoded=new ArrayList<>();
            for(int i=0;i<6;i++){
                int[] rgb=new int[256];
                for(int j=0;j<rgb.length;j++){
                    int off=(i*256+j)*3;
                    rgb[j]=((raw[off]&255)<<16)|((raw[off+1]&255)<<8)|(raw[off+2]&255);
                }
                decoded.add(rgb);
            }
            List<CinemaAnalysis.QuickShot> actual=CinemaAnalysis.quickShots(
                3000,new long[]{0,500,1000,1500,2000,2500},decoded);
            check(actual.size()==3&&actual.get(0).endMs==1000
                &&actual.get(1).endMs==2000&&actual.get(2).endMs==3000);
            System.out.println("PASS: actual FFmpeg-decoded video fixture (RGB, 3 cuts/segments)");
        }else if(args.length==2){
            var real=CinemaAnalysis.analyze(new long[]{0,1000},Arrays.asList(json(args[0]),json(args[1])));
            check(!real.get(1).candidate&&real.get(0).group==real.get(1).group);
            System.out.println("Real repeated-image embeddings: cosine="+real.get(1).similarity);
        }
        System.out.println("PASS: sample bounds, timecodes, synthetic visual transitions, stable grouping, invalid vectors");
    }
}

