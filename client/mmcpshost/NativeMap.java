package mmcpshost;

import arc.files.Fi;
import arc.struct.StringMap;
import arc.util.serialization.*;
import mindustry.io.*;
import mindustry.type.Sector;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Convert only the metadata region. All world, entity and custom chunks stay byte-for-byte intact. */
final class NativeMap {
    private static final String[] channels={"coop-tech-160","coop-atlas-160","coop-pad-1","coop-panel",
        "coop-clock-160","coop-multi","coop-atlas-planets"};
    static String hash(Path path)throws IOException{
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=Files.newInputStream(path)){
                byte[] b=new byte[65536];
                for(int n;(n=in.read(b))>0;)digest.update(b,0,n);
            }
            return Base64.getEncoder().encodeToString(digest.digest());
        }catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    static void replace(Path from,Path to)throws IOException{
        try{Files.move(from,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        catch(AtomicMoveNotSupportedException ex){Files.move(from,to,StandardCopyOption.REPLACE_EXISTING);}
    }
    static void install(Path src,Path to)throws IOException{
        Path tmp=Files.createTempFile(to.getParent(),"mmcps-backup-",".tmp");
        try{
            Files.copy(src,tmp,StandardCopyOption.REPLACE_EXISTING);
            try(java.nio.channels.FileChannel ch=java.nio.channels.FileChannel.open(tmp,StandardOpenOption.WRITE)){ch.force(true);}
            replace(tmp,to);
        }finally{Files.deleteIfExists(tmp);}
    }
    static void stage(Path from,Path to,Sector expected)throws IOException{
        try(DataInputStream in=new DataInputStream(new InflaterInputStream(new BufferedInputStream(Files.newInputStream(from))));
            DataOutputStream out=new DataOutputStream(new DeflaterOutputStream(new BufferedOutputStream(Files.newOutputStream(to))))){
            if(in.readInt()!=0x4d534156)throw new IOException("Bad map header");
            int version=in.readInt(),length=in.readInt();
            SaveVersion codec=SaveIO.getSaveWriter(version);
            if(codec==null||length<=0||length>16777216)throw new IOException("Unexpected map metadata");
            byte[] header=new byte[length];in.readFully(header);
            DataInputStream meta=new DataInputStream(new ByteArrayInputStream(header));
            StringMap tags=codec.readStringMap(meta);
            if(meta.available()!=0)throw new IOException("Unsupported metadata extension");
            JsonValue rules=new JsonReader().parse(tags.get("rules"));
            JsonValue flags=rules.get("tags");
            if(flags!=null)for(String channel:channels)flags.remove(channel);
            rules.remove("researched");
            tags.put("rules",rules.toJson(JsonWriter.OutputType.json));
            if(expected.save!=null&&expected.save.meta!=null){
                StringMap before=expected.save.meta.tags;
                for(String k:new String[]{"playtime","viewpos","controlGroups","controlledType","playerteam"})
                    if(before.containsKey(k))tags.put(k,before.get(k));
            }
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            codec.writeStringMap(new DataOutputStream(data),tags);
            out.writeInt(0x4d534156);out.writeInt(version);out.writeInt(data.size());data.writeTo(out);
            byte[] buffer=new byte[65536];
            for(int n;(n=in.read(buffer))>0;)out.write(buffer,0,n);
        }
        SaveMeta result=SaveIO.getMeta(new Fi(to.toFile()));
        if(result.rules.sector!=expected)throw new IOException("Sector mismatch: "+from.getFileName());
        for(String channel:channels)if(result.rules.tags.containsKey(channel))throw new IOException("Room marker retained: "+channel);
    }
}
