package fr.studioniko.automation;

/** Studio Niko — bounded PCM16 output-timeline fades; no allocation per sample. */
final class AudioFade {
    private final long total, in, out;
    private final int channels;
    AudioFade(long durationMs,long inMs,long outMs,int rate,int channels){
        if(durationMs<1||durationMs>120000||inMs<0||outMs<0||inMs>5000||outMs>5000||inMs+outMs>durationMs||rate<8000||rate>96000||channels<1||channels>2)
            throw new IllegalArgumentException("Invalid audio fade configuration");
        this.channels=channels;
        total=frames(durationMs,rate);in=frames(inMs,rate);out=frames(outMs,rate);
    }
    private static long frames(long ms,int rate){return (ms*rate+500)/1000;}
    double gain(long frame){
        if(frame<0)throw new IllegalArgumentException("Negative frame");
        double g=1;
        if(in>0)g=Math.min(g,Math.min(1.0,frame/(double)Math.max(1,in-1)));
        if(out>0)g=Math.min(g,Math.max(0.0,Math.min(1.0,(total-1-frame)/(double)Math.max(1,out-1))));
        return g*g*(3-2*g);
    }
    /** In-place processing of complete interleaved frames. Frame origin is explicit across buffers. */
    void apply(short[] pcm,int offset,int frameCount,long firstFrame){
        if(pcm==null||offset<0||frameCount<0||firstFrame<0||offset>pcm.length||frameCount>(pcm.length-offset)/channels||firstFrame>Long.MAX_VALUE-frameCount)
            throw new IllegalArgumentException("Invalid PCM range");
        if(in==0&&out==0)return;
        for(int i=0;i<frameCount;i++){
            double g=gain(firstFrame+i);
            for(int c=0;c<channels;c++){
                int p=offset+i*channels+c;
                pcm[p]=(short)Math.round(pcm[p]*g);
            }
        }
    }
}
