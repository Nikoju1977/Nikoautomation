package fr.studioniko.automation;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import org.json.JSONObject;
final class ResourceGuard {
    final Context context;
    ResourceGuard(Context context){this.context=context.getApplicationContext();}
    private ActivityManager.MemoryInfo memory(){ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();context.getSystemService(ActivityManager.class).getMemoryInfo(m);return m;}
    JSONObject snapshot(long modelMiB){try{
        ActivityManager.MemoryInfo m=memory(); Intent b=context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level=b==null?-1:b.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=b==null?-1:b.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
        int battery=level<0||scale<=0?-1:100*level/scale;
        boolean charging=b!=null&&b.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;
        PowerManager power=context.getSystemService(PowerManager.class);
        int thermal=Build.VERSION.SDK_INT>=29?power.getCurrentThermalStatus():-1;
        boolean powerSave=power.isPowerSaveMode();
        long ram=m.availMem/1048576; ResourcePolicy.Decision d=ResourcePolicy.decideWithPhysicalCap(m.totalMem/1048576,ram,m.lowMemory,battery,charging,thermal,Runtime.getRuntime().availableProcessors(),modelMiB,powerSave);
        return new JSONObject().put("availableMiB",ram).put("totalMiB",m.totalMem/1048576).put("physicalModelBudgetMiB",ResourcePolicy.physicalModelBudgetMiB(m.totalMem/1048576)).put("lowMemory",m.lowMemory).put("battery",battery).put("thermal",thermal).put("charging",charging).put("powerSave",powerSave).put("threads",d.threads).put("reason",d.reason);
    }catch(Exception e){throw new IllegalStateException("Mesure des ressources indisponible",e);}}
}
