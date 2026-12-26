package coopcampaign;

import arc.*;
import arc.assets.AssetManager;
import arc.files.Fi;
import arc.util.*;
import mindustry.Vars;
import mmcpshost.CampaignValues;
import mindustry.core.*;
import mindustry.game.EventType.*;
import mindustry.mod.Mods;
import mindustry.net.*;
import mindustry.ui.Fonts;
import arc.struct.Seq;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import static mindustry.Vars.*;

/** Loaded in a private copy of the desktop engine. No application singleton crosses into the UI. */
public final class HostedRoom implements Consumer<Object[]> {
    static NetConnection owner;
    static boolean linked;
    private static int endpoint;
    static void listen(){
        try{net.host(endpoint);}
        catch(IOException ex){throw new IllegalStateException("TCP/UDP "+endpoint+" · "+ex,ex);}
    }
    @SuppressWarnings("unchecked")
    public void accept(Object[] args){
        AtomicBoolean stop=(AtomicBoolean)args[0];
        Runnable ready=(Runnable)args[1];
        Fi profile=new Fi((File)args[2]);
        endpoint=(Integer)args[4];
        String mode=(String)args[5];
        Set<String> expectedIds=(Set<String>)args[6];
        Set<String> requiredMods=(Set<String>)args[7];
        String title=(String)args[8];
        Object[] bridge=(Object[])args[9];
        linked=bridge!=null;
        SimulationApp app=new SimulationApp();
        CampaignServer campaign=null;
        boolean opened=false;
        try{
            platform=new Platform(){};
            net=new Net(platform.getNet());
            Core.settings.setDataDirectory(profile);
            headless=true;loadLocales=false;
            Vars.loadSettings();
            if(!Core.settings.getDataDirectory().file().equals(profile.file()))throw new IOException("Room data directory mismatch");
            if(linked){
                CampaignValues.seed((Set<String>)bridge[3],(Map<String,Object>)bridge[4]);
                Core.settings.remove("coop-last-planet");
            }
            Core.settings.put("port",endpoint);
            Core.settings.put("name",title);
            Core.settings.put("strict",true);
            mods=ModProfile.mounted((File[])args[3]);
            Vars.init();
            try{UI.class.getMethod("loadColors").invoke(null);}catch(NoSuchMethodException old){}
            try{Fonts.class.getMethod("loadContentIconsHeadless").invoke(null);}catch(NoSuchMethodException old){}
            new CampaignPlugin();
            content.createBaseContent();
            mods.loadScripts();content.createModContent();content.init();
            Set<String> actualMods=new TreeSet<>();
            for(Mods.LoadedMod m:mods.list())if(ModProfile.local(m))actualMods.add(m.name+":"+m.meta.version);
            if(mods.hasContentErrors()||!requiredMods.equals(actualMods))
                throw new IOException("Content mods failed to load · "+requiredMods+" / "+actualMods);
            bases.load();Core.assets=new AssetManager();
            app.addListener(new ApplicationListener(){public void update(){asyncCore.begin();}});
            app.addListener(logic=new Logic());
            app.addListener(netServer=new NetServer());
            netServer.init();
            // Only a loopback connection with the UI's own per-destination identity can be the host.
            // Never persist this privilege in the room's administrator database.
            Events.on(PlayerConnect.class,e->{
                NetConnection c=e.player.con;
                if(owner==null&&c!=null&&"127.0.0.1".equals(c.address)&&expectedIds.contains(c.usid)){
                    owner=c;e.player.admin=true;
                    Log.info("MMCPS Host | owner connected");
                }
            });
            campaign=new CampaignServer(new CommandHandler(""),linked?new Fi((File)bridge[2]):dataDirectory.child("campaign"));
            app.addListener(campaign);
            CampaignClock.install(campaign);
            app.addListener(new ApplicationListener(){public void update(){asyncCore.end();}});
            Time.setDeltaProvider(()->1f);
            mods.eachClass(m->m.init());
            Events.fire(new ServerLoadEvent());
            if(stop.get())return;
            campaign.scanSaves(linked?(Set<String>)bridge[6]:Collections.emptySet());
            String result;
            switch(mode){
                case "current":{
                    mindustry.type.Planet p=CampaignServer.planet((String)bridge[0]);
                    mindustry.type.Sector s=p==null?null:campaign.resolve(p,(String)bridge[1]);
                    if(s!=null&&campaign.protection(s)!=null)throw new IOException("#"+s.id+" · "+campaign.protection(s));
                    if(s==null||!s.hasBase()||!campaign.file(s).exists())
                        throw new IOException("无法读取当前基地，不会重新生成 / Cannot resume the current base");
                    result=campaign.select(new String[]{p.name,String.valueOf(s.id)});
                    break;
                }
                case "duel":case "siege":case "resume":
                    result=campaign.war.start(mode.equals("siege"),mode.equals("resume"));break;
                default:result=campaign.select(mode.equals("continue")?new String[0]:new String[]{mode});
            }
            if(!net.server()||!campaign.running()&&!campaign.war.active)throw new IOException(result);
            opened=true;
            Log.info("MMCPS Host | @ | TCP/UDP @",result,endpoint);
            long next=System.nanoTime(),step=1000000000L/60;
            if(!stop.get())ready.run();
            long waitingSince=System.nanoTime();
            while(!stop.get()&&!app.done&&net.server()){
                app.before();
                Seq<ApplicationListener> listeners=app.getListeners();
                for(int i=0;i<listeners.size;i++)listeners.get(i).update();
                if(owner!=null&&owner.hasDisconnected)break;
                if(owner==null&&System.nanoTime()-waitingSince>90000000000L)
                    throw new IOException("房主验证超时 / Host connection timed out");
                next+=step;
                long wait=next-System.nanoTime();
                if(wait>0)LockSupport.parkNanos(wait);
                else if(wait < -step*3)next=System.nanoTime();
            }
        }catch(Exception ex){throw new IllegalStateException(ex.getMessage(),ex);}
        finally{
            try{
                if(campaign!=null){
                    app.removeListener(campaign);
                    if(opened){
                        if(campaign.war.active){
                            try{campaign.war.save();}finally{campaign.war.closeWorlds();}
                        }else if(campaign.running()){
                            boolean saved=campaign.checkpointSafe();
                            if(campaign.multi.enabled){
                                if(!saved)for(Room r:campaign.multi.rooms.values())r.keep=true;
                                campaign.multi.closeRooms();
                            }
                            if(!saved)throw new IOException("Final campaign save failed");
                        }
                    }
                    campaign.multi.shutdown();
                    if(linked&&opened&&owner!=null&&owner.hasConnected){
                        if(!campaign.running()||campaign.war.active||java.nio.file.Files.exists(campaign.saves.ready))
                            throw new IOException("Campaign stopped without a complete checkpoint");
                        Map<String,Object> out=(Map<String,Object>)bridge[5];
                        out.putAll(CampaignValues.snapshot((Set<String>)bridge[3]));
                        for(mindustry.type.Sector s:campaign.checks.keySet())
                            if(campaign.protection(s)!=null)out.remove(CampaignValues.info(s));
                        out.put("coop-last-planet",Core.settings.getString("coop-last-planet",(String)bridge[0]));
                    }
                }
            }catch(Exception ex){throw new IllegalStateException("Room save failed · "+ex,ex);}
            finally{
                if(net!=null&&net.server())try{net.closeServer();}catch(Throwable ex){Log.err(ex);}
                Lane.shutdown();
                Log.info("MMCPS Host | stopped");
            }
        }
    }
}
