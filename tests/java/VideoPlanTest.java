package fr.studioniko.automation;
public final class VideoPlanTest{
    static void check(boolean b){if(!b)throw new AssertionError();}
    static void reject(Runnable r){try{r.run();throw new AssertionError("Invalid input accepted");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args){
        VideoPlan p=VideoPlan.compute(1920,1080,2000,1080,2,2400,3,0,false);check(p.width==1920&&p.height==1080&&p.profile==1080);
        p=VideoPlan.compute(1920,1080,2000,1080,2,1600,2,0,false);check(p.width==1280&&p.height==720&&p.profile==720);
        p=VideoPlan.compute(960,720,2000,1080,2,2400,3,0,true);check(p.width==640&&p.height==480&&p.profile==480);
        p=VideoPlan.compute(720,960,2000,1080,2,2400,3,2,false);check(p.width==480&&p.height==640&&p.profile==480);
        p=VideoPlan.compute(320,240,2000,1080,2,2400,3,0,false);check(p.width==320&&p.height==240);
        check(VideoPlan.compute(1280,720,2000,720,1,2400,3,0,false).bitrate<VideoPlan.compute(1280,720,2000,720,3,2400,3,0,false).bitrate);
        reject(()->VideoPlan.compute(1920,1080,2000,1080,2,2400,0,0,false));
        reject(()->VideoPlan.compute(1920,1080,2000,1080,2,2400,3,4,false));
        reject(()->VideoPlan.compute(1920,1080,120001,1080,2,2400,3,0,false));
        reject(()->VideoPlan.compute(100000,100000,2000,1080,2,2400,3,0,false));
        System.out.println("PASS: adaptive video planning, resource rejection, aspect ratio and bitrate.");
    }
}
