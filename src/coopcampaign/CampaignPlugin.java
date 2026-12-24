package coopcampaign;

import arc.*;
import arc.util.*;
import arc.util.io.PropertiesUtils;



import java.io.*;
import java.nio.charset.StandardCharsets;
import static mindustry.Vars.*;

/** Localized names for the room and its isolated simulations. */
final class CampaignPlugin{
    public CampaignPlugin(){
        if(!headless) return;
        // Vanilla headless skips locale loading. Seed names before base content is built.
        try(InputStream in=getClass().getResourceAsStream("/coopcampaign/bundle_zh_CN.properties")){
            if(in!=null) PropertiesUtils.load(Core.bundle.getProperties(),new InputStreamReader(in,StandardCharsets.UTF_8));
        }catch(IOException e){Log.err(e);}
    }
}
