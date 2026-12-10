package fr.studioniko.automation;
import java.util.Arrays;
public final class AudioFadeTest {
    static int checks;
    static void check(boolean ok){checks++;if(!ok)throw new AssertionError("check "+checks);}
    static void reject(Runnable r){checks++;try{r.run();throw new AssertionError("accepted invalid input");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        for(int rate:new int[]{8000,44100,48000,96000}) for(int channels:new int[]{1,2}){
            int n=rate; AudioFade f=new AudioFade(1000,250,250,rate,channels);
            short[] a=new short[n*channels]; Arrays.fill(a,(short)30000);short[] b=a.clone();
            f.apply(a,0,n,0);f.apply(b,0,rate/3,0);f.apply(b,rate/3*channels,n-rate/3,rate/3);
            check(Arrays.equals(a,b));check(a[0]==0);check(a[a.length-1]==0);check(a[n/2*channels]==30000);
            for(int i=1;i<n/4;i++)check(a[i*channels]>=a[(i-1)*channels]);
            for(int i=3*n/4+1;i<n;i++)check(a[i*channels]<=a[(i-1)*channels]);
            if(channels==2)for(int i=0;i<n;i++)check(a[i*2]==a[i*2+1]);
            short[] extremes={Short.MIN_VALUE,Short.MAX_VALUE};new AudioFade(1000,0,0,rate,1).apply(extremes,0,2,0);check(extremes[0]==Short.MIN_VALUE&&extremes[1]==Short.MAX_VALUE);
        }
        AudioFade f=new AudioFade(1000,500,500,8000,2);
        check(f.gain(3999)==1);check(f.gain(4000)==1);check(f.gain(Long.MAX_VALUE)==0);
        short[] guard={17,-30000,30000,19};f.apply(guard,1,1,0);check(Arrays.equals(guard,new short[]{17,0,0,19}));
        reject(()->new AudioFade(0,0,0,8000,1));reject(()->new AudioFade(1000,501,500,8000,1));reject(()->new AudioFade(1000,-1,0,8000,1));reject(()->new AudioFade(1000,0,0,7999,1));reject(()->new AudioFade(1000,0,0,8000,3));reject(()->f.apply(new short[2],0,2,0));reject(()->f.apply(new short[2],0,1,-1));reject(()->f.apply(new short[2],0,1,Long.MAX_VALUE));reject(()->f.apply(null,0,0,0));
        System.out.println("PASS: "+checks+" PCM audio fade assertions");
    }
}
