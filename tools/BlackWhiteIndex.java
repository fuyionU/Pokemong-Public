import arena.model.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import static arena.model.Format.*;

/** 在根目录构建 JAR 后执行 java -cp build/StarIsles.jar tools/BlackWhiteIndex.java 同步离线规则页。 */
public class BlackWhiteIndex {
    static final List<Format> FORMATS=List.of(BW1_OU,BW_OU,GBU,BW_DOU,VGC11,VGC12,VGC13);
    static String code(Predicate<Format> test){
        StringBuilder bits=new StringBuilder();
        for(Format f:FORMATS)bits.append(test.test(f)?'1':'0');
        return bits.toString();
    }
    static String row(String kind,int id,String name,String key,String... flags){
        StringJoiner fields=new StringJoiner(",","[","]");
        for(String s:List.of(kind,""+id,name,key,String.join(" ",flags)))
            fields.add("\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("<","\\u003c")+"\"");
        return fields.toString();
    }
    public static void main(String[] args)throws Exception{
        var entries=new ArrayList<String>();
        for(var pet:Roster.ALL){
            int i=Roster.byKey(pet.art());
            var b=Loadout.defaults(i);
            var hidden=Profile.hiddenSlot(pet);
            if(pet.art().equals("arceus-mystery"))continue;
            entries.add(row("精灵",pet.dex(),pet.name(),pet.art(),code(f->f.bannedSpecies(i)),
                    code(f->!f.problem(b).isEmpty()),code(f->f.hiddenAllowed(pet)),
                    hidden==null?"-":Profile.abilityName(hidden.id()),hidden!=null&&hidden.maleOnly()?"1":"0"));
        }
        for(int i=1;i<=559;i++){
            int move=i;
            if(Roster.enabled(move))entries.add(row("招式",move,Roster.move(move).name(),"",code(f->f.bannedMove(move))));
        }
        for(int i=1;i<=164;i++){
            int ability=i;
            entries.add(row("特性",i,Profile.abilityName(i),"",code(f->f.bannedAbility(ability))));
        }
        for(var item:HeldItem.ALL)entries.add(row("道具",item.id(),item.name(),item.english(),code(f->f.bannedItem(item.id()))));
        Path path=Path.of("docs/battle/formats/black-white.html");
        String html=Files.readString(path);
        String marker="<script type=\"application/json\" id=\"data\">";
        int start=html.indexOf(marker)+marker.length(),end=html.indexOf("</script>",start);
        if(start<marker.length()||end<start)throw new IllegalArgumentException("未找到查禁表数据区");
        Files.writeString(path,html.substring(0,start)+"[\n"+String.join(",\n",entries)+"\n]"+html.substring(end));
        System.out.println("黑白规则库 "+FORMATS.size()+" 套，离线索引 "+entries.size()+" 条");
    }
}
