package fr.studioniko.automation;

import androidx.media3.common.C;
import androidx.media3.common.audio.BaseAudioProcessor;
import androidx.media3.common.audio.AudioProcessor.AudioFormat;
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException;
import androidx.media3.common.util.UnstableApi;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Studio Niko: composition-level PCM16 gain, with a continuous output-frame cursor. */
@UnstableApi
final class AudioFadeProcessor extends BaseAudioProcessor {
    private final long durationMs,inMs,outMs;
    private AudioFade fade;
    private long frame;
    private int channels;
    AudioFadeProcessor(VideoFade timing){durationMs=timing.durationMs;inMs=timing.inMs;outMs=timing.outMs;}
    @Override protected AudioFormat onConfigure(AudioFormat f)throws UnhandledAudioFormatException{
        if(f.encoding!=C.ENCODING_PCM_16BIT||f.channelCount<1||f.channelCount>2||f.sampleRate<8000||f.sampleRate>96000)
            throw new UnhandledAudioFormatException(f);
        return f;
    }
    @Override protected void onFlush(){
        frame=0;fade=null;channels=0;
        if(inputAudioFormat==AudioFormat.NOT_SET)return;
        channels=inputAudioFormat.channelCount;
        fade=new AudioFade(durationMs,inMs,outMs,inputAudioFormat.sampleRate,channels);
    }
    @Override protected void onReset(){fade=null;frame=0;channels=0;}
    @Override public void queueInput(ByteBuffer input){
        if(fade==null||channels==0)throw new IllegalStateException("Audio fade not configured");
        int bytes=input.remaining();
        if(bytes%(channels*2)!=0)throw new IllegalArgumentException("Incomplete PCM frame");
        ByteBuffer output=replaceOutputBuffer(bytes).order(ByteOrder.nativeOrder());
        input.order(ByteOrder.nativeOrder());
        while(input.hasRemaining()){
            double gain=fade.gain(frame++);
            for(int c=0;c<channels;c++)output.putShort((short)Math.round(input.getShort()*gain));
        }
        output.flip();
    }
}
