package fr.studioniko.automation;

/** Mixes a normalized SDR LUT with its identity grid in RGB code values. */
final class VideoLutMix {
    private VideoLutMix(){}
    static int[][][] apply(int[][][] cube,int percent){
        if(percent<0||percent>100||cube==null||cube.length<2||cube.length>33)throw new IllegalArgumentException("Intensité ou taille LUT invalide");
        int n=cube.length;
        int[][][] result=new int[n][n][n];
        for(int r=0;r<n;r++){
            if(cube[r]==null||cube[r].length!=n)throw new IllegalArgumentException("Cube LUT invalide");
            for(int g=0;g<n;g++){
                if(cube[r][g]==null||cube[r][g].length!=n)throw new IllegalArgumentException("Cube LUT invalide");
                for(int b=0;b<n;b++){
                    int color=cube[r][g][b];
                    result[r][g][b]=0xff000000|(mix(r,(color>>>16)&255,n,percent)<<16)|(mix(g,(color>>>8)&255,n,percent)<<8)|mix(b,color&255,n,percent);
                }
            }
        }
        return result;
    }
    private static int mix(int index,int target,int n,int percent){
        int denominator=100*(n-1);
        return (index*255*(100-percent)+target*percent*(n-1)+denominator/2)/denominator;
    }
}
