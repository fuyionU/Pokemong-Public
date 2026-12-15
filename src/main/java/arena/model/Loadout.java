package arena.model;

import java.util.*;
import java.util.stream.Collectors;

/** 仓库、存档和对战共用一份配招及训练配置。 */
public record Loadout(int species, List<Integer> ids, Training training,Profile profile) {
    public Loadout(int species,List<Integer> ids,Training training){this(species,ids,training,Profile.defaults(species));}
    public int itemId(){return profile.item();}
    public HeldItem item(){return HeldItem.get(itemId());}
    public Loadout equip(int item){return equip(new Profile(profile.gender(),profile.friendship(),item,profile.alternate()));}
    public Loadout equip(Profile next){return new Loadout(species,ids,training,next);}
    public Loadout(int species,List<Integer> ids){this(species,ids,Training.DEFAULT);}
    public Loadout {
        Objects.requireNonNull(training);
        if(species<0||species>=Roster.ALL.size())throw new IllegalArgumentException("未知的精灵");
        profile.validate(species);
        ids=List.copyOf(ids);
        int count=Math.min(4,Roster.pool(species).size());
        if(ids.size()!=count||new HashSet<>(ids).size()!=count)throw new IllegalArgumentException("须配置 "+count+" 个不同的招式");
        if(!Roster.pool(species).keySet().containsAll(ids))throw new IllegalArgumentException("该精灵不能学习这组招式");
    }
    public static Loadout defaults(int species){
        var pet=Roster.get(species);
        return new Loadout(species,pet.moves().stream().map(Roster.Move::id).toList());
    }
    public List<Roster.Move> moves(){return ids.stream().map(Roster.pool(species)::get).toList();}
    public int stat(Training.Stat stat){return training.value(Roster.get(species),stat);}
    public Loadout train(Training next){return new Loadout(species,ids,next,profile);}
    public Loadout put(int slot,int id){
        var next=new ArrayList<>(ids);
        int existing=next.indexOf(id);
        if(existing>=0) Collections.swap(next,slot,existing);
        else next.set(slot,id);
        return new Loadout(species,next,training,profile);
    }
    public String encode(){
        String token=Roster.get(species).art()+":"+ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        if(!profile.equals(Profile.defaults(species)))return token+":"+training.encode()+":"+profile.encode();
        return training.equals(Training.DEFAULT)?token:token+":"+training.encode();
    }
    private static List<Integer> numbers(String s){
        return Arrays.stream(s.split(",",-1)).map(Integer::valueOf).toList();
    }
    public static Loadout parse(String token){
        String[] parts=token.split(":",-1);
        Training training=switch(parts.length){
            case 2 -> Training.DEFAULT;
            case 4,5 -> new Training(Integer.parseInt(parts[2]),numbers(parts[3]));
            default -> throw new IllegalArgumentException("未知的精灵配置");
        };
        var build=new Loadout(Roster.byKey(parts[0]),numbers(parts[1]),training);
        return parts.length==5?build.equip(Profile.parse(parts[4])):build;
    }
    public static List<Loadout> party(String data){
        if(data.isEmpty())return List.of();
        String[] tokens=data.split(";",-1);
        if(tokens.length>Roster.LIMIT)throw new IllegalArgumentException("同行队伍最多 6 只");
        var result=Arrays.stream(tokens).map(Loadout::parse).toList();
        if(result.stream().map(Loadout::species).distinct().count()!=result.size())
            throw new IllegalArgumentException("同行队伍不能重复");
        return result;
    }
    public static String encodeParty(List<Loadout> party){
        return party.stream().map(Loadout::encode).collect(Collectors.joining(";"));
    }
}
