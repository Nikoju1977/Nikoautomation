package fr.studioniko.automation;

/** Bounded opening/closing fade to black in output-timeline microseconds. */
final class VideoFade {
    final long durationMs,inMs,outMs;
    private VideoFade(long duration,long in,long out){durationMs=duration;inMs=in;outMs=out;}
    static VideoFade of(long duration,long in,long out){
        if(duration<1||duration>120000||in<0||out<0||in>5000||out>5000||in+out>duration)
            throw new IllegalArgumentException("Fondus : 0 à 5000 ms chacun, sans chevauchement");
        return new VideoFade(duration,in,out);
    }
    boolean enabled(){return inMs!=0||outMs!=0;}
    float gain(long timeUs){
        long end=durationMs*1000L;
        long t=Math.max(0,Math.min(end,timeUs));
        double gain=1;
        if(inMs>0)gain=Math.min(gain,t/(inMs*1000.0));
        if(outMs>0)gain=Math.min(gain,(end-t)/(outMs*1000.0));
        return (float)(gain*gain*(3-2*gain));
    }
    float[] matrix(long timeUs){
        float g=gain(timeUs);
        return new float[]{g,0,0,0,0,g,0,0,0,0,g,0,0,0,0,1};
    }
}
