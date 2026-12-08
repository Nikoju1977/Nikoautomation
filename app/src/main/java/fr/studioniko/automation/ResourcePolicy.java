package fr.studioniko.automation;
/** Conservative, deterministic budget. Android readings are supplied by ResourceGuard. */
final class ResourcePolicy {
    static final class Decision {
        final int threads; final String reason;
        Decision(int threads,String reason){this.threads=threads;this.reason=reason;}
    }
    static Decision decide(long availableMiB, boolean lowMemory, int battery, boolean charging, int thermal, int cores, long modelMiB) {
        if(lowMemory || availableMiB < Math.max(768,modelMiB+512))return new Decision(0,"RAM insuffisante");
        if(thermal>=4)return new Decision(0,"Température critique");
        if(!charging&&battery>=0&&battery<=10)return new Decision(0,"Batterie critique");
        boolean eco=thermal>=2||(!charging&&battery>=0&&battery<=25)||availableMiB<1800;
        return new Decision(Math.max(1,Math.min(eco?1:3,cores-2)),eco?"Éco":"Équilibré");
    }
}
