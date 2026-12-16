package arena.server;

import arena.model.*;
import java.util.*;
import static arena.model.Format.*;
import static arena.model.Roster.*;
import static arena.server.FormatTest.*;
import static arena.model.State.Phase.*;

public final class BlackWhiteTest {
    private static Loadout hidden(int dex){
        var b=mon(dex);
        int id=Profile.hiddenFor(get(b.species()));
        check(id>0,"隐藏特性 "+dex);
        return b.equip(b.profile().withAlternate(id));
    }
    private static void species(){
        for(int dex=1;dex<=DEX_COUNT;dex++){
            boolean unova=dex>=495&&dex<=645&&dex!=643&&dex!=644;
            check(VGC11.bannedSpecies(byDex(dex))!=unova,"2011 "+dex);
            check(VGC13.bannedSpecies(byDex(dex))==GBU.bannedSpecies(byDex(dex)),"全国名单 "+dex);
        }
        for(var name:List.of("tornadus-therian","thundurus-therian","landorus-therian")){
            int i=byKey(name);
            check(VGC11.bannedSpecies(i)&&VGC12.bannedSpecies(i)&&!VGC13.bannedSpecies(i),"三云 "+name);
        }
        check(!VGC12.bannedSpecies(byDex(445))&&VGC12.bannedSpecies(byDex(441))&&GBU.bannedSpecies(byDex(494)),"全国限制");
        check(!BW1_OU.bannedSpecies(byDex(91))&&BW_OU.bannedSpecies(byDex(91)),"刺甲贝");
        check(BW1_OU.bannedSpecies(byDex(445))&&!BW_OU.bannedSpecies(byDex(445)),"烈咬陆鲨");
        check(!BW1_OU.bannedSpecies(byKey("deoxys-defense"))&&BW_OU.bannedSpecies(byKey("deoxys-defense")),"防御形态");
        check(BW_OU.bannedSpecies(byDex(645))&&!BW_OU.bannedSpecies(byKey("landorus-therian")),"土地云");
        check(!BW_OU.bannedSpecies(byDex(641))&&BW_OU.bannedSpecies(byKey("tornadus-therian")),"龙卷云");
        check(BW_OU.bannedSpecies(byKey("kyurem-white"))&&!BW_OU.bannedSpecies(byKey("kyurem-black")),"黑白酋雷姆");
        check(BW_DOU.bannedSpecies(byDex(385))&&!BW_DOU.bannedSpecies(byDex(649)),"双打分级");
        System.out.println("PASS 黑白初版、后期、双打 OU 形态分级和 649 个编号的合众及全国报名范围");
    }
    private static void clausesBW(){
        var rain=hidden(186).put(3,182);
        var sun=hidden(38);
        check(!BW1_OU.check(List.of(rain,mon(230))).isEmpty()&&!BW_OU.check(List.of(rain,mon(230))).isEmpty(),"降雨组合");
        check(BW1_OU.check(List.of(sun,mon(549))).isEmpty()&&BW_OU.check(List.of(sun,mon(549))).contains("日照"),"日照组合");
        check(BW_DOU.check(List.of(rain,mon(230))).isEmpty()&&GBU.check(List.of(rain,mon(230))).isEmpty(),"其他赛制不限天气组合");
        check(!BW1_OU.bannedMove(147)&&BW_OU.bannedMove(147)&&!BW_OU.bannedMove(156),"限睡与禁眠");
        check(!BW_OU.bannedMove(356)&&BW_DOU.bannedMove(356)&&BW_DOU.bannedMove(464),"双打禁令");
        check(BW_OU.bannedAbility(146)&&!BW_DOU.bannedAbility(146)&&!VGC11.bannedAbility(146),"拨沙");
        check(BW_OU.problem(new Loadout(byDex(235),List.of(226,14,182,33))).contains("接棒"),"接棒与剑舞");
        check(BW_OU.problem(new Loadout(byDex(235),List.of(226,212,182,33))).isEmpty(),"黑白允许接棒和黑色目光");
        check(BW1_OU.bannedItem(201)&&!BW_OU.bannedItem(201)&&VGC11.bannedItem(177)&&!VGC12.bannedItem(177),"树果");
        check(BW_OU.bannedItem(221)&&!BW_DOU.bannedItem(221)&&VGC13.bannedItem(225),"道具");
        for(var f:List.of(VGC11,VGC12,VGC13,GBU)){
            check(f.bannedMove(507)&&f.bannedMove(464)&&!f.bannedMove(32),"平坦规则 "+f);
            check(!f.check(List.of(mon(635).equip(157),mon(639).equip(157))).isEmpty(),"禁重复道具 "+f);
        }
        check(!BW1_OU.problem(hidden(132)).isEmpty()&&BW_OU.problem(hidden(132)).isEmpty(),"初版与后期梦特");
        check(BW_OU.problem(hidden(497)).contains("隐藏")&&FREE.problem(hidden(497)).isEmpty(),"未开放的隐藏槽");
        var male=hidden(3).put(3,182);
        check(GBU.problem(male).isEmpty()&&GBU.problem(male.equip(new Profile(2,70,0,34))).contains("雄性"),"性别限制");
        check(!PLATINUM.problem(rain).isEmpty()&&PARTNERS.problem(rain).isEmpty(),"白金和村规保持兼容");
        System.out.println("PASS 天气组合、接棒、道具条款、催眠、隐藏槽发售和性别限制");
    }
    private static void roomChecks(){
        var x=new FormatTest(BW_OU);
        var roster=new ArrayList<>(ExampleTeams.forSeat(BW_OU,0));
        roster.set(5,mon(230));x.team(0,roster);reject(()->x.send(0,"READY 1"));
        x.team(0,ExampleTeams.forSeat(BW_OU,0));x.ready();
        check(x.view[0].phase()==SELECT&&x.view[0].at(1).party().size()==6,"预览全部");
        check(x.view[0].at(1).party().stream().allMatch(m->m.itemId()==0&&!m.conditions().isEmpty()),"仅显示是否携带");
        reject(()->x.choose(0,"1,2,3,4,5"));
        x.choose(0,"4,5,3,1,2,0");x.choose(1,"1,0,2,3,4,5");
        check(x.view[0].self().species()==roster.get(4).species()&&x.view[0].self().party().size()==6,"六选六重排");
        var y=new FormatTest(BW_DOU);y.ready();y.advance(90);
        var p=y.room.seats[0];
        check(p.partner!=null&&p.reserves().size()==4&&p.partner.reserves().equals(p.reserves()),"双打六只共享后备");
        var field=new Battle(y.room.seats,new Random(0),new ArrayList<>());
        field.format=BW_DOU;
        check(field.status(p,"睡眠",true)&&!field.status(p.partner,"睡眠",true),"双打两席共享限睡");
        int lead=p.current().species;
        p.current().initialSleep=3;p.current().sleep=1;
        p.switchTo(p.reserves().get(0));p.switchTo(lead);
        check(p.current().sleep==3,"重新出场恢复第五世代睡眠计数");
        System.out.println("PASS 服务端拒绝非法报名、预览隐藏道具、首发排序、双控四后备、限睡及换下睡眠计数");
    }
    public static void main(String[] args){species();clausesBW();roomChecks();}
}
