package mmcpshost;

import arc.Core;
import arc.files.Fi;
import arc.util.Log;
import coopcampaign.SaveCheck;
import mindustry.content.TechTree;
import mindustry.ctype.*;
import mindustry.game.Saves;
import mindustry.io.SaveIO;
import mindustry.type.*;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import static mindustry.Vars.*;
import static mmcpshost.NativeMap.*;

/** A linked room holds an exclusive lease until the desktop thread publishes or rejects its result. */
final class NativeCampaign implements AutoCloseable {
    final Sector origin;
    final Path root,run,worlds;
    final Set<String> keys;
    final Map<String,Object> seed,output=new LinkedHashMap<>();
    private final Map<String,Path> sources=new LinkedHashMap<>();
    private final Set<String> missingFiles=new LinkedHashSet<>();
    private final Map<String,String> hashes=new HashMap<>();
    private final Map<String,Sector> sectors=new LinkedHashMap<>();
    private final FileChannel lease;
    private static Path root(){return dataDirectory.child("mmcps-host/current").file().toPath().toAbsolutePath().normalize();}
    private static String name(Sector s){return s.planet.name+"-"+s.id+".msav";}
    private static Path file(Sector s)throws IOException{
        Path base=saveDirectory.file().toPath().toRealPath();
        Path path=(s.save==null?control.saves.getSectorFile(s):s.save.file).file().toPath().toAbsolutePath().normalize();
        if(!path.getParent().toRealPath().startsWith(base)||Files.isSymbolicLink(path)||!path.getFileName().toString().endsWith(".msav"))
            throw new IOException("Unexpected campaign path: "+path);
        return path;
    }
    private static FileChannel lock(Path root)throws IOException{
        Files.createDirectories(root);
        FileChannel channel=FileChannel.open(root.resolve("campaign.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
        try{
            if(channel.tryLock()==null)throw new IOException("战役正在使用中 / Campaign in use");
            return channel;
        }catch(Throwable ex){channel.close();throw ex;}
    }
    NativeCampaign(Sector origin)throws Exception{
        this.origin=origin;root=root();lease=lock(root);
        try{
            if(Files.exists(root.resolve("pending")))throw new IOException("请先重启游戏恢复战役 / Restart for campaign recovery");
            // Do not erase evidence of a missing provider by saving an already degraded world first.
            if(origin.save!=null||control.saves.getSectorFile(origin).exists()){
                SaveCheck original=SaveCheck.inspect(new Fi(file(origin).toFile()),origin);
                if(original.blocked())throw new SaveCheck.Failure(origin,original);
            }
            run=Files.createTempDirectory(root,"run-");
            worlds=Files.createDirectory(run.resolve("campaign"));
            // Use the normal desktop save pipeline to include even the last unsaved construction and research.
            control.saves.saveSector(origin);
            Core.settings.forceSave();
            keys=CampaignValues.keys();
            seed=CampaignValues.snapshot(keys);
            for(Planet p:content.planets()){
                if(!p.name.matches("[\\p{L}\\p{N}_+().-]+"))continue;
                for(Sector sector:p.sectors){
                    String key=name(sector);
                    sectors.put(key,sector);
                    // Vanilla silently drops unreadable slots from its list. Keep their files protected too.
                    if(sector.save==null&&!control.saves.getSectorFile(sector).exists()){
                        if(SaveIO.backupFileFor(control.saves.getSectorFile(sector)).exists())missingFiles.add(key);
                        continue;
                    }
                    Path f=file(sector);
                    if(!Files.isRegularFile(f)){
                        if(sector==origin)throw new SaveCheck.Failure(origin,SaveCheck.missing);
                        missingFiles.add(key);
                        continue;
                    }
                    if(sector==origin&&!seed.containsKey(CampaignValues.info(sector)))
                        throw new SaveCheck.Failure(origin,SaveCheck.info);
                    sources.put(key,f);
                }
            }
            if(!sources.containsKey(name(origin))||!origin.info.hasCore)throw new IOException("当前基地不可用 / No live campaign base");
        }catch(Throwable ex){close();throw ex;}
    }
    // The worker only sees immutable paths, never the desktop Sector objects.
    void copyWorlds()throws IOException{
        for(Map.Entry<String,Path> entry:sources.entrySet()){
            Path copy=worlds.resolve(entry.getKey());
            Files.copy(entry.getValue(),copy);
            hashes.put(entry.getKey(),hash(copy));
        }
    }
    Object[] bridge(){
        return new Object[]{origin.planet.name,String.valueOf(origin.id),worlds.toFile(),keys,seed,output,missingFiles};
    }
    @Override public void close()throws IOException{lease.close();}
    void finish(boolean joined,boolean success)throws Exception{
        try{
            if(!joined){
                removeTree(run);
            }else if(success){
                if(output.isEmpty())throw new IOException("未收到完整战役快照 / Missing final snapshot");
                publish();
            }
        }finally{close();}
    }
    private static void checkTarget(Path dest,String old)throws IOException{
        if(old==null?Files.exists(dest,LinkOption.NOFOLLOW_LINKS):
            !Files.isRegularFile(dest,LinkOption.NOFOLLOW_LINKS)||!old.equals(hash(dest)))
            throw new IOException("本地存档已更改，取消覆盖 / Save changed: "+dest.getFileName());
    }
    private void publish()throws Exception{
        Path before=Files.createDirectory(run.resolve("before")),after=Files.createDirectory(run.resolve("after"));
        Properties plan=new Properties();
        Map<String,Path> changes=new LinkedHashMap<>();
        // All validation and recompression precede the first change to a desktop map.
        try(DirectoryStream<Path> files=Files.newDirectoryStream(worlds,"*.msav")){
            for(Path f:files){
                String k=f.getFileName().toString();
                if(k.endsWith("-backup.msav"))continue;
                Sector sector=sectors.get(k);
                if(sector==null)throw new IOException("Unknown sector: "+k);
                String old=hashes.get(k);
                Path dest=file(sector);
                checkTarget(dest,old);
                if(old!=null&&old.equals(hash(f)))continue;
                if(!output.containsKey(CampaignValues.info(sector)))throw new IOException("Protected sector: "+k);
                if(old!=null){
                    Files.copy(dest,before.resolve(k));
                    checkTarget(before.resolve(k),old);
                }
                NativeMap.stage(f,after.resolve(k),sector);
                plan.setProperty(k,(old==null?"-":old)+" "+hash(after.resolve(k)));
                changes.put(k,dest);
            }
        }
        for(String k:sources.keySet())if(!Files.isRegularFile(worlds.resolve(k),LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Missing room sector: "+k);
        Map<String,Object> delta=new LinkedHashMap<>();
        for(String key:keys){
            Object v=output.get(key);
            if(v!=null&&!Objects.deepEquals(v,seed.get(key)))delta.put(key,v);
        }
        Set<String> touched=new LinkedHashSet<>(delta.keySet());
        String last=(String)output.get("coop-last-planet");
        if(last!=null){
            Object index=output.get(last+"-last-sector");
            Sector active=sectors.get(last+"-"+index+".msav");
            if(active!=null&&Files.isRegularFile(worlds.resolve(name(active)))){
                delta.put("lastplanet",last);
                delta.put("last-sector-save",active.save==null?control.saves.getSectorFile(active).nameWithoutExtension():active.save.getName());
                touched.add("lastplanet");touched.add("last-sector-save");
            }
        }
        for(String k:changes.keySet()){
            Sector sector=sectors.get(k);
            if(sector.save==null){
                String id=control.saves.getSectorFile(sector).nameWithoutExtension();
                delta.put("save-"+id+"-name",id);touched.add("save-"+id+"-name");
            }
        }
        writeValues(before.resolve("campaign.bin"),touched,CampaignValues.snapshot(touched));
        try(OutputStream out=Files.newOutputStream(before.resolve("maps.properties"))){plan.store(out,"MMCPS Host desktop sector rollback");}
        Path marker=root.resolve("pending");
        Path staged=Files.write(run.resolve("marker"),run.getFileName().toString().getBytes("UTF-8"));
        for(Map.Entry<String,Path> entry:changes.entrySet())checkTarget(entry.getValue(),hashes.get(entry.getKey()));
        replace(staged,marker);
        try{
            for(Map.Entry<String,Path> entry:changes.entrySet())install(after.resolve(entry.getKey()),entry.getValue());
            delta.forEach(Core.settings::put);
            refresh(changes.keySet(),sectors,touched);
            persist(touched);
            Files.delete(marker);
        }catch(Throwable failure){
            try{rollback(root);}catch(Throwable nested){failure.addSuppressed(nested);}
            throw failure;
        }
        Log.info("MMCPS Host | campaign synchronized · @ maps · @ keys",changes.size(),delta.size());
        // Only completed transactions can be pruned. Keep the latest two pre-host snapshots.
        try{
            Files.createFile(run.resolve("complete"));
            removeTree(after);removeTree(worlds);
            List<Path> completed=new ArrayList<>();
            try(DirectoryStream<Path> dirs=Files.newDirectoryStream(root,"run-*")){
                for(Path dir:dirs)if(dir.getFileName().toString().matches("run-[0-9]+")&&
                    Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)&&Files.isRegularFile(dir.resolve("complete"),LinkOption.NOFOLLOW_LINKS))completed.add(dir);
            }
            completed.sort(Comparator.comparingLong(p->p.resolve("complete").toFile().lastModified()));
            for(int i=0;i<completed.size()-2;i++)if(!completed.get(i).equals(run))removeTree(completed.get(i));
        }catch(IOException ex){Log.warn("MMCPS Host | cleanup deferred: @",ex);}
    }
    private static void removeTree(Path dir)throws IOException{
        Path base=root(),run=dir.getParent().equals(base)?dir:dir.getParent();
        if(!run.getParent().equals(base)||!run.getFileName().toString().matches("run-[0-9]+")||Files.isSymbolicLink(run)
            ||!dir.equals(run)&&!dir.equals(run.resolve("campaign"))&&!dir.equals(run.resolve("after")))
            throw new IOException("Unexpected temporary path");
        try(java.util.stream.Stream<Path> entries=Files.walk(dir)){
            for(Path p:(Iterable<Path>)entries.sorted(Comparator.reverseOrder())::iterator)Files.delete(p);
        }
    }
    static void recover()throws Exception{
        Path dir=root();
        if(Files.exists(dir.resolve("pending")))try(FileChannel held=lock(dir)){rollback(dir);}
    }
    private static void rollback(Path root)throws Exception{
        Path marker=root.resolve("pending");
        String id=new String(Files.readAllBytes(marker),"UTF-8");
        if(!id.matches("run-[0-9]+")||Files.isSymbolicLink(root.resolve(id)))throw new IOException("Invalid recovery marker");
        Path before=root.resolve(id).resolve("before");
        Properties plan=new Properties();
        try(InputStream in=Files.newInputStream(before.resolve("maps.properties"))){plan.load(in);}
        Map<String,Sector> sectors=new LinkedHashMap<>();
        for(Planet p:content.planets())for(Sector s:p.sectors)sectors.put(name(s),s);
        Set<String> allowed=CampaignValues.keys();
        allowed.add("lastplanet");allowed.add("last-sector-save");
        List<String> revert=new ArrayList<>();
        for(String name:plan.stringPropertyNames()){
            Sector s=sectors.get(name);
            if(s==null||!name.equals(Paths.get(name).getFileName().toString()))throw new IOException("Re-enable the original content mods for recovery");
            Path target=file(s);
            allowed.add("save-"+control.saves.getSectorFile(s).nameWithoutExtension()+"-name");
            String[] sums=plan.getProperty(name).split(" ");
            String current=Files.exists(target)?hash(target):"-";
            if(current.equals(sums[0]))continue;
            if(!current.equals(sums[1])||!sums[0].equals("-")&&!sums[0].equals(hash(before.resolve(name))))
                throw new IOException("Recovery conflict: "+name);
            revert.add(name);
        }
        Set<String> touched=new LinkedHashSet<>();
        Map<String,Object> prior=readValues(before.resolve("campaign.bin"),allowed,touched);
        for(String name:revert){
            Path target=file(sectors.get(name)),old=before.resolve(name);
            if(plan.getProperty(name).startsWith("- "))Files.delete(target);else install(old,target);
        }
        CampaignValues.seed(touched,prior);
        refresh(plan.stringPropertyNames(),sectors,touched);
        persist(touched);Files.delete(marker);
        Log.warn("MMCPS Host | rolled back interrupted campaign write");
    }
    private static void persist(Set<String> touched)throws IOException{
        // Arc can route write failures through its error handler instead of throwing.
        Core.settings.forceSave();
        arc.Settings disk=new arc.Settings();
        disk.loadValues(Core.settings.getSettingsFile());
        for(String k:touched)if(!Objects.deepEquals(Core.settings.get(k,null),disk.get(k,null)))
            throw new IOException("战役设置写入未完成 / Settings verification failed: "+k);
    }
    private static void refresh(Set<String> changed,Map<String,Sector> sectors,Set<String> touched)throws Exception{
        Saves saves=control.saves;
        for(String key:changed){
            Sector s=sectors.get(key);
            Path target=file(s);
            if(Files.exists(target)){
                if(s.save==null){s.save=saves.new SaveSlot(new Fi(target.toFile()));saves.getSaveSlots().add(s.save);}
                s.save.meta=SaveIO.getMeta(s.save.file);
            }else if(s.save!=null){saves.getSaveSlots().remove(s.save,true);s.save=null;}
        }
        for(Planet p:content.planets()){
            for(Sector s:p.sectors)if(s.save!=null||Core.settings.has(CampaignValues.info(s))||changed.contains(name(s)))s.loadInfo();
            for(String method:new String[]{"loadRules","loadStats"})try{Planet.class.getMethod(method).invoke(p);}catch(NoSuchMethodException old){}
            p.updateBaseCoverage();
        }
        for(arc.struct.Seq<Content> group:content.getContentMap())for(Content c:group)if(c instanceof UnlockableContent){
            UnlockableContent u=(UnlockableContent)c;
            String key=u.name+"-unlocked";
            if(!touched.contains(key))continue;
            if(Core.settings.getBool(key,false))u.quietUnlock();
            else{
                boolean existed=Core.settings.has(key);
                u.clearUnlock();
                if(!existed)Core.settings.remove(key);
            }
        }
        for(TechTree.TechNode n:TechTree.all)for(ItemStack paid:n.finishedRequirements)
            paid.amount=Core.settings.getInt("req-"+n.content.name+"-"+paid.item.name,0);
        java.lang.reflect.Method load=mindustry.game.Universe.class.getDeclaredMethod("load");load.setAccessible(true);load.invoke(universe);
        try{
            java.lang.reflect.Field field=Saves.class.getDeclaredField("lastSectorSave");field.setAccessible(true);
            String name=Core.settings.getString("last-sector-save","");
            field.set(saves,saves.getSaveSlots().find(slot->slot.isSector()&&slot.getName().equals(name)));
        }catch(NoSuchFieldException old){}
    }
    private static void writeValues(Path file,Set<String> keys,Map<String,Object> values)throws IOException{
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))){
            out.writeInt(keys.size());
            for(String k:keys){
                out.writeUTF(k);Object v=values.get(k);
                if(v==null)out.writeByte(0);
                else if(v instanceof Boolean){out.writeByte(1);out.writeBoolean((Boolean)v);}
                else if(v instanceof Integer){out.writeByte(2);out.writeInt((Integer)v);}
                else if(v instanceof byte[]||v instanceof String){
                    byte[] bytes=v instanceof String?((String)v).getBytes("UTF-8"):(byte[])v;
                    out.writeByte(v instanceof String?3:4);out.writeInt(bytes.length);out.write(bytes);
                }else throw new IOException("Unexpected campaign data: "+k);
            }
        }
    }
    private static Map<String,Object> readValues(Path file,Set<String> allowed,Set<String> keys)throws IOException{
        Map<String,Object> result=new LinkedHashMap<>();
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))){
            int n=in.readInt();if(n<0||n>allowed.size())throw new IOException("Invalid backup size");
            for(int i=0;i<n;i++){
                String k=in.readUTF();if(!allowed.contains(k)||!keys.add(k))throw new IOException("Unexpected backup key: "+k);
                int type=in.readUnsignedByte();
                if(type==0)continue;
                if(type==1)result.put(k,in.readBoolean());
                else if(type==2)result.put(k,in.readInt());
                else if(type==3||type==4){
                    int length=in.readInt();if(length<0||length>64000000)throw new IOException("Invalid backup length");
                    byte[] bytes=new byte[length];in.readFully(bytes);result.put(k,type==3?new String(bytes,"UTF-8"):bytes);
                }else throw new IOException("Invalid backup type");
            }
        }
        return result;
    }
}
