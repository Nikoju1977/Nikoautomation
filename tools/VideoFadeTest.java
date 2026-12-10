package fr.studioniko.automation;

public final class VideoFadeTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static void reject(long duration,long in,long out){try{VideoFade.of(duration,in,out);throw new AssertionError("Invalid fade accepted");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        VideoFade f=VideoFade.of(2000,500,500);
        check(f.enabled()&&f.gain(0)==0&&f.gain(250000)==0.5f&&f.gain(500000)==1);
        check(f.gain(1500000)==1&&f.gain(1750000)==0.5f&&f.gain(2000000)==0);
        check(f.gain(Long.MIN_VALUE)==0&&f.gain(Long.MAX_VALUE)==0);
        float prev=0;
        for(int t=0;t<=500000;t+=1000){float g=f.gain(t);check(g>=prev&&g<=1);prev=g;}
        prev=1;
        for(int t=1500000;t<=2000000;t+=1000){float g=f.gain(t);check(g<=prev&&g>=0);prev=g;}
        float[] m=f.matrix(250000);check(m.length==16);
        for(int i=0;i<16;i++)check(m[i]==(i==15?1f:i==0||i==5||i==10?0.5f:0f));
        m[0]=0;check(f.matrix(250000)[0]==0.5f);
        VideoFade none=VideoFade.of(1,0,0);check(!none.enabled()&&none.gain(0)==1&&none.gain(Long.MAX_VALUE)==1);
        check(VideoFade.of(1000,500,500).gain(500000)==1);
        check(VideoFade.of(5000,5000,0).gain(5000000)==1);
        check(VideoFade.of(5000,0,5000).gain(0)==1);
        reject(0,0,0);reject(120001,0,0);reject(1000,-1,0);reject(1000,0,-1);reject(120000,5001,0);reject(120000,0,5001);reject(1000,500,501);reject(1000,Long.MAX_VALUE,Long.MAX_VALUE);
        System.out.println("PASS: VideoFade endpoints, monotonic curves, matrix and alpha, disabled mode, exact bounds; 8 invalid ranges rejected");
    }
}
