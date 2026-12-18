package arena.client;

import arena.model.*;
import arena.model.State.*;
import java.util.*;
import java.util.function.Consumer;
import static arena.client.CanvasPanel.*;

/** 赛制选择及赛前选出。只保留本机未提交的顺序，服务器确认后才锁定。 */
final class FormatView {
    private final ArenaPanel ui;
    private Format choice;
    private boolean blackWhite,showBans;
    private final List<Integer> order=new ArrayList<>();
    private static final Format[] platinum={Format.PLATINUM,Format.UXIE,Format.VGC,Format.PARTNERS,
            Format.DPP,Format.VGC09,Format.VGC10,Format.FULL,Format.FLASH,Format.FREE};
    private static final Format[] unova={Format.BW1_OU,Format.BW_OU,Format.GBU,Format.BW_DOU,
            Format.VGC11,Format.VGC12,Format.VGC13,Format.FREE,Format.PARTNERS,Format.FULL,Format.FLASH};
    private static final Map<Format,List<String>> details=new EnumMap<>(Format.class);
    private static final Map<Format,List<String>> bans=new EnumMap<>(Format.class);
    FormatView(ArenaPanel ui){this.ui=ui;}
    void open(Format selected){
        choice=selected;
        blackWhite=selected.blackWhite();
        showBans=false;
    }
    private void library(boolean bw,State s){
        if(bw==blackWhite)return;
        blackWhite=bw;
        showBans=false;
        if(s!=null&&s.size()==4){choice=s.format().multi()?s.format():Format.PARTNERS;return;}
        if(s!=null&&s.format().blackWhite()==bw&&!s.format().houseRules())choice=s.format();
        else choice=bw?Format.BW1_OU:Format.PLATINUM;
    }
    boolean visible(){return choice!=null;}
    void close(){choice=null;ui.syncFields();ui.clearHits();ui.requestFocusInWindow();}
    void reset(){order.clear();}

    private static List<String> describe(Format f){
        if(f==Format.FREE)return List.of("全国 649 只 · 双人单打或四人组队。","每人自选 1 至 6 只，第一格首发。",
                "道具可重复，每人图鉴编号不能重复。","房主可在准备前选择地图天气。","可选隐藏特性，招式按各自习得表选择。");
        List<String> result=new ArrayList<>();
        result.add("同队图鉴编号不重复  ·  道具"+(f.uniqueItems?"不重复":"可重复"));
        result.add(f.vgc()?"一人双控，共享后备。每回合共 60 秒。":
                f.multi()?"每人控制一席，后备不互通。":"每人控制一席，倒下后自行补位。");
        if(f.blackWhite()){
            result.add(switch(f.pick){
                case 3->"看六选三，按出战顺序选择，第一只首发。";
                case 4->"看六选四，前两只首发，另两只为后备。";
                default->f.vgc()?"预览后排列六只，前两只同时首发。":"预览后排列六只，第一只首发。";
            });
            result.add("限时 90 秒，超时按报名顺序出战。");
            result.add("隐藏特性须已在该版本开放，保留性别限制。");
            if(f.bw1())result.add("三云仅限化身，不含黑白 2 新增形态。");
            if(f==Format.VGC11)result.add("可用编号 #495–642 和 #645。");
            else if(f.flatRules())result.add("禁幻兽、限制级、聒噪鸟和心之水滴。");
            if(f.flatRules())result.add("禁用暗黑洞、自由落体，不限睡眠数量。");
            if(f.sleepLimit())result.add("对方被催眠的成员至多一只，自用睡觉不计。");
            if(f==Format.BW1_OU||f==Format.BW_OU)result.add("接棒不能搭配强化招式、特性或道具。");
            if(f==Format.BW_OU){
                result.add("同队禁降雨＋悠游自如、日照＋叶绿素。");
                result.add("禁用属性宝石和主动催眠招式，允许睡觉。");
            }
        }else result.addAll(banList(f));
        if(f.houseRules())result.add("保留物种限制，可用隐藏特性。");
        if(f==Format.DPP)result.add("接棒不能搭配强化或困敌手段。");
        if(f==Format.UXIE)result.add("最后一只不能使用同命、终焉之歌。");
        if(f==Format.VGC10)result.add("限制级含超梦、洛奇亚、凤王及丰缘、神奥封面神。");
        if(f.selfKo())result.add("自爆导致双方全灭时，使用方负。");
        return result;
    }
    private static List<String> banList(Format f){
        List<String> result=new ArrayList<>();
        List<String> names=new ArrayList<>(),moves=new ArrayList<>(),other=new ArrayList<>();
        if(!f.gen5Mechanics())names.add("合众 #494–649");
        for(int i=f==Format.VGC11?494:1;i<=Roster.DEX_COUNT;i++){
            if(i>Roster.PLATINUM_DEX&&!f.gen5Mechanics())break;
            var base=Roster.get(Roster.byDex(i));
            if(f.bannedSpecies(Roster.byDex(i))){
                if(i==386&&f==Format.BW1_OU)names.add("代欧奇希斯（防御形态可用）");
                else if((i==642||i==645)&&f==Format.BW_OU)names.add(base.name()+"（化身）");
                else names.add(base.name());
            }else if(i==492&&f.bannedSpecies(Roster.byKey("shaymin-sky")))names.add("天空谢米");
            else if(i==646&&f.bannedSpecies(Roster.byKey("kyurem-white")))
                names.add(f.bw1()?"黑白酋雷姆":"焰白酋雷姆");
            else if((i==641||i==642||i==645)&&f.bannedSpecies(Roster.byKey(base.art()+"-therian")))names.add("灵兽"+base.name());
        }
        if(f==Format.UXIE)names.add("家电洛托姆");
        for(int i=1;i<=559;i++)if(f.bannedMove(i))moves.add(Roster.move(i).name());
        for(int i=1;i<=164;i++)if(f.bannedAbility(i))other.add(Profile.abilityName(i));
        for(var i:HeldItem.ALL)if(!HeldItem.unova(i.id())&&f.bannedItem(i.id()))other.add(i.name());
        lines(result,"禁用精灵",names);
        lines(result,"禁用招式",moves);
        if(!f.gen5Mechanics())other.add("隐藏特性");
        if(!f.gen5Mechanics())other.add("合众新增携带物");
        else if(f.bannedItem(116))other.add("合众卡带");
        if(f.blackWhite()&&f.bannedItem(548))other.add("全部属性宝石");
        lines(result,"禁用特性与物品",other);
        return result;
    }
    private static void lines(List<String> rows,String label,List<String> values){
        if(values.isEmpty())return;
        String current=label+"   ";
        for(String v:values){
            if(current.length()+v.length()>27){rows.add(current);current="";}
            current+=v+"、";
        }
        rows.add(current.substring(0,current.length()-1));
    }
    void picker(State s,int size,Consumer<Format> use,Consumer<Format> trial){
        ui.clearHits();ui.shade(0,0,W,H,INK,217);
        ui.box(40,30,1040,634,LINE,INK);
        ui.bold("选择赛制",74,77,27,WHITE);
        ui.tab("白金",232,53,142,44,!blackWhite,()->library(false,s));
        ui.tab("黑白",386,53,142,44,blackWhite,()->library(true,s));
        ui.fit(s==null?"先选规则库，再选择赛制或示例练习":"当前房间  ·  "+s.format().title,557,77,17,379,DIM);
        ui.tab("返回",950,55,92,39,false,this::close);
        Format[] menu=blackWhite?unova:platinum;
        ui.text(blackWhite?"双人赛制与自由对战":"常用赛制",76,128,18,CYAN);
        for(int i=0;i<menu.length;i++){
            Format f=menu[i];
            if(!blackWhite&&i==4)ui.text("自定义房间",76,326,18,CYAN);
            if(blackWhite&&i==8)ui.text("四人村规",76,424,18,CYAN);
            int x=74+237*(i%2),y=blackWhite?148+i/2*64+(i>=8?38:0):149+i/2*78+(i>=4?44:0);
            int height=blackWhite?56:68;
            boolean enabled=s==null||f.fits(size);
            boolean on=f==choice,over=ui.hot(x,y,225,height,enabled?()->{choice=f;showBans=false;}:null);
            ui.box(x,y,225,height,on?GOLD:over?WHITE:LINE,on?0x453952:enabled?PANEL:INK);
            ui.fit(f.title,x+14,y+(blackWhite?17:21),20,200,on?GOLD:enabled?WHITE:DIM);
            ui.text(!enabled?"需"+(f.multi()?"四":"两")+"人房间":f==Format.FREE?"保留原有玩法":f.sizeLabel()+"   "+f.roster(),x+14,y+(blackWhite?40:48),15,enabled?CYAN:LINE);
        }
        ui.box(551,115,492,454,LINE,PANEL);
        ui.bold(choice.title,575,150,25,WHITE);
        ui.text(choice==Format.FREE?"自由编队":"Lv.50   "+choice.series()+"   "+(choice.preview?"展示名单":"不展示名单"),575,185,17,GOLD);
        ui.fit(choice.summary,575,217,18,448,CYAN);
        ui.rect(576,238,440,2,LINE);
        if(choice.blackWhite())ui.tab(showBans?"赛制说明":"禁用名单",879,133,139,37,showBans,()->showBans=!showBans);
        List<String> text=showBans?bans.computeIfAbsent(choice,FormatView::banList):details.computeIfAbsent(choice,FormatView::describe);
        int step=Math.min(32,300/text.size());
        for(int i=0;i<text.size();i++){
            String row=text.get(i);
            int color=showBans?(row.startsWith("禁用")?GOLD:WHITE):i<2?WHITE:DIM;
            ui.fit(row,575,262+i*step,choice.blackWhite()?17:16,445,color);
        }
        boolean host=s==null||s.me()==s.setup().host();
        boolean can=host&&(s==null||choice.fits(size)&&s.contest().game()==1&&s.units().stream().noneMatch(Unit::ready));
        ui.fit(s==null?"示例练习不修改个人存档":!host?"仅房主可更改赛制":can?"新赛制在全房间同步生效":"已锁定，请先取消准备或结束系列赛",76,609,17,455,DIM);
        if(s==null)ui.tab("示例练习",552,588,205,48,false,()->{Format f=choice;close();trial.accept(f);});
        ui.button(s==null?"选为建房赛制":"应用赛制",771,588,273,48,GOLD,can?()->{Format f=choice;close();use.accept(f);}:null);
    }

    void toggle(State s,int index){
        if(s.self().locked()||index<0||index>=s.self().party().size())return;
        if(order.remove(Integer.valueOf(index)))return;
        if(order.size()==s.format().pick){ui.note("已选满，点击已选成员可撤下");return;}
        if(s.format().restricted(s.self().party().get(index).species())&&order.stream()
                .filter(i->s.format().restricted(s.self().party().get(i).species())).count()>=2){
            ui.note("限制级最多出战 2 只");return;
        }
        order.add(index);
    }
    void confirm(State s,Consumer<String> send){
        if(!s.self().locked()&&order.size()==s.format().pick)
            send.accept("SELECT\t"+s.contest().serial()+"\t"+String.join(",",order.stream().map(Object::toString).toList()));
    }
    void selection(State s,long deadline,Consumer<String> send,Runnable quit){
        Format f=s.format();boolean locked=s.self().locked();
        ui.menuPanel(32,10,1056,62);
        ui.bold(f.title,48,43,28,GOLD);
        ui.text(s.contest().score(),342,43,20,WHITE);
        // 只显示服务器确认的电脑锁定状态，不公开选出的成员和顺序。
        var computers=s.units().stream().filter(u->!Trainer.PLAYERS.contains(u.trainer())).toList();
        if(!computers.isEmpty()&&computers.stream().allMatch(Unit::locked))
            ui.center("电脑已锁定",633,43,18,GOLD);
        ui.bold("选出倒计时  "+Math.max(0,(deadline-System.nanoTime()+999999999)/1000000000)+" s",730,43,19,CYAN);
        ui.tab("离开",986,23,99,40,false,quit);
        ui.menuPanel(32,85,1056,186);
        if(!f.preview){
            ui.center("本赛制不展示对方阵容",560,156,26,WHITE);
            ui.center("双方独立选出四只，前两只同时上场",560,205,18,DIM);
        }else{
            ui.bold("对方名单",55,112,18,PINK);
            if(f.multi())ui.text("按座位分组展示",172,112,16,DIM);
            int j=0;
            for(Unit u:s.units())if(u.seat()%2!=s.me()%2){
                for(Member m:u.party()){
                    int x=53+j++*(1018/(f.register*(f.multi()?2:1)));
                    ui.slab(x,137,158,117,PANEL);
                    ui.pet(m.species(),x+79,218,80,false,false);
                    ui.text(Roster.seat(u.seat()),x+9,155,14,PINK);
                    if(!m.conditions().isBlank())ui.ballIcon(x+144,154,13,true);
                    ui.center(m.pet().shortName(),x+79,235,16,WHITE);
                }
            }
            if(f==Format.UXIE||f.blackWhite())ui.text("球标表示携带道具",862,112,15,CYAN);
        }
        ui.menuPanel(32,281,1056,44);
        ui.bold("我方选出    "+order.size()+" / "+f.pick,42,303,21,WHITE);
        if(f.vgc())ui.text("前两只同时首发，其余成员为共享后备",275,304,17,CYAN);
        else{
            String tip=f==Format.FLASH?"选择唯一的出战成员，没有后备":"第一只首发，后续按顺序进入后备";
            ui.text(tip,275,304,17,CYAN);
        }
        if(f.multi()){
            Unit mate=s.at(s.me()^2);
            String names=String.join("、",mate.party().stream().map(m->m.pet().shortName()).toList());
            ui.fit("队友 "+Roster.seat(mate.seat())+" · "+names,660,304,16,416,GOLD);
        }
        for(int i=0;i<s.self().party().size();i++){
            var m=s.self().party().get(i);int index=i;
            int x=34+(i%3)*354,y=330+(i/3)*122;
            int position=order.indexOf(i);boolean picked=position>=0;
            boolean over=ui.hot(x,y,342,110,locked?null:()->toggle(s,index));
            ui.box(x,y,342,110,picked?GOLD:over?WHITE:LINE,picked?0x423650:PANEL);
            ui.pet(m.species(),x+49,y+98,88,false,false);
            ui.fit((i+1)+"  "+m.pet().shortName(),x+95,y+23,18,155,WHITE);
            String label=picked?(position+1)+" "+(position<(f.vgc()?2:1)?"首发":"后备"):f.restricted(m.species())?"限制级":"";
            ui.center(label,x+293,y+23,16,picked?GOLD:PINK);
            ui.fit(m.item().name()+"  ·  "+Profile.abilityName(m.build().profile().ability(m.pet())),x+95,y+49,15,232,CYAN);
            var names=m.moves().stream().map(Roster.Move::name).toList();
            for(int r=0;r<2&&2*r<names.size();r++)
                ui.fit(String.join("    ",names.subList(2*r,Math.min(2*r+2,names.size()))),x+95,y+73+20*r,15,228,DIM);
        }
        if(f.multi()){
            ui.menuPanel(322,505,476,44);
            ui.center("每人独立锁定自己的出战成员，不能使用队友的后备。",560,527,18,WHITE);
        }
        ui.menuPanel(32,599,646,52);
        ui.fit(locked?"已锁定，等待其他训练师选出…":"点击成员或按数字键排序，再点一次撤下。超时按报名顺序自动选出。",40,625,17,625,locked?GOLD:DIM);
        ui.tab("清空重选",697,599,144,52,false,locked?null:order::clear);
        ui.button(locked?"已锁定":"确认出战",855,599,230,52,GOLD,locked||order.size()!=f.pick?null:()->confirm(s,send));
    }
}
