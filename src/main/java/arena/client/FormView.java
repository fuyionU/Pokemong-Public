package arena.client;

import arena.model.Forms;
import arena.model.Forms.*;
import arena.model.Roster;
import arena.model.Profile;
import java.time.LocalDateTime;
import java.util.concurrent.ThreadLocalRandom;
import static arena.client.CanvasPanel.*;
import static arena.model.Forms.Visit.*;

/** 独立于战斗地图的地点事件。固定外观通过遭遇、进化换入个体，战斗形态只提示触发方式。 */
final class FormView {
    private static final int[] DEX={479,487,492,386,493,351,421,412,413,422,423,201};
    private static final int[] UNOVA={550,555,585,586,641,642,645,646,647,648,649};
    private final ArenaPanel ui;
    private final TeamStore team;
    private final Forms forms;
    private final Runnable save;
    private final boolean local;
    private int dex;
    private String result="";
    FormView(ArenaPanel ui,TeamStore team,int dex,boolean local,Runnable save){
        this.ui=ui;this.team=team;this.local=local;this.save=save;forms=team.forms;
        this.dex=Forms.VARIABLE.contains(dex)?dex:479;
    }
    private void select(int next){dex=next;result="";}
    private void act(Runnable action){
        try{
            result="";
            action.run();
            team.syncForm(dex);
            save.run();
            if(result.isEmpty())result="当前个体  ·  "+Roster.get(team.current(dex).species()).shortName();
        }catch(IllegalArgumentException e){ui.note(e.getMessage());}
    }
    private void option(int i,String label,boolean selected,Runnable run){
        ui.tab(label,365+(i%2)*338,352+(i/2)*55,322,43,selected,()->act(run));
    }
    private void visit(int i,String label,Visit v){
        option(i,forms.visited(v)?label+"  ·  已完成":label,forms.visited(v),()->{
            forms.visit(v,team.inParty(dex));result=label+"  ·  已完成";
        });
    }
    private void guide(String title,String a,String b){
        ui.bold(title,365,234,23,GOLD);
        ui.fit(a,365,275,18,661,WHITE);
        ui.fit(b,365,309,17,661,DIM);
    }
    void draw(){
        ui.clearHits();ui.shade(0,0,W,H,INK,222);
        ui.box(44,33,1032,630,LINE,INK);
        ui.bold("形态条件",78,76,27,GOLD);
        ui.text("每个编号只展示当前个体",351,76,18,DIM);
        boolean unova=dex>Roster.PLATINUM_DEX;
        ui.tab("神奥及以前",591,54,139,40,!unova,()->select(479));
        ui.tab("合众",738,54,116,40,unova,()->select(550));
        ui.tab("返回仓库",893,54,146,40,false,ui::closeForms);
        ui.rect(78,108,961,2,LINE);
        int[] list=unova?UNOVA:DEX;
        for(int i=0;i<list.length;i++){
            int d=list[i],y=122+i*43;
            boolean over=ui.hot(75,y,242,39,()->select(d));
            if(d==dex||over)ui.slab(75,y,242,39,d==dex?0x254765:LIGHT);
            GameArt.party(ui,team.current(d).species(),100,y+20);
            ui.text("#"+d,128,y+20,16,d==dex?CYAN:DIM);
            ui.text(Roster.get(Roster.byDex(d)).name(),186,y+20,18,d==dex?CYAN:WHITE);
        }
        ui.rect(332,125,2,505,LINE);
        var build=team.current(dex);
        var pet=Roster.get(build.species());
        ui.slab(360,126,674,78,PANEL);
        ui.pet(build.species(),410,197,75,false,false);
        ui.fit(pet.shortName(),463,152,23,268,WHITE);
        ui.text(pet.types()+"  ·  "+Profile.abilityName(build.profile().ability(pet)),463,181,16,CYAN);
        ui.fit(build.item().name(),736,166,17,132,DIM);
        boolean party=team.inParty(dex);
        ui.tab(party?"移出队伍":"加入队伍",874,144,144,40,party,()->act(()->team.toggle(build.species())));
        switch(dex){
            case 479 -> rotom(party);
            case 386 -> {
                guide("帷幕市  ·  陨石坑","带代欧奇希斯调查陨石。每块陨石固定对应一种形态。","中间坑恢复普通形态。配招中不再适用的招式会替换为可用招式。");
                String[] names={"普通","速度","攻击","防御"};
                for(var m:Meteor.values())option(m.ordinal(),m.label+"  ·  "+names[m.ordinal()],forms.meteor()==m,
                        ()->forms.investigate(m,party));
            }
            case 487,493 -> {
                boolean orb=dex==487;
                if(orb)guide("白金宝珠  ·  起源形态","携带白金宝珠变为起源形态，特性变为飘浮。取下恢复别种形态。",
                        "房主在地图天气中选「毁坏的世界」，本局无需宝珠也能变形。");
                else guide("多属性  ·  16 种石板","携带石板后，阿尔宙斯和制裁光砾变为对应属性。取下恢复一般属性。",
                        "选择道具后请确认携带，再保存配置。白金版没有可用的 ??? 石板。");
                ui.button(orb?"选择白金宝珠":"选择石板",365,352,322,43,GOLD,()->ui.formItems(dex,orb?"白金宝珠":"石板"));
                ui.button("取下携带物",703,352,322,43,CYAN,build.itemId()==0?null:()->act(()->team.apply(build.equip(0),-1)));
            }
            case 492 -> {
                guide("花之乐园与花苑镇  ·  葛拉西蒂亚花","命中注定相遇的陆上谢米须在队中，未濒死、未冰冻。可在 04:00–19:59 使用。",
                        "入夜、冰冻或移出队伍后恢复陆上形态。花可以重复使用。");
                visit(0,"花之乐园相遇",FATEFUL);
                visit(1,"花苑镇领取花",FLOWER);
                option(2,"使用葛拉西蒂亚花",forms.sky(),()->forms.useFlower(party,build.stat(arena.model.Training.Stat.HP),false,LocalDateTime.now()));
                ui.text(Forms.daylight(LocalDateTime.now())?"当前时段  ·  白天":"当前时段  ·  夜晚",735,428,18,CYAN);
            }
            case 351,421 -> {
                if(dex==351)guide("战斗中  ·  阴晴不定","大晴天变火属性，下雨变水属性，冰雹变冰属性。沙暴和雾没有专属形态。",
                        "阴晴不定失效时保留当前样子。换下或离开战斗后恢复普通形态。");
                else guide("战斗中  ·  晴天形态","招式大晴天或日照生效时绽放，属性仍为草。天气结束或离场后恢复阴天形态。",
                        "外形变化不依赖花之礼。特性有效时，晴天提升己方攻击与特防。");
                ui.text("可用招式",365,380,18,WHITE);
                int i=0;
                for(int move:new int[]{241,240,258})if(Roster.pool(build.species()).containsKey(move)){
                    ui.tab(Roster.move(move).name(),474+i++*151,358,137,43,build.ids().contains(move),null);
                }
                ui.button("前往配招",365,434,212,43,GOLD,()->ui.formMoves(dex));
            }
            case 412 -> {
                guide("结草儿  ·  场地练习","先入队，再让结草儿亲自打完单打练习。联机战和中途退出不会改变蓑衣。",
                        local?"草丛换草木，洞窟换砂土，桥上换垃圾。雪地、水面和沼泽同草丛。":"请从首页精灵仓库打开本页进行场地练习。");
                var terrain=new Terrain[]{Terrain.GRASS,Terrain.CAVE,Terrain.BRIDGE};
                String[] names={"草丛","洞窟","桥上"};
                for(int i=0;i<3;i++){
                    var where=terrain[i];
                    ui.button(names[i]+"练习",365+224*i,352,210,43,GOLD,local?()->ui.trainBurmy(where):null);
                }
                ui.tab("查看进化条件",365,416,210,43,false,()->select(413));
            }
            case 413 -> {
                var parent=team.current(412);
                guide("结草贵妇  ·  继承蓑衣","雌性结草儿达到 20 级后进化，进化时的蓑衣永久固定。当前队伍等级为 50 级。",
                        "进化获得的个体会换入 #413，保留 #412 的训练配置。性别可在携带设置中调整。");
                ui.text("结草儿  ·  "+parent.profile().sex()+"  ·  "+forms.cloak().label+"蓑衣",365,372,19,CYAN);
                ui.button("进化并换入",365,418,205,43,GOLD,()->act(()->forms.evolveBurmy(parent,50)));
                ui.tab("配置结草儿",589,418,205,43,false,()->ui.formMoves(412));
                ui.tab("场地练习",813,418,205,43,false,()->select(412));
            }
            case 422,423 -> {
                boolean shell=dex==422;
                guide("天冠山东西两侧  ·  "+(shell?"草丛":"冲浪"),"外观在遭遇时确定。探索会换入当地个体，不会改变原个体的外观。",
                        "无壳海兔达到 30 级可进化为同海域的海兔兽。当前队伍等级为 50 级。");
                String[] names={"212 号道路","213 号道路","205 号道路","218 号道路","212 号道路","213 号道路","224 号道路","湿原市","218 号道路","水脉市"};
                int start=shell?0:4;
                for(int i=start;i<(shell?4:10);i++){
                    var place=Encounter.values()[i];
                    option(i-start,names[i]+(i<2||i>=4&&i<8?"  ·  东海":"  ·  西海"),false,()->forms.encounter(place));
                }
                if(!shell)option(6,"进化当前无壳海兔",false,()->forms.evolveShellos(50));
            }
            case 201 -> unown();
            case 550 -> {
                guide("野蛮鲈鱼  ·  钓鱼遭遇","条纹由遭遇时决定。选择水域会换入对应条纹的个体。","红条纹和蓝条纹分别保留配招、训练与携带物。");
                option(0,"黑  ·  红条纹",!pet.isForm(),()->forms.fish(false));
                option(1,"白  ·  蓝条纹",pet.isForm(),()->forms.fish(true));
            }
            case 555 -> {
                guide("达摩狒狒  ·  战斗中变化","选择隐藏特性「达摩模式」，回合结束时 HP 低于一半会切换为火／超能。","HP 恢复至一半或以上、换下或结束对战时恢复普通模式。");
                for(int id:new int[]{0,161})option(id==0?0:1,id==0?"普通特性 · 强行":"隐藏特性 · 达摩模式",
                        build.profile().alternate()==id,()->{
                            if(id!=0&&!ui.teamFormat().hiddenAllowed(pet))throw new IllegalArgumentException("本赛制不能使用该隐藏特性");
                            team.apply(build.equip(build.profile().withAlternate(id)),-1);
                        });
            }
            case 585,586 -> {
                guide("合众四季  ·  按月份换季","1、5、9 月为春，2、6、10 月为夏，3、7、11 月为秋，4、8、12 月为冬。",
                        "入队、读档或在这里刷新时，同行精灵会跟随当前月份换季。仓库中保留原样。");
                option(0,"刷新同行精灵的季节",false,()->{
                    if(!party)throw new IllegalArgumentException("请先加入队伍");
                    forms.season(dex,LocalDateTime.now());
                });
            }
            case 641,642,645 -> {
                guide("丰饶之祠  ·  现形镜","黑２／白２  ·  在丰饶之祠取得现形镜，可对三云神反复使用。",
                        "切换形态会同时改变能力值和特性，原有配招和训练保留。");
                if(!forms.visited(REVEAL_GLASS))visit(0,"与灵兽土地云前往丰饶之祠",REVEAL_GLASS);
                else option(0,"使用现形镜  ·  "+(pet.isForm()?"化身形态":"灵兽形态"),false,()->forms.reveal(dex));
            }
            case 646 -> {
                guide("酋雷姆  ·  基因之楔","黑２／白２  ·  两只龙都需入队。合体后另一只暂时离队，分离需要一个空位。",
                        "可怕面孔和冰封世界将随形态换成对应的专属招式。");
                if(forms.fused()!=0)option(0,"使用基因之楔  ·  分离",false,()->team.splice(0));
                else {
                    option(0,"与捷克罗姆合体  ·  暗黑",false,()->team.splice(644));
                    option(1,"与莱希拉姆合体  ·  焰白",false,()->team.splice(643));
                }
            }
            case 647 -> {
                guide("誓约之林  ·  神秘之剑","黑２／白２  ·  调查岩石，学会神秘之剑并变成觉悟的样子。",
                        "未学会时将替换第一个招式。忘记神秘之剑并保存配置后恢复平常的样子。");
                option(0,"调查刻有剑痕的岩石",pet.isForm(),team::learnSword);
                ui.button("前往配招",703,352,322,43,GOLD,()->ui.formMoves(dex));
            }
            case 648 -> {
                guide("美洛耶塔  ·  战斗中变化","古老之歌至少命中一个目标时，在歌声和舞步形态之间切换。",
                        "免疫、隔音或强行阻止变化。换下或结束对战后恢复歌声形态。");
                ui.button("前往配招",365,352,322,43,GOLD,()->ui.formMoves(dex));
            }
            case 649 -> {
                guide("P2 实验室  ·  四种卡带","携带卡带可改变外观和高科技光炮的属性。取下后恢复一般属性。",
                        "水流、闪电、火焰、冰冻卡带分别对应水、电、火、冰。");
                ui.button("选择卡带",365,352,322,43,GOLD,()->ui.formItems(dex,"卡带"));
                ui.button("取下携带物",703,352,322,43,CYAN,build.itemId()==0?null:()->act(()->team.apply(build.equip(0),-1)));
            }
        }
        ui.rect(365,577,660,2,LINE);
        ui.fit(result.isEmpty()?"变化会自动保存。点击左侧编号查看其他条件。":result,365,608,17,655,result.isEmpty()?DIM:CYAN);
    }
    private void rotom(boolean party){
        guide("百代市  ·  洛托姆的房间","取得秘密钥匙，清空银河大厦，带洛托姆打开一楼隐藏门。",
                "进入电器会改变副属性并学会专属招式。先脱离再更换，脱离后恢复原配招。");
        if(!forms.visited(ROOM)){
            visit(0,"领取秘密钥匙",SECRET_KEY);visit(1,"清空银河大厦",CLEARED);visit(2,"打开隐藏门",ROOM);
            return;
        }
        for(var a:Appliance.values()){
            String types=Roster.get(Roster.byKey(a.key)).types();
            String label=a.label+" · "+types+(a.move==0?"":" · "+Roster.move(a.move).name());
            option(a.ordinal(),label,a==forms.appliance(),()->forms.investigate(a,party));
        }
    }
    private void unown(){
        guide("随意遗迹  ·  已见字母 "+forms.lettersSeen()+" / 26","主路依次向右上、左下、右上、左上、左上、左下。岔路随机遇见其余字母。",
                "见过 26 种字母后开通遗迹迷隧道。点击下方亮起的符号可换回已遇见的个体。");
        for(int i=0;i<6;i++){
            int room=i+2;
            ui.tab(room+" 室",365+111*i,340,102,38,false,()->explore(room));
        }
        ui.tab("探索岔路",365,390,322,39,false,()->explore(0));
        ui.button("隧道上层  ·  ! / ?",703,390,322,39,GOLD,forms.lettersSeen()==26?()->explore(8):null);
        for(int i=0;i<28;i++){
            int n=i,x=365+i%14*47,y=449+i/14*52;
            String sign=Forms.LETTERS.substring(i,i+1);
            if(forms.seen(i))ui.tab(sign,x,y,41,40,true,()->act(()->forms.selectUnown(n)));
            else {ui.slab(x,y,41,40,PANEL);ui.center(sign,x+20,y+20,17,DIM);}
        }
    }
    private void explore(int room){
        act(()->result="遇见了未知图腾 "+forms.explore(room,ThreadLocalRandom.current())+"，已登记并换入。");
    }
}
