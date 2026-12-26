import arc.*;
import arc.backend.sdl.*;
import arc.input.KeyCode;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.ui.*;
import arc.util.*;
import mindustry.ClientLauncher;
import mindustry.content.Blocks;
import mindustry.game.EventType.*;
import mindustry.gen.Call;
import java.io.*;
import static mindustry.Vars.*;

/** Simulates desktop input on an isolated SDL instance. No changes to a user's game installation. */
public class CheckClient extends ClientLauncher{
    static String shot,nick;
    static int port;
    static KeyCode pending,held;
    static void out(String s){System.out.println("CHECK "+s);}
    static void tap(Element b){
        Vec2 v=b.localToStageCoordinates(new Vec2(b.getWidth()/2f,b.getHeight()/2f));
        Element hit=Core.scene.hit(v.x,v.y,true);
        while(hit!=null && hit!=b)hit=hit.parent;
        if(hit==null)throw new AssertionError("Cannot hit "+b+" at "+v);
        Vec2 point=Core.scene.stageToScreenCoordinates(v.cpy());
        if(Core.scene.screenToStageCoordinates(point.cpy()).dst(v)>10)point.y=Core.graphics.getHeight()-point.y;
        Core.scene.touchDown((int)point.x,(int)point.y,0,KeyCode.mouseLeft);
        Core.scene.touchUp((int)point.x,(int)point.y,0,KeyCode.mouseLeft);
    }
    static void connect(){player.name=nick;ui.join.connect("127.0.0.1",port);}
    static void command(String s){
        Dialog dlg=Core.scene.getDialog();
        if(s.equals("quit")){net.disconnect();Core.app.exit();}
        if(s.equals("leave"))net.disconnect();
        if(s.equals("join"))connect();
        if(s.equals("pause-ui"))ui.paused.show();
        if(s.equals("single")||s.equals("single-other")){
            player.name=nick;Core.settings.put("name",nick);Core.settings.put("port",port);
            Core.settings.put("hostinfo",true);
            control.playSector((s.equals("single")?mindustry.content.Planets.serpulo:mindustry.content.Planets.erekir).getStartSector());
        }
        if(s.equals("host-dialog")){
            Element button=dlg.find(el->el instanceof TextButton&&((TextButton)el).getText().toString().equals(Core.bundle.get("hostserver")));
            if(button==null)throw new AssertionError("Host Game not found");
            tap(button);
        }
        if(s.equals("host-fields")){
            java.util.List<TextField> fields=new java.util.ArrayList<>();
            dlg.forEach(el->{if(el instanceof TextField)fields.add((TextField)el);});
            fields.get(0).setText(nick);
            if(fields.size()>1)fields.get(1).setText(String.valueOf(port));
            CheckBox b=dlg.find("mmcps-current");
            out("HOSTFORM "+fields.size()+" checked="+b.isChecked()+" visible="+b.visible);
        }
        if(s.equals("native-host")){
            Element button=dlg.find(el->el instanceof TextButton&&((TextButton)el).getText().toString().equals(Core.bundle.get("host")));
            tap(button);
        }
        if(s.equals("native-status")){
            mindustry.type.Sector sec=mindustry.content.Planets.serpulo.getStartSector();
            mindustry.type.Sector other=mindustry.content.Planets.erekir.getStartSector();
            int walls=0;
            if(state.isGame())for(mindustry.world.Tile tile:world.tiles)
                if(tile.block()==Blocks.copperWall&&tile.team()==state.rules.defaultTeam)walls++;
            out("NATIVE menu="+state.isMenu()+" client="+net.client()+" server="+net.server()+" sector="+(state.isCampaign()?state.getSector().id:"none")+
                " belt="+Core.settings.getBool("conveyor-unlocked",false)+" unlocked="+Blocks.conveyor.unlocked()+
                " stored="+sec.info.items.get(mindustry.content.Items.copper)+" erekir="+other.hasBase()+" linked="+state.rules.tags.containsKey("coop-tech-160")+
                " walls="+walls+" paid="+Blocks.conveyor.techNode.finishedRequirements[0].amount+
                " wave="+state.wave+" copper="+(state.rules.defaultTeam.core()==null?-1:state.rules.defaultTeam.items().get(mindustry.content.Items.copper)));
        }
        if(s.equals("seed-campaign")){
            if(!state.isCampaign()||net.active())throw new AssertionError("offline only");
            state.rules.defaultTeam.items().set(mindustry.content.Items.copper,87);
            state.wave=3;
            state.wavetime=28000;
            mindustry.content.Items.lead.quietUnlock();
            Blocks.conveyor.techNode.finishedRequirements[0].amount=2;
            Blocks.conveyor.techNode.save();
            for(mindustry.world.Tile tile:world.tiles)if(tile.block()==Blocks.air&&!tile.floor().isLiquid&&tile.floor().placeableOn){
                tile.setBlock(Blocks.copperWall,state.rules.defaultTeam);break;
            }
            out("SEEDED");
        }
        if(s.equals("single-reset"))logic.reset();
        if(s.equals("check-source")){
            if(!state.isCampaign()||net.active())throw new AssertionError("isolated single-player profile required");
            control.saves.saveSector(state.getSector());
            out("SOURCE "+state.getSector().save.file.name());
        }
        if(s.startsWith("check-save ")){
            String scenario=s.substring(11);
            mindustry.type.Sector current=state.getSector();
            String key=current.planet.name+"-s-"+current.id+"-info";
            Object info=Core.settings.get(key,null);
            try{
                if(scenario.equals("missing-info"))Core.settings.remove(key);
                if(scenario.equals("bad-info"))Core.settings.put(key,new byte[]{2,3});
                Class<?> cls=mods.locateMod("mmcps-host").main.getClass().getClassLoader().loadClass("coopcampaign.SaveCheck");
                java.lang.reflect.Method method=cls.getDeclaredMethod("withInfo",arc.files.Fi.class,mindustry.type.Sector.class);
                method.setAccessible(true);
                Object result=method.invoke(null,dataDirectory.child("probe.msav"),scenario.equals("wrong-sector")?
                    mindustry.content.Planets.erekir.getStartSector():current);
                String msg=cls.getField("message").get(result).toString().replace('\n',' ');
                Class<?> words=cls.getClassLoader().loadClass("coopclock.Words");
                out("REPORT "+scenario+" "+cls.getField("kind").get(result)+" "+msg+" | "+words.getMethod("en",String.class).invoke(null,msg));
            }catch(ReflectiveOperationException e){throw new RuntimeException(e);}
            finally{if(info!=null)Core.settings.put(key,info);}
        }
        if(s.equals("build-belt")){
            if(!net.client()||player.admin)throw new AssertionError("ordinary guest required");
            for(mindustry.world.Tile t:world.tiles){
                if(t.block()!=Blocks.air||!player.unit().within(t.worldx(),t.worldy(),48f))continue;
                mindustry.entities.units.BuildPlan plan=new mindustry.entities.units.BuildPlan(t.x,t.y,0,Blocks.conveyor);
                if(plan.placeable(player.team())){
                    player.unit().addBuild(plan);
                    out("PLACEMENT "+t.x+" "+t.y);return;
                }
            }
            throw new AssertionError("no placement");
        }
        if(s.startsWith("tile-at ")){
            String[] xy=s.split(" ");
            out("TILE "+world.tile(Integer.parseInt(xy[1]),Integer.parseInt(xy[2])).block().name);
        }
        if(s.equals("mine-copper")){
            for(mindustry.world.Tile tile:world.tiles){
                if(tile.drop()==mindustry.content.Items.copper&&player.unit().validMine(tile)){
                    player.unit().mineTile=tile;
                    out("MINING "+tile.x+" "+tile.y);return;
                }
            }
            out("NO ORE");
        }
        if(s.equals("mine-stop"))player.unit().mineTile=null;
        if(s.equals("threads")){
            StringBuilder b=new StringBuilder();
            for(Thread th:Thread.getAllStackTraces().keySet()){
                ClassLoader loader=th.getContextClassLoader();
                if(loader instanceof java.net.URLClassLoader)for(java.net.URL url:((java.net.URLClassLoader)loader).getURLs())
                    if(url.toString().contains("MMCPS-Host-0."))b.append(th.getName()).append(",");
            }
            out("THREADS "+(b.length()==0?"clear":b));
        }
        if(s.equals("rooms")){
            Element b=ui.menuGroup.find(el->el instanceof TextButton&&((TextButton)el).getText().toString().contains(" / PvP"));
            if(b==null)throw new AssertionError("Missing Host campaign / PvP menu");
            tap(b);
        }
        if(s.equals("fields")){
            ((TextField)dlg.find("mmcps-port")).setText(String.valueOf(port));
            ((TextField)dlg.find("mmcps-name")).setText(nick);
        }
        if(s.equals("state"))out("STATE "+state.isMenu()+" "+net.client()+" "+netClient.isConnecting()+" "+(dlg==null?"none":dlg.name)+" profile="+dataDirectory);
        if(s.equals("dismiss")){while(Core.scene.getDialog()!=null)Core.scene.getDialog().hide(null);}

        if(s.startsWith("/"))Call.sendChatMessage(s);
        if(s.startsWith("say "))Call.sendChatMessage(s.substring(4));
        if(s.equals("messages")){
            Object messages=arc.util.Reflect.get(ui.chatfrag,"messages");
            out("MESSAGES "+messages.toString().replace('\n',' '));
        }
        if(s.startsWith("shot "))shot=s.substring(5);
        if(s.equals("close") && dlg!=null)dlg.hide(null);
        if(s.equals("launcher"))tap(ui.hudGroup.find("coop-launcher"));
        if(s.equals("warhud"))tap(ui.hudGroup.find("coop-war-hud"));
        if(s.equals("warstats"))out("WARSTATS "+state.rules.tags.get("coop-war")+" sector="+state.rules.tags.get("coop-war-sector")+
            " id="+player.id+" unit="+(player.unit()==null?-1:player.unit().id)+" team="+player.team().name+" players="+mindustry.gen.Groups.player.size()+" alive="+!player.dead()+" admin="+player.admin+
            " paused="+state.isPaused()+" conveyor="+!state.rules.bannedBlocks.contains(Blocks.conveyor)+" router="+!state.rules.bannedBlocks.contains(Blocks.router)+
            " copper="+player.team().items().get(mindustry.content.Items.copper)+" tick="+state.tick);
        if(s.equals("stats"))out("STATS "+(state.isCampaign()?state.getPlanet().name+" "+state.getSector().id:"lobby")+" "+state.tick+
            " players="+mindustry.gen.Groups.player.size()+" alive="+!player.dead()+" admin="+player.admin+" wave="+state.wave+
            " menu="+(dlg==null?"none":dlg.name)+" paused="+state.isPaused()+" mobile="+mobile+
            " active="+state.rules.tags.get("coop-multi")+" inventory="+(state.rules.defaultTeam.core()==null?"none":state.rules.defaultTeam.items().get(mindustry.content.Items.copper)));
        if(s.equals("openpad")){
            for(mindustry.gen.Building b:player.team().data().buildings)if(b.block.name.equals("landing-pad")){
                ((mindustry.input.DesktopInput)control.input).panning=true;
                Core.camera.position.set(b.x,b.y);
                control.input.config.showConfig(b);out("OPENPAD "+b.config());break;
            }
        }
        if(s.equals("padui")){
            Label l=ui.hudGroup.find("coop-pad-rate");
            TextButton b=ui.hudGroup.find("coop-pad-redirect");
            out("PADUI "+(l==null?"none":l.getText())+" button="+(b==null?"none":b.isDisabled()?"disabled":"enabled")+" shown="+control.input.config.isShown());
        }
        if(s.equals("redirect"))tap(ui.hudGroup.find("coop-pad-redirect"));
        if(s.equals("map"))ui.planet.show();
        if(s.equals("panel")){
            StringBuilder b=new StringBuilder("PANEL ");
            if(dlg!=null)dlg.forEach(el->{
                if(el.name!=null && el.name.startsWith("parallel-")){
                    for(Element n=el;n!=null;n=n.parent)if(!n.visible)return;
                    b.append(el.name).append(" ").append(el instanceof TextButton?((TextButton)el).getText():el instanceof Label?((Label)el).getText():"").append(" | ");
                }
            });
            out(b.toString());
        }
        if(s.equals("tree"))ui.research.show();
        if(s.equals("N")||s.equals("J")){
            pending="N".equals(s)?KeyCode.n:KeyCode.j;
        }
        if(s.equals("globe")){
            Core.scene.touchDown(Core.graphics.getWidth()/2,Core.graphics.getHeight()/2,0,KeyCode.mouseLeft);
            Core.scene.touchUp(Core.graphics.getWidth()/2,Core.graphics.getHeight()/2,0,KeyCode.mouseLeft);
        }
        if(s.equals("atlas")){
            if(dlg==null || !"coop-atlas".equals(dlg.name)){out("ATLAS closed "+(dlg==null?"none":dlg.getClass()));return;}
            Element btn=dlg.find("atlas-review");
            Label data=dlg.find("atlas-data"),perm=dlg.find("atlas-permission");
            boolean review=true;
            for(Element a=btn;a!=null;a=a.parent)if(!a.visible)review=false;
            out("ATLAS review="+review+" "+perm.getText()+" "+data.getText().toString().replace('\n',' ')+" center="+Core.scene.hit(Core.scene.getWidth()/2f,Core.scene.getHeight()/2f,true).name);
        }
        if(s.startsWith("act "))tap(dlg.find(s.substring(4)));
        if(s.startsWith("find "))((TextField)dlg.find("atlas-search")).setText(s.substring(5));
        if(s.startsWith("pan ") || s.startsWith("click ")){
            String key=s.substring(s.indexOf(' ')+1);
            Element tile=ui.research.view.getChildren().find(el -> el.userObject==content.block(key).techNode);
            if(tile==null || !tile.visible)throw new AssertionError("No tile "+key);
            if(s.startsWith("pan")){
                ui.research.view.panX+=(ui.research.view.getWidth()-tile.getWidth())/2f-tile.x;
                ui.research.view.panY+=(ui.research.view.getHeight()-tile.getHeight())/2f-tile.y;
            }else tap(tile);
        }
        if(s.equals("menu")){
            StringBuilder b=new StringBuilder("MENU ");
            if(dlg!=null)dlg.forEach(el->{if(el instanceof TextButton)b.append(((TextButton)el).getText()).append(" | ");});
            out(b.toString());
        }
        if(s.startsWith("button ")){
            Element b=dlg.find(el -> el instanceof TextButton && ((TextButton)el).getText().toString().contains(s.substring(7)));
            if(b==null)throw new AssertionError("Button "+s);
            tap(b);
        }
        if(s.startsWith("speed "))((Slider)ui.hudGroup.find("coop-time-slider")).setValue(Integer.parseInt(s.substring(6)));
        if(s.equals("pause")||s.equals("reset"))tap(ui.hudGroup.find("coop-time-"+s));
        if(s.equals("clock"))out("CLOCK "+Time.time+" "+Time.millis()+" "+state.tick);
        if(s.equals("vanilla")){
            out("VANILLA game="+state.isGame()+" campaign="+state.isCampaign()+" map="+ui.planet.getClass().getName()+
                " tree="+ui.research.getClass().getName()+" panel="+(ui.hudGroup.find("coop-time-panel")!=null));
        }
        if(s.equals("seedview"))ui.research.items.add(mindustry.content.Items.copper,75);
        if(s.equals("wallet")){
            out("WALLET local="+Core.settings.getBool("conveyor-unlocked",false)+" items="+(ui.research.items==null?"unopened":ui.research.items.get(mindustry.content.Items.copper))+
                " invested="+Blocks.conveyor.techNode.finishedRequirements[0].amount);
        }
        if(s.equals("status")){
            Slider bar=ui.hudGroup.find("coop-time-slider");
            TextButton toggle=ui.hudGroup.find("coop-time-pause");
            Element panel=ui.hudGroup.find("coop-time-panel");
            arc.struct.ObjectSet researched=state.rules.researched;
            boolean belt=researched.contains(Blocks.conveyor)||researched.contains("conveyor");
            out("STATUS "+(state.isGame()?state.getPlanet().name+" "+state.getSector().id:"menu")+
                " paused="+state.isPaused()+" belt="+belt+" mods="+mods.list().size+
                " bar="+(bar==null?"none":bar.getValue()+" visible="+panel.visible+" toggle="+toggle.getText()+" disabled="+toggle.isDisabled())+
                " map="+ui.planet.getClass().getName()+" tree="+ui.research.isShown()+" root="+ui.research.lastNode.content.name);
        }
    }
    public static void main(String[] args){
        port=Integer.parseInt(args[0]);nick=args[1];
        SdlConfig cfg=new SdlConfig();cfg.title="MMCPS Host isolated test";cfg.initialVisible=false;cfg.disableAudio=true;
        cfg.width=Integer.getInteger("test.width",1280);cfg.height=Integer.getInteger("test.height",800);
        try{SdlConfig.class.getField("glVersions").set(cfg,new int[][]{{3,3},{3,2},{2,1}});}catch(ReflectiveOperationException old){}
        Events.run(Trigger.update,()->{
            if(held!=null){Core.input.getInputMultiplexer().keyUp(held);held=null;}
            if(pending!=null){
                held=pending;pending=null;
                Core.input.getInputMultiplexer().keyDown(held);
                out("KEY "+held+" tap="+Core.input.keyTap(held)+" dialog="+Core.scene.hasDialog()+" field="+Core.scene.hasField());
            }
        });
        Events.run(Trigger.uiDrawEnd,()->{
            if(shot!=null){ScreenUtils.saveScreenshot(Core.files.local(shot+".png"));out("SCREEN "+shot);shot=null;}
        });
        Events.on(ClientLoadEvent.class,e -> Core.app.post(()->{
            if(Boolean.getBoolean("test.touch"))mobile=true;
            if(Integer.getInteger("test.fps",0)>0)Core.settings.put("fpscap",Integer.getInteger("test.fps"));
            out("READY "+mods.list().size);
            Thread in=new Thread(()->{
                try(BufferedReader reader=new BufferedReader(new InputStreamReader(System.in,"UTF-8"))){
                    for(String s;(s=reader.readLine())!=null;){
                        final String cmd=s;
                        Core.app.post(()->{try{command(cmd);}catch(Throwable t){t.printStackTrace();out("FAILED "+cmd);}});
                    }
                }catch(Exception ex){throw new RuntimeException(ex);}
            });
            in.setDaemon(true);in.start();if(!Boolean.getBoolean("test.host"))connect();
        }));
        new SdlApplication(new CheckClient(),cfg);
    }
}
