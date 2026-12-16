package arena.client;

import arena.model.Trainer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;

/** Only the standalone single-window client owns these settings. Never store
 * room codes, server addresses, local demo seats or temporary battle choices. */
record DesktopPreferences(String nickname, Trainer trainer, boolean muted) {
    static final String FILE="desktop.prefs";
    private static final DesktopPreferences DEFAULT=new DesktopPreferences("星旅人",Trainer.HILBERT,false);

    static boolean validName(String s){return s.matches("[\\p{L}\\p{N}_-]{1,8}");}
    byte[] encode(){
        return (nickname+"\t"+trainer.key+"\t"+muted).getBytes(StandardCharsets.UTF_8);
    }
    static DesktopPreferences parse(byte[] bytes)throws IOException {
        var fields=new String(bytes,StandardCharsets.UTF_8).split("\t",-1);
        if(fields.length==3 && validName(fields[0])){
            for(var t:Trainer.PLAYERS)if(t.key.equals(fields[1])){
                var pref=new DesktopPreferences(fields[0],t,Boolean.parseBoolean(fields[2]));
                if(Arrays.equals(bytes,pref.encode()))return pref;
            }
        }
        throw new IOException("独立对战设置无效");
    }
    static DesktopPreferences load()throws IOException {
        var file=TeamStore.directory().resolve(FILE);
        if(Files.notExists(file))return DEFAULT;
        if(Files.size(file)>128)throw new IOException("独立对战设置无效");
        return parse(Files.readAllBytes(file));
    }
    void save()throws IOException {
        var dir=Files.createDirectories(TeamStore.directory());
        SaveArchive.atomic(dir.resolve(FILE),encode());
    }
}
