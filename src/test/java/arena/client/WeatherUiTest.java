package arena.client;

import arena.model.*;
import arena.model.State.*;
import java.io.File;
import java.time.MonthDay;
import java.util.*;
import javax.swing.SwingUtilities;
import static arena.client.UiTest.*;
import static arena.model.Weather.*;

/** 用固定场景逐一验证天气绘制、选招提示与事件播放。 */
public final class WeatherUiTest {
    private static void require(boolean ok){if(!ok)throw new AssertionError("天气界面或回放不一致");}
    private static Unit unit(int seat,Loadout load,Weather w){
        var m=new Member(load,load.stat(Training.Stat.HP),"",load.moves().stream().map(Roster.Move::uses).toList());
        m=m.withForm(w.form(m.pet().dex(),load.profile().ability(m.pet())));
        return new Unit(seat,List.of("星旅人","晚霞","晨风","极光").get(seat),true,true,false,0,List.of(m));
    }
    private static State sample(Sky sky){
        Weather w=sky.effective();
        var list=new ArrayList<Unit>();
        list.add(unit(0,new Loadout(Roster.byDex(351),List.of(311,87,59,76)),w));
        list.add(unit(1,Loadout.defaults(Roster.byDex(sky.suppressed()?384:395)),w));
        if(w==SUN||w==RAIN||w==HAIL){
            list.add(unit(2,Loadout.defaults(Roster.byDex(421)),w));
            list.add(unit(3,Loadout.defaults(Roster.byDex(448)),w));
        }
        return new State("21557",list.size(),Phase.BATTLE,3,-1,-1,0,List.copyOf(list),List.of(),
                switch(w){case SUN -> 1;case SAND -> 4;case FOG -> 8;case HAIL -> 6;default -> 3;},
                new Climate.Setup(w==FOG?Climate.ROUTE_210:Climate.STANDARD,MonthDay.of(12,14),0),sky);
    }
    private static void previews(){
        var panel=panels[0]=new ArenaPanel(()->2_130_000_000L);
        panel.setSize(1120,700);
        for(var w:List.of(SUN,RAIN,SAND,HAIL,FOG,CLEAR)){
            var sky=w==CLEAR?new Sky(HAIL,3,true):new Sky(w,w==FOG?0:4,false);
            State s=sample(sky);
            panel.update(null,State.decode(s.encode()));
            require(get(0).equals(s));
            var m=MoveDetails.battleMove(Roster.move(311),w,s.self().current());
            require(m.power()==(w==CLEAR?50:100)&&m.type()==w.ballType);
            var img=render(panel);
            BattleHudTest.badge(img,GameArt.typeKey(w.ballType),s.size()==2?815:BattleHud.left(0)+15,s.size()==2?342:BattleHud.TOP+BattleHud.BADGE_Y);
            if(w!=CLEAR){
                var g=img.createGraphics();
                var stateCards=img.getRGB(0,80,542,120,null,0,542);
                panel.g=g;
                WeatherArt.details(panel,sky);
                g.dispose();
                require(Arrays.equals(stateCards,img.getRGB(0,80,542,120,null,0,542)));
                var layer=new java.awt.image.BufferedImage(1280,720,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                panel.g=layer.createGraphics();
                panel.g.translate(80,10);panel.stadium=true;
                WeatherArt.draw(panel,w,2_130_000_000L,0,710);
                panel.stadium=false;
                panel.g.dispose();panel.g=null;
                for(int y:new int[]{497,498,530,718})require((layer.getRGB(60,y)>>>24)>0);
            }
            save(w==CLEAR?"weather-blocked":"weather-"+w.art);
            // 在同一背景和时钟下对照天气被特性屏蔽时的画面。
            var suppressed=new Sky(sky.weather(),sky.turns(),true);
            panel.update(null,new State(s.code(),s.size(),s.phase(),s.round(),-1,-1,s.me(),
                    s.units(),List.of(),s.backgroundId(),s.setup(),suppressed));
            var blocked=render(panel);
            require((img.getRGB(559,164)==blocked.getRGB(559,164))==(w==CLEAR));
            panel.leave();
        }
        var before=sample(new Sky(FOG,0,false));
        var play=new Playback();
        var rain=new Sky(RAIN,5,false);
        var events=List.of(new Event(0,0,0,"发动招式"),new Event(-1,-1,0,"下雨",Kind.WEATHER,-1,0,rain),
                new Event(0,0,0,"阴晴不定",Kind.FORM,Roster.byKey("castform-rainy")),new Event(1,0,-5,"受击"));
        play.begin(before,events,0);
        require(play.sky.weather()==FOG);
        play.tick(2_000_000_000L);
        require(play.sky.equals(rain)&&play.visible(0,1).pet().has(Roster.Element.NORMAL));
        play.tick(4_000_000_000L);play.tick(6_000_000_000L);
        require(play.visible(0,1).pet().has(Roster.Element.WATER)&&play.visible(0,1).hp()==before.self().hp()-5);
        for(var pair:List.of(List.of("giratina","giratina-origin"),List.of("shaymin-sky","shaymin"))){
            var reserve=unit(0,Loadout.defaults(Roster.byKey(pair.get(0))),CLEAR).current()
                    .withForm(Roster.byKey(pair.get(1)));
            var u=new Unit(0,"训练师",true,false,false,0,List.of(before.self().current(),reserve));
            var start=new State("00000",2,Phase.BATTLE,1,-1,-1,0,List.of(u,before.at(1)),List.of());
            play.begin(start,List.of(new Event(0,0,0,"出场",Kind.DEPLOY,reserve.species())),0);
            require(play.visible(0,1).appearance()==reserve.appearance());
        }
        System.out.println("PASS 五种天气默认绘制、特性屏蔽、动态选招与形态回放");
    }
    static void hiddenOptions()throws Exception{
        var team=new TeamStore("隐藏特性测试");
        for(int dex:new int[]{497,184,609})team.toggle(Roster.byDex(dex));
        team.apply(team.current(497).equip(234).train(Training.DEFAULT.withEv(Training.Stat.SPEED,252)),0);
        team.write();
        SwingUtilities.invokeAndWait(()->{
            panels[0].leave();
            var p=panels[0]=new ArenaPanel(()->time);
            p.setSize(1120,700);p.name.setText(team.name);
            click(0,395,653);p.search.setText("梦特");checkWarehouseOrder(p);save("hidden-filter");
            for(String term:List.of("静电","一般皮肤","第二特性","引爆","唱反调")){
                p.search.setText(term);checkWarehouseOrder(p);
                if(term.equals("一般皮肤"))save("ordinary-filter");
            }
            for(int i=0;i<3;i++){
                click(0,928,292+i*50);click(0,945,71);click(0,806,207);
                save("hidden-"+i);click(0,955,73);click(0,930,614);
            }
            p.search.setText("497");click(0,620,600);save("hidden-stats");click(0,883,127);
            p.leave();
        });
        var saved=new TeamStore(team.name);saved.read();
        require(saved.current(497).profile().alternate()==126&&saved.current(497).itemId()==234
                &&saved.current(497).training().ev(Training.Stat.SPEED)==252);
        require(saved.current(184).profile().alternate()==157&&saved.current(609).profile().alternate()==23);
        System.out.println("PASS 普通与隐藏特性检索、三槽选择、原版未解锁、道具与训练保存");
    }
    static void abilityOptions()throws Exception{
        int species=Roster.byDex(184);
        var team=new TeamStore("特性选择");
        team.toggle(species);
        team.apply(team.build(species).equip(284),0);
        team.write();
        SwingUtilities.invokeAndWait(()->{
            panels[0].leave();
            var panel=panels[0]=new ArenaPanel(()->time);
            panel.setSize(1120,700);
            panel.name.setText(team.name);
            click(0,395,653);
        });
        for(int option:new int[]{680,530}){
            SwingUtilities.invokeAndWait(()->{
                click(0,928,292);click(0,945,71);click(0,option,207);
                if(option==680)save("ability-options");
                click(0,955,73);click(0,930,614);
            });
            var saved=new TeamStore(team.name);
            saved.read();
            var original=team.build(species);
            require(saved.build(species).equals(option==680?original.equip(original.profile().withAlternate(37)):original));
        }
        System.out.println("PASS 玛力露丽可选择大力士、改回厚脂肪并保留携带物");
    }
    static void duelWeather(int port)throws Exception{
        var dir=java.nio.file.Path.of(System.getProperty("starisles.saves"));
        var old=dir.resolve("57.v2-557.team");
        var data="castform:311,241,87,76;psyduck:56,58,94,347";
        java.nio.file.Files.writeString(old,data);
        SwingUtilities.invokeAndWait(()->{
            for(var panel:panels)panel.leave();
            for(int i=0;i<2;i++){
                panels[i]=new ArenaPanel(()->time);
                panels[i].setSize(1120,700);
            }
            var p=panels[0];p.name.setText("W");click(0,395,653);
            click(0,928,342);click(0,945,71);click(0,680,207);
            click(0,570,137);click(0,195,137);click(0,435,375);
            save("weather-ability");
            click(0,955,73);click(0,930,614);click(0,901,639);
            p.launchLocal("W",port,2,null,null);
        });
        waitUntil(s->s.self().party().size()==2,1);
        checkPreparation(1);
        var saved=new TeamStore("W");saved.read();
        require(saved.build(Roster.byDex(54)).profile().alternate()==13&&java.nio.file.Files.readString(old).equals(data));
        SwingUtilities.invokeAndWait(()->{
            click(0,682,29);click(0,250,286);
            panels[1].launchLocal("天气乙",port,2,get(0).code(),null);
        });
        waitUntil(s->s.units().size()==2&&s.setup().initial()==RAIN,2);
        checkPreparation(2);
        SwingUtilities.invokeAndWait(()->{panels[1].search.setText("129");click(1,110,313);});
        waitUntil(s->s.at(1).party().size()==1,2);
        SwingUtilities.invokeAndWait(()->{click(0,915,633);click(1,915,633);});
        waitUntil(s->s.phase()==Phase.BATTLE&&s.sky().weather()==RAIN&&s.at(0).pet().has(Roster.Element.WATER),2);
        SwingUtilities.invokeAndWait(()->{
            for(int i=0;i<2;i++){require(!panels[i].playback.active());click(i,985,631);}
            click(0,838,432);click(0,263,345);
            click(1,848,580);click(1,260,335);
        });
        waitUntil(s->s.round()==2&&s.sky().equals(new Sky(SUN,4,false))&&s.at(0).pet().has(Roster.Element.FIRE),2);
        finishPlayback(2);
        SwingUtilities.invokeAndWait(()->{
            click(0,68,666);click(0,662,235);
            click(1,848,580);click(1,260,335);
        });
        waitUntil(s->s.round()==3&&s.sky().equals(new Sky(SUN,3,true))&&s.at(0).pet().dex()==54,2);
        finishPlayback(2);
        SwingUtilities.invokeAndWait(()->{
            click(0,68,666);click(0,331,235);
            click(1,848,580);click(1,260,335);
        });
        waitUntil(s->s.round()==4&&s.sky().equals(new Sky(SUN,2,false))&&s.at(0).pet().has(Roster.Element.FIRE),2);
        finishPlayback(2);
        System.out.println("PASS 旧队伍保留、第二特性保存、双端开场雨、晴天变形、屏蔽换入和换出");
    }
    static void lobby()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            click(0,682,29);require(!panels[0].search.isVisible());
            click(0,262,505);
        });
        waitUntil(s->s.setup().initial()==FOG,4);
        SwingUtilities.invokeAndWait(()->{
            click(0,682,29);save("weather-maps");click(0,259,209);
        });
        waitUntil(s->s.setup().map()==Climate.STANDARD,4);
        System.out.println("PASS 大厅地图选择与四端同步");
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0){folder=new File(args[0]);folder.mkdirs();}
        SwingUtilities.invokeAndWait(WeatherUiTest::previews);
    }
}
