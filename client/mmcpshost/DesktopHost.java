package mmcpshost;

import arc.*;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.gen.Icon;
import mindustry.gen.Call;
import mindustry.ui.dialogs.BaseDialog;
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
            ui.host.cont.row();
            ui.host.cont.button(tr("如何主持战役 / PvP","How to host campaign / PvP"),Icon.planet,this::show)
                .width(382f).height(58f).colspan(3).padTop(8f).name("mmcps-launch");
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
    private void manage(){
        Session s=room;
        if(s==null||!net.client())return;
        BaseDialog dialog=new BaseDialog(tr("房间管理","Manage room"));
        dialog.name="mmcps-room-controls";
        String addresses=s.addresses();
        boolean war=state.rules.tags.containsKey("coop-war");
        dialog.cont.pane(t->{
            t.defaults().pad(4);
            t.add("[accent]"+tr("存档 ","Slot ")+s.slot+"  ·  "+tr("端口 ","Port ")+s.port).colspan(2).row();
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
            ui.showInfo(tr("请先保存当前游戏并返回主菜单，再点「主持战役 / PvP」。房间存档独立保管。",
                "Save and return to the main menu, then select Host campaign / PvP. Rooms have separate saves."));return;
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
                progress=new BaseDialog("MMCPS Host");
                progress.cont.add(tr("正在加载房间…","Loading room…")).pad(18f);
                progress.buttons.button("@cancel",()->{session.stop.set(true);progress.hide();}).size(190,54).name("mmcps-cancel");
                progress.hidden(()->{if(!session.joining)session.stop.set(true);});
                room=session;progress.show();session.thread.start();
            }catch(Throwable ex){room=null;ui.showException(ex);}
        };
        if((mode.equals("duel")||mode.equals("siege"))&&dataDirectory.child("mmcps-host/room-"+number+"/campaign-pvp").exists()){
            ui.showConfirm(tr("新建对战","New match"),tr("新对战将成为此存档下次恢复的对局，旧文件仍会保留。","Resume will open the new match. Previous files remain on disk."),start);
        }else start.run();
    }
    private void poll(){
        Session s=room;if(s==null||closing)return;
        if(s.finished){
            room=null;
            if(progress.isShown())progress.hide();
            if(s.failure==null&&s.joined)ui.showInfoToast(tr("房间已关闭","Room closed"),3f);
            if(s.failure!=null)ui.showErrorMessage(tr("主持失败或存档异常，请查看日志。","Room or save error. Check the log.")+"\n"+s.failure);
            return;
        }
        if(s.stop.get())return;
        if(s.ready&&!s.joining){
            if(net.active()||!state.isMenu()){s.stop.set(true);return;}
            s.joining=true;progress.hide();s.started=Time.millis();
            ui.join.connect("127.0.0.1",s.port);
        }
        if(s.joining){
            if(net.client()&&state.isGame())s.joined=true;
            long elapsed=Time.timeSinceMillis(s.started);
            if(s.joined&&!net.client()||!s.joined&&(elapsed>90000||elapsed>2000&&!net.active()&&!netClient.isConnecting()))
                s.stop.set(true);
        }
    }
    private void shutdown(){
        closing=true;
        if(room!=null){
            room.stop.set(true);
            try{room.thread.join(30000);}catch(InterruptedException ex){Thread.currentThread().interrupt();}
        }
    }
}
