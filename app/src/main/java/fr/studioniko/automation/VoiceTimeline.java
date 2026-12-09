package fr.studioniko.automation;

/** Observed decoder PTS against the concatenated PCM sample clock. Not an A/V sync guarantee. */
final class VoiceTimeline {
    static final long TOLERANCE_US=50000, MAX_PTS_US=86400000000L;
    private long firstUs, maxDeviationUs, frames, previousUs;
    private int rate, blocks, discontinuities;
    private boolean invalid;
    void observe(long ptsUs,int sampleRate,int count){
        if(sampleRate<8000||sampleRate>96000||count<=0||count>128*1024*1024||ptsUs==-1||ptsUs < -MAX_PTS_US||ptsUs>MAX_PTS_US||blocks>=1000000||frames+count>600L*sampleRate){invalid=true;return;}
        if(blocks==0){firstUs=ptsUs;rate=sampleRate;}
        if(rate!=sampleRate){invalid=true;return;}
        long deviation=Math.abs(ptsUs-firstUs-frames*1000000L/rate);
        maxDeviationUs=Math.max(maxDeviationUs,deviation);
        if(deviation>TOLERANCE_US||(blocks>0&&ptsUs<=previousUs))discontinuities++;
        previousUs=ptsUs;frames+=count;blocks++;
    }
    boolean measured(){return blocks>0&&!invalid;}
    long firstPtsUs(){return firstUs;}
    long maxDeviationUs(){return maxDeviationUs;}
    int blocks(){return blocks;}
    int discontinuities(){return discontinuities;}
    boolean continuous(){return measured()&&discontinuities==0;}
}
