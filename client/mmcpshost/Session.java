package mmcpshost;

import arc.util.Log;
import mindustry.Vars;
import mindustry.mod.Mods;
import java.io.*;
import java.net.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import static mindustry.Vars.*;

/** Only immutable launch data, a cancellation flag and a ready callback cross engine boundaries. */
final class Session implements Runnable {
    final AtomicBoolean stop=new AtomicBoolean();
    final Thread thread=new Thread(this,"MMCPS-Host");
    final File folder;
    final int port,slot;
    NativeCampaign linked;
    Object[] bridge;
    final String mode,title;
    final URL library,engine;
    final Set<String> ids=new HashSet<>(), required=new TreeSet<>();
    final ArrayList<File> sources=new ArrayList<>();
    volatile boolean ready,finished;
    volatile String failure;
    boolean joining,joined;
    long started;

    Session(int number,int port,String mode,String name)throws Exception{
        this.slot=number;this.port=port;this.mode=mode;title="MMCPS · "+name;
        folder=dataDirectory.child("mmcps-host").child(mode.equals("current")?"current":"room-"+number).file().getCanonicalFile();
        library=mods.locateMod("mmcps-host").file.file().toURI().toURL();
        engine=Vars.class.getProtectionDomain().getCodeSource().getLocation();
        java.lang.reflect.Method method=mindustry.core.NetClient.class.getDeclaredMethod("getUsid",String.class);
        method.setAccessible(true);
        // Arc has used both the bare IP and Java's socket address as its identity key.
        for(String address:new String[]{"127.0.0.1","127.0.0.1:"+port})
            ids.add((String)method.invoke(netClient,address));
        for(Mods.LoadedMod m:mods.list())if(m.enabled()&&!m.meta.hidden){
            sources.add(m.file.file().getAbsoluteFile());
            required.add(m.name+":"+m.meta.version);
        }
        thread.setDaemon(true);
    }
    String addresses(){
        List<String> result=new ArrayList<>();
        try{
            for(NetworkInterface nic:Collections.list(NetworkInterface.getNetworkInterfaces())){
                if(!nic.isUp()||nic.isLoopback())continue;
                for(InetAddress ip:Collections.list(nic.getInetAddresses()))
                    if(ip instanceof Inet4Address&&ip.isSiteLocalAddress())result.add(ip.getHostAddress()+":"+port);
            }
        }catch(SocketException ignored){}
        return String.join("  ·  ",result);
    }
    @SuppressWarnings("unchecked")
    @Override public void run(){
        try{
            Path root=Files.createDirectories(folder.toPath());
            try(FileChannel lock=FileChannel.open(root.resolve("host.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
                FileLock held=lock.tryLock()){
                if(held==null)throw new IOException("房间存档正在使用中 / Room already in use");
                // Catch conflicts before starting a new match or committing a fresh campaign.
                try(ServerSocket tcp=new ServerSocket();DatagramSocket udp=new DatagramSocket(null)){
                    tcp.setReuseAddress(false);udp.setReuseAddress(false);
                    tcp.bind(new InetSocketAddress(port));udp.bind(new InetSocketAddress(port));
                }catch(IOException ex){throw new IOException("端口被占用或无法监听 / Port unavailable · "+port,ex);}
                if(linked!=null)linked.copyWorlds();
                ClassLoader previous=thread.getContextClassLoader();
                try(URLClassLoader loader=new URLClassLoader(new URL[]{library,engine},ClassLoader.getSystemClassLoader().getParent())){
                    if(stop.get())return;
                    thread.setContextClassLoader(loader);
                    Consumer<Object[]> runner=(Consumer<Object[]>)loader.loadClass("coopcampaign.HostedRoom").getConstructor().newInstance();
                    runner.accept(new Object[]{stop,(Runnable)()->ready=true,folder,sources.toArray(new File[0]),port,mode,ids,required,title,bridge});
                }finally{thread.setContextClassLoader(previous);}
            }
        }catch(Throwable t){
            Log.err(t);
            failure=t.getMessage()==null?t.toString():t.getMessage();
        }finally{finished=true;}
    }
}
