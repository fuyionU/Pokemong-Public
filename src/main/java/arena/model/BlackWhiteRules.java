package arena.model;

import java.util.*;
import static arena.model.Format.*;

/** 第五世代的分级、形态和组合限制。来源与游戏内取舍见 docs/battle/formats/黑白赛制.md。 */
final class BlackWhiteRules {
    private BlackWhiteRules(){}
    private static final Set<Integer> OU_BANS=Set.of(150,249,250,257,382,383,384,483,484,487,490,491,493,643,644,649);
    private static final Set<Integer> DOUBLES_BANS=Set.of(150,249,250,382,383,384,385,483,484,487,493,643,644);
    // 初版额外未开放的隐藏槽，依全国编号检查。其余仍需通过 Profile 的发售和性别限制。
    private static final Set<Integer> BW1_LOCKED=Set.of(
            13,15,23,24,46,47,48,49,88,89,127,132,143,190,204,205,214,249,250,265,267,269,
            273,274,275,285,286,290,291,315,316,317,335,336,387,388,389,390,391,392,393,394,395,401,
            402,406,407,415,416,424,483,484,487,504,505,506,507,508,509,510,511,512,513,514,515,516,
            519,520,521,522,523,524,525,526,527,528,529,530,531,532,533,534,535,536,537,538,539,540,
            541,542,543,544,545,546,547,548,549,550,551,552,553,556,557,558,559,560,561,564,565,568,
            569,572,573,575,576,577,578,579,580,581,582,583,584,585,586,587,588,589,590,591,592,593,
            594,595,596,600,601,605,606,610,611,612,613,614,616,617,618,619,620,621,622,623,624,625,
            626,628,629,630,631,632,641,642,645);
    static boolean bw1HiddenLocked(int dex){return BW1_LOCKED.contains(dex);}

    static boolean bannedSpecies(Format f,Roster.Species pet){
        int dex=pet.dex();
        String key=pet.art();
        if(f.bw1()&&(dex>=647||key.endsWith("-therian")||dex==646&&pet.isForm()))return true;
        if(f.flatRules()){
            // 旧地区的限制级与幻兽在 Format 统一拦截。
            return f==VGC11&&dex<494||dex==441||dex==494||dex==643||dex==644||dex>=646;
        }
        if(f==BW_DOU)return DOUBLES_BANS.contains(dex)||key.equals("kyurem-white");
        if(OU_BANS.contains(dex)||key.equals("shaymin-sky")||key.equals("thundurus"))return true;
        if(f==BW1_OU)return dex==445||dex==530||dex==386&&!key.equals("deoxys-defense");
        return dex==91||dex==386||key.equals("tornadus-therian")||key.equals("landorus")||key.equals("kyurem-white");
    }

    static boolean bannedItem(Format f,int item){
        if(f==BW_OU&&HeldItem.gem(item))return true;
        if(item==225)return true; // 心之水滴
        if(f.bw1()&&(Forms.drive(item)||item>=201&&item<=205||item>=209&&item<=212))return true;
        if(f==VGC11)return item>=177&&item<=179||item>=181&&item<=183;
        if(f.flatRules())return false;
        if(item==213||item==255)return true; // 光粉、悠闲薰香
        return f!=BW_DOU&&(item==221||item==327);
    }

    // 黑白单打允许不传递能力提升的接棒，和白金的强化、困敌组合禁令分开判定。
    private static final Set<Integer> BOOST_MOVES=Set.of(14,74,96,97,99,106,110,111,112,116,130,133,151,159,174,
            187,211,232,246,254,268,294,309,318,322,334,336,339,347,349,367,397,417,451,455,466,468,475,483,
            488,489,504,508,526,538,552);
    private static final Set<Integer> BOOST_ABILITIES=Set.of(3,31,78,80,83,88,114,128,133,153,154,155,157);
    static boolean illegalPass(Format f,Loadout b,int ability){
        return (f==BW1_OU||f==BW_OU)&&b.ids().contains(226)
                &&(BOOST_ABILITIES.contains(ability)||b.itemId()>=201&&b.itemId()<=207
                ||b.itemId()==HeldItem.ABSORB_BULB||b.itemId()==HeldItem.CELL_BATTERY
                ||b.ids().stream().anyMatch(BOOST_MOVES::contains));
    }
    static String teamProblem(Format f,List<Loadout> roster){
        if(f!=BW1_OU&&f!=BW_OU)return "";
        Set<Integer> abilities=new HashSet<>();
        for(var b:roster)abilities.add(b.profile().ability(Roster.get(b.species())));
        if(abilities.contains(2)&&abilities.contains(33))return "同队不能同时使用降雨和悠游自如";
        if(f==BW_OU&&abilities.contains(70)&&abilities.contains(34))return "同队不能同时使用日照和叶绿素";
        return "";
    }
}
