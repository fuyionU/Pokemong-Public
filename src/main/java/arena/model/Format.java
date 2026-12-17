package arena.model;

import java.util.*;

/** 编队提示和服务端共用同一套报名规则。原有赛制的名称和顺序用于兼容旧房间。 */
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
    FLASH("闪电双打","村规 · 每人二选一 · 无后备",2,1,true,false,3),
    BW1_OU("66 黑白初版 OU","初版环境 · 限睡一只 · 降雨与悠游自如互斥",6,6,true,false,2),
    BW_OU("66 黑白 OU","黑白 2 环境 · 禁催眠招式 · 限制天气加速组合",6,6,true,false,2),
    GBU("63 GBU 单打","随机对战规则 · 看六选三 · 不限催眠",6,3,true,true,1),
    VGC11("64 VGC 2011","黑白初版 · 仅合众图鉴 · 双首发",6,4,true,true,2),
    VGC12("64 VGC 2012","黑白初版 · 全国图鉴 · 三云仅化身形态",6,4,true,true,2),
    VGC13("64 VGC 2013","黑白 2 环境 · 全国图鉴 · 可用灵兽形态",6,4,true,true,2),
    BW_DOU("66 黑白双打 OU","六只全出 · 双首发 · 限睡一只",6,6,true,false,2);

    public final String title,summary;
    public final int register,pick,wins;
    public final boolean preview,uniqueItems;

    Format(String title,String summary,int register,int pick,boolean preview,boolean uniqueItems,int wins){
        this.title=title;this.summary=summary;this.register=register;this.pick=pick;
        this.preview=preview;this.uniqueItems=uniqueItems;this.wins=wins;
    }
    public boolean multi(){return this==PARTNERS||this==FULL||this==FLASH;}
    public boolean houseRules(){return this==FREE||multi();}
    public boolean blackWhite(){
        return switch(this){case BW1_OU,BW_OU,GBU,VGC11,VGC12,VGC13,BW_DOU->true;default->false;};
    }
    public boolean bw1(){return this==BW1_OU||this==VGC11||this==VGC12;}
    public boolean flatRules(){return this==GBU||this==VGC11||this==VGC12||this==VGC13;}
    public boolean gen5Mechanics(){return houseRules()||blackWhite();}
    // 一名训练师操作两个场位，共享后备和时钟。黑白双打 OU 也使用这套控制。
    public boolean vgc(){return switch(this){case VGC,VGC09,VGC10,VGC11,VGC12,VGC13,BW_DOU->true;default->false;};}
    public boolean fits(int size){return this==FREE||size==(multi()?4:2);}
    public boolean select(){return preview||register>pick;}
    public boolean sleepLimit(){return this==PLATINUM||this==UXIE||this==BW1_OU||this==BW_DOU;}
    public boolean selfKo(){return this==UXIE||this==GBU||vgc()&&this!=BW_DOU;}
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
        if(blackWhite()){
            if(flatRules())return id==507||id==464;
            if(id==207||id==367)return true;
            if(this==BW_DOU&&(id==464||id==356))return true;
            if(this==BW_OU&&(id==274||SLEEP.contains(id)))return true;
        }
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
        if(blackWhite()){
            if(flatRules()&&(MYTHICAL.contains(n)||RESTRICTED.contains(n)))return true;
            return BlackWhiteRules.bannedSpecies(this,pet);
        }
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
        if(blackWhite()&&!flatRules())
            return a==141||this!=BW1_OU&&(a==8||a==81||a==23)||this==BW_OU&&(a==71||a==146);
        return this==DPP&&(a==8||a==81||a==71);
    }
    public boolean hiddenAllowed(Roster.Species pet){
        if(houseRules())return true;
        var slot=Profile.hiddenSlot(pet);
        return blackWhite()&&slot!=null&&!slot.unreleased()&&(!bw1()||!BlackWhiteRules.bw1HiddenLocked(pet.dex()))
                &&!bannedAbility(slot.id());
    }
    public boolean bannedItem(int item){
        if(houseRules())return false;
        if(blackWhite())return BlackWhiteRules.bannedItem(this,item);
        return HeldItem.unova(item)||item==225||this==DPP&&(item==213||item==217||item==255)
                ||this==UXIE&&item==112||this==VGC09&&item>=210&&item<=212;
    }
    public String problem(Loadout b){
        if(this==FREE)return "";
        var pet=Roster.get(b.species());
        int item=b.itemId(),a=b.profile().ability(pet);
        String prefix=pet.shortName()+" · ";
        if(bannedSpecies(b.species()))return prefix+"本赛制禁止参赛";
        if(b.profile().hidden(pet)){
            if(!hiddenAllowed(pet))return prefix+"本赛制禁用隐藏特性「"+Profile.abilityName(a)+"」，请切换普通特性";
            if(blackWhite()&&Profile.hiddenSlot(pet).maleOnly()&&b.profile().gender()!=1)
                return prefix+"本赛制中该隐藏特性仅限雄性";
        }
        if(bannedAbility(a))
            return prefix+"禁用特性「"+Profile.abilityName(a)+"」";
        if(bannedItem(item))
            return prefix+"禁用「"+b.item().name()+"」";
        for(int id:b.ids())if(bannedMove(id))return prefix+"请换下「"+Roster.move(id).name()+"」";
        if(blackWhite()&&BlackWhiteRules.illegalPass(this,b,a))return prefix+"接棒不能搭配能力强化手段";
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
        return blackWhite()?BlackWhiteRules.teamProblem(this,roster):"";
    }
}
