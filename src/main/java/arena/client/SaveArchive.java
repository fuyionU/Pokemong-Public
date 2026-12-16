package arena.client;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;

import static java.nio.file.StandardCopyOption.*;

/** Portable saves. Only the game reads the JSON. Team validation uses the same
 * decoder as the editor, with a private directory for all intermediate files. */
public final class SaveArchive {
    private static final String PROFILE="journey.json";
    private static final Pattern TEAM=Pattern.compile("([0-9a-f]{2,128})(?:\\.platinum|\\.v2|\\.v2-557|\\.v2\\.1-557|\\.v2\\.2-forms)?\\.team");
    private static final int LIMIT=16*1024*1024, ENTRY=512*1024, COUNT=2048;
    private static final HexFormat HEX=HexFormat.of();

    private static void require(boolean ok) throws IOException {
        if(!ok)throw new IOException("存档内容或大小无效");
    }
    private static String key(String filename) throws IOException {
        var match=TEAM.matcher(filename);
        require(match.matches());
        String id=match.group(1);
        require(id.length()%2==0);
        String nickname=new String(HEX.parseHex(id),StandardCharsets.UTF_8);
        require(!nickname.isBlank() && nickname.chars().noneMatch(Character::isISOControl)
                && HEX.formatHex(nickname.getBytes(StandardCharsets.UTF_8)).equals(id));
        return id;
    }
    private static byte[] read(Path file) throws IOException {
        require(Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) && Files.size(file)<=ENTRY);
        try(var in=Files.newInputStream(file)){
            var bytes=in.readNBytes(ENTRY+1);
            require(bytes.length<=ENTRY);
            return bytes;
        }
    }
    static void atomic(Path file,byte[] data) throws IOException {
        Path temp=Files.createTempFile(file.getParent(),".save-",".tmp");
        try{
            Files.write(temp,data);
            try{Files.move(temp,file,ATOMIC_MOVE,REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,file,REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
    private static Map<String,byte[]> teams(Path folder) throws IOException {
        var result=new TreeMap<String,byte[]>();
        if(Files.notExists(folder))return result;
        int total=0;
        try(var paths=Files.newDirectoryStream(folder,"*.team")){
            for(var p:paths){
                String name=p.getFileName().toString();
                if(!TEAM.matcher(name).matches())continue;
                key(name);
                var data=read(p);
                total+=data.length;
                require(total<=LIMIT-2*ENTRY && result.size()<COUNT-1);
                result.put(name,data);
            }
        }
        return result;
    }
    // Decode only the newest generation for each trainer, leaving older
    // originals intact. Obsolete copies must never mask a newer team.
    private static Map<String,byte[]> validated(Map<String,byte[]> files,boolean legacyOnly) throws IOException {
        var result=new TreeMap<String,byte[]>();
        if(files.isEmpty())return result;
        var dir=Files.createTempDirectory("pokemong-import-");
        try{
            var ids=new TreeSet<String>();
            for(var entry:files.entrySet()){
                if(entry.getKey().equals(DesktopPreferences.FILE)){
                    if(!legacyOnly)result.put(DesktopPreferences.FILE,DesktopPreferences.parse(entry.getValue()).encode());
                    continue;
                }
                ids.add(key(entry.getKey()));
                Files.write(dir.resolve(entry.getKey()),entry.getValue(),StandardOpenOption.CREATE_NEW);
            }
            for(String id:ids){
                String filename=id+TeamStore.CURRENT;
                if(legacyOnly && files.containsKey(filename))continue;
                var store=new TeamStore(new String(HEX.parseHex(id),StandardCharsets.UTF_8),dir);
                store.read();
                if(!files.containsKey(filename))store.write();
                result.put(filename,read(dir.resolve(filename)));
            }
            return result;
        }finally{
            try(var paths=Files.newDirectoryStream(dir)){
                for(var p:paths)Files.delete(p);
            }
            Files.delete(dir);
        }
    }
    private static void add(ZipOutputStream zip,String path,byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(bytes);
        zip.closeEntry();
    }
    static void pack(Path profile,Path dest,boolean migrate) throws IOException {
        Path folder=TeamStore.directory();
        require(dest.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"));
        var data=read(profile);
        var files=teams(folder);
        var prefs=folder.resolve(DesktopPreferences.FILE);
        if(Files.exists(prefs))files.put(DesktopPreferences.FILE,read(prefs));
        Files.createDirectories(dest.getParent());
        var temp=Files.createTempFile(dest.getParent(),".export-",".tmp");
        try{
            try(var zip=new ZipOutputStream(Files.newOutputStream(temp))){
                add(zip,PROFILE,data);
                for(var e:files.entrySet())add(zip,"teams/"+e.getKey(),e.getValue());
            }
            // Never replace an existing archive, including an earlier backup.
            Files.move(temp,dest);
        }finally{Files.deleteIfExists(temp);}
        if(migrate){
            for(var e:validated(files,true).entrySet()){
                Path target=folder.resolve(e.getKey());
                if(Files.exists(target))continue;
                var copy=Files.createTempFile(folder,".migrate-",".tmp");
                try{
                    Files.write(copy,e.getValue());
                    Files.move(copy,target);
                }finally{Files.deleteIfExists(copy);}
            }
        }
    }
    record Contents(byte[] profile, Map<String,byte[]> teams){}
    static Contents unpack(Path source) throws IOException {
        require(Files.size(source)<=LIMIT+1024*1024);
        byte[] profile=null;
        int total=0;
        var files=new TreeMap<String,byte[]>();
        try(var zip=new ZipFile(source.toFile())){
            require(zip.size()<=COUNT+1);
            for(var it=zip.entries();it.hasMoreElements();){
                var e=it.nextElement();
                String name=e.getName();
                require(!e.isDirectory() && e.getSize()>0 && e.getSize()<=ENTRY);
                byte[] bytes;
                try(var in=zip.getInputStream(e)){bytes=in.readNBytes(ENTRY+1);}
                var crc=new CRC32();crc.update(bytes);
                total+=bytes.length;
                require(bytes.length==e.getSize() && total<=LIMIT && crc.getValue()==e.getCrc());
                if(name.equals(PROFILE)){
                    require(profile==null);
                    profile=bytes;
                }else{
                    require(name.startsWith("teams/"));
                    String filename=name.substring(6);
                    if(!filename.equals(DesktopPreferences.FILE))key(filename);
                    require(files.put(filename,bytes)==null);
                }
            }
        }
        require(profile!=null);
        return new Contents(profile,validated(files,false));
    }
    static void install(Contents archive,Path profile,Path normalized,Path backup) throws IOException {
        var data=read(normalized);
        var folder=TeamStore.directory();
        Files.createDirectories(folder);
        var previous=new LinkedHashMap<Path,byte[]>();
        for(String name:archive.teams.keySet()){
            Path file=folder.resolve(name);
            previous.put(file,Files.notExists(file)?null:read(file));
        }
        pack(profile,backup,false);
        var changed=new ArrayList<Path>();
        try{
            for(var entry:archive.teams.entrySet()){
                var file=folder.resolve(entry.getKey());
                atomic(file,entry.getValue());
                changed.add(file);
            }
            atomic(profile,data);
        }catch(IOException failure){
            for(Path file:changed){
                try{
                    if(previous.get(file)==null)Files.deleteIfExists(file);
                    else atomic(file,previous.get(file));
                }catch(IOException ex){failure.addSuppressed(ex);}
            }
            throw failure;
        }
    }
    // Match the exact bytes previewed in the title menu, including the teams.
    private static String digest(Path source)throws IOException,NoSuchAlgorithmException{
        require(Files.size(source)<=LIMIT+1024*1024);
        var hash=MessageDigest.getInstance("SHA-256");
        try(var stream=new DigestInputStream(Files.newInputStream(source),hash)){
            stream.transferTo(OutputStream.nullOutputStream());
        }
        return HEX.formatHex(hash.digest());
    }
    public static void main(String[] args){
        try{
            var source=Path.of(args[1]).toAbsolutePath();
            var dest=Path.of(args[2]).toAbsolutePath();
            switch(args[0]){
                case "pack","migrate" -> pack(source,dest,args[0].equals("migrate"));
                case "inspect" -> {
                    var archive=unpack(source);
                    atomic(dest,archive.profile);
                    System.out.println("TEAMS "+archive.teams.keySet().stream().filter(k->k.endsWith(".team")).count());
                }
                case "install" -> {
                    require(digest(source).equals(args[3]));
                    var archive=unpack(source);
                    require(digest(source).equals(args[3]));
                    install(archive,dest,Path.of(args[4]),Path.of(args[5]));
                }
                default -> throw new IOException("未知操作");
            }
        }catch(Exception ex){
            System.err.println(ex);
            System.exit(1);
        }
    }
}
