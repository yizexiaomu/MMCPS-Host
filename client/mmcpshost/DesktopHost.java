package mmcpshost;

import arc.*;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.gen.Icon;
import mindustry.gen.Call;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.ui.dialogs.HostDialog;
import arc.scene.ui.CheckBox;
import mindustry.type.Sector;
import static mindustry.Vars.*;

/** UI and connection lifecycle only. No host simulation on the graphics thread. */
public final class DesktopHost {
    private Session room;
    private BaseDialog settings,progress;
    private TextField name,portField;
    private int number;
    private boolean closing;
    private static String tr(String zh,String en){
        return coopclock.Words.english()?en:zh;
    }
    public void init(){
        ui.menufrag.addButton(tr("主持战役 / PvP","Host campaign / PvP"),Icon.planet,this::show);
        Events.on(ClientLoadEvent.class,e->{
            ui.paused.shown(()->{
                if(room==null||!room.joined||room.stop.get()||!net.client())return;
                ui.paused.cont.row();
                ui.paused.cont.button(tr("房间管理","Manage room"),Icon.planet,this::manage)
                    .size(450,52).colspan(2).name("mmcps-manage");
            });
            try{NativeCampaign.recover();}catch(Throwable t){Log.err(t);Core.app.post(()->ui.showException(t));}
            ui.host=new CampaignHostDialog();
            // Rebuild older menus that had already laid out their buttons before Mod.init().
            try{
                java.lang.reflect.Method method=ui.menufrag.getClass().getDeclaredMethod("buildDesktop");
                method.setAccessible(true);method.invoke(ui.menufrag);
            }catch(ReflectiveOperationException ignored){}
        });
        Core.app.addListener(new ApplicationListener(){
            public void update(){poll();}
            public void dispose(){shutdown();}
        });
    }
    private final class CampaignHostDialog extends HostDialog {
        final CheckBox linked;
        private TextField legacyPort;
        CampaignHostDialog(){
            // The original v140 form only had a name field.
            int[] fields={0};
            cont.forEach(e->{if(e instanceof TextField)fields[0]++;});
            cont.row();
            Table extra=fields[0]<2?cont.table(t->{
                t.add(tr("端口","Port")).padRight(10);
                legacyPort=t.field(String.valueOf(Core.settings.getInt("port",6567)),v->{}).width(120).maxTextLength(5).get();
            }).colspan(3).padTop(8).get():null;
            cont.row();
            linked=cont.check(tr("使用 MMCPS 主持当前战役","Host this campaign with MMCPS"),true,v->{})
                .colspan(3).padTop(10).name("mmcps-current").get();
            if(extra!=null)extra.visible(()->eligible()&&linked.isChecked());
            cont.row();
            arc.scene.ui.Label info=cont.add("").width(410).wrap().center().colspan(3).padTop(6).get();
            info.update(()->info.setText(linked.isChecked()?tr("[lightgray]关房时写回当前战役，并保留备份。",
                "[lightgray]Closing updates this campaign and keeps a backup."):
                tr("[lightgray]使用游戏原版主持功能。","[lightgray]Use vanilla hosting.")));
            shown(()->{
                linked.setChecked(true);
                info.visible=linked.visible=eligible();
            });
        }
        boolean eligible(){return state.isCampaign()&&!state.isEditor()&&!net.active()&&state.getSector()!=null;}
        @Override public void runHost(){
            if(!eligible()||!linked.isChecked()){super.runHost();return;}
            if(room!=null){ui.showInfo(tr("房间正在保存。","The room is saving."));return;}
            Sector sector=state.getSector();
            if(state.gameOver||state.rules.defaultTeam.core()==null||mods.requiresReload()){
                ui.showInfo(tr("请确认当前基地仍有核心，且模组变更已生效。","A live core and fully loaded mods are required."));return;
            }
            int port=legacyPort==null?Core.settings.getInt("port",6567):Strings.parseInt(legacyPort.getText(),-1);
            if(port<1||port>65535){ui.showInfo(tr("端口范围为 1–65535。","Use a port from 1 to 65535."));return;}
            Session session=null;
            try{
                session=new Session(0,port,"current",Core.settings.getString("name",""));
                session.linked=new NativeCampaign(sector);
                session.bridge=session.linked.bridge();
                hide();startRoom(session);
            }catch(Throwable t){
                if(session!=null&&session.linked!=null)try{session.linked.close();}catch(Exception ignored){}
                room=null;
                if(t instanceof coopcampaign.SaveCheck.Failure)ui.showErrorMessage(coopclock.Words.ui(t.getMessage()));
                else ui.showException(t);
            }
        }
    }
    private void manage(){
        Session s=room;
        if(s==null||!net.client())return;
        BaseDialog dialog=new BaseDialog(tr("房间管理","Manage room"));
        dialog.name="mmcps-room-controls";
        String addresses=s.addresses();
        boolean war=state.rules.tags.containsKey("coop-war");
        dialog.cont.pane(t->{
            t.defaults().pad(4);
            t.add("[accent]"+(s.linked==null?tr("存档 ","Slot ")+s.slot:tr("当前战役","Current campaign"))+"  ·  "+tr("端口 ","Port ")+s.port).colspan(2).row();
            if(!addresses.isEmpty()){
                t.add(tr("局域网地址","LAN addresses")).colspan(2).padTop(12f).row();
                t.add("[lightgray]"+addresses).width(456).wrap().center().colspan(2).row();
            }
            t.add(tr("[lightgray]好友在「加入游戏」输入房主地址和端口。","[lightgray]Friends can enter the address and port in Join Game."))
                .width(456).wrap().center().colspan(2).padBottom(12f).row();
            option(t,dialog,"save",tr("立即保存","Save now"),war?"/war save":"/campsave");
            option(t,dialog,"ops",tr("玩家与权限","Players and roles"),"/campops");t.row();
            option(t,dialog,"sectors",war?tr("对战设置","PvP settings"):tr("并行区块","Sectors"),war?"/war":"/multi");
            option(t,dialog,"config",tr("战役设置","Settings"),"/campsettings");t.row();
            t.button(tr("保存并关闭房间","Save and close room"),Icon.exit,()->ui.showConfirm(
                tr("所有玩家将断开连接，是否继续？","Disconnect all players and close the room?"),()->{
                    if(s!=room||!net.client())return;
                    dialog.hide();ui.paused.hide();netClient.disconnectQuietly();logic.reset();
                })).size(458,52).colspan(2).padTop(12f).name("mmcps-stop");
        }).grow();
        dialog.addCloseButton();dialog.show();
    }
    private void option(Table t,BaseDialog d,String id,String label,String command){
        t.button(label,()->{
            d.hide();ui.paused.hide();
            if(room!=null&&net.client())Call.sendChatMessage(command);
        }).size(225,48).name("mmcps-room-"+id);
    }
    private void show(){
        if(room!=null){ui.showInfo(tr("正在启动或保存房间，请稍候。","Room is starting or saving. Please wait."));return;}
        if(!state.isMenu()||net.active()){
            ui.showInfo(tr("当前战役请用暂停菜单的「创建联机游戏」。独立存档和 PvP 请从主菜单开启。",
                "Use Host Game from the campaign pause menu. Open separate slots and PvP from the main menu."));return;
        }
        if(ui.host.isShown())ui.host.hide();
        settings=new BaseDialog(tr("主持战役 / PvP","Host campaign / PvP"));
        settings.name="mmcps-rooms";
        number=Math.max(1,Math.min(3,Core.settings.getInt("mmcps-slot",1)));
        settings.cont.pane(t->{
            t.defaults().pad(4f);
            t.table(fields->{
                fields.add(tr("昵称","Name")).padRight(10f);
                name=fields.field(Core.settings.getString("name",""),v->{}).width(192).maxTextLength(40).name("mmcps-name").get();
                fields.add(tr("端口","Port")).padLeft(14f).padRight(10f);
                portField=fields.field(String.valueOf(Core.settings.getInt("mmcps-port",Core.settings.getInt("port",6567))),v->{})
                    .width(104).maxTextLength(5).name("mmcps-port").get();
            }).colspan(2).row();
            t.table(slots->{
                for(int i=1;i<=3;i++){
                    final int n=i;
                    slots.button(tr("存档 ","Slot ")+i,()->number=n).size(152,44).pad(3f)
                        .disabled(b->number==n).name("mmcps-slot-"+i);
                }
            }).colspan(2).row();
            t.add(tr("[lightgray]合作与对战分别存档，不影响单人战役。","[lightgray]Each slot keeps co-op and PvP separate from single-player.")).colspan(2).row();
            t.add(tr("[accent]共享战役","[accent]Shared campaign")).colspan(2).padTop(12f).row();
            t.button(tr("继续上次战役","Continue campaign"),Icon.play,()->launch("continue")).size(466,50).colspan(2).name("mmcps-continue").row();
            action(t,"serpulo","赛普罗","Serpulo");action(t,"erekir","埃里克尔","Erekir");t.row();
            t.add(tr("[accent]赛普罗全球 PvP","[accent]Serpulo planetary PvP")).colspan(2).padTop(12f).row();
            action(t,"duel","新建双队战役","New duel");action(t,"siege","新建攻防战役","New siege");t.row();
            t.button(tr("恢复上次对战","Resume last match"),()->launch("resume")).size(466,48).colspan(2).name("mmcps-resume").row();
            t.add(tr("[lightgray]好友需使用相同版本和内容模组。房主退出时自动存档。","[lightgray]Match game and content mods. Leaving saves and closes the room."))
                .width(468).wrap().center().colspan(2).padTop(10);
        }).grow();
        settings.addCloseButton();
        settings.show();
    }
    private void action(Table table,String key,String zh,String en){
        table.button(tr(zh,en),()->launch(key)).size(229,48).name("mmcps-"+key);
    }
    private void launch(String mode){
        if(room!=null||net.active()||!state.isMenu())return;
        int port=Strings.parseInt(portField.getText(),-1);
        String nick=name.getText().trim();
        if(nick.isEmpty()){ui.showInfo("@noname");return;}
        if(port<1||port>65535){ui.showInfo(tr("端口范围为 1–65535。","Use a port from 1 to 65535."));return;}
        if(mods.requiresReload()){ui.showInfo(tr("请先重启游戏以应用模组变更。","Restart the game to apply mod changes."));return;}
        Runnable start=()->{
            if(room!=null||net.active()||!state.isMenu())return;
            try{
                Session session=new Session(number,port,mode,nick);
                player.name=nick;Core.settings.put("name",nick);
                Core.settings.put("mmcps-port",port);Core.settings.put("mmcps-slot",number);
                settings.hide();
                startRoom(session);
            }catch(Throwable ex){room=null;ui.showException(ex);}
        };
        if((mode.equals("duel")||mode.equals("siege"))&&dataDirectory.child("mmcps-host/room-"+number+"/campaign-pvp").exists()){
            ui.showConfirm(tr("新建对战","New match"),tr("新对战将成为此存档下次恢复的对局，旧文件仍会保留。","Resume will open the new match. Previous files remain on disk."),start);
        }else start.run();
    }
    private void startRoom(Session session){
        progress=new BaseDialog("MMCPS Host");
        progress.cont.add(session.linked==null?tr("正在加载房间…","Loading room…"):
            tr("正在加载当前战役…","Loading current campaign…")).pad(18f);
        progress.buttons.button("@cancel",()->{session.stop.set(true);progress.hide();}).size(190,54).name("mmcps-cancel");
        progress.hidden(()->{if(!session.joining)session.stop.set(true);});
        room=session;progress.show();session.thread.start();
    }
    private void complete(Session s){
        if(s.linked==null)return;
        try{
            if(s.joined&&s.failure==null&&!closing&&(!state.isMenu()||net.active()))
                throw new IllegalStateException("当前已进入其他游戏，保留联机副本 / Another game is active");
            s.linked.finish(s.joined,s.failure==null);
            if(s.joined&&s.failure!=null)s.failure+="\n"+s.linked.run;
        }catch(Throwable ex){
            Log.err(ex);
            s.failure=ex+"\n"+s.linked.run;
            try{s.linked.close();}catch(Exception ignored){}
        }
    }
    private void poll(){
        Session s=room;if(s==null||closing)return;
        if(s.finished){
            if(s.linked!=null&&s.joined&&net.client()&&!s.stop.get()&&state.rules.tags.containsKey("coop-tech-160")){
                netClient.disconnectQuietly();logic.reset();
            }
            room=null;
            complete(s);
            if(progress.isShown())progress.hide();
            if(s.failure==null&&s.joined)ui.showInfoToast(s.linked==null?tr("房间已关闭","Room closed"):tr("已保存到当前战役","Campaign updated"),3f);
            if(s.failure!=null)ui.showErrorMessage(coopclock.Words.ui(s.failure));
            return;
        }
        if(s.stop.get())return;
        if(s.ready&&!s.joining){
            if(net.active()||(s.linked==null?!state.isMenu():!state.isCampaign()||state.getSector()!=s.linked.origin)){
                s.stop.set(true);return;
            }
            s.joining=true;progress.hide();s.started=Time.millis();
            if(s.linked!=null){
                ui.paused.hide();
                logic.reset();
            }
            ui.join.connect("127.0.0.1",s.port);
        }
        if(s.joining){
            if(net.client()&&state.isGame())s.joined=true;
            long elapsed=Time.timeSinceMillis(s.started);
            if(s.joined&&!net.client()||!s.joined&&(elapsed>90000||elapsed>2000&&!net.active()&&!netClient.isConnecting())){
                s.stop.set(true);
                if(s.joined&&s.linked!=null&&state.isMenu()){
                    progress=new BaseDialog("MMCPS Host");
                    progress.cont.add(tr("正在写回当前战役…","Saving this campaign…")).pad(18f);
                    progress.show();
                }
            }
        }
    }
    private void shutdown(){
        closing=true;
        if(room!=null){
            room.stop.set(true);
            try{room.thread.join(30000);if(room.finished)complete(room);}catch(InterruptedException ex){Thread.currentThread().interrupt();}
        }
    }
}
