package arena.model;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 双端共用图鉴。只有服务端可以根据这些数据改变战局。 */
public final class Roster {
    private Roster() {}
    public static final int LIMIT = 6, DEX_COUNT = 649, PLATINUM_DEX = 493;
    private static final Set<Integer> CONTACT=new HashSet<>();
    static {for(String[] row:rows("contact"))CONTACT.add(Integer.parseInt(row[0]));}
    public static boolean contact(int id){
        return CONTACT.contains(id)||switch(id){
            case 480,484,488,490,492,498,507,509,512,514,525,528,529,530,531,532,533,534,535,537,541,543,544,550,557 -> true;
            default -> false;
        };
    }

    public enum Element {
        FIRE("火",0xff865d), WATER("水",0x63d9ff), LEAF("草",0xa6e779),
        NORMAL("一般",0xe8dfce), FIGHT("格斗",0xff9974), FLY("飞行",0xafcaff),
        POISON("毒",0xee98ff), GROUND("地面",0xf0bf88), ROCK("岩石",0xf2d881),
        BUG("虫",0xc6e95a), GHOST("幽灵",0xbba0ff), STEEL("钢",0xc0d4f9),
        ELECTRIC("电",0xffdc56), PSYCHIC("超能",0xff93c5), ICE("冰",0x98f5ff),
        DRAGON("龙",0xb4a1ff), DARK("恶",0xe1bead), MYSTERY("???",0x89ded4);
        public final String label;
        public final int rgb;
        Element(String label, int rgb) { this.label = label; this.rgb = rgb; }
        public int against(Element defense) { return CHART[ordinal()][defense.ordinal()]; }
        public int percent(Species target) {
            int[] row = CHART[ordinal()];
            int percent = row[target.element.ordinal()];
            return target.secondary == null ? percent : percent * row[target.secondary.ordinal()] / 100;
        }
    }
    public enum Effect { HIT, SWEEP, DRAIN, SELF, DEBUFF }
    public enum Category { PHYSICAL, SPECIAL, STATUS }
    public record Move(String name, Effect effect, int power, int priority, int uses, String help,
                       int id, Element type, Category category, int accuracy) {
        public boolean ally() { return effect == Effect.SELF; }
        public boolean area() { return effect == Effect.SWEEP || switch(id){case 39,43,45,81,230,298,377,445,464 -> true; default -> false;}; }
        /** 范围是否包含同伴席位，实际生效仍由服务端判定属性、特性和保护。 */
        public boolean includesPartner(Format format) {
            return switch(id){
                case 222,298,485 -> true;
                case 57,89,120,153,435,436,482,523,545 -> format!=Format.FREE;
                default -> false;
            };
        }
        public boolean randomOpponent() {
            return switch(id){case 37,80,165,200,253 -> true; default -> false;};
        }
        public boolean retaliates() {
            return switch(id){case 68,117,243,368 -> true; default -> false;};
        }
        public boolean canTarget(boolean sameSeat, boolean sameTeam) {
            // 范围、随机和反击招式仍用对手席位确认，实际受击者在行动时确定。
            if(category!=Category.STATUS)
                return !sameSeat&&(!sameTeam||!area()&&!randomOpponent()&&!retaliates());
            if(id==270)return sameTeam&&!sameSeat;
            if(id==470||id==471||id==493||id==494||id==495||id==505||id==516)return !sameSeat;
            if(id==272||id==285||id==380||id==388)return !sameSeat;
            if(id==367)return sameTeam;
            if(id==174)return sameSeat||!sameTeam;
            return ally() ? sameSeat : !sameTeam;
        }
    }
    /** 四代的一般皮肤连属性可变的招式也会转换。无属性招式始终保留。 */
    public static boolean normalizable(int id,boolean house){
        return switch(id){
            case 165,117,251 -> false;
            case 237,311,363,449,546 -> !house;
            default -> true;
        };
    }
    public static final Move STRUGGLE = new Move("挣扎", Effect.HIT, 50, 0, -1, "无属性攻击，反伤 ¼ HP",
            165,null,Category.PHYSICAL,0);
    public record Species(String art, String name, Element element, int hp, int speed, List<Move> moves,
                          int dex, Element secondary, int attack, int defense, int specialAttack, int specialDefense) {
        public String types() {
            return element.label + (secondary == null ? "" : "/" + secondary.label);
        }
        public boolean has(Element e) { return e != null && (element == e || secondary == e); }
        public boolean isForm(){return this!=get(byDex(dex));}
        public String shortName(){
            if(dex==201&&art.equals("unown"))return "未知图腾A";
            int open=name.indexOf('（');
            if(open<0)return name;
            String base=name.substring(0,open);
            String suffix=name.substring(open+1,name.length()-1).replace("形态","").replace("的样子","")
                    .replace("蓑衣","").replace("超能力","超能");
            if(dex==646)return suffix;
            if(dex==201)return base+suffix;
            if(dex==386)return base+"·"+suffix.substring(0,1);
            return base+"·"+suffix;
        }
        public boolean levitates(){return Profile.traits(this).ability()==26;}
    }
    private static final int[][] CHART = chart();
    private static final Map<Integer,Move> MOVES = new LinkedHashMap<>();
    private static final Map<Integer,Move> UNOVA = new HashMap<>();
    public static Move moveFor(int dex,int id){
        return dex>PLATINUM_DEX&&UNOVA.containsKey(id)?UNOVA.get(id):move(id);
    }
    private static final Set<Integer> NEW_MOVES = new HashSet<>();
    public static boolean added(int id){return NEW_MOVES.contains(id);}
    public static Move move(int id){return Objects.requireNonNull(MOVES.get(id));}
    public static boolean enabled(int id){return ENABLED.contains(id);}
    private static final Set<Integer> ENABLED = new HashSet<>();
    private static final Map<String,Integer> BY_KEY = new HashMap<>();
    private static final Map<Integer,Integer> BY_DEX = new HashMap<>();
    public static final List<Species> ALL = load();
    private static final Map<Integer,Map<Integer,Move>> UNAVAILABLE = new HashMap<>();
    private static final Map<Integer,Map<Integer,Move>> POOLS = pools();
    public static int byDex(int dex){return BY_DEX.getOrDefault(dex,-1);}
    public static int byKey(String art){return BY_KEY.getOrDefault(art,-1);}
    public static Map<Integer,Move> pool(int species){return POOLS.get(species);}
    public static Map<Integer,Move> unavailable(int species){return UNAVAILABLE.getOrDefault(species,Map.of());}
    private static Map<Integer,Map<Integer,Move>> pools(){
        var pools=new HashMap<Integer,Map<Integer,Move>>();
        for(String[] f:rows("learnsets")){
            int species=byKey(f[0]);
            if(species<0||pools.containsKey(species))throw new IllegalStateException("习得表形态错误 "+f[0]);
            var options=new LinkedHashMap<Integer,Move>();
            var locked=new LinkedHashMap<Integer,Move>();
            for(int j=1;j<f.length;j++){
                int id=Integer.parseInt(f[j]);
                var group=ENABLED.contains(id)?options:locked;
                if(id==165||group.put(id,moveFor(get(species).dex(),id))!=null)
                    throw new IllegalStateException("习得表招式错误 "+f[0]+" / "+id);
            }
            var added=new LinkedHashMap<Integer,Move>();
            for(int id:List.copyOf(options.keySet()))if(added(id))added.put(id,options.remove(id));
            options.putAll(added);
            var preset=get(species).moves();
            if(!options.values().containsAll(preset)||preset.size()!=Math.min(4,options.size())
                    ||new HashSet<>(preset).size()!=preset.size())throw new IllegalStateException("初始招式错误 "+f[0]);
            UNAVAILABLE.put(species,Collections.unmodifiableMap(locked));
            pools.put(species,Collections.unmodifiableMap(options));
        }
        if(pools.size()!=ALL.size())throw new IllegalStateException("缺少可学招式表");
        return Map.copyOf(pools);
    }

    static List<String[]> rows(String file) {
        try (var in = Roster.class.getResourceAsStream("/" + file + ".tsv")) {
            if (in == null) throw new IllegalStateException("缺少图鉴文件 " + file);
            return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines()
                    .filter(s -> !s.startsWith("#") && !s.isBlank()).map(s -> s.split("\t")).toList();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private static int[][] chart() {
        int size = Element.values().length;
        int[][] chart = new int[size][size];
        for (String[] f : rows("types")) {
            int[] row = chart[Element.valueOf(f[0]).ordinal()];
            Arrays.fill(row,100);
            for (int i=1;i<=3;i++) if (!f[i].equals("-"))
                for (String t : f[i].split(",")) row[Element.valueOf(t).ordinal()] = i==1?200:i==2?50:0;
        }
        return chart;
    }
    private static Move readMove(String[] f) {
        int id = Integer.parseInt(f[0]), power = Integer.parseInt(f[4]), accuracy = Integer.parseInt(f[6]);
        Element type = f[2].equals("MYSTERY")?null:Element.valueOf(f[2]);
        Category category = Category.valueOf(f[3]);
        if(f[8].equals("0"))
            return new Move(f[1],Effect.HIT,power,Integer.parseInt(f[7]),Integer.parseInt(f[5]),
                    (type==null?"???":type.label)+"  "+f[9],id,type,category,accuracy);
        ENABLED.add(id);
        if(f[10].equals("0"))NEW_MOVES.add(id);
        // 本作无个体值系统。按六项 31 计算觉醒力量。
        if(id==237){type=Element.DARK;power=70;}
        Effect effect = switch (id) {
            case 13,51,57,59,75,89,120,129,145,153,157,181,196,239,257,284,304,314,323,330,435,436 -> Effect.SWEEP;
            case 71,72,138,141,202,409 -> Effect.DRAIN;
            case 222,482,485,510,522,523,527,545,547,549,555 -> Effect.SWEEP;
            case 532 -> Effect.DRAIN;
            case 470,471,477,487,493,494,495,505,516 -> Effect.DEBUFF;
            case 18,28,46,48,50,73,102,108,109,134,148,166,169,170,171,174,180,186,191,193,
                 199,207,212,213,220,227,230,244,259,260,262,269,270,271,272,281,285,298,316,335,357,373,380,388,
                 375,377,382,384,385,390,391,415,432,445,446 -> Effect.DEBUFF;
            case 39,43,45,47,77,78,79,81,86,92,95,103,137,139,142,144,147,178,184,204,261,297,313,319,320,321,464 -> Effect.DEBUFF;
            default -> category == Category.STATUS ? Effect.SELF : Effect.HIT;
        };
        if(added(id)){
            String detail=id==100?"训练师对战中必定失败。仅野生战可逃走。":f[9];
            return new Move(f[1],effect,power,Integer.parseInt(f[7]),Integer.parseInt(f[5]),
                    (type==null?"???":type.label)+"  "+detail,id,type,category,accuracy);
        }
        String note = switch (id) {
            case 14 -> "自身攻击 +2";
            case 133 -> "自身特防 +2";
            case 39,43 -> "敌方防御 -1";
            case 45 -> "敌方攻击 -1";
            case 74 -> "自身特攻 +1";
            case 77,139 -> "使对手中毒";
            case 78,86,137 -> "使对手麻痹";
            case 47,79,95,142,147,320,464 -> "使对手睡眠";
            case 81 -> "敌方速度 -1";
            case 92 -> "使对手中剧毒";
            case 97,397 -> "自身速度 +2";
            case 103 -> "敌方防御 -2";
            case 106,110,111 -> "自身防御 +1";
            case 144 -> "临时复制对手，换下解除";
            case 150 -> "无战斗效果";
            case 173 -> "仅睡眠时可用";
            case 194 -> "被直接击倒时带走对手";
            case 156 -> "回满生命，睡眠两回合";
            case 178,184 -> "敌方速度 -2";
            case 182,197 -> "保护自己一回合";
            case 204,297 -> "敌方攻击 -2";
            case 105,135,208,234,235,236,303,355,456 -> "回复一半 HP";
            case 261 -> "使对手灼伤";
            case 215,312 -> "解除队伍异常";
            case 287 -> "解除自身异常";
            case 313,319 -> "敌方特防 -2";
            case 321 -> "敌方攻防 -1";
            case 322,455 -> "自身防御、特防 +1";
            case 96,159,336 -> "自身攻击 +1";
            case 339 -> "自身攻击、防御 +1";
            case 347 -> "自身特攻、特防 +1";
            case 49 -> "固定伤害 20";
            case 68 -> "返还两倍物理伤害";
            case 69,101 -> "固定伤害 50";
            case 82 -> "固定伤害 40";
            case 243 -> "返还两倍特殊伤害";
            case 284,323 -> "自身 HP 越高威力越大";
            case 360 -> "比对手越慢威力越大";
            case 378,462 -> "对手 HP 越高威力越大";
            case 175,179 -> "生命越低威力越大";
            case 283 -> "令对方 HP 降至与己相同";
            case 112,151,334 -> "自身防御 +2";
            case 349 -> "攻击、速度 +1";
            case 294,417 -> "自身特攻 +2";
            case 162 -> "对手当前 HP 减半";
            default -> (category==Category.SPECIAL?"特殊 ":"物理 ")+power+" · "+(accuracy==0?"必中":accuracy+"%");
        };
        return new Move(f[1],effect,power,Integer.parseInt(f[7]),Integer.parseInt(f[5]),
                type.label+"  "+note,id,type,category,accuracy);
    }
    private static List<Species> load() {
        var all = new ArrayList<Species>();
        for (String[] f : rows("moves")) {
            Move move = readMove(f);
            if(MOVES.put(move.id(),move)!=null)throw new IllegalArgumentException("重复招式 "+move.id());
        }
        for(String[] f:rows("unova-moves")){
            var m=readMove(f);
            if(UNOVA.put(m.id(),m)!=null)throw new IllegalArgumentException("重复合众招式 "+m.id());
            MOVES.putIfAbsent(m.id(),m);
        }
        for (String[] f : rows("roster")) {
            int dex=Integer.parseInt(f[0]);
            if (f.length<12 || f.length>15 || dex<=0 || dex>DEX_COUNT || BY_KEY.put(f[1],all.size())!=null)
                throw new IllegalArgumentException("图鉴列数、编号或图片键有误 " + dex);
            // 每个编号首次出现的是基础个体。合众条目排在原 557 个键之后，保留旧战斗索引。
            BY_DEX.putIfAbsent(dex,all.size());
            var set = new ArrayList<Move>();
            for (int i=11;i<f.length;i++) set.add(moveFor(dex,Integer.parseInt(f[i])));
            int[] stats = Arrays.stream(f,5,11).mapToInt(Integer::parseInt).toArray();
            // 表内已是 50 级、零努力值、无性格修正的能力值。
            all.add(new Species(f[1],f[2],Element.valueOf(f[3]),stats[0],stats[5],List.copyOf(set),
                    dex,f[4].equals("-")?null:Element.valueOf(f[4]),
                    stats[1],stats[2],stats[3],stats[4]));
        }
        if(all.size()!=732||BY_DEX.size()!=DEX_COUNT)throw new IllegalStateException("图鉴数量错误");
        return List.copyOf(all);
    }
    public static Species get(int index) { return ALL.get(index); }
    public static String seat(int i) { return (i % 2 == 0 ? "A" : "B") + (i / 2 + 1); }
}
