package fr.studioniko.automation;
public final class VoiceTimelineTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        VoiceTimeline t=new VoiceTimeline();check(!t.measured()&&!t.continuous());
        t.observe(0,48000,4800);check(t.measured()&&t.continuous()&&t.blocks()==1);
        t.observe(100000,48000,4800);check(t.maxDeviationUs()==0&&t.discontinuities()==0);
        t.observe(220000,48000,4800);check(t.maxDeviationUs()==20000&&t.continuous());
        t.observe(400000,48000,4800);check(t.maxDeviationUs()==100000&&t.discontinuities()==1&&!t.continuous());
        t=new VoiceTimeline();t.observe(2000000,44100,4410);t.observe(2100000,44100,4410);check(t.firstPtsUs()==2000000&&t.continuous());
        t.observe(1800000,44100,4410);check(!t.continuous()&&t.maxDeviationUs()==400000);
        t=new VoiceTimeline();t.observe(-20000,16000,1600);check(t.measured()&&t.firstPtsUs()==-20000);
        t.observe(80000,48000,4800);check(!t.measured());
        t=new VoiceTimeline();t.observe(Long.MIN_VALUE,16000,1600);check(!t.measured());
        t=new VoiceTimeline();t.observe(0,16000,0);check(!t.measured());
        t=new VoiceTimeline();t.observe(0,16000,9600001);check(!t.measured());
        t=new VoiceTimeline();t.observe(-1,16000,1600);check(!t.measured());
        t.observe(100000,16000,1600);check(!t.measured());
        t=new VoiceTimeline();t.observe(0,48000,480);t.observe(0,48000,480);check(t.discontinuities()==1&&!t.continuous());
        t=new VoiceTimeline();for(int i=0;i<1000;i++)t.observe(i*1024L*1000000/44100,44100,1024);check(t.continuous()&&t.maxDeviationUs()==0);
        System.out.println("VoiceTimeline: 16 checks PASS");
    }
}
