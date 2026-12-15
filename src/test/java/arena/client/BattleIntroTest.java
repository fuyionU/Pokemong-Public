package arena.client;

import arena.model.State;
import arena.model.Trainer;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

import static arena.client.UiTest.*;

/** Check the actual alpha layer, independent of the 3D scene and wall clock. */
final class BattleIntroTest {
    private static BufferedImage draw(ArenaPanel p,State s,int ms){
        var frame=new BufferedImage(1120,700,BufferedImage.TYPE_INT_ARGB);
        p.g=frame.createGraphics();
        try{
            p.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            BattleIntro.draw(p,s,ms);
        }finally{p.g.dispose();p.g=null;}
        return frame;
    }
    private static void check(boolean test,String why){if(!test)throw new AssertionError(why);}
    private static void checkArt(BufferedImage rendered,BufferedImage strip,int frame,int side,int x,int y){
        int points=0;
        for(int j=0;j<side;j++)for(int i=0;i<side;i++){
            var c=strip.getRGB(frame*side+i,j);
            if((c>>>24)==0 || y+j*3>=520)continue;
            check(rendered.getRGB(x+3*i+1,y+3*j+1)==c,"角色或朝向错误，帧 "+frame+" 坐标 "+i+","+j);
            points++;
        }
        check(points>300,"立绘内容缺失");
    }
    /** Sample the apex and the release on both throws, away from the HUD. */
    private static void checkBall(ArenaPanel p,State s,boolean ally,boolean opening){
        int start=ally?BattleIntro.RELEASE:BattleIntro.FOE_THROW;
        var actual=draw(p,s,start+(opening?418:220));
        int x=ally?(opening?268:249):(opening?836:810);
        int y=ally?(opening?334:236):(opening?168:81);
        int diameter=ally?(opening?42:45):(opening?36:34);
        var expected=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        var g=expected.createGraphics();
        try{
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            if(opening){
                double f=(.95-.78)/.22;
                CaptureBall.draw(g,64,64,diameter,ally,f*f*(3-2*f));
            }else CaptureBall.throwing(g,64,64,diameter,ally,.5);
        }finally{g.dispose();}
        check(opaque(expected)>500,"投出的球没有正确渲染");
        for(int j=0;j<128;j++)for(int i=0;i<128;i++){
            int color=expected.getRGB(i,j);
            if((color>>>24)!=0)check(actual.getRGB(x+i-64,y+j-64)==color,"投球应使用立体球并在出场前翻盖");
        }
    }
    private static State.Unit actor(State.Unit u,Trainer t){
        return new State.Unit(u.seat(),u.name(),true,true,false,0,u.party(),0,false,t);
    }
    static void run(){
        var p=panels[0]=new ArenaPanel();
        p.setSize(1120,700);
        int[] times={2550,2840,3030,3200,3370};
        for(int i=0;i<4;i++){
            Trainer self=Trainer.PLAYERS.get(i),foe=Trainer.PLAYERS.get((i+1)%4);
            click(0,105+144*i,576);
            check(p.selectedTrainer==self,"首页选择角色");
            p.stadium=true;
            for(int me=0;me<2;me++){
                var sample=BattleAudioTest.sample(2,me);
                var a=actor(sample.at(0),me==0?self:foe);
                var b=actor(sample.at(1),me==1?self:foe);
                var s=State.decode(new State("11111",2,State.Phase.BATTLE,1,-1,-1,me,List.of(a,b),List.of()).encode());
                p.update(null,s);
                var before=draw(p,s,940);
                var front=CanvasPanel.image("trainers/"+foe.key);
                checkArt(before,front,front.getWidth()/80-1,80,719,46);
                check(opaque(before.getSubimage(0,250,540,270))==0,"迎战前不应显示我方");
                var strip=CanvasPanel.image("trainers/"+self.key+"_back");
                check(strip.getWidth()==640&&strip.getHeight()==128,"背面投球拆件尺寸");
                for(int j=0;j<times.length;j++){
                    check(BattleIntro.pose(times[j])==j,"投球帧顺序");
                    var during=draw(p,s,times[j]);
                    if(j==0)checkArt(during,strip,0,128,-18,182);
                    if(j==4)check((during.getRGB(234,215)>>>24)!=0,"抛出精灵球");
                }
                for(boolean ally:new boolean[]{false,true}){
                    checkBall(p,s,ally,false);
                    checkBall(p,s,ally,true);
                }
                var after=draw(p,s,4200);
                check(opaque(after.getSubimage(0,208,131,BattlePlate.ALLY-208))==0,"左侧退场后仍有残影");
                check(opaque(after.getSubimage(140,221,260,263))>1000,"己方宝可梦未登场");
                check(opaque(after.getSubimage(740,85,200,205))>1000,"对手宝可梦未登场");
                p.leave();
            }
        }
        for(Trainer npc:Trainer.RIVALS){
            var im=CanvasPanel.image("trainers/"+npc.key);
            check(im.getHeight()==80&&im.getWidth()%80==0&&opaque(im)>300,"NPC 正面素材 "+npc.key);
        }
        check(BattleIntro.pose(1900)==-1&&BattleIntro.pose(3900)==-1,"开场阶段边界");
        p.leave();
        System.out.println("PASS 双方视角、四种角色正背面、五个投球姿势、六位 NPC、双方立体投球与翻盖、先后出场与离场");
    }
}
