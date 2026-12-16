package arena.client;

import arena.model.*;
import arena.model.State.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** 不依赖网络。逐招解码图集，再以可控时钟验证不同视角的战斗回放。 */
public final class FxTest {
    private static long now;
    private static Path output;
    private static void check(boolean condition,String reason){
        if(!condition)throw new AssertionError(reason);
    }
    private static void catalog()throws IOException{
        int atlases=0,poses=0,anchored=0,frames=0;
        for(int id=1;id<=467;id++){
            var clip=MoveFx.read(id);
            if(clip==null)continue;
            int end=0;
            boolean bitmap=false,placed=false,combined=false;
            for(var f:clip.frames()){
                check(f.end()>end,"帧时长错误 #"+id);
                if(f.sprite()!=null){
                    bitmap=true;
                    check(f.x()>=0&&f.y()>=0&&f.x()+f.sprite().getWidth()<=256&&f.y()+f.sprite().getHeight()<=144,"越界 #"+id);
                    stadiumEdges(id,clip,f);
                }
                if(f.anchor()!=MoveFx.Anchor.AUTO)placed=true;
                if(f.motion()!=null&&f.sprite()!=null)combined=true;
                end=f.end();
            }
            check(end==clip.duration()&&clip.at(1)==null,"时间轴错误 #"+id);
            check(bitmap,"缺少透明图集 #"+id);
            atlases++;
            frames+=clip.frames().length;
            if(combined)poses++;
            if(placed)anchored++;
        }
        check(atlases==387&&frames==26199&&anchored==56&&poses==10,"图集、状态提示或角色动作缺失");
        var cues=new HashSet<Integer>();
        for(int id=468;id<=559;id++)if(Roster.enabled(id)){
            int cue=MoveFx.cue(id);
            check(cue<468&&FxTest.class.getResource("/fx/"+cue+".tsv")!=null,"合众招式动效 "+id);
            cues.add(id);
        }
        check(cues.size()==89,"合众招式数");
        check(MoveFx.read(119)!=null&&MoveFx.read(267)!=null,"鹦鹉学舌和自然之力应有独立画面");
        check(MoveFx.read(137)==null,"原片缺失的招式应回退到基础动作");
        System.out.println("PASS 387 组透明图集、26,199 帧、56 组状态提示、10 组同步动作");
    }
    private static void stadiumEdges(int id,MoveFx.Clip clip,MoveFx.Frame f){
        for(int from=0;from<=1;from++){
            var event=new Event(from,1-from,0,"",Kind.ACTION,0,id);
            var scene=new MoveFx.Scene(f,actor(2,0,from),actor(2,0,1-from),event,clip.anchor());
            if(scene.coversField()){
                var tx=scene.fieldTransform(80);
                tx.translate(-f.x(),-f.y());
                var area=tx.createTransformedShape(new java.awt.Rectangle(256,144)).getBounds2D();
                check(area.contains(-80,60,1280,396),"竞技场全屏特效未覆盖两侧 #"+id);
                if(id==76)check(tx.getScaleY()>0&&tx.getShearY()==0,"日光束应竖直落下");
                continue;
            }
            var sprite=MoveFx.localSprite(f);
            int w=sprite.getWidth(),h=sprite.getHeight();
            for(int x=0;x<w;x++){
                if(f.y()==0)check((sprite.getRGB(x,0)>>>24)==0,"特效上缘 #"+id);
                if(f.y()+h==144)check((sprite.getRGB(x,h-1)>>>24)==0,"特效下缘 #"+id);
            }
            for(int y=0;y<h;y++){
                if(f.x()==0)check((sprite.getRGB(0,y)>>>24)==0,"特效左缘 #"+id);
                if(f.x()+w==256)check((sprite.getRGB(w-1,y)>>>24)==0,"特效右缘 #"+id);
            }
            if(f.x()+w/2>=10&&f.x()+w/2<246&&f.y()+h/2>=10&&f.y()+h/2<134)
                check(sprite.getRGB(w/2,h/2)==f.sprite().getRGB(w/2,h/2),"局部特效中心改变 #"+id);
            break; // 局部图只处理原片边缘，换边不会改变源图。
        }
    }
    private static void alignment(int move,int count,int viewer,int from,int to,double progress){
        var clip=MoveFx.prepare(move).join();
        var frame=clip.at(progress);
        var src=actor(count,viewer,from);
        var dst=actor(count,viewer,to);
        var event=new Event(from,to,0,"",Kind.ACTION,src.species(),move);
        var scene=new MoveFx.Scene(frame,src,dst,event,clip.anchor());
        var tx=scene.transform();
        tx.translate(-frame.x(),-frame.y());
        if(move==453){
            point(tx,74,111,src.x()+(src.ally()?1:-1)*src.size()*.15,src.y()-src.size()*.08);
            point(tx,190,63,dst.x(),dst.y());
        }else if(move==449){
            point(tx,188,72,dst.x(),dst.y());
        }else if(progress<.5){
            point(tx,64,108,src.x(),src.y());
        }else{
            point(tx,192,54,dst.x(),dst.y());
        }
    }
    private static MoveFx.Actor actor(int count,int viewer,int seat){
        var slot=ArenaPanel.DoubleSlot.of(viewer,seat);
        boolean ally=slot.ally();
        return count==2 ? new MoveFx.Actor(ally?270:839,ally?484:288,ally?266:203,ally,0)
                :new MoveFx.Actor(slot.x(),slot.foot(),slot.size(),ally,0);
    }
    private static void point(java.awt.geom.AffineTransform tx,int x,int y,double px,double py){
        var p=tx.transform(new java.awt.Point(x,y),null);
        check(p.distance(px,py)<.01,"特效锚点漂移 "+p+" / "+px+","+py);
    }
    private static void sunColumn(){
        var clip=MoveFx.prepare(76).join();
        for(int count:new int[]{2,4})for(int viewer=0;viewer<count;viewer++)for(int seat=0;seat<count;seat++){
            int from=seat^1,inset=count==2?80:0,top=count==2?10:0;
            var target=actor(count,viewer,seat);
            var event=new Event(from,seat,0,"",Kind.ACTION,0,76);
            for(double progress:new double[]{.27,.48,.53}){
                var scene=new MoveFx.Scene(clip.at(progress),actor(count,viewer,from),target,event,clip.anchor());
                var img=new BufferedImage(1120+inset*2,700+top*2,BufferedImage.TYPE_INT_ARGB);
                var g=img.createGraphics();
                g.translate(inset,top);scene.overlay(g,inset);g.dispose();
                if(progress==.27){
                    for(int y=60+top;y<(inset>0?720:456);y+=5)for(int x=0;x<img.getWidth();x+=3)
                        check((img.getRGB(x,y)>>>24)>190,"日光束闪光有缺口");
                }else{
                    int y=target.y()+top;
                    long sum=0,weighted=0;
                    for(int x=0;x<img.getWidth();x++){
                        int alpha=img.getRGB(x,y)>>>24;
                        sum+=alpha;weighted+=(long)alpha*x;
                    }
                    check(sum>0&&Math.abs((double)weighted/sum-target.x()-inset)<8,"日光束中心偏移");
                    if(count==4)check((img.getRGB(actor(count,viewer,seat^2).x(),y)>>>24)<30,"光柱覆盖相邻席位");
                }
            }
        }
        System.out.println("PASS 竞技场与双打各席位的日光束覆盖和光柱位置");
    }
    private static void positions(){
        for(int size:new int[]{2,4})for(int viewer=0;viewer<size;viewer++)
            for(int from=0;from<size;from++)for(int to=0;to<size;to++)if((from+to)%2!=0){
                alignment(453,size,viewer,from,to,.42);
                alignment(449,size,viewer,from,to,.72);
                alignment(313,size,viewer,from,to,.25);
                alignment(313,size,viewer,from,to,.8);
            }
        System.out.println("PASS 水流喷射起止点、制裁光砾中心、假哭与能力下降各席位定位");
    }
    private static void example(int move,int count,int viewer,int from,int to,double f,String name){
        var clip=MoveFx.prepare(move).join();
        check(clip!=null,"缺少特效 #"+move);
        var panel=new ArenaPanel(()->now);
        panel.setSize(1120,700);
        var units=new ArrayList<Unit>();
        int[] dex=switch(move){
            case 453 -> new int[]{9,217,395,448};
            case 449 -> new int[]{493,77,395,448};
            case 313 -> new int[]{136,114,395,448};
            default -> new int[]{move==85?25:392,389,395,448};
        };
        for(int i=0;i<count;i++){
            var build=Loadout.defaults(Roster.byDex(dex[i]));
            var pp=build.moves().stream().map(Roster.Move::uses).toList();
            var m=new Member(build,build.stat(Training.Stat.HP),"",pp);
            units.add(new Unit(i,"训练师"+(i+1),true,true,false,0,List.of(m)));
        }
        panel.update(null,new State("23580",count,Phase.BATTLE,1,-1,-1,viewer,units,List.of(),6));
        String text=units.get(from).pet().name()+" 使用了"+Roster.move(move).name()+"！";
        var e=new Event(from,to,0,text,Kind.ACTION,units.get(from).species(),move);
        var result=new State("23580",count,Phase.BATTLE,2,-1,-1,viewer,units,List.of(e),6);
        panel.update(null,State.decode(result.encode()));
        check(panel.playback.clip()==clip&&panel.playback.event().moveId()==move,"未按招式编号回放");
        now+=(long)(Math.min(1500,Math.max(440,clip.duration()))*1_000_000*f);
        BufferedImage image=UiTest.render(panel);
        if(output!=null)try{ImageIO.write(image,"png",output.resolve(name+".png").toFile());}
        catch(IOException ex){throw new UncheckedIOException(ex);}
        panel.playback.skipText();
        UiTest.render(panel);
        check(panel.playback.active(),"跳过了正在播放的特效");
        now+=State.TEXT_MS*1_000_000L;
        UiTest.render(panel);
        check(!panel.playback.active(),"播放未结束");
        var mouse=new java.awt.event.MouseEvent(panel,java.awt.event.MouseEvent.MOUSE_PRESSED,
                System.currentTimeMillis(),0,420,30,1,false,java.awt.event.MouseEvent.BUTTON1);
        panel.dispatchEvent(mouse);
        check(panel.getCursor().getType()!=java.awt.Cursor.HAND_CURSOR,"旧特效按钮仍可点击");
        var key=new java.awt.event.KeyEvent(panel,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_F,'f');
        for(var listener:panel.getKeyListeners())listener.keyPressed(key);
        panel.update(null,result);
        check(panel.playback.clip()==clip,"旧开关或快捷键关闭了特效");
        panel.leave();
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0)output=Files.createDirectories(Path.of(args[0]));
        catalog();
        positions();
        sunColumn();
        SwingUtilities.invokeAndWait(()->{
            example(53,2,0,0,1,.32,"fx-flame");
            example(53,2,1,0,1,.32,"fx-reverse");
            example(85,4,0,0,3,.24,"fx-double");
            example(39,2,0,0,1,.48,"fx-mask");
            example(93,4,3,2,1,.61,"fx-motion");
            example(453,2,0,0,1,.425,"fx-jet");
            example(453,2,1,0,1,.425,"fx-jet-reverse");
            example(453,4,1,0,3,.425,"fx-jet-double");
            example(449,2,0,0,1,.78,"fx-hole");
            example(449,4,1,0,3,.78,"fx-hole-reverse");
            example(313,2,0,0,1,.39,"fx-tears");
            example(313,4,1,0,3,.39,"fx-tears-reverse");
            example(313,4,0,0,3,.79,"fx-tears-status");
        });
        System.out.println("PASS 单双打招式编号同步、双方视角、动作回放、快进边界和特效常开");
    }
}
