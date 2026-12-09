package fr.studioniko.automation;

/** Pure resource admission and sizing; no inference or device performance claims. */
final class VideoPlan{
    final int width,height,profile,bitrate,quality;
    final long estimatedBytes;
    final String reason;
    private VideoPlan(int w,int h,int profile,int bitrate,int quality,long bytes,String reason){
        width=w;height=h;this.profile=profile;this.bitrate=bitrate;this.quality=quality;estimatedBytes=bytes;this.reason=reason;
    }
    static VideoPlan compute(int width,int height,long durationMs,int requested,int quality,long availableMiB,int threads,int thermal,boolean powerSave){
        if(width<2||height<2||Math.max(width,height)>4096||(long)width*height>9_000_000L||durationMs<=0||durationMs>120000||
            !(requested==480||requested==720||requested==1080)||quality<1||quality>3)throw new IllegalArgumentException("Source ou profil vidéo hors limites");
        if(threads<=0||availableMiB<768||thermal>=4)throw new IllegalArgumentException("Ressources insuffisantes pour le transcodage");
        boolean eco=powerSave||thermal>=2||threads==1||availableMiB<1200;
        int cap=eco?480:availableMiB<1800?720:1080;
        int p=Math.min(requested,cap);
        int longer=p==480?854:p==720?1280:1920;
        double scale=Math.min(1.0,Math.min(p/(double)Math.min(width,height),longer/(double)Math.max(width,height)));
        int w=Math.max(2,((int)Math.floor(width*scale))/2*2),h=Math.max(2,((int)Math.floor(height*scale))/2*2);
        // Keep bitrate bounded by actual output pixels, with headroom for small images.
        int base=(int)Math.max(350000,Math.min(p==480?1200000:p==720?2500000:5000000,((long)w*h*5)/2));
        int bitrate=quality==1?base*3/4:quality==3?base*6/5:base;
        long estimate=((long)bitrate+192000)*durationMs/8000+1024*1024;
        return new VideoPlan(w,h,p,bitrate,quality,estimate,p<requested?(eco?"Profil réduit : mode éco / ressources":"Profil réduit : mémoire disponible"):"Profil demandé autorisé");
    }
}
