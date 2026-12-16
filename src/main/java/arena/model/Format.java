package arena.model;

import java.util.*;

/** 预设同时提供给编队提示和服务端。历史赛制保留第四世代范围，形态用独立键。 */
public enum Format {
    FREE("自由对战","1–6 只，自选地图天气",0,0,false,false,1),
    PLATINUM("66 白金复古","六只全出 · 不预览 · 限睡一只",6,6,false,false,2),
    UXIE("63 由克希杯","互看六只 · 选三只 · 禁多催",6,3,true,true,1),
    VGC("64 白金预览","双首发 · 共享后备 · 禁暗黑洞",6,4,true,true,2),
    PARTNERS("标准搭档","村规 · 每人三选二 · 个人后备",3,2,true,false,2),
    DPP("66 现行 OU","六只全出 · 禁催眠招 · 限冻一只",6,6,false,false,2),
    VGC09("64 VGC 2009","无预览 · 禁班基拉斯和洛托姆",6,4,false,true,2),
    VGC10("64 VGC 2010","无预览 · 限制级最多报四选二",6,4,false,true,2),
    FULL("全员双打","村规 · 每人三只全出 · 不预览",3,3,false,false,1),
    FLASH("闪电双打","村规 · 每人二选一 · 无后备",2,1,true,false,3);

    public final String title,summary;
    public final int register,pick,wins;
    public final boolean preview,uniqueItems;

    Format(String title,String summary,int register,int pick,boolean preview,boolean uniqueItems,int wins){
        this.title=title;this.summary=summary;this.register=register;this.pick=pick;
        this.preview=preview;this.uniqueItems=uniqueItems;this.wins=wins;
    }
    public boolean multi(){return this==PARTNERS||this==FULL||this==FLASH;}
    public boolean houseRules(){return this==FREE||multi();}
    public boolean vgc(){return this==VGC||this==VGC09||this==VGC10;}
    public boolean fits(int size){return this==FREE||size==(multi()?4:2);}
    public boolean select(){return register>pick;}
    public boolean sleepLimit(){return this==PLATINUM||this==UXIE;}
    public boolean selfKo(){return this==UXIE||vgc();}
    public String series(){return wins==1?"一局决胜":wins==2?"三局两胜":"五局三胜";}
    public String sizeLabel(){return multi()?"四人双打":vgc()?"双人双打":"双人单打";}
    public String roster(){return this==FREE?"1–6 只":register==pick?"带 "+register+" 只":register+" 选 "+pick;}
    public static Format parse(String text){
        try{return valueOf(text);}catch(IllegalArgumentException e){throw new IllegalArgumentException("未知对战赛制");}
    }

    private static final Set<Integer> MYTHICAL=Set.of(151,251,385,386,489,490,491,492,493);
    private static final Set<Integer> RESTRICTED=Set.of(150,249,250,382,383,384,483,484,487);
    private static final Set<Integer> DOU=Set.of(150,249,250,381,382,383,384,386,445,483,484,487,491,493);
    private static final Set<Integer> SINGLE=Set.of(151,202,360,490);
    private static final Set<Integer> SLEEP=Set.of(47,79,95,142,147,281,320,464);
    private static final Set<Integer> PASS=Set.of(151,367,97,133,246,274,112,187,335,339,347,268,451,
            322,174,455,111,349,74,385,106,391,336,334,275,212,309,96,232,417,466,379,244,99,278,
            397,159,318,130,169,211,254,14,294,110);
    public boolean restricted(int species){return this==VGC10&&RESTRICTED.contains(Roster.get(species).dex());}
    public boolean bannedMove(int id){
        if(houseRules()||this==VGC10)return false;
        if(this==UXIE)return id==267||id==290||id==293;
        if(this==VGC09)return id==449;
        if(this==VGC)return id==464;
        if(switch(id){case 12,32,90,329,104,107->true;default->false;})return true;
        return this==DPP&&(id==367||id==207||SLEEP.contains(id));
    }
    public boolean bannedSpecies(int species){
        if(this==FREE)return false;
        var pet=Roster.get(species);
        int n=pet.dex();
        if(n>Roster.PLATINUM_DEX)return !houseRules();
        boolean excluded;
        if(vgc()||this==UXIE){
            excluded=MYTHICAL.contains(n)||this!=VGC10&&RESTRICTED.contains(n)
                    ||this==VGC09&&(n==248||n==479)||this==UXIE&&n==479&&pet.isForm();
        }else{
            excluded=DOU.contains(n)||pet.art().equals("shaymin-sky")||!multi()&&SINGLE.contains(n)
                    ||this==DPP&&(n==68||n==373);
        }
        return excluded;
    }
    public boolean bannedAbility(int a){
        return this==DPP&&(a==8||a==81||a==71);
    }
    public boolean bannedItem(int item){
        if(houseRules())return false;
        return Forms.drive(item)||item==225||this==DPP&&(item==213||item==217||item==255)
                ||this==UXIE&&item==112||this==VGC09&&item>=210&&item<=212;
    }
    public String problem(Loadout b){
        if(this==FREE)return "";
        var pet=Roster.get(b.species());
        int item=b.itemId(),a=b.profile().ability(pet);
        String prefix=pet.shortName()+" · ";
        if(bannedSpecies(b.species()))return prefix+"本赛制禁止参赛";
        if(!houseRules()&&b.profile().hidden(pet))
            return prefix+"本赛制禁用隐藏特性「"+Profile.abilityName(a)+"」，请切换普通特性";
        if(bannedAbility(a))
            return prefix+"禁用特性「"+Profile.abilityName(a)+"」";
        if(bannedItem(item))
            return prefix+"禁用「"+b.item().name()+"」";
        for(int id:b.ids())if(bannedMove(id))return prefix+"请换下「"+Roster.move(id).name()+"」";
        if(this==DPP&&b.ids().contains(226)&&(a==3||item>=201&&item<=205||item==207||b.ids().stream().anyMatch(PASS::contains)))
            return prefix+"接棒不能搭配强化或困敌手段";
        return "";
    }
    /** 同队的完整报名表，含没有在本局选出的成员。 */
    public String check(List<Loadout> roster){
        if(this==FREE)return "";
        Set<Integer> species=new HashSet<>(),items=new HashSet<>();
        int count=0;
        for(var b:roster){
            String error=problem(b);
            if(!error.isEmpty())return error;
            var pet=Roster.get(b.species());
            if(!species.add(pet.dex()))return "同队图鉴编号重复 · "+pet.shortName();
            if(uniqueItems&&b.itemId()!=0&&!items.add(b.itemId()))return "同队道具重复 · "+b.item().name();
            if(restricted(b.species())&&++count>4)return "限制级宝可梦最多报名 4 只";
        }
        return "";
    }
}
