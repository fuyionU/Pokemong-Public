package arena.model;

import java.time.LocalDateTime;
import java.util.*;
import java.util.random.RandomGenerator;
import static arena.model.Roster.*;

/** 形态键只描述外观。仓库按全国编号保存当前个体，另存决定形态的事件与遭遇记录。 */
public final class Forms {
    public static final Set<Integer> VARIABLE=Set.of(201,351,386,412,413,421,422,423,479,487,492,493);
    public static final int ORB=112;
    public static final String LETTERS="ABCDEFGHIJKLMNOPQRSTUVWXYZ!?";
    public static final String FRIEND="FRIEND";
    private static final String SIDE="ABCGHJKLMOPQSTUVWXYZ";
    private static final int ALPHABET=(1<<26)-1;

    public enum Appliance {
        NONE("脱离电器","rotom",0), OVEN("微波炉","rotom-heat",315),
        WASHER("洗衣机","rotom-wash",56), FRIDGE("冰箱","rotom-frost",59),
        FAN("电风扇","rotom-fan",403), MOWER("割草机","rotom-mow",437);
        public final String label,key;
        public final int move;
        Appliance(String label,String key,int move){this.label=label;this.key=key;this.move=move;}
    }
    public enum Meteor {
        MIDDLE("中间坑","deoxys"), UPPER("最上方","deoxys-speed"),
        RIGHT("下方坑右上","deoxys-attack"), LEFT("下方坑左下","deoxys-defense");
        public final String label,key;
        Meteor(String label,String key){this.label=label;this.key=key;}
    }
    public enum Cloak {
        PLANT("草木",""), SANDY("砂土","-sandy"), TRASH("垃圾","-trash");
        public final String label,suffix;
        Cloak(String label,String suffix){this.label=label;this.suffix=suffix;}
    }
    public enum Terrain {
        GRASS,FOREST,SNOW,ICE,WATER,MARSH,PLAIN,SAND,MOUNTAIN,CAVE,DISTORTION_WORLD,BUILDING,BRIDGE,LEAGUE;
        public Cloak cloak(){
            return switch(this){
                case PLAIN,SAND,MOUNTAIN,CAVE,DISTORTION_WORLD -> Cloak.SANDY;
                case BUILDING,BRIDGE,LEAGUE -> Cloak.TRASH;
                default -> Cloak.PLANT;
            };
        }
    }
    public enum Encounter { GRASS_212, GRASS_213, GRASS_205, GRASS_218, SURF_212, SURF_213, SURF_224, PASTORIA, SURF_218, CANALAVE }
    public enum Visit { SECRET_KEY, CLEARED, ROOM, FATEFUL, FLOWER }
    private final EnumSet<Visit> visits=EnumSet.noneOf(Visit.class);
    private Appliance appliance=Appliance.NONE;
    private Meteor meteor=Meteor.MIDDLE;
    private Terrain terrain=Terrain.GRASS;
    private Cloak evolved=Cloak.PLANT;
    private boolean eastShell,eastGastro;
    private int seen=1,letter; // A 是本项目已有的初始个体
    private long flowerDay=Long.MIN_VALUE;

    private static void require(boolean ok,String why){if(!ok)throw new IllegalArgumentException(why);}
    public boolean visited(Visit visit){return visits.contains(visit);}
    public Appliance appliance(){return appliance;}
    public Meteor meteor(){return meteor;}
    public Cloak cloak(){return terrain.cloak();}
    public boolean seen(int i){return i>=0&&i<28&&(seen&(1<<i))!=0;}
    public int lettersSeen(){return Integer.bitCount(seen&ALPHABET);}
    public boolean sky(){return flowerDay!=Long.MIN_VALUE;}
    public static boolean daylight(LocalDateTime now){return now.getHour()>=4&&now.getHour()<20;}
    public boolean landIfExpired(LocalDateTime now){
        if(!sky()||daylight(now)&&flowerDay==now.toLocalDate().toEpochDay())return false;
        land();
        return true;
    }
    public void land(){flowerDay=Long.MIN_VALUE;}
    public void visit(Visit visit,boolean inParty){
        switch(visit){
            case ROOM -> require(inParty&&visited(Visit.SECRET_KEY)&&visited(Visit.CLEARED),"需携带洛托姆、取得秘密钥匙并清空银河大厦");
            case FLOWER -> require(inParty&&visited(Visit.FATEFUL),"请带命中注定相遇的谢米前往花苑镇");
            default -> {}
        }
        visits.add(visit);
    }
    public void useFlower(boolean inParty,int hp,boolean frozen,LocalDateTime now){
        require(!sky()&&inParty&&hp>0&&!frozen&&daylight(now)&&visited(Visit.FLOWER)&&visited(Visit.FATEFUL),
                "需在白天对队中健康、命中注定相遇的陆上谢米使用葛拉西蒂亚花");
        flowerDay=now.toLocalDate().toEpochDay();
    }
    public void investigate(Appliance next,boolean inParty){
        require(inParty&&visited(Visit.ROOM),"请先带洛托姆进入隐藏房间");
        require(next==Appliance.NONE||appliance==Appliance.NONE,"请先让洛托姆脱离当前电器");
        appliance=next;
    }
    public void investigate(Meteor next,boolean inParty){
        require(inParty,"请先让代欧奇希斯加入同行队伍");
        meteor=next;
    }
    public void afterBattle(Terrain where,boolean participated,boolean localTrainerBattle){
        if(participated&&localTrainerBattle)terrain=where;
    }
    public void evolveBurmy(Loadout parent,int level){
        require(parent.species()==species(412,0)&&parent.profile().gender()==2&&level>=20,"需雌性结草儿达到 20 级");
        evolved=cloak();
    }
    public void encounter(Encounter location){
        switch(location){
            case GRASS_212,GRASS_213 -> eastShell=true;
            case GRASS_205,GRASS_218 -> eastShell=false;
            case SURF_212,SURF_213,SURF_224,PASTORIA -> eastGastro=true;
            case SURF_218,CANALAVE -> eastGastro=false;
        }
    }
    public void evolveShellos(int level){
        require(level>=30,"无壳海兔需达到 30 级");
        eastGastro=eastShell;
    }
    /** 2–7 为主路线，0 为岔路，8 为由隧道进入的上层。 */
    public char explore(int room,RandomGenerator random){
        char c;
        if(room>=2&&room<=7)c=FRIEND.charAt(room-2);
        else if(room==0)c=SIDE.charAt(random.nextInt(SIDE.length()));
        else{
            require(room==8&&lettersSeen()==26,"见过 26 种字母后才能通过遗迹迷隧道");
            c=random.nextBoolean()?'!':'?';
        }
        letter=LETTERS.indexOf(c);
        seen|=1<<letter;
        return c;
    }
    public void selectUnown(int i){
        require(seen(i),"还没有遇见这个未知图腾");
        letter=i;
    }
    public static boolean plate(int item){return item>=298&&item<=313;}
    public static int heldSpecies(int dex,int item){
        if(dex==487&&item==ORB)return byKey("giratina-origin");
        if(dex==493&&plate(item)){
            var type=HeldItem.get(item).boost();
            for(var p:ALL)if(p.dex()==493&&p.element()==type)return byKey(p.art());
            throw new IllegalStateException("石板缺少对应形态");
        }
        return byDex(dex);
    }
    public int species(int dex,int item){
        return switch(dex){
            case 201 -> switch(letter){
                case 0 -> byDex(201);
                case 26 -> byKey("unown-exc");
                case 27 -> byKey("unown-que");
                default -> byKey("unown-"+(char)('a'+letter));
            };
            case 386 -> byKey(meteor.key);
            case 412 -> byKey("burmy"+cloak().suffix);
            case 413 -> byKey("wormadam"+evolved.suffix);
            case 422 -> eastShell?byKey("shellos-east-sea"):byDex(422);
            case 423 -> eastGastro?byKey("gastrodon-east-sea"):byDex(423);
            case 479 -> byKey(appliance.key);
            case 492 -> sky()?byKey("shaymin-sky"):byDex(492);
            default -> heldSpecies(dex,item);
        };
    }
    public static Loadout equipped(Loadout build){
        int dex=get(build.species()).dex();
        require(build.itemId()!=ORB||dex==487,"只有骑拉帝纳可以携带白金宝珠");
        return dex==487||dex==493?change(build,heldSpecies(dex,build.itemId())):build;
    }
    /** 保留相容招式的槽位。洛托姆进入电器时自动学会专属招式，脱离时忘记。 */
    public static Loadout change(Loadout before,int to){
        require(get(to).dex()==get(before.species()).dex(),"形态与图鉴号不符");
        if(before.species()==to)return before;
        var moves=new ArrayList<>(before.ids());
        if(get(to).dex()==479&&get(to).isForm()){
            int special=get(to).moves().get(0).id();
            if(!moves.contains(special))moves.set(0,special);
        }
        var defaults=get(to).moves().stream().map(Move::id).toList();
        for(int i=0;i<moves.size();i++)if(!pool(to).containsKey(moves.get(i)))
            moves.set(i,defaults.stream().filter(id->!moves.contains(id)).findFirst().orElseThrow());
        return new Loadout(to,moves,before.training(),before.profile());
    }
    /** 服务端从事件记录、道具和当前时间重算。无记录的旧 TEAM 只能提交基础配置。 */
    public Loadout validate(Loadout build,LocalDateTime now){
        var pet=get(build.species());
        int expected=species(pet.dex(),build.itemId());
        if(pet.dex()==492&&sky())require(daylight(now)&&flowerDay==now.toLocalDate().toEpochDay(),"谢米已到还原时间");
        if(pet.dex()==479&&appliance!=Appliance.NONE)
            require(build.ids().contains(appliance.move),"缺少对应电器的专属招式");
        require(build.species()==expected||!pet.isForm()&&(pet.dex()==487||pet.dex()==493),"尚未满足该形态的触发条件");
        return equipped(build);
    }

    // 保存原因而非可直接指定的形态编号。枚举使用稳定名称，未知值拒绝载入。
    public String encode(){
        var flags=String.join(".",visits.stream().map(Enum::name).toList());
        return String.join(",",flags,appliance.name(),meteor.name(),terrain.name(),evolved.name(),
                eastShell?"E":"W",eastGastro?"E":"W",""+seen,""+letter,""+flowerDay);
    }
    public static Forms decode(String data){
        var f=new Forms();
        String[] a=data.split(",",-1);
        require(a.length==10,"形态记录不完整");
        if(!a[0].isEmpty())for(String flag:a[0].split("\\.",-1))f.visit(Visit.valueOf(flag),true);
        f.investigate(Meteor.valueOf(a[2]),true);
        if(!a[1].equals("NONE"))f.investigate(Appliance.valueOf(a[1]),true);
        f.terrain=Terrain.valueOf(a[3]);f.evolved=Cloak.valueOf(a[4]);
        f.eastShell=a[5].equals("E");f.eastGastro=a[6].equals("E");
        f.seen=Integer.parseInt(a[7]);
        require(f.seen(0)&&f.seen>>>28==0&&(f.seen<=ALPHABET||f.lettersSeen()==26),"未知图腾遭遇记录不合法");
        f.selectUnown(Integer.parseInt(a[8]));
        f.flowerDay=Long.parseLong(a[9]);
        require(!f.sky()||f.visited(Visit.FLOWER),"缺少葛拉西蒂亚花");
        require(data.equals(f.encode()),"形态记录格式错误");
        return f;
    }
}
