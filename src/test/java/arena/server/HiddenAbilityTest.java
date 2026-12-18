package arena.server;

import arena.model.*;
import java.util.*;
import static arena.model.Roster.*;
import static arena.model.Training.Stat.*;
import static arena.model.Roster.Element.*;
import static arena.model.Weather.*;

/** Real saved loadouts for the catalogue, with deterministic rolls for the mechanical boundaries. */
public final class HiddenAbilityTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static void reject(Runnable r){try{r.run();throw new AssertionError("应拒绝配置");}catch(IllegalArgumentException expected){}}
    static Loadout base(int dex){return Loadout.defaults(byDex(dex));}
    static Loadout hidden(int dex){
        var b=base(dex);int id=Profile.hiddenFor(get(b.species()));
        check(id>0,"缺隐藏特性 "+dex);
        return b.equip(b.profile().withAlternate(id));
    }
    static void catalogue(){
        int baseCount=0,unreleased=0,variants=0,maleOnly=0;
        var ids=new HashSet<Integer>();
        for(int i=0;i<ALL.size();i++){
            var pet=get(i);
            var h=Profile.hiddenSlot(pet);
            var normal=Loadout.defaults(i);
            check(!normal.profile().hidden(pet),"默认特性");
            int second=Profile.alternateFor(pet);
            if(second!=0)check(!normal.profile().withAlternate(second).hidden(pet),"第二普通特性");
            for(int id=1;id<=164;id++){
                if(id==second||id==Profile.hiddenFor(pet))continue;
                int bad=id;reject(()->normal.equip(normal.profile().withAlternate(bad)));
            }
            if(h==null)continue;
            if(pet.isForm())variants++;
            else{baseCount++;if(h.unreleased())unreleased++;if(h.maleOnly())maleOnly++;}
            ids.add(h.id());
            var b=normal.equip(normal.profile().withAlternate(h.id())).equip(234).train(Training.DEFAULT.withEv(HP,252));
            check(Loadout.parse(b.encode()).equals(b)&&b.profile().hidden(pet)&&b.profile().ability(pet)==h.id(),pet.art());
            check(!Profile.abilityHelp(h.id()).contains("暂无")&&!Profile.abilityHelp(h.id()).isBlank(),"说明 "+h.id());
            for(var f:Format.values()){
                if(f.blackWhite()){
                    if(h.unreleased()||f.bannedSpecies(i)||f.bannedAbility(h.id())||h.maleOnly()&&b.profile().gender()!=1)
                        check(!f.problem(b).isEmpty(),"黑白隐藏特性限制 "+f+" "+pet.art());
                    continue;
                }
                boolean eligible=f.houseRules()&&!f.bannedSpecies(i);
                check(f.problem(b).isEmpty()==eligible,f+" "+pet.art());
            }
            if(!pet.isForm()){
                var p=new Player("测试",s->{});p.configure(b.encode());
                check(p.ability()==h.id()&&p.view().current().build().equals(b),"配置同步 "+pet.art());
            }
        }
        check(baseCount==568&&variants==13&&unreleased==36&&maleOnly==39&&ids.size()==120,"特性覆盖");
        check(hidden(555).profile().alternate()==161&&Profile.alternateFor(555)==0,"达摩模式存档");
        check(Profile.hiddenFor(get(byKey("tornadus-therian")))==0,"灵兽形态没有隐藏槽");
        check(Profile.hiddenFor(get(byKey("giratina-origin")))==0,"起源形态没有隐藏槽");
        var form=new Forms();form.visit(Forms.Visit.REVEAL_GLASS,true);form.reveal(641);
        var change=Forms.change(hidden(641),form.species(641,0));
        check(change.profile().alternate()==0&&change.profile().ability(get(change.species()))==144,"切换不兼容的灵兽特性");
        check(Forms.equipped(hidden(487).equip(112)).profile().alternate()==0,"白金宝珠切换特性");
        check(Forms.change(hidden(585),byKey("deerling-autumn")).profile().alternate()==32,"季节保留天恩");
        check(Format.PLATINUM.problem(base(382)).contains("禁止参赛"),"保留物种限制");
        check(Format.PLATINUM.problem(base(94)).isEmpty(),"历史赛制普通特性");
        check(Format.PLATINUM.problem(hidden(38)).contains("隐藏特性"),"禁止隐藏日照");
        check(Format.VGC10.problem(base(383)).isEmpty(),"普通日照不误禁");
        System.out.println("PASS 568 只基础、13 个其他形态、120 种隐藏特性、36 个未解锁、39 个仅雄性标记、全赛制及非法编号");
    }
    private int roll=1;
    private final Random random=new Random(){public int nextInt(int bound){return roll%bound;}};
    private Battle b;
    private Player a,t;
    private void setup(Loadout... pets){
        roll=1;
        var players=new Player[pets.length];
        for(int i=0;i<pets.length;i++){
            var p=players[i]=new Player("测试"+i,s->{});
            p.slot=i;p.configure(pets[i].encode());
        }
        a=players[0];t=players[1];b=new Battle(players,random,new ArrayList<>());b.round=1;
        b.weather.start(Climate.Setup.DEFAULT);b.refresh();
    }
    private void hit(int id){
        new Damage(b).hit(a,t,move(id),false,1,0);
    }
    private void use(int id){
        a.order=new Player.Order(a.current().moveSlot(id),move(id).ally()?0:1);
        b.play(List.of(a),1);
    }
    private void effects(int id){new Effects(b).apply(a,t,move(id),0);}
    private void field(){
        setup(hidden(38),base(143));check(b.weather.effective()==SUN,"九尾日照");
        setup(hidden(186),hidden(108));check(b.weather.effective()==CLEAR&&b.weather.snapshot().weather()==RAIN,"无关天气");
        t.v.suppressed=true;b.weather.sync();check(b.weather.effective()==RAIN,"压制后恢复天气");
        setup(hidden(609),base(143));t.party.add(new Player.Member(byDex(25)));
        check(t.trapped,"原版未解锁的踩影生效");reject(()->t.requestSwap(byDex(25)));
        t.hold(295);b.refresh();check(!t.trapped,"美丽空壳");
        t.hold(0);t.v.ability=23;b.refresh();check(!t.trapped&&!a.trapped,"双方踩影");
        t.v.ability=50;b.refresh();check(t.trapped,"逃跑不用于训练师战");
        a.v.suppressed=true;b.refresh();check(!t.trapped,"压制解锁");
        setup(hidden(132),hidden(497).put(0,437));
        check(a.pet()==t.pet()&&a.ability()==126&&a.maxHp()==base(132).stat(HP)
                &&Arrays.stream(a.current().pp).allMatch(n->n==5),"变身者复制隐藏特性、配招和能力");
        a.party.add(new Player.Member(byDex(133)));a.switchTo(byDex(133));t.v.sub=10;
        b.switchIn(a,byDex(132),false);check(a.pet().dex()==132&&a.current().moves.size()==1,"替身挡住变身者");
        setup(hidden(211),hidden(395));check(t.stages[1]==1,"威吓触发不服输");
        setup(hidden(133),base(235).put(0,280));check(b.events.stream().anyMatch(e->e.text().contains("危险预知")),"危险预知");
        setup(hidden(40),base(143).equip(234));check(b.events.stream().anyMatch(e->e.text().contains("吃剩的东西")),"察觉");
        setup(base(235).put(0,33),hidden(320));
        int original=a.current().pp[0];use(33);check(a.current().pp[0]==original-2,"压迫感额外 PP");
        setup(base(235).put(0,153),hidden(46));use(153);
        check(a.current().hp==a.maxHp()&&t.current().hp==t.maxHp(),"湿气阻止大爆炸");
        setup(hidden(216),base(143));b.abilities.rewards(a);
        check(a.item()==HeldItem.HONEY.id()&&a.current().build.itemId()==0,"采蜜仅在本局结算");
        a.reset();check(a.item()==0,"采蜜不写回");reject(()->base(216).equip(HeldItem.HONEY.id()));
        System.out.println("PASS 隐藏天气、踩影与脱离、变身者、威吓、不服输、危险预知、察觉、压迫感、湿气及赛后采蜜");
    }
    private void status(){
        setup(hidden(497).put(0,437),base(143));use(437);
        check(a.stages[SPECIAL.ordinal()]==2,"唱反调飞叶风暴");
        b.drop(t,a,ATTACK,1);check(a.stages[1]==1,"反转外部下降");
        a.v.suppressed=true;b.drop(t,a,ATTACK,1);check(a.stages[1]==0,"特性压制");
        setup(hidden(527),base(143));a.boost(DEFENSE,2);check(a.stages[2]==4,"单纯");
        setup(hidden(445),hidden(177));effects(92);check(a.current().status.equals("剧毒")&&t.current().status.isEmpty(),"魔法镜反射剧毒");
        effects(446);check(b.side(a).rocks&&!b.side(t).rocks,"魔法镜反射岩钉");
        setup(hidden(529),hidden(177));effects(92);check(t.current().status.equals("剧毒"),"破格无视魔法镜");
        setup(hidden(41),base(25));b.side(t).safe=b.side(t).mist=5;
        effects(92);effects(45);check(t.current().status.equals("剧毒")&&t.stages[1]==-1,"穿透神秘守护和白雾");
        setup(base(143),hidden(411));effects(45);check(t.stages[1]==0,"隔音挡叫声");
        setup(base(143),hidden(183));effects(73);check(t.stages[1]==1&&t.v.seed<0,"食草挡寄生种子");
        setup(base(143),hidden(345));effects(487);check(t.stages[3]==1&&t.v.changedType==null,"引水吸收浸水");
        for(int dex:new int[]{599,631,16}){
            setup(base(143),hidden(dex));effects(103);check(t.stages[2]==0,"防止降低防御 "+dex);
        }
        setup(base(143),hidden(431));effects(28);check(t.stages[Player.ACC]==0,"锐利目光");
        setup(hidden(191),base(143));a.current().status="睡眠";a.current().sleep=3;
        a.order=new Player.Order(0,1);b.play(List.of(a),1);check(a.current().sleep==1,"早起");
        setup(hidden(66),base(143));a.flinched=true;a.order=new Player.Order(0,1);b.play(List.of(a),1);
        check(a.stages[5]==1,"不屈之心");
        setup(hidden(19),base(143));roll=80;check(b.missed(a,t,move(33))&&!b.missed(a,t,move(85)),"活力仅影响物理命中");
        setup(base(143),hidden(49));roll=50;check(b.missed(a,t,move(92)),"奇迹皮肤");
        setup(base(143),hidden(84));t.v.confusion=2;roll=51;check(b.missed(a,t,move(85)),"蹒跚");
        setup(hidden(269),base(143));roll=89;check(!b.missed(a,t,move(87)),"复眼");
        setup(hidden(588),base(143));roll=99;check(!b.missed(a,t,move(12)),"无防守");
        System.out.println("PASS 唱反调、单纯、魔法镜与破格、穿透、声音和属性免疫、能力下降、早起与命中边界");
    }
    private void turnEffects(){
        setup(hidden(472),base(143));a.current().hp-=60;a.current().status="剧毒";
        int hp=a.current().hp;b.endTurn();check(a.current().hp==hp+a.maxHp()/8,"毒疗");
        setup(hidden(102).equip(158),base(143));a.current().hp=a.maxHp()/2;b.checkBerry(a);check(a.item()==0,"树果消耗");
        roll=70;b.endTurn();check(a.item()==0,"收获概率");b.weather.move(t,241);b.endTurn();check(a.item()==158,"晴天收获");
        b.consume(a);a.hold(234);a.hold(0);b.endTurn();check(a.item()==0,"其他道具中断收获");
        setup(hidden(23),base(143).equip(158));t.current().hp/=2;b.checkBerry(t);check(t.item()==158,"紧张感");
        a.v.suppressed=true;b.checkBerry(t);check(t.item()==0,"紧张感解除");
        setup(hidden(106).equip(158),base(143));int speed=b.speed(a);a.hold(0);
        check(b.speed(a)==speed*2,"轻装");a.hold(234);check(b.speed(a)==speed,"重新持有");
        setup(hidden(135),base(143));speed=b.speed(a);a.current().status="麻痹";
        check(b.speed(a)==speed*3/2,"飞毛腿");
        setup(hidden(399),base(143));b.endTurn();
        check(Arrays.stream(a.stages).max().orElseThrow()==2&&Arrays.stream(a.stages).min().orElseThrow()==-1,"心情不定");
        setup(hidden(79),base(143));a.current().hp-=70;hp=a.current().hp;int max=a.maxHp();
        a.party.add(new Player.Member(byDex(25)));b.switchIn(a,byDex(25),false);
        check(a.party.get(0).hp==hp+max/3,"再生力");
        setup(hidden(335),hidden(425));a.current().status="中毒";t.current().status="灼伤";
        check(b.combatStat(a,ATTACK)==a.stat(ATTACK)*3/2&&b.combatStat(t,SPECIAL)==t.stat(SPECIAL)*3/2,"中毒激升与受热激升");
        setup(hidden(255),base(143));b.endTurn();check(a.stages[5]==1,"加速");
        System.out.println("PASS 毒疗、收获、紧张感、轻装、飞毛腿、心情不定、再生力、异常能力修正和加速");
    }
    private void doubles(){
        setup(base(235).put(0,85),base(143),base(25),hidden(25));
        var preview=b.matchups(a);
        check(preview.get(0).moves().get(0)==State.Effectiveness.IMMUNE&&b.seats[3].stages[3]==0,"重定向预览只读");
        use(85);check(t.current().hp==t.maxHp()&&b.seats[3].stages[3]==1,"避雷针吸引单体攻击");
        setup(base(235).put(0,55),base(143),hidden(345),base(25));use(55);
        check(t.current().hp==t.maxHp()&&b.seats[2].stages[3]==1,"己方引水");
        setup(hidden(179),base(143),hidden(309),base(25));
        for(int i:new int[]{0,2})check(b.combatStat(b.seats[i],SPECIAL)==b.seats[i].stat(SPECIAL)*3/2,"正电负电");
        setup(hidden(113),base(143),base(25),base(26));b.seats[2].current().status="麻痹";b.endTurn();
        check(b.seats[2].current().status.isEmpty(),"治愈之心");
        setup(base(235).put(0,222),base(143),hidden(202),base(25));use(222);
        check(b.seats[2].current().hp==b.seats[2].maxHp()&&t.current().hp<t.maxHp(),"心灵感应");
        setup(base(235).put(0,33),base(143),hidden(202),base(25));
        var mate=b.seats[2];
        a.order=new Player.Order(0,2);b.play(List.of(a),1);
        check(mate.current().hp==mate.maxHp()&&t.current().hp==t.maxHp()
                &&b.events.stream().anyMatch(e->e.text().contains("心灵感应")),"心灵感应也能避开指定的单体攻击");
        a.v.ability=104;a.order=new Player.Order(0,2);b.play(List.of(a),2);
        check(mate.current().hp<mate.maxHp(),"破格无视同伴的心灵感应");
        setup(base(235),base(143),base(25),hidden(35));hit(33);int guarded=t.maxHp()-t.current().hp;
        b.seats[3].v.suppressed=true;t.current().hp=t.maxHp();hit(33);
        check(guarded<t.maxHp()-t.current().hp,"友情防守");
        System.out.println("PASS 双打单体重定向、避雷针、引水、正电负电、治愈之心、心灵感应及友情防守");
    }
    private int damage(int id){
        int hp=t.current().hp;hit(id);return hp-t.current().hp;
    }
    private void attacks(){
        setup(base(235),hidden(149));
        int first=damage(33),second=damage(33);check(first==second/2&&first>0,"多重鳞片只减满血首击");
        setup(base(235),hidden(149));check(damage(69)==50,"多重鳞片不减固定伤害");
        setup(hidden(529),hidden(149));check(damage(33)==damage(33),"破格无视多重鳞片");
        setup(base(445),hidden(369));hit(437);check(t.current().hp==1,"满血结实");
        setup(base(235),hidden(445));hit(33);check(a.current().hp==a.maxHp()-a.maxHp()/8,"粗糙皮肤");
        setup(hidden(63),hidden(445));hit(33);check(a.current().hp==a.maxHp(),"魔法防守免除接触伤害");
        setup(base(235),hidden(100));t.current().hp=1;hit(33);
        check(a.current().hp==a.maxHp()-a.maxHp()/4,"引爆");
        setup(base(235).equip(234),hidden(215));hit(33);check(a.item()==0&&t.item()==234,"顺手牵羊");
        setup(base(235),hidden(77));hit(33);check(a.current().status.equals("灼伤"),"火焰之躯");
        setup(base(235),hidden(45));hit(33);check(a.current().status.equals("麻痹"),"孢子");
        setup(hidden(88),base(25));hit(33);check(t.current().status.equals("中毒"),"毒手");
        setup(base(235),hidden(323));hit(480);check(t.stages[1]==6,"愤怒穴位");
        setup(base(235),hidden(95));hit(33);check(t.stages[2]==-1&&t.stages[5]==1,"碎裂铠甲");
        setup(base(235),hidden(129));hit(44);check(t.stages[5]==1,"胆怯");
        setup(base(235),hidden(448));hit(44);check(t.stages[1]==1,"正义之心");
        setup(hidden(130),base(25));t.current().hp=1;hit(33);check(a.stages[1]==1,"自信过度");
        setup(base(235).put(0,85),hidden(353));hit(85);check(a.v.disabled==85&&a.v.disableUntil>0,"咒术之躯");
        setup(hidden(573),base(143));hit(541);
        check(b.events.stream().filter(e->e.kind()==State.Kind.DAMAGE).count()==5,"连续攻击五段");
        setup(hidden(31).equip(270),base(25));hit(53);ItemEffects.afterMove(b,a,270);
        check(t.current().status.isEmpty()&&a.current().hp==a.maxHp(),"强行取消追加效果与命玉反伤");
        setup(hidden(585),base(25));roll=15;hit(53);check(t.current().status.equals("灼伤"),"天恩翻倍");
        setup(hidden(44),base(25));hit(33);check(t.flinched,"恶臭");
        setup(base(235),hidden(36));int normal=damage(33);a.boost(ATTACK,6);
        check(normal==damage(33),"防守方纯朴");
        setup(hidden(36),base(143));normal=damage(33);t.boost(DEFENSE,6);
        check(normal==damage(33),"进攻方纯朴");
        for(int[] pair:new int[][]{{392,7},{398,36},{81,33},{407,33},{267,33},{341,55},{15,480}}){
            setup(hidden(pair[0]),base(143));int stronger=damage(pair[1]);
            t.current().hp=t.maxHp();a.v.suppressed=true;
            check(stronger>damage(pair[1]),"攻击修正 "+pair[0]);
        }
        setup(hidden(12),base(9));normal=damage(55);a.v.suppressed=true;
        check(normal>damage(55),"有色眼镜");
        setup(base(235),hidden(304));normal=damage(67);t.current().hp=t.maxHp();t.v.suppressed=true;
        check(normal>damage(67),"重金属");
        setup(base(235),hidden(212));normal=damage(67);t.current().hp=t.maxHp();t.v.suppressed=true;
        check(normal<damage(67),"轻金属");
        System.out.println("PASS 满血减伤、接触反应、偷取、状态、五段攻击、强行、天恩、纯朴和体重");
    }
    private void boundaries(){
        for(int dex:new int[]{104,389}){
            setup(base(235),hidden(dex));hit(480);
            check(b.events.stream().noneMatch(e->e.text().contains("要害")),"防要害 "+dex);
        }
        for(int[] row:new int[][]{{427,0},{225,1},{125,1},{207,2},{226,3}}){
            setup(base(235),hidden(row[0]));
            check(!b.status(t,new String[]{"麻痹","睡眠","中毒","灼伤"}[row[1]],true),"免疫 "+row[0]);
        }
        setup(base(235),hidden(270));b.confuse(t,false);check(t.v.confusion==0,"我行我素");
        setup(base(235),hidden(363));effects(213);check(t.v.love<0,"迟钝");
        for(int[] row:new int[][]{{243,85},{170,55},{124,55}}){
            setup(base(235),hidden(row[0]));t.current().hp-=50;int hp=t.current().hp;
            hit(row[1]);check(t.current().hp>hp,"特性吸收 "+row[0]);
        }
        setup(base(235),hidden(155));hit(53);check(t.v.flashFire&&t.current().hp==t.maxHp(),"引火");
        setup(base(235),hidden(587));hit(85);check(t.stages[5]==1,"电气引擎");
        setup(hidden(276),base(94));check(b.percent(a,t,NORMAL)==100,"胆量");
        setup(hidden(531).equip(287),base(25));check(a.item()==0,"笨拙");
        setup(hidden(69).equip(201),base(25));a.current().hp=a.maxHp()/2;b.checkBerry(a);check(a.stages[1]==1,"贪吃鬼");
        setup(hidden(632),base(25));a.v.turns=1;a.order=new Player.Order(0,1);int pp=a.current().pp[0];
        b.play(List.of(a),1);check(a.current().pp[0]==pp,"懒惰");
        setup(hidden(198).put(0,92),base(101).put(0,85));a.order=new Player.Order(0,1);t.order=new Player.Order(0,0);
        b.play(List.of(a,t),1);check(b.events.get(0).from()==0,"恶作剧之心");
        setup(base(235).put(0,33),hidden(96));t.flinched=true;t.order=new Player.Order(0,0);pp=t.current().pp[0];
        b.play(List.of(t),1);check(t.current().pp[0]==pp-1,"精神力");
        setup(base(235),hidden(350));t.current().build=t.current().build.equip(new Profile(2,70,0,56));hit(33);
        check(a.v.love==1,"迷人之躯");
        setup(hidden(405),base(143));int normal=damage(33);a.current().status="灼伤";
        check(damage(33)>normal,"毅力");
        setup(base(235),hidden(147));normal=damage(33);t.current().status="麻痹";
        check(damage(33)<normal,"神奇鳞片");
        setup(base(235),hidden(220));normal=damage(53);t.v.suppressed=true;check(damage(53)>normal,"厚脂肪");
        setup(hidden(175),base(143));roll=8;hit(33);
        check(b.events.stream().anyMatch(e->e.text().contains("要害")),"超幸运");
        for(int[] row:new int[][]{{511,22},{513,52},{515,55},{595,41}}){
            setup(hidden(row[0]),base(143));normal=damage(row[1]);a.current().hp=1;
            check(damage(row[1])>normal,"低 HP 增伤 "+row[0]);
        }
        System.out.println("PASS 状态免疫、属性吸收、防要害、贪吃鬼、懒惰、先制、毅力、鳞片及低 HP 增伤");
    }
    private void weather(){
        setup(hidden(54),base(25));b.weather.move(t,240);check(b.speed(a)==a.stat(SPEED)*2,"悠游自如");
        setup(hidden(1),base(25));b.weather.move(t,241);check(b.speed(a)==a.stat(SPEED)*2,"叶绿素");
        setup(hidden(27),base(25));b.weather.move(t,201);check(b.speed(a)==a.stat(SPEED)*2,"拨沙");
        setup(hidden(152),base(25));b.weather.move(t,241);check(!b.status(a,"麻痹",true),"叶子防守");
        setup(hidden(7),hidden(131));b.weather.move(a,240);a.current().hp-=50;t.current().status="麻痹";b.endTurn();
        check(a.current().hp>a.maxHp()-50&&t.current().status.isEmpty(),"雨盘和湿润之躯");
        setup(hidden(4),base(25));b.weather.move(t,241);check(b.combatStat(a,SPECIAL)==a.stat(SPECIAL)*3/2,"太阳之力");
        b.endTurn();check(a.current().hp<a.maxHp(),"太阳之力扣血");
        setup(hidden(86),hidden(90));b.weather.move(t,258);a.current().hp-=50;b.endTurn();
        check(a.current().hp>a.maxHp()-50&&t.current().hp==t.maxHp(),"冰冻之躯和防尘");
        setup(base(235),hidden(74));b.weather.move(t,201);roll=85;check(b.missed(a,t,move(85)),"沙隐");
        setup(base(235),hidden(144));b.weather.move(t,258);roll=85;check(b.missed(a,t,move(85)),"雪隐");
        setup(hidden(50),base(143));int normal=damage(89);t.current().hp=t.maxHp();b.weather.move(t,201);
        check(damage(89)>normal,"沙之力");
        System.out.println("PASS 全图鉴隐藏特性的天气速度、回复、能力、伤害和闪避效果");
    }
    static void network(int port)throws Exception{
        try(var a=new TcpTest.Client(port);var t=new TcpTest.Client(port)){
            a.send("CREATE 隐藏甲 2");String code=a.until(s->true).code();
            t.send("JOIN 隐藏乙 "+code);t.until(s->s.units().size()==2);
            a.send("FORMAT PLATINUM");a.until(s->s.format()==Format.PLATINUM);
            var registered=List.of(hidden(38),base(25),base(1),base(4),base(7),base(143));
            a.send("TEAM "+Loadout.encodeParty(registered));a.until(s->s.self().party().size()==6);
            a.reject("READY 1");
            a.reject("TEAM pikachu:85,98,231,86:1:0,0,0,0,0,0:1,70,0,126");
            a.send("FORMAT FREE");a.until(s->s.format()==Format.FREE);
            var x=hidden(609).put(0,182);
            a.send("TEAM "+x.encode());a.send("READY 1");
            t.send("TEAM "+hidden(497).put(0,437).encode()+";"+base(25).encode());t.send("READY 1");
            for(var c:List.of(a,t)){
                var s=c.until(v->v.phase()==State.Phase.BATTLE);
                check(s.at(0).current().build().equals(x)&&s.at(1).current().trapped(),"TCP 传输未解锁特性");
            }
            t.reject("SWAP 1 "+byDex(25));
            a.send("ACT 1 0 0");t.send("ACT 1 0 0");
            for(var c:List.of(a,t))check(c.until(s->s.round()==2).at(1).current().trapped(),"TCP 踩影");
        }
        System.out.println("PASS TCP 拒绝历史赛制隐藏特性和伪造编号，自由对战允许未解锁组合，阻止非法换人");
    }
    public static void main(String[] args){
        catalogue();
        var test=new HiddenAbilityTest();
        test.field();test.status();test.turnEffects();test.doubles();test.attacks();test.boundaries();test.weather();
    }
}
