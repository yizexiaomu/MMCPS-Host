package mmcpshost;

import arc.Core;
import mindustry.content.TechTree;
import mindustry.ctype.*;
import mindustry.type.*;
import java.util.*;
import static mindustry.Vars.*;

/** The only settings shared by the game and a linked campaign. Excludes identities and player preferences. */
public final class CampaignValues {
    private CampaignValues(){}
    public static Set<String> keys(){
        Set<String> keys=new LinkedHashSet<>(Arrays.asList("utimei","turn"));
        for(Planet p:content.planets()){
            keys.add(p.name+"-last-sector");
            keys.add(p.name+"-campaign-rules");
            keys.add(p.name+"-campaign-stats");
            for(Sector s:p.sectors)keys.add(info(s));
        }
        for(arc.struct.Seq<Content> group:content.getContentMap())for(Content c:group)
            if(c instanceof UnlockableContent)keys.add(((UnlockableContent)c).name+"-unlocked");
        for(TechTree.TechNode n:TechTree.all)for(ItemStack cost:n.finishedRequirements)
            keys.add("req-"+n.content.name+"-"+cost.item.name);
        return keys;
    }
    public static String info(Sector s){return s.planet.name+"-s-"+s.id+"-info";}
    public static Map<String,Object> snapshot(Set<String> keys){
        Map<String,Object> values=new LinkedHashMap<>();
        for(String k:keys){
            Object value=Core.settings.get(k,null);
            if(value instanceof byte[])value=((byte[])value).clone();
            if(value!=null)values.put(k,value);
        }
        return values;
    }
    public static void seed(Set<String> keys,Map<String,Object> input){
        for(String k:keys){
            if(input.containsKey(k))Core.settings.put(k,input.get(k));
            else if(Core.settings.has(k))Core.settings.remove(k);
        }
    }
}
