package fr.studioniko.automation;

public final class VideoLutMixTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static void reject(Runnable r){try{r.run();throw new AssertionError("accepted invalid input");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        for(int n:new int[]{2,3,17,33}){
            int[][][] cube=new int[n][n][n];
            for(int r=0;r<n;r++)for(int g=0;g<n;g++)for(int b=0;b<n;b++)cube[r][g][b]=0xff000000|((b*255/(n-1))<<16)|((g*255/(n-1))<<8)|(r*255/(n-1));
            for(int percent:new int[]{0,1,25,50,75,99,100}){
                int[][][] mixed=VideoLutMix.apply(cube,percent);
                for(int r=0;r<n;r++)for(int g=0;g<n;g++)for(int b=0;b<n;b++){
                    int actual=mixed[r][g][b],target=cube[r][g][b];
                    int[] indices={r,g,b};
                    for(int i=0;i<3;i++){
                        int shift=16-i*8;
                        int expected=(int)Math.round((indices[i]*255.0*(100-percent)/(n-1)+((target>>>shift)&255)*percent)/100.0);
                        check(((actual>>>shift)&255)==expected);
                    }
                    check((actual>>>24)==255);
                    if(percent==100)check(actual==target);
                }
                mixed[0][0][0]=0;check(cube[0][0][0]==0xff000000);
            }
        }
        int[][][] x=new int[2][2][2];x[1][0][0]=0xff0000ff;
        check(VideoLutMix.apply(x,50)[1][0][0]==0xff800080);
        reject(()->VideoLutMix.apply(x,-1));reject(()->VideoLutMix.apply(x,101));reject(()->VideoLutMix.apply(null,50));
        reject(()->VideoLutMix.apply(new int[1][1][1],50));reject(()->VideoLutMix.apply(new int[34][34][34],50));reject(()->VideoLutMix.apply(new int[2][][],50));
        System.out.println("PASS: four cube sizes, seven intensity levels, exact channels, immutable input, six invalid cases");
    }
}
