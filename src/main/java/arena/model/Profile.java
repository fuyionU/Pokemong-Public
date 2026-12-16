package arena.model;

import java.util.*;

/** 对战前的个人设定。对局中的交换和消耗不写回这里。 */
public record Profile(int gender,int friendship,int item,int alternate) {
    public Profile(int gender,int friendship,int item){this(gender,friendship,item,0);}
    // 旧存档的第四项保存特性编号，0 表示当前形态的第一普通特性。
    public int ability(Roster.Species pet){
        return alternate!=0&&(alternate==alternateFor(pet)||hidden(pet))?alternate:traits(pet).ability();
    }
    public boolean hidden(Roster.Species pet){return alternate!=0&&alternate==hiddenFor(pet);}
    public record Hidden(int id,boolean unreleased,boolean maleOnly){}
    private static final Map<String,Hidden> HIDDEN=new HashMap<>();
    private static final Map<Integer,String> HELP=new HashMap<>();
    public static Hidden hiddenSlot(Roster.Species pet){return HIDDEN.get(pet.art());}
    public static int hiddenFor(Roster.Species pet){
        var h=hiddenSlot(pet);
        return h==null?0:h.id;
    }
    public static String abilityHelp(int id){return HELP.getOrDefault(id,"该普通特性暂无额外对战说明。");}
    public Profile withAlternate(int id){return new Profile(gender,friendship,item,id);}
    public static int alternateFor(int dex){return SECOND.getOrDefault(dex,0);}
    public static int alternateFor(Roster.Species pet){return alternateFor(pet.dex());}
    private static final Map<Integer,Integer> SECOND=new HashMap<>();
    public record Traits(int weight,int ratio,int friendship,int ability){}
    private static final Map<Integer,Traits> TRAITS=new HashMap<>();
    private static final Map<String,Traits> FORMS=new HashMap<>();
    private static final String[] ABILITIES=new String[165];
    public static String abilityName(int id){return ABILITIES[id];}
    public static final List<HeldItem> CHOICES;
    static {
        ABILITIES[0]="特性失效";
        for(var f:Roster.rows("second-abilities"))SECOND.put(num(f[0]),num(f[1]));
        for(var f:Roster.rows("abilities"))ABILITIES[num(f[0])]=f[1];
        for(var f:Roster.rows("traits"))TRAITS.put(num(f[0]),new Traits(num(f[1]),num(f[2]),num(f[3]),num(f[4])));
        for(var f:Roster.rows("form-traits")){
            var base=traits(Roster.get(Roster.byKey(f[0])).dex());
            FORMS.put(f[0],new Traits(num(f[1]),base.ratio,base.friendship,num(f[2])));
        }
        for(var f:Roster.rows("unova-abilities"))ABILITIES[num(f[0])]=f[1];
        for(var f:Roster.rows("unova-traits")){
            var pet=Roster.get(Roster.byKey(f[0]));
            var t=new Traits(num(f[1]),num(f[2]),num(f[3]),num(f[4]));
            if(pet.isForm())FORMS.put(pet.art(),t);
            else {
                TRAITS.put(pet.dex(),t);
                if(num(f[5])!=0)SECOND.put(pet.dex(),num(f[5]));
            }
        }
        for(var f:Roster.rows("ability-help"))HELP.put(num(f[0]),f[1]);
        for(var f:Roster.rows("hidden-abilities")){
            var pet=Roster.get(Roster.byKey(f[0]));
            int id=num(f[1]);
            var h=new Hidden(id,f[2].equals("1"),f[3].equals("1"));
            if(!HELP.containsKey(id)||abilityName(id)==null||traits(pet).ability()==id||alternateFor(pet)==id
                    ||HIDDEN.putIfAbsent(pet.art(),h)!=null)throw new IllegalStateException("隐藏特性表有误 "+f[0]);
        }
        var items=new ArrayList<HeldItem>();
        items.add(HeldItem.NONE);
        items.addAll(HeldItem.ALL);
        CHOICES=List.copyOf(items);
    }
    private static int num(String s){return Integer.parseInt(s);}
    public static Traits traits(int dex){return TRAITS.get(dex);}
    public static Traits traits(Roster.Species pet){return FORMS.getOrDefault(pet.art(),traits(pet.dex()));}
    public static HeldItem held(int id){return HeldItem.get(id);}
    public static Profile defaults(int species){
        if(species<0||species>=Roster.ALL.size())throw new IllegalArgumentException("未知的精灵");
        int dex=Roster.get(species).dex();
        var t=traits(dex);
        return new Profile(t.ratio<0?0:t.ratio>4?2:1,t.friendship,0);
    }
    public void validate(int species){
        int ratio=traits(Roster.get(species).dex()).ratio;
        if(held(item).rewardOnly())throw new IllegalArgumentException("赛后纪念品不能用于报名");
        if(alternate!=0&&alternate!=alternateFor(Roster.get(species))&&!hidden(Roster.get(species)))
            throw new IllegalArgumentException("该精灵不能使用所选特性");
        if(friendship<0||friendship>255||
                !(gender==0&&ratio<0||gender==1&&ratio>=0&&ratio<8||gender==2&&ratio>0))
            throw new IllegalArgumentException("性别、亲密度或道具无效");
    }
    public String sex(){return gender==0?"无性别":gender==1?"雄性":"雌性";}
    String encode(){return gender+","+friendship+","+item+(alternate==0?"":","+alternate);}
    static Profile parse(String s){
        var a=s.split(",",-1);
        if(a.length!=3&&a.length!=4)throw new IllegalArgumentException("个人设定格式错误");
        return new Profile(num(a[0]),num(a[1]),num(a[2]),a.length==4?num(a[3]):0);
    }
}
