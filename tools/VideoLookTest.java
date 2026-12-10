package fr.studioniko.automation;

public final class VideoLookTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(VideoLook.values().length==6);
        for(VideoLook look:VideoLook.values()){
            check(VideoLook.parse(look.id)==look);
            check(look.red>=0.9f&&look.red<=1.1f&&look.green>=0.9f&&look.green<=1.1f&&look.blue>=0.9f&&look.blue<=1.1f);
            check(Math.abs(look.brightness)<=0.15f&&Math.abs(look.contrast)<=0.15f);
        }
        check(!VideoLook.NEUTRAL.hasColorScale()&&!VideoLook.NEUTRAL.grayscale&&VideoLook.NEUTRAL.brightness==0&&VideoLook.NEUTRAL.contrast==0);
        check(VideoLook.MONO.grayscale&&!VideoLook.MONO.hasColorScale());
        check(VideoLook.WARM.hasColorScale()&&VideoLook.WARM.red>VideoLook.WARM.blue);
        check(VideoLook.COOL.hasColorScale()&&VideoLook.COOL.red<VideoLook.COOL.blue);
        check(VideoLook.CONTRAST.contrast>0&&VideoLook.SOFT.contrast<0&&VideoLook.SOFT.brightness>0);
        for(String invalid:new String[]{null,"","MONO","unknown","mono\n","warm "}){
            try{VideoLook.parse(invalid);throw new AssertionError("accepted invalid look");}catch(IllegalArgumentException expected){}
        }
        System.out.println("VideoLook: all checks passed (6 presets and 6 invalid inputs)");
    }
}
