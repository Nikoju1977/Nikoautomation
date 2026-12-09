package fr.studioniko.automation;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
public final class VoiceSegmentsTest {
    static byte[] packet(int[] times,String... text)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(out);d.writeInt(0x4e565431);d.writeInt(text.length);
        for(int i=0;i<text.length;i++){byte[] raw=text[i].getBytes(StandardCharsets.UTF_8);d.writeInt(times[2*i]);d.writeInt(times[2*i+1]);d.writeInt(raw.length);d.write(raw);}return out.toByteArray();
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void reject(byte[] p)throws IOException{try{VoiceSegments.parse(p,16000);throw new AssertionError("Accepted packet");}catch(IOException expected){}}
    public static void main(String[] args)throws Exception{
        byte[] raw=packet(new int[]{0,30,40,90}," Bonjour"," été");VoiceSegments r=VoiceSegments.parse(raw,16000);
        check(r.timed&&r.text.equals("Bonjour été")&&r.cues.size()==2&&r.cues.get(1).startMs==400&&r.cues.get(1).endMs==900);
        for(int[] times:new int[][]{{0,30,20,90},{0,30,40,101},{0,0,40,90},{-1,30,40,90}}){r=VoiceSegments.parse(packet(times," Bonjour"," été"),16000);check(!r.timed&&r.cues.isEmpty()&&r.text.equals("Bonjour été"));}
        r=VoiceSegments.parse(packet(new int[]{0,30}," <tag>"),16000);check(!r.timed&&r.cues.isEmpty());
        r=VoiceSegments.parse(packet(new int[]{},new String[]{}),16000);check(!r.timed&&r.text.isEmpty());
        reject(Arrays.copyOf(raw,raw.length-1));reject(Arrays.copyOf(raw,raw.length+1));byte[] bad=raw.clone();bad[0]=0;reject(bad);bad=raw.clone();bad[7]=(byte)201;reject(bad);bad=raw.clone();bad[20]=(byte)255;reject(bad);
        r=VoiceSegments.parse(packet(new int[]{0,150,6000,6150}," Bonjour"," retour"),1120000);check(r.timed&&r.cues.get(1).startMs==60000&&r.cues.get(1).endMs==61500);
        r=VoiceSegments.parse(packet(new int[]{6000,7001}," Retour"),1120000);check(!r.timed&&r.cues.isEmpty());
        r=VoiceSegments.parse(packet(new int[]{59999,60000}," Fin"),9600000);check(r.timed&&r.cues.get(0).endMs==600000);
        try{VoiceSegments.parse(raw,9600001);throw new AssertionError("Accepted duration > 10 min");}catch(IOException expected){}
        System.out.println("VoiceSegments: 16 cases PASS");
    }
}
