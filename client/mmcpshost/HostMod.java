package mmcpshost;

import arc.Core;
import mindustry.mod.*;
import static mindustry.Vars.*;

/** The mobile DEX contains the guest UI only. Desktop hosting is loaded on demand. */
public final class HostMod extends Mod {
    @Override public void init(){
        if(headless)return;
        Mods.LoadedMod old=mods.locateMod("coop-tech-click");
        if(old==null||!old.enabled())new cooptech.TechClick().init();
        if(!Core.app.isDesktop())return;
        try{
            Class<?> type=Class.forName("mmcpshost.DesktopHost",true,getClass().getClassLoader());
            type.getMethod("init").invoke(type.getConstructor().newInstance());
        }catch(ReflectiveOperationException e){throw new IllegalStateException("MMCPS Host UI",e);}
    }
}
