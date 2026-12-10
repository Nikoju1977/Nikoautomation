package fr.studioniko.automation;
import java.nio.charset.StandardCharsets;
public final class VideoLutTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static final String ID="LUT_3D_SIZE 2\n0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n";
    private static void reject(String s){try{VideoLut.parse(bytes(s));throw new AssertionError("accepted invalid LUT");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        VideoLut lut=VideoLut.parse(bytes("\ufeff# test\r\nTITLE \"Studio Niko\"\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 1 1 1\n"+ID));
        check(lut.size==2);int[][][] cube=lut.cube();
        for(int r=0;r<2;r++)for(int g=0;g<2;g++)for(int b=0;b<2;b++)check(cube[r][g][b]==(0xff000000|(r*255<<16)|(g*255<<8)|b*255));
        cube[1][0][0]=0;check(lut.cube()[1][0][0]==0xffff0000);
        StringBuilder text=new StringBuilder("LUT_3D_SIZE 33\nLUT_3D_INPUT_RANGE 0 1\n");
        for(int i=0;i<33*33*33;i++)text.append(".5 0 1e0 # sample\n");
        VideoLut large=VideoLut.parse(bytes(text.toString()));check(large.size==33&&large.cube()[32][32][32]==0xff8000ff);
        String swap=ID.replace("1 0 0\n","0 0 1\n");check(VideoLut.parse(bytes(swap)).cube()[1][0][0]==0xff0000ff);
        for(String bad:new String[]{"",ID.replace("SIZE 2","SIZE 34"),ID.replace("SIZE 2","SIZE 1"),ID.replace("SIZE 2","SIZE 2.0"),ID+"0 0 0\n",ID.substring(0,ID.lastIndexOf("1 1 1")),"LUT_1D_SIZE 2\n"+ID,"DOMAIN_MIN -1 0 0\n"+ID,"DOMAIN_MAX 1 2 1\n"+ID,"LUT_3D_INPUT_RANGE 0 2\n"+ID,"DOMAIN_MIN 0 0 0\nDOMAIN_MIN 0 0 0\n"+ID,"LUT_3D_SIZE 2\n"+ID,ID.replace("1 0 0","NaN 0 0"),ID.replace("1 0 0","Infinity 0 0"),ID.replace("1 0 0","-0.1 0 0"),ID.replace("1 0 0","0x1.0p0 0 0"),ID.replace("1 0 0","1.01 0 0"),ID.replace("1 0 0","1 0 0 0"),ID+"TITLE \"late\"\n",ID.replace("1 0 0","1\u0000 0 0"),"LUT_3D_INPUT_RANGE 0 1\nDOMAIN_MIN 0 0 0\n"+ID})reject(bad);
        try{VideoLut.parse(new byte[]{(byte)0xff});throw new AssertionError();}catch(IllegalArgumentException expected){}
        try{VideoLut.parse(new byte[VideoLut.MAX_BYTES+1]);throw new AssertionError();}catch(IllegalArgumentException expected){}
        System.out.println("PASS: VideoLut identity axes, channel mapping, 33-cube, immutable copy, 23 invalid inputs");
    }
}
