package fr.studioniko.automation;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Only private inbox IDs and fixed options cross the local WebView bridge. */
final class VideoAssemblyRequest {
    final String codec;
    final int profile,quality;
    final VideoLook look;
    final String lutId;
    final int lutStrength;
    final long fadeInMs,fadeOutMs;final boolean audioFades;
    private final String[] ids;
    private final long[] starts,ends;
    private VideoAssemblyRequest(String codec,int profile,int quality,VideoLook look,String[] ids,long[] starts,long[] ends,String lutId,int lutStrength,long fadeInMs,long fadeOutMs,boolean audioFades){
        this.codec=codec;this.profile=profile;this.quality=quality;this.look=look;
        this.ids=ids;this.starts=starts;this.ends=ends;this.lutId=lutId;this.lutStrength=lutStrength;this.fadeInMs=fadeInMs;this.fadeOutMs=fadeOutMs;this.audioFades=audioFades;
    }
    private static String string(JSONObject o,String key){
        Object v=o.opt(key);if(!(v instanceof String))throw new IllegalArgumentException("Texte requis : "+key);
        return (String)v;
    }
    private static long integer(JSONObject o,String key){
        Object v=o.opt(key);
        if(!(v instanceof Number))throw new IllegalArgumentException("Entier requis : "+key);
        Number n=(Number)v;long x=n.longValue();
        if(x<0||x>120000||n.doubleValue()!=x)throw new IllegalArgumentException("Entier hors limites : "+key);
        return x;
    }
    static VideoAssemblyRequest parse(String raw){
        if(raw==null||raw.length()>4096)throw new IllegalArgumentException("Requête de montage trop longue");
        try{
            JSONObject o=new JSONObject(raw);
            if(o.length()!=5+(o.has("lutId")?1:0)+(o.has("lutStrength")?1:0)+(o.has("fadeInMs")?1:0)+(o.has("fadeOutMs")?1:0)+(o.has("audioFades")?1:0))throw new IllegalArgumentException("Options de montage invalides");
            String lutId=o.has("lutId")?string(o,"lutId"):null;
            if(lutId!=null&&!lutId.matches("[a-f0-9]{32}"))throw new IllegalArgumentException("Identifiant LUT invalide");
            if(o.has("lutStrength")&&lutId==null)throw new IllegalArgumentException("Intensité sans LUT");
            int lutStrength=lutId==null?0:o.has("lutStrength")?(int)integer(o,"lutStrength"):100;
            if(lutStrength>100)throw new IllegalArgumentException("Intensité LUT limitée à 100 %");
            if(o.has("fadeInMs")!=o.has("fadeOutMs"))throw new IllegalArgumentException("Deux durées de fondu requises");
            long fadeInMs=o.has("fadeInMs")?integer(o,"fadeInMs"):0;
            long fadeOutMs=o.has("fadeOutMs")?integer(o,"fadeOutMs"):0;
            if(o.has("audioFades")&&!(o.opt("audioFades") instanceof Boolean))throw new IllegalArgumentException("Option audio booléenne requise");
            boolean audioFades=o.optBoolean("audioFades",false);
            if(audioFades&&fadeInMs==0&&fadeOutMs==0)throw new IllegalArgumentException("Durée de fondu audio requise");
            if(fadeInMs>5000||fadeOutMs>5000)throw new IllegalArgumentException("Fondus limités à 5000 ms chacun");
            String codec=string(o,"codec");
            int profile=(int)integer(o,"profile"),quality=(int)integer(o,"quality");
            if(!("avc".equals(codec)||"hevc".equals(codec))||!(profile==480||profile==720||profile==1080)||quality<1||quality>3)
                throw new IllegalArgumentException("Codec ou profil de montage invalide");
            VideoLook look=VideoLook.parse(string(o,"look"));
            JSONArray clips=o.getJSONArray("clips");int count=clips.length();
            if(count<2||count>VideoSequence.MAX_CLIPS)throw new IllegalArgumentException("Choisir 2 à 4 plans");
            String[] ids=new String[count];long[] starts=new long[count],ends=new long[count];
            for(int i=0;i<count;i++){
                JSONObject c=clips.getJSONObject(i);
                ids[i]=string(c,"id");
                if(!ids[i].matches("[a-f0-9]{32}")||ids[i].equals(lutId))throw new IllegalArgumentException("Identifiant de plan invalide");
                if(c.length()==1){starts[i]=-1;ends[i]=-1;}
                else{
                    if(c.length()!=3)throw new IllegalArgumentException("Début et fin requis ensemble");
                    starts[i]=integer(c,"startMs");ends[i]=integer(c,"endMs");
                    if(ends[i]-starts[i]<500)throw new IllegalArgumentException("Plan : 500 ms minimum");
                }
            }
            long knownDuration=0;boolean allTrimmed=true;
            for(int i=0;i<count;i++){if(starts[i]<0)allTrimmed=false;else knownDuration+=ends[i]-starts[i];}
            if(allTrimmed&&fadeInMs+fadeOutMs>knownDuration)throw new IllegalArgumentException("Fondus plus longs que le montage");
            return new VideoAssemblyRequest(codec,profile,quality,look,ids,starts,ends,lutId,lutStrength,fadeInMs,fadeOutMs,audioFades);
        }catch(JSONException e){throw new IllegalArgumentException("JSON de montage invalide",e);}
    }
    int size(){return ids.length;}
    List<File> resolve(FileInbox inbox)throws IOException{
        if(inbox==null)throw new IOException("Dépôt indisponible");
        List<File> files=new ArrayList<>();
        for(String id:ids)files.add(inbox.payload(id));
        return files;
    }
    VideoTranscode.Prepared prepare(FileInbox inbox,JSONObject resources)throws Exception{
        VideoLut lut=lutId==null?null:VideoLut.read(inbox.payload(lutId));
        VideoTranscode.Prepared prepared=VideoTranscode.prepareAssembly(resolve(inbox),starts.clone(),ends.clone(),codec,profile,quality,resources,look);
        if(lut!=null)prepared=prepared.withLut(lut,lutStrength);
        return fadeInMs==0&&fadeOutMs==0?prepared:prepared.withFade(fadeInMs,fadeOutMs,audioFades);
    }
}
