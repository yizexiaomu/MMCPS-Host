package coopcampaign;

import arc.files.Fi;
import arc.util.Log;
import mindustry.ctype.ContentType;
import mindustry.gen.EntityMapping;
import mindustry.io.*;
import mindustry.mod.Mods;
import mindustry.type.Sector;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static mindustry.Vars.*;

/** Read-only inspection. Never loads a world, applies patches, changes the content mapper or runs chunk handlers. */
public final class SaveCheck {
    public enum Kind { OK, MISSING_MOD, CONTENT, MISSING_FILE, INFO, CORRUPT, VERSION, WRONG_SECTOR, IO, MIRROR }
    public final Kind kind;
    public final String message;

    private SaveCheck(Kind kind,String message){this.kind=kind;this.message=message;}
    public static final class Failure extends IOException{
        public Failure(Sector s,SaveCheck issue){super("#"+s.id+" · "+issue.message);}
    }
    public boolean blocked(){return kind!=Kind.OK;}
    public static final SaveCheck missing=new SaveCheck(Kind.MISSING_FILE,"区块文件缺失，请找回对应的 .msav 文件。");
    public static final SaveCheck info=new SaveCheck(Kind.INFO,"区块信息缺失，请检查与地图配套的 settings.bin 备份。");
    private static final SaveCheck badInfo=new SaveCheck(Kind.INFO,"区块信息无法解析，请检查配套设置和模组版本。");
    static SaveCheck withInfo(Fi file,Sector s){
        SaveCheck check=inspect(file,s);
        if(check.blocked())return check;
        String key=mmcpshost.CampaignValues.info(s);
        if(!arc.Core.settings.has(key))return info;
        if(arc.Core.settings.getJson(key,mindustry.game.SectorInfo.class,()->null)==null)return badInfo;
        return check;
    }
    static final SaveCheck mirror=new SaveCheck(Kind.MIRROR,"区块与存档镜像校验失败，请检查备份和文件权限。");
    private static final SaveCheck corrupt=new SaveCheck(Kind.CORRUPT,"区块存档损坏或不完整，已保护原档。请检查备份。");
    private static final SaveCheck io=new SaveCheck(Kind.IO,"无法读取区块文件，请检查文件权限和磁盘。");
    private static final SaveCheck wrong=new SaveCheck(Kind.WRONG_SECTOR,"地图与区块编号不符，请核对存档。");
    private static final SaveCheck clean=new SaveCheck(Kind.OK,"");
    private static String safe(String id){
        String value=id.replaceAll("[\\p{Cntrl}\\[\\]]","?");
        return value.length()>72?value.substring(0,69)+"...":value;
    }
    private static String list(Collection<String> names){
        StringJoiner result=new StringJoiner(", ");int i=0;
        for(String name:names){if(i++==3){result.add("…");break;}result.add(safe(name));}
        return result.toString();
    }
    public static SaveCheck inspect(Fi file,Sector expected){
        Path path=file.file().toPath();
        try(InputStream disk=Files.newInputStream(path);
            DataInputStream in=new DataInputStream(new BufferedInputStream(new InflaterInputStream(new BufferedInputStream(disk)),32768))){
            if(in.readInt()!=0x4d534156)return corrupt;
            int version=in.readInt();
            SaveVersion codec=SaveIO.getSaveWriter(version);
            if(version<1)return corrupt;
            if(codec==null||version>13)return new SaveCheck(Kind.VERSION,"不支持此存档格式，请检查游戏版本。 v"+version);
            return new Scan().read(in,codec,version,expected);
        }catch(NoSuchFileException e){return missing;}
        catch(EOFException|ZipException|UTFDataFormatException|InvalidObjectException e){
            Log.warn("MMCPS | invalid save @ · @",file.name(),e);return corrupt;
        }catch(IOException|SecurityException e){
            Log.warn("MMCPS | save I/O @ · @",file.name(),e);return io;
        }catch(RuntimeException e){
            Log.warn("MMCPS | unreadable save metadata @ · @",file.name(),e);return corrupt;
        }
    }

    /** A bounded region prevents one malformed length from consuming another section or allocating the declared size. */
    private static final class Limit extends FilterInputStream{
        int remaining;
        Limit(DataInputStream in)throws IOException{super(in);remaining=in.readInt();check(remaining>=0);}
        public int read()throws IOException{
            if(remaining==0)return -1;
            int b=in.read();if(b<0)throw new EOFException();remaining--;return b;
        }
        public int read(byte[] b,int off,int len)throws IOException{
            if(remaining==0)return -1;
            int n=in.read(b,off,Math.min(remaining,len));if(n<0)throw new EOFException();remaining-=n;return n;
        }
        public long skip(long n)throws IOException{long count=in.skip(Math.min(n,remaining));remaining-=count;return count;}
        public int available(){return remaining;}
    }
    private static void check(boolean ok)throws InvalidObjectException{if(!ok)throw new InvalidObjectException("Invalid MSAV region");}
    private static final class Region extends DataInputStream{
        Region(DataInputStream in)throws IOException{super(new Limit(in));}
        void end()throws IOException{check(available()==0);}
        void skipExact(int n)throws IOException{check(n>=0&&n<=available()&&skipBytes(n)==n);}
        void drain()throws IOException{skipExact(available());}
    }
    // The protected registry is the same one the game's save reader uses to resolve custom chunks.
    private abstract static class Chunks extends SaveVersion{
        Chunks(){super(0);}
        static boolean knows(String name){return customChunks.containsKey(name);}
    }
    private static final class Scan{
        final Set<String> absent=new LinkedHashSet<>(),unresolved=new LinkedHashSet<>(),providers=new LinkedHashSet<>();
        int blockCount;
        void unresolved(String type,String name){
            if(unresolved.size()<4)unresolved.add(type+"/"+safe(name));
            String provider=null;
            for(String id:absent)if((provider==null||id.length()>provider.length())&&
                (name.equals(id)||name.startsWith(id+"-")||name.startsWith(id+":")))provider=id;
            if(provider!=null)providers.add(provider);
        }
        SaveCheck read(DataInputStream in,SaveVersion codec,int version,Sector expected)throws IOException{
            Region meta=new Region(in);
            // getMeta consumes the region length itself. Supply a bounded copy of just this small header.
            int length=meta.available();
            check(length>0&&length<=16777216);
            byte[] header=new byte[length+4];
            header[0]=(byte)(length>>>24);header[1]=(byte)(length>>>16);header[2]=(byte)(length>>>8);header[3]=(byte)length;
            meta.readFully(header,4,length);
            DataInputStream data=new DataInputStream(new ByteArrayInputStream(header));
            SaveMeta tags=codec.getMeta(data);
            check(data.available()==0&&tags.rules!=null);
            if(tags.mods!=null)for(String item:tags.mods){
                if(item==null||item.isEmpty())continue;
                int i=item.lastIndexOf(':');
                String id=i<0?item:item.substring(0,i);
                Mods.LoadedMod installed=mods.locateMod(id);
                if(installed==null||!installed.enabled())absent.add(id);
            }
            if(version>=12)new Region(in).drain();
            registry(new Region(in));
            if(version==11)new Region(in).drain();
            Region map=new Region(in);
            if(version>=7)tiles(map,version);else map.drain();
            Region entities=new Region(in);
            if(version>=6){
                int count=entities.readShort();check(count>=0&&count<=256);
                for(int i=0;i<count;i++){
                    int id=entities.readShort();check(id>=0&&id<EntityMapping.idMap.length);
                    String name=entities.readUTF();
                    if(EntityMapping.map(name)==null)unresolved("entity",name);
                }
                check(entities.available()>=8);
            }
            entities.drain();
            if(version>=8)new Region(in).drain();
            if(version>=7){
                Region custom=new Region(in);
                int count=custom.readInt();check(count>=0&&count<=custom.available()/6);
                for(int i=0;i<count;i++){
                    String name=custom.readUTF();
                    if(!Chunks.knows(name))unresolved("chunk",name);
                    custom.skipExact(custom.readInt());
                }
                custom.end();
            }
            check(in.read()==-1); // Also consume the compression trailer and verify the checksum.
            if(!unresolved.isEmpty()){
                String names=list(unresolved);
                if(!absent.isEmpty())return new SaveCheck(Kind.MISSING_MOD,
                    (providers.isEmpty()?"缺少模组，旧存档记录为 ":"缺少模组 ")+list(providers.isEmpty()?absent:providers)+
                    "\n无法解析的内容 "+names+"\n请启用兼容版本后重新开房。");
                return new SaveCheck(Kind.CONTENT,"模组或游戏内容不兼容 "+names+"\n请核对内容版本后重新开房。");
            }
            if(expected!=null&&tags.rules.sector!=expected)return wrong;
            return absent.isEmpty()?clean:new SaveCheck(Kind.OK,"旧模组未启用，内容映射完整，允许加载 "+list(absent));
        }
        void registry(Region r)throws IOException{
            int groups=r.readUnsignedByte();
            EnumSet<ContentType> seen=EnumSet.noneOf(ContentType.class);
            for(int i=0;i<groups;i++){
                int ord=r.readUnsignedByte();check(ord<ContentType.all.length);
                ContentType type=ContentType.all[ord];check(seen.add(type));
                int count=r.readShort();check(count>=0);
                if(type==ContentType.block)blockCount=count;
                for(int j=0;j<count;j++){
                    String name=r.readUTF();
                    String mapped=type==ContentType.block?SaveFileReader.mapFallback(name):name;
                    // Never substitute ID zero for unknown content. Inventories, plans and scripts can refer
                    // to entries that are not visible as a tile on this particular map.
                    if(content.getByName(type,mapped)==null)unresolved(type.name(),name);
                }
            }
            check(blockCount>0);r.end();
        }
        void tiles(Region map,int version)throws IOException{
            long cells=(long)map.readUnsignedShort()*map.readUnsignedShort();
            check(cells>0&&cells<=Integer.MAX_VALUE);
            for(long left=cells;left>0;){
                check(map.readUnsignedShort()<blockCount&&map.readUnsignedShort()<blockCount);
                left-=1+map.readUnsignedByte();check(left>=0);
            }
            for(long left=cells;left>0;){
                check(map.readUnsignedShort()<blockCount);
                int flags=map.readUnsignedByte();
                boolean building=(flags&1)!=0,legacy=version<10&&(flags&2)!=0,extra=(flags&4)!=0;
                if(extra)map.skipExact(7);
                if(building){
                    if(map.readBoolean()){
                        int len=version>=10?map.readInt():map.readUnsignedShort();
                        check(len>0);map.skipExact(len);
                    }
                }else if(legacy)map.readByte();
                else if(!extra)left-=map.readUnsignedByte();
                left--;check(left>=0);
            }
            map.end();
        }
    }
}
