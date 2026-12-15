package arena.model;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/** 存档、联机和能力预览共用的训练配置。六项努力值按能力栏顺序存储。 */
public record Training(int natureId, List<Integer> evs) {
    public static final int TOTAL=510, LIMIT=252;

    public enum Stat {
        HP("HP"), ATTACK("物攻"), DEFENSE("物防"), SPECIAL("特攻"), RESIST("特防"), SPEED("速度");
        public final String label;
        Stat(String label){this.label=label;}
        static Stat fromLabel(String label){
            if(label.equals("—"))return null;
            for(Stat stat:values())if(stat!=HP&&stat.label.equals(label))return stat;
            throw new IllegalArgumentException("未知的性格修正项 "+label);
        }
        int neutral(Roster.Species pet){
            return switch(this){
                case HP -> pet.hp();
                case ATTACK -> pet.attack();
                case DEFENSE -> pet.defense();
                case SPECIAL -> pet.specialAttack();
                case RESIST -> pet.specialDefense();
                case SPEED -> pet.speed();
            };
        }
    }

    public record Nature(int id,String name,Stat up,Stat down,String likes,String dislikes){
        public int percent(Stat stat){return stat==up?110:stat==down?90:100;}
    }
    public static final List<Nature> NATURES=loadNatures();
    public static final Training DEFAULT=new Training(1,List.of(0,0,0,0,0,0));

    private static List<Nature> loadNatures(){
        var result=new ArrayList<Nature>();
        try(var in=Training.class.getResourceAsStream("/natures.csv")){
            if(in==null)throw new IllegalStateException("缺少性格表");
            var reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8));
            reader.readLine();
            for(String line;(line=reader.readLine())!=null;){
                String[] f=line.split(",",-1);
                int id=Integer.parseInt(f[0]);
                Stat up=Stat.fromLabel(f[3]),down=Stat.fromLabel(f[4]);
                if(id!=result.size()+1||(up==null)!=(down==null)||up!=null&&up==down)
                    throw new IllegalStateException("性格表有误 "+id);
                result.add(new Nature(id,f[2],up,down,f[5],f[6]));
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
        if(result.size()!=25)throw new IllegalStateException("性格表不完整");
        return List.copyOf(result);
    }

    public Training {
        if(natureId<1||natureId>NATURES.size())throw new IllegalArgumentException("未知性格");
        evs=List.copyOf(evs);
        if(evs.size()!=Stat.values().length)throw new IllegalArgumentException("需要六项努力值");
        int total=0;
        for(int ev:evs){
            if(ev<0||ev>LIMIT)throw new IllegalArgumentException("单项努力值范围为 0–"+LIMIT);
            total+=ev;
        }
        if(total>TOTAL)throw new IllegalArgumentException("努力值总和不能超过 "+TOTAL);
    }
    public Nature nature(){return NATURES.get(natureId-1);}
    public int ev(Stat stat){return evs.get(stat.ordinal());}
    public int used(){return evs.stream().mapToInt(Integer::intValue).sum();}
    public int available(Stat stat){return Math.min(LIMIT,ev(stat)+TOTAL-used());}
    public Training withNature(int id){return new Training(id,evs);}
    public Training withEv(Stat stat,int amount){
        var next=new ArrayList<>(evs);
        next.set(stat.ordinal(),amount);
        return new Training(natureId,next);
    }
    // 图鉴数值已含 Lv.50、个体值 31、零努力值的基础部分。
    // 先加 floor((31 + floor(EV/4)) / 2) - floor(31/2)，最后应用性格并向下取整。
    public int value(Roster.Species pet,Stat stat){
        int bonus=(31+ev(stat)/4)/2-31/2;
        return (stat.neutral(pet)+bonus)*nature().percent(stat)/100;
    }
    String encode(){
        return natureId+":"+evs.stream().map(String::valueOf).collect(Collectors.joining(","));
    }
}
