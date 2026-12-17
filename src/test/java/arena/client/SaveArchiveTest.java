package arena.client;

import arena.model.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class SaveArchiveTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static void reject(Path zip,String key,byte[] data)throws Exception{
        try(var out=new ZipOutputStream(Files.newOutputStream(zip))){
            out.putNextEntry(new ZipEntry("journey.json"));out.write("{}".getBytes());out.closeEntry();
            out.putNextEntry(new ZipEntry(key));out.write(data);out.closeEntry();
        }
        try{SaveArchive.unpack(zip);throw new AssertionError("unexpected import "+key);}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        var root=Files.createTempDirectory("pokemong-test-");
        try{
            var folder=Files.createDirectories(root.resolve("旧 存档"));
            System.setProperty("starisles.saves",folder.toString());
            Path profile=root.resolve("journey.json"), zip=root.resolve("迁移.zip");
            Files.writeString(profile,"old profile");
            var a=folder.resolve("41.team");
            Files.writeString(a,"infernape:7,183,370,332");
            var original=Files.readString(a);
            var prefs=new DesktopPreferences("星星",Trainer.BIANCA,true);prefs.save();
            var team=new TeamStore("斗子");
            team.toggle(Roster.byDex(25));team.write();
            var builders=ExampleTeams.forSeat(Format.BW_OU,0);
            var alternate=TeamStore.collected("斗子",Loadout.encodeParty(builders),new Forms().encode());
            alternate.saveAs(1,false);
            try{team.saveAs(1,false);throw new AssertionError("覆盖未确认");}
            catch(FileAlreadyExistsException expected){}
            check(team.open(1).encode().equals(alternate.encode()));
            check(new TeamStore("斗也").open(1)==null);
            Files.writeString(folder.resolve("local.txt"),"unchanged");
            SaveArchive.pack(profile,zip,true);
            check(Files.readString(a).equals(original) && Files.exists(folder.resolve("41"+TeamStore.CURRENT)));
            var contents=SaveArchive.unpack(zip);
            check(contents.teams().size()==4 && new String(contents.profile()).equals("old profile"));
            Path target=Files.createDirectories(root.resolve("新电脑"));
            System.setProperty("starisles.saves",target.toString());
            var b=new TeamStore("B");
            b.toggle(Roster.byDex(196));b.write();
            var old=new TeamStore("A");
            old.toggle(Roster.byDex(6));old.write();
            var local=target.resolve("41"+TeamStore.CURRENT);
            byte[] before=Files.readAllBytes(local);
            var backup=root.resolve("导入前.zip");
            var normalized=root.resolve("normalized");
            Files.writeString(normalized,"new profile");
            try{SaveArchive.install(contents,profile,normalized,zip);throw new AssertionError();}
            catch(FileAlreadyExistsException expected){}
            check(Arrays.equals(before,Files.readAllBytes(local)));
            SaveArchive.install(contents,profile,normalized,backup);
            var imported=new TeamStore("A");imported.read();
            check(imported.encode().equals(original));
            var unchanged=new TeamStore("B");unchanged.read();check(b.encode().equals(unchanged.encode()));
            var trainer=new TeamStore("斗子");trainer.read();check(trainer.encode().equals(team.encode()));
            var slot=trainer.open(1);
            check(slot.name.equals("斗子")&&slot.slot==1&&slot.command().equals(alternate.command()));
            slot.toggle(slot.at(0));slot.write();
            check(trainer.open(1).size()==5&&trainer.open(0).encode().equals(team.encode()));
            trainer.saveAs(1,true);check(trainer.open(1).size()==1);
            trainer.removeSlot(1);check(trainer.open(1)==null);
            System.out.println("PASS 多队位隔离、确认覆盖、队伍独立编辑和备份恢复");
            check(Files.readString(profile).equals("new profile"));
            check(DesktopPreferences.load().equals(prefs));
            check(Arrays.equals(SaveArchive.unpack(backup).teams().get("41"+TeamStore.CURRENT),before));
            check(new String(SaveArchive.unpack(backup).profile()).equals("old profile"));
            var bad=root.resolve("bad.zip");
            reject(bad,"teams/../41.team",before);
            reject(bad,"teams/00.team",before);
            reject(bad,"teams/desktop.prefs",before);
            reject(bad,"teams/41"+TeamStore.CURRENT,"bad team".getBytes());
            reject(bad,"other.txt",before);
            reject(bad,"teams/41.team",new byte[524289]);
            check(Files.readString(a).equals(original));
            System.out.println("PASS 自动迁移、备份、跨目录导入、保留其他昵称、拒绝损坏或越界的文件");
        }finally{
            try(var paths=Files.walk(root)){
                for(var file:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(file);
            }
        }
    }
}
