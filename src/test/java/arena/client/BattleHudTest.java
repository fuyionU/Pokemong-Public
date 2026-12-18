package arena.client;

import arena.model.State;
import arena.model.Roster;
import arena.model.Format;
import arena.model.Loadout;
import java.util.List;
import java.io.File;
import java.awt.image.BufferedImage;
import java.awt.event.KeyEvent;
import java.nio.file.Files;
import javax.swing.SwingUtilities;
import static arena.client.UiTest.*;
import static java.awt.event.KeyEvent.*;

/** 在真实房间中用键盘完成练习。用独立时钟快进动画，不跳过房间校验。 */
public final class BattleHudTest {
    private static void check(boolean yes,String msg){if(!yes)throw new AssertionError(msg);}
    private static void key(int code,boolean down){
        var panel=panels[0];
        var e=new KeyEvent(panel,down?KEY_PRESSED:KEY_RELEASED,0,0,code,CHAR_UNDEFINED);
        for(var listener:panel.getKeyListeners()){
            if(down)listener.keyPressed(e);else listener.keyReleased(e);
        }
    }
    private static void press(int code){
        key(code,true);key(code,false);render(panels[0]);
        time+=400_000_000L;
    }
    private static void spring(){
        var spring=new BattleHud.Spring();
        check(spring.follow(0,0)==0,"焦点起始位置");
        double partial=spring.follow(270,50_000_000);
        check(partial>0&&partial<270&&spring.follow(0,50_000_000)==partial,"反向改选时跳帧");
        check(Math.abs(spring.follow(0,350_000_000))<1,"焦点未收敛");
        System.out.println("PASS 连续改选、反向移动和焦点收敛");
    }
    private static void textPages(){
        var moves=new java.util.HashSet<Roster.Move>();
        for(int i=0;i<Roster.ALL.size();i++)moves.addAll(Roster.pool(i).values());
        moves.add(Roster.STRUGGLE);
        check(MoveDetails.battleEffect(Roster.move(352)).contains("20%")&&
              MoveDetails.battleEffect(Roster.move(451)).contains("70%"),"追加效果与概率");
        var g=new BufferedImage(4,4,BufferedImage.TYPE_INT_RGB).createGraphics();
        try{
            for(double scale:new double[]{1,.75,1.5}){
                g.setTransform(java.awt.geom.AffineTransform.getScaleInstance(scale,scale));
                var fm=g.getFontMetrics(CanvasPanel.font(MoveRibbon.SIZE,true));
                for(int width:new int[]{493,594,644}){
                    int limit=width-MoveRibbon.LEFT-MoveRibbon.RIGHT;
                    for(var m:moves){
                        var pages=MoveRibbon.content(m,fm,limit);
                        String original=MoveDetails.battleEffect(m).replace(" ","");
                        check(!original.isBlank()&&String.join("",pages).replace(" ","").startsWith(original),
                                "详情被截断 "+m.name());
                        for(String line:pages){
                            check(!line.isBlank()&&fm.stringWidth(line)<=limit,"详情溢出 "+m.name()+" "+line);
                            check("。！？％%，、；".indexOf(line.charAt(0))<0,"标点出现在页首 "+line);
                        }
                    }
                }
                var parts=MoveRibbon.paginate("威力翻倍，10% 概率回复 1/2 HP，持续 2～5 回合。",fm,150);
                for(String token:List.of("10%","1/2 HP","2～5 回合"))
                    check(parts.stream().anyMatch(line->line.contains(token)),"数值被拆页 "+token);
            }
        }finally{g.dispose();}
        System.out.println("PASS "+moves.size()+" 种招式与版本、三种缩放、三档宽度、数值和标点分页");
    }
    private static void ribbon(){
        for(int seats:new int[]{2,4}){
            var p=panels[0]=new ArenaPanel(()->time);
            p.setSize(1120,700);
            var s=BattleAudioTest.sample(seats,0);
            var team=new java.util.ArrayList<>(s.units());
            var build=Loadout.defaults(Roster.byDex(448)).put(1,89).equip(287);
            var actor=new State.Member(build,s.self().hp(),"",build.moves().stream().map(Roster.Move::uses).toList(),
                    null,List.of(),0,false,"反射壁3  光墙4  讲究道具锁招",build.itemId(),false,-1);
            team.set(0,new State.Unit(0,"星旅人",true,true,false,0,List.of(actor)));
            var contest=new State.Contest(seats==4?Format.FULL:Format.FREE,1,1,0,0,false,false,-1,false,-1,
                    State.Surrender.NONE,0,-1);
            var state=new State(s.code(),seats,s.phase(),2,-1,-1,0,team,List.of(),1,s.setup(),s.sky(),List.of(),contest);
            var quake=Roster.move(89);
            check(!MoveDetails.partnerInRange(s,quake)&&MoveDetails.partnerInRange(state,quake)==(seats==4),
                    "地震须遵循赛制");
            check(MoveDetails.partnerInRange(s,Roster.move(222))==(seats==4),"震级范围");
            check(MoveDetails.scope(state,Roster.move(240)).equals("全场")&&
                  MoveDetails.scope(state,Roster.move(270)).equals(seats==4?"队友":"无队友"),"场地与辅助范围");
            check(MoveDetails.scope(state,Roster.move(85)).equals(seats==4?"指定单体":"单体")
                    &&!MoveDetails.partnerInRange(state,Roster.move(85)),"手选同伴不能显示群攻预警");
            if(seats==4)check(MoveDetails.scope(state,Roster.move(200)).equals("随机对手")
                    &&MoveDetails.scope(state,Roster.move(68)).equals("自动反击"),"自动目标提示");
            p.update(null,state);
            press(VK_2);
            var first=render(p);
            save("ribbon-item-"+seats);
            var ribbon=p.hud.ribbon;
            check(ribbon.counter().startsWith("1/"),"未从第一页开始");
            key(VK_V,true);key(VK_V,true);key(VK_V,false);
            check(ribbon.counter().startsWith("2/"),"按住 V 重复翻页");
            var second=render(p);
            // 场上精灵的待机帧独立播放，只逐像素比较指令区，排除“详情/返回”、页码和说明正文。
            for(int x=0;x<1120;x++)for(int y=seats==2?590:456;y<700;y++){
                int label=seats==2?533:432;
                if(x>=label&&x<label+83&&y>=654&&y<678)continue;
                if(x>=(seats==2?675:573)&&y>=(seats==2?662:666))continue;
                if(first.getRGB(x,y)!=second.getRGB(x,y))throw new AssertionError("翻页影响了其他信息 "+x+","+y);
            }
            check(get(0)==state,"翻页不能提交指令");
            click(0,781,680);
            check(!ribbon.counter().startsWith("2/"),"点击说明翻页");
            press(VK_4);
            check(ribbon.counter().startsWith("1/"),"改选后未回首页");
            press(VK_ENTER);press(VK_V);
            check(ribbon.counter().startsWith("2/"),"目标选择中翻页");
            press(VK_ESCAPE);
            check(ribbon.counter().startsWith("2/"),"退出瞄准仍应保留相同招式的页码");
            p.leave();
        }
        System.out.println("PASS 单双打持有物、范围预警、按键去重、鼠标翻页、目标和改选");
    }
    static void badge(BufferedImage frame,String key,int x,int y){
        BufferedImage source=CanvasPanel.image(key);
        for(int row=0;row<28;row++)for(int col=0;col<64;col++){
            int pixel=source.getRGB(col/2,row/2);
            if((pixel>>>24)==255)check(frame.getRGB(x+col,y+row)==pixel,"徽章被替换或着色 "+key);
        }
    }
    private static void pixelHud(ArenaPanel p){
        var frame=render(p);
        var self=get(0).self();
        for(int i=0;i<self.pp().size();i++){
            var move=self.current().moves().get(i);
            int y=BattleHud.courtSlot(i,0,false).y+18;
            badge(frame,GameArt.typeKey(move.type()),815,y);
            badge(frame,GameArt.categoryKey(move.category()),883,y);
        }
        badge(frame,GameArt.typeKey(self.pet().element()),325,BattlePlate.ALLY+47);
        int y=BattlePlate.ALLY+16;
        check((frame.getRGB(174,y-4)&0xffffff)==0xff423e&&
              (frame.getRGB(174,y+4)&0xffffff)==0xcad9ea&&
              (frame.getRGB(174,y+9)&0xffffff)==CanvasPanel.GOLD,"在场红白球或金线缺失");
        check((frame.getRGB(174,BattlePlate.TOP+16)&0xffffff)==0x030408,"对手空球位颜色错误");
        System.out.println("PASS 对战栏红白球、黑球、当前标记、原色属性和分类徽章");
    }
    private static int labelPixels(BufferedImage frame,int slot,int from,int to,int color){
        int count=0;
        for(int x=from;x<to;x++)for(int y=0;y<26;y++)
            if((frame.getRGB(BattleHud.left(slot)+x,BattleHud.TOP+BattleHud.EFFECT_Y+y)&0xffffff)==color)count++;
        return count;
    }
    private static void checkLabels(ArenaPanel p,int size){
        var frame=render(p);
        if(size==2){
            check((frame.getRGB(752,332)&0xffffff)==0x090d0b&&
                  (frame.getRGB(752,560)&0xffffff)==BattleHud.PAPER,"单打反黑焦点和白底普通招式");
            for(int slot:new int[]{0,3}){
                int count=0,y=BattleHud.courtSlot(slot,0,false).y;
                var effect=get(0).matchups().get(0).moves().get(slot);
                int expected=slot==0?switch(effect){
                    case SUPER->0xa6f1a8;case NORMAL->BattleHud.PAPER;default->0xffab93;
                }:switch(effect){
                    case SUPER->BattleHud.PINE;case NORMAL->BattleHud.MUTED;default->BattleHud.RUST;
                };
                for(int xx=970;xx<1110;xx++)for(int yy=y+35;yy<y+59;yy++)
                    if((frame.getRGB(xx,yy)&0xffffff)==expected)count++;
                check(count>40,"单打相性预览 "+slot);
            }
            return;
        }
        check((frame.getRGB(BattleHud.left(0)+175,BattleHud.TOP+10)&0xffffff)==BattleHud.TEXT
            &&(frame.getRGB(BattleHud.left(3)+8,BattleHud.TOP+10)&0xffffff)==BattleHud.PAPER,"黑底选中和白底普通招式");
        check(labelPixels(frame,0,10,127,BattleHud.PAPER)>40,"选中招式缺少普通效果");
        check(labelPixels(frame,3,10,127,BattleHud.RUST)>40,"钢对火应显示效果不好");
        if(size==4){
            check(labelPixels(frame,0,131,248,BattleHud.PAPER)>40,"格斗对第二个对手应显示效果不好");
            check(labelPixels(frame,3,131,248,BattleHud.MUTED)>40,"第二个对手的效果预览有误");
        }
    }
    private static void narration(){
        var s=get(0);
        var p=new ArenaPanel(()->time);
        p.setSize(1120,700);
        p.update(null,s);
        String line="A1 "+s.self().pet().name()+" 使用了神速！";
        var action=new State.Event(0,1,0,line,State.Kind.ACTION,s.self().species());
        p.playback.begin(s,java.util.List.of(action),time);
        var first=render(p);
        p.playback.skipText();
        var skipped=render(p);
        int ink=0;
        for(int y=622;y<684;y++)for(int x=187;x<1000;x++){
            if((first.getRGB(x,y)&0xffffff)==BattleHud.PAPER)ink++;
            check(first.getRGB(x,y)==skipped.getRGB(x,y),"快进时旁白提前消失");
        }
        check(ink>400&&p.playback.active(),"动作期间旁白缺失");
        p.leave();
        System.out.println("PASS 快进保留动作期间的战斗旁白");
    }
    private static void practice(int size)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            ArenaPanel p=panels[0]=new ArenaPanel(()->time);
            p.setSize(1120,700);
            if(size==2){
                // 固定构筑，避免击掌奇袭阻断测试中指定的神速。
                p.practiceTeams.setSeed(2);
                click(0,770,447);click(0,221,646);
            }else p.practice(4);
        });
        waitUntil(s->s.size()==size&&s.phase()==State.Phase.BATTLE,1);
        SwingUtilities.invokeAndWait(()->{
            var p=panels[0];
            render(p);
            check(arena.model.Trainer.RIVALS.contains(get(0).at(1).trainer()),"人机对手须为 NPC");
            if(size==4)check(get(0).at(2).trainer()==arena.model.Trainer.PROFESSOR_JUNIPER&&
                    get(0).at(1).trainer()!=get(0).at(3).trainer(),"人机双打阵容");
            press(VK_ENTER);
            save("practice-"+size);
            checkLabels(p,size);
            if(size==2){pixelHud(p);narration();}
            press(VK_4);save("practice-effect-"+size);press(VK_1);
            press(VK_H);press(VK_V);
            check(!p.hd,"战场切换失败");
            press(VK_V);press(VK_V);press(VK_ESCAPE);
            check(p.hd&&p.bridge,"未回到夜桥");
            press(VK_L);press(VK_ENTER);
            press(VK_Q);save("practice-team");
            press(VK_RIGHT);press(VK_ESCAPE);
            click(0,1050,31);save("settings-"+size);
            press(VK_ENTER);press(VK_V);check(!p.hd,"设置未打开对战手册");
            press(VK_V);press(VK_V);press(VK_ESCAPE);
            press(VK_ESCAPE);press(VK_DOWN);press(VK_ENTER);save("leave-"+size);press(VK_ENTER); // 离开默认取消
            p.setSize(840,600); // 画布缩放到 75%，上下另有留白
            render(p);
            p.dispatchEvent(new java.awt.event.MouseEvent(p,java.awt.event.MouseEvent.MOUSE_PRESSED,
                    0,0,size==2?778:511,size==2?429:38+(BattleHud.TOP+BattleHud.EFFECT_Y+13)*3/4,1,false,java.awt.event.MouseEvent.BUTTON1)); // 缩放后第三项的相性提示
            p.setSize(1120,700);
            press(VK_LEFT);
            key(VK_ENTER,true);key(VK_ENTER,true);key(VK_ENTER,false);
            press(VK_ESCAPE);
            check(!get(0).self().locked()&&get(0).round()==1,"按键连发误提交");
            press(VK_ENTER);
            if(size==4)press(VK_RIGHT);
            save("practice-target-"+size);
            if(size==4){
                var frame=render(p);
                check(labelPixels(frame,1,10,127,CanvasPanel.GOLD)==0&&labelPixels(frame,1,131,248,CanvasPanel.GOLD)>100,
                        "效果框应跟随键盘切换到第二个对手");
                press(VK_RIGHT);
                save("practice-target-ally");
                frame=render(p);
                check(labelPixels(frame,1,10,248,CanvasPanel.GOLD)==0,"选中同伴时不应高亮对手的相性");
                press(VK_LEFT);
            }
            press(VK_ENTER);
        });
        waitUntil(s->s.round()>1||s.phase()!=State.Phase.BATTLE,1);
        int target=size==4?3:1;
        check(get(0).events().stream().anyMatch(e->e.kind()==State.Kind.ACTION&&e.from()==0
                &&e.moveId()==245&&e.to()==target),"键盘未选中指定目标或招式");
        SwingUtilities.invokeAndWait(()->save("practice-narration-"+size));
        finishPlayback(1);
        // A critical hit can knock out our lead too. Confirm the first
        // reserve before waiting for the next turn, just like a real player.
        if(get(0).self().needsReplacement()){
            SwingUtilities.invokeAndWait(()->press(VK_ENTER));
            waitUntil(s->s.self().active()==1,1);
        }
        // Drain any CPU deployment before testing the next turn's swap keys.
        waitUntil(s->s.phase()==State.Phase.BATTLE&&s.round()>1,1);
        finishPlayback(1);
        SwingUtilities.invokeAndWait(()->{
            press(VK_L);save("practice-log-"+size);press(VK_ESCAPE);
            press(VK_Q);
            // When the lead fainted, slot 2 is already the first eligible reserve.
            if(get(0).self().active()==1)press(VK_LEFT);
            press(VK_RIGHT);press(VK_ENTER);
        });
        waitUntil(s->s.self().active()==2,1);
        finishPlayback(1);
        // 轮转上场的成员可能在同一回合被集火击倒。先完成强制补位，确保点击的是设置。
        if(get(0).self().needsReplacement()){
            SwingUtilities.invokeAndWait(()->press(VK_ENTER));
            waitUntil(s->s.self().active()!=2&&s.self().current().hp()>0,1);
        }
        waitUntil(s->s.phase()==State.Phase.BATTLE&&s.round()>=3,1);
        finishPlayback(1);
        SwingUtilities.invokeAndWait(()->{
            check(get(0).contest().surrender()==State.Surrender.SOLO,"电脑搭档不参与投票");
            click(0,1050,31);click(0,455,459);
        });
        waitUntil(s->s.phase()==State.Phase.END&&s.winner()==1,1);
        check(get(0).events().stream().anyMatch(e->e.text().contains("投降")),"单人直接投降");
        if(size==2){
            finishPlayback(1);
            SwingUtilities.invokeAndWait(()->{
                save("rival-result");click(0,720,617);save("rival-save");click(0,860,267);
            });
            var store=new TeamStore(panels[0].name.getText());
            check(store.open(1)!=null&&store.open(1).size()==3&&store.open(0).size()==0,"结算页只另存电脑队");
            store.removeSlot(1);
            System.out.println("PASS 练习结算页收藏电脑报名队，保留主队");
        }
        SwingUtilities.invokeAndWait(()->panels[0].leave());
        System.out.println("PASS "+size+" 人练习赛、按键去重、换图、选招、选目标、记录和换人");
    }
    private static void fieldTraining()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            var panel=panels[0]=new ArenaPanel(()->time);
            panel.setSize(1120,700);panel.name.setText("蓑衣测试");
            click(0,395,653);panel.search.setText("412");click(0,110,313);
            click(0,500,599);save("forms-burmy");click(0,665,370);
        });
        waitUntil(s->s.phase()==State.Phase.BATTLE,1);
        SwingUtilities.invokeAndWait(()->press(VK_ENTER));
        for(int i=0;i<30&&get(0).phase()!=State.Phase.END;i++){
            int round=get(0).round();
            SwingUtilities.invokeAndWait(()->{press(VK_1);press(VK_ENTER);press(VK_ENTER);});
            waitUntil(s->s.phase()==State.Phase.END||s.round()!=round,1);
            finishPlayback(1);
        }
        int sandy=arena.model.Roster.byKey("burmy-sandy");
        check(get(0).phase()==State.Phase.END&&get(0).self().appearance()==sandy,"场地结算");
        SwingUtilities.invokeAndWait(()->{
            save("forms-field-end");press(VK_ENTER);save("forms-field-return");
            click(0,943,75);check(panels[0].search.isVisible(),"场地练习未返回仓库");
            panels[0].leave();
        });
        var store=new TeamStore("蓑衣测试");store.read();
        check(store.size()==1&&store.at(0)==sandy,"结草儿练习结果未保存");
        System.out.println("PASS 仓库发起洞窟单打、结草儿出场、战后更换蓑衣与读档");
    }
    private static void voteDisplay(){
        var mate=BattleAudioTest.sample(4,0).at(2);
        class VoteCanvas extends BattleCanvas {
            int seconds;
            boolean agree;
            final BattleDialogs dialogs=new BattleDialogs(this);
            @Override void draw(){dialogs.vote(mate,seconds,agree,()->{},()->{});}
        }
        var panel=new VoteCanvas();
        panel.setSize(1120,700);
        var image=new BufferedImage(1120,700,BufferedImage.TYPE_INT_RGB);
        for(int seconds:new int[]{20,6,5,1,0}){
            panel.seconds=seconds;
            panel.agree=seconds==5;
            var g=image.createGraphics();
            try{panel.paint(g);}finally{g.dispose();}
            for(int i=0;i<20;i++){
                int color=image.getRGB(606+i*8,240)&0xffffff;
                int expected=i>=seconds?0x414947:seconds>5?BattleHud.ACCENT:0xff8070;
                check(color==expected,"投票倒计时分格或末五秒颜色错误 "+seconds+" / "+i);
            }
            check((image.getRGB(panel.agree?790:510,426)&0xffffff)==BattleHud.DEEP,"投票选中背景");
        }
        System.out.println("PASS 投票二十格倒计时、末五秒警示、拒绝和同意焦点");
    }
    private static void meter(){
        check(BattlePlate.health(101,200)==BattlePlate.GREEN&&BattlePlate.health(100,200)==BattlePlate.AMBER&&
              BattlePlate.health(41,200)==BattlePlate.AMBER&&BattlePlate.health(40,200)==BattlePlate.RED,"半血、红血临界值");
        for(int w:new int[]{105,247}){
            check(BattlePlate.fill(1,362,w)==3&&BattlePlate.fill(0,362,w)==0&&BattlePlate.fill(362,362,w)==w,"空槽与最低可见宽度");
            int previous=0;
            for(int n=0;n<=362;n++){
                int width=BattlePlate.fill(n,362,w);
                check(width>=previous&&width<=w,"血量宽度必须单调");
                previous=width;
            }
        }
        for(int seats:new int[]{2,4})for(int me=0;me<seats;me++){
            var state=BattleAudioTest.sample(seats,me);
            var play=new Playback();
            int target=me^1;
            play.begin(state,java.util.List.of(new State.Event(me,target,-50,"受击"),
                    new State.Event(target,target,19,"回复")),0);
            check(play.trail(target,550_000_000L)==state.at(target).hp()&&
                    play.visible(target,play.progress(550_000_000L)).hp()<state.at(target).hp()&&
                    play.trail(me,550_000_000L)==0,"受击拖影须跟随目标");
            check(play.trail(target,920_000_000L)==state.at(target).hp()-50,"拖影未追上当前值");
            play.skipText();play.tick(920_000_000L);
            check(play.trail(target,950_000_000L)==0,"回复带有上次受击拖影");
        }
        System.out.println("PASS 单双打所有视角 HP 阈值、1 HP、空槽、拖影和快进");
    }
    public static void main(String[] args)throws Exception{
        var saves=Files.createTempDirectory("practice-");
        System.setProperty("starisles.saves",saves.toString());
        if(args.length>0){folder=new File(args[0]);folder.mkdirs();}
        spring();meter();textPages();SwingUtilities.invokeAndWait(BattleHudTest::voteDisplay);
        SwingUtilities.invokeAndWait(BattleHudTest::ribbon);
        practice(2);
        practice(4);
        try(var files=Files.list(saves)){check(files.findAny().isEmpty(),"练习不应写入存档");}
        fieldTraining();
    }
}
