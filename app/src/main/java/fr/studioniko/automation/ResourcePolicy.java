package fr.studioniko.automation;
/** Conservative, deterministic budget. Android readings are supplied by ResourceGuard. */
final class ResourcePolicy {
    static final class Decision {
        final int threads; final String reason;
        Decision(int threads,String reason){this.threads=threads;this.reason=reason;}
    }
    // Android balanced physical cap adapted from OGAM memoryBudget.ts (MIT).
    // See third_party/ogam/LICENSE and docs/OGAM_INTEGRATION.md.
    // No aggressive mode, no override, and no credit for hypothetical reclaimable RAM.
    static long physicalModelBudgetMiB(long totalMiB) {
        if(totalMiB<=1500)return 0;
        int percent=totalMiB<=4096?50:totalMiB<=8192?60:70;
        long share=(totalMiB/100)*percent+((totalMiB%100)*percent)/100;
        return Math.min(share,totalMiB-1500);
    }
    static Decision decideWithPhysicalCap(long totalMiB,long availableMiB,boolean lowMemory,int battery,boolean charging,int thermal,int cores,long modelMiB,boolean powerSave) {
        Decision live=decide(availableMiB,lowMemory,battery,charging,thermal,cores,modelMiB,powerSave);
        if(live.threads==0||modelMiB==0)return live;
        // The extra 512 MiB is the existing estimate for context/native overhead,
        // not a measured peak; enforce both live RAM and physical limits.
        if(modelMiB+512>physicalModelBudgetMiB(totalMiB))return new Decision(0,"Budget physique du modèle dépassé");
        return live;
    }
    /** Round actual GGUF size up; avoid integer overflow. */
    static long modelMiB(long bytes) {
        if(bytes<=0)throw new IllegalArgumentException("Modèle vide");
        return 1+(bytes-1)/1048576L;
    }
    /** A later stage can only reduce the initially authorized worker count. */
    static int stageThreads(int initial,int current) {
        if(initial<=0||current<=0)return 0;
        return Math.min(initial,current);
    }
    static Decision decide(long availableMiB, boolean lowMemory, int battery, boolean charging, int thermal, int cores, long modelMiB) {
        return decide(availableMiB,lowMemory,battery,charging,thermal,cores,modelMiB,false);
    }
    static Decision decide(long availableMiB, boolean lowMemory, int battery, boolean charging, int thermal, int cores, long modelMiB, boolean powerSave) {
        if(modelMiB<0||modelMiB>Long.MAX_VALUE-512||lowMemory || availableMiB < Math.max(768,modelMiB+512))return new Decision(0,"RAM insuffisante");
        if(thermal>=4)return new Decision(0,"Température critique");
        if(!charging&&battery>=0&&battery<=10)return new Decision(0,"Batterie critique");
        boolean eco=powerSave||thermal>=2||(!charging&&battery>=0&&battery<=25)||availableMiB<1800;
        int capacity=cores<=2?1:cores-2;
        return new Decision(Math.min(eco?1:3,capacity),powerSave?"Économie Android":eco?"Éco":"Équilibré");
    }
    /** Native thread count is fixed during generation. Never claim to resize a live context.
     * Critical readings stop immediately; two successive budget reductions stop a stage.
     * A healthy sample or new stage clears the counter. Called under LocalAi's monitor.
     */
    static final class RuntimeGuard {
        private int reducedSamples;
        void reset(){reducedSamples=0;}
        boolean shouldStop(int active,int permitted){
            if(permitted<=0){reset();return true;}
            if(active<=0||permitted>=active){reset();return false;}
            reducedSamples=Math.min(2,reducedSamples+1);
            return reducedSamples>=2;
        }
    }
}
