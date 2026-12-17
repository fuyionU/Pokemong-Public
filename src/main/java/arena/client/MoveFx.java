package arena.client;

import arena.model.State.Event;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;

/** 特效只参与本地回放，不改变命中、目标、伤害或联机计时。 */
final class MoveFx {
    private MoveFx(){}
    private static final Executor READER=Executors.newSingleThreadExecutor(task->{
        Thread thread=new Thread(task,"move-atlas-reader");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<Integer,CompletableFuture<Clip>> CACHE=new LinkedHashMap<>(8,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Integer,CompletableFuture<Clip>> e){
            return size()>6;
        }
    };
    private record Pose(int dx,int dy,float width,float height,float light,int left,int right,float alpha,boolean copy){
        static Pose read(String[] t,int k){
            return new Pose(Integer.parseInt(t[k]),Integer.parseInt(t[k+1]),Float.parseFloat(t[k+2]),
                    Float.parseFloat(t[k+3]),Float.parseFloat(t[k+4]),Integer.parseInt(t[k+5]),
                    Integer.parseInt(t[k+6]),Float.parseFloat(t[k+7]),t[k+8].equals("1"));
        }
    }
    private record Motion(float dim,int camera,Pose caster,Pose target,int copyX,int copyY,float alpha){}
    enum Anchor { AUTO, CASTER, TARGET, FIELD, PATH, BEAM, JET }
    record Frame(int end,BufferedImage sprite,int x,int y,Anchor anchor,Motion motion){}
    record Clip(Frame[] frames,int duration,Anchor anchor){
        Frame at(double progress){
            if(progress>=1)return null;
            int ms=(int)(progress*duration);
            for(Frame f:frames)if(f.end>ms)return f;
            return null;
        }
    }
    // The Unova pack supplies character frames only. Share an existing cue for each new
    // move while retaining the actual move ID for battle rules, narrative and targeting.
    static int cue(int id){
        return switch(id){
            case 468,489,526 -> 336;
            case 469,501 -> 182;
            case 470,471 -> 220;
            case 472,478 -> 356;
            case 473,485 -> 60;
            case 474,482,491 -> 188;
            case 475,508 -> 97;
            case 476 -> 266;
            case 477 -> 393;
            case 479 -> 88;
            case 480,509 -> 66;
            case 481,488,510,517,519,545,551,552,557,558 -> 53;
            case 483 -> 349;
            case 484,537,543 -> 34;
            case 486,521,528,550,559 -> 85;
            case 487,503,518 -> 55;
            case 490 -> 67;
            case 492,498,514 -> 185;
            case 493,494 -> 285;
            case 495 -> 227;
            case 496,497,547 -> 47;
            case 499 -> 123;
            case 500 -> 295;
            case 502 -> 271;
            case 504 -> 116;
            case 505 -> 135;
            case 506,539 -> 399;
            case 507,512 -> 17;
            case 515 -> 179;
            case 516 -> 217;
            case 520,536 -> 75;
            case 522,555 -> 304;
            case 523,529 -> 89;
            case 525,530 -> 407;
            case 527 -> 209;
            case 531 -> 93;
            case 532 -> 202;
            case 533,534,548 -> 163;
            case 535 -> 172;
            case 538 -> 151;
            case 541 -> 3;
            case 542 -> 16;
            case 544 -> 360;
            case 546 -> 324;
            case 524,549,553,554 -> 58;
            case 556 -> 333;
            default -> id;
        };
    }
    static synchronized CompletableFuture<Clip> prepare(int id){
        return CACHE.computeIfAbsent(cue(id),key->CompletableFuture.supplyAsync(()->{
            try{return read(key);}
            catch(IOException|RuntimeException e){
                System.err.println("无法读取招式特效 #"+key+"，沿用普通动作。"+e.getMessage());
                return null;
            }
        },READER));
    }
    static Clip read(int id)throws IOException{
        try(var stream=MoveFx.class.getResourceAsStream("/fx/"+id+".tsv")){
            if(stream==null)return null;
            var in=new BufferedReader(new InputStreamReader(stream,StandardCharsets.US_ASCII));
            String[] head=in.readLine().split(" ");
            var pages=new BufferedImage[Integer.parseInt(head[0])];
            for(int i=0;i<pages.length;i++){
                try(var page=MoveFx.class.getResourceAsStream("/fx/"+id+"-"+i+".png")){
                    pages[i]=ImageIO.read(page);
                }
            }
            int end=0,minCenter=256,maxCenter=0;
            var frames=new Frame[Integer.parseInt(head[1])];
            for(int i=0;i<frames.length;i++){
                String[] t=in.readLine().split("\t");
                end+=Integer.parseInt(t[0]);
                // 成片的图集与可选动作共用同一时间轴，不能互相覆盖。
                if(t.length!=9&&t.length!=32)throw new IOException("特效帧格式错误 #"+id);
                int page=Integer.parseInt(t[1]);
                var sprite=page<0?null:pages[page].getSubimage(Integer.parseInt(t[2]),Integer.parseInt(t[3]),
                        Integer.parseInt(t[4]),Integer.parseInt(t[5]));
                int x=Integer.parseInt(t[6]),y=Integer.parseInt(t[7]);
                Anchor anchor=Anchor.valueOf(t[8]);
                Motion motion=t.length==9?null:new Motion(Float.parseFloat(t[9]),Integer.parseInt(t[10]),
                        Pose.read(t,11),Pose.read(t,20),Integer.parseInt(t[29]),Integer.parseInt(t[30]),Float.parseFloat(t[31]));
                if(sprite!=null&&anchor==Anchor.AUTO){
                    int center=x+sprite.getWidth()/2;
                    minCenter=Math.min(minCenter,center);
                    maxCenter=Math.max(maxCenter,center);
                }
                frames[i]=new Frame(end,sprite,x,y,anchor,motion);
            }
            return new Clip(frames,end,placement(id,minCenter,maxCenter));
        }
    }
    // 同一段动画使用固定参照系，飞散粒子越过中线时不切换角色。
    // 独立的状态提示用帧内锚点，不能把“假哭”等两段局部动画当作跨场光束。
    private static Anchor placement(int id,int minCenter,int maxCenter){
        return switch(id){
            case 54,59,114,148,201,230,234,240,241,258,356,432 -> Anchor.FIELD;
            case 53,55,58,60,61,62,63,76,324,406,451 -> Anchor.BEAM;
            case 453 -> Anchor.JET;
            case 101,180,220,224,272,357,429 -> Anchor.PATH;
            case 25,99,348,376,400,449 -> Anchor.TARGET;
            case 248 -> Anchor.AUTO; // 预知未来先蓄力，间隔后在目标处命中。
            default -> minCenter<120&&maxCenter>145 ? Anchor.PATH
                    : minCenter+maxCenter<256 ? Anchor.CASTER : Anchor.TARGET;
        };
    }
    // Fixed-size shots have a hard cut at the edges of the original 256×144
    // canvas. Fade only that perimeter for local effects, never the atlas
    // crop around a particle. Reading the crop in source coordinates keeps
    // the same falloff as its bounding box moves between animation frames.
    private static final int[] EDGE={0,7,27,55,90,128,165,200,228,248};
    static BufferedImage localSprite(Frame frame){
        var src=frame.sprite;
        int w=src.getWidth(),h=src.getHeight(),x=frame.x,y=frame.y;
        if(x>=EDGE.length&&y>=EDGE.length&&x+w<=256-EDGE.length&&y+h<=144-EDGE.length)return src;
        var dst=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        int[] pixels=((DataBufferInt)dst.getRaster().getDataBuffer()).getData();
        src.getRGB(0,0,w,h,pixels,0,w);
        for(int row=0;row<h;row++){
            int vertical=Math.min(y+row,143-y-row);
            for(int col=0;col<w;col++){
                int distance=Math.min(vertical,Math.min(x+col,255-x-col));
                if(distance>=EDGE.length)continue;
                int i=row*w+col;
                int alpha=((pixels[i]>>>24)*EDGE[distance]+127)/255;
                pixels[i]=(pixels[i]&0xffffff)|(alpha<<24);
            }
        }
        return dst;
    }

    record Actor(int x,int foot,int size,boolean ally,int species){
        int y(){return foot-size/2;}
    }
    // 原始画面为 256×144，施术者和目标中心分别为 (64,108)、(192,54)。
    // 映射到实际座位，局部特效保持正向，跨场飞行的特效随两端相对位置旋转。
    record Scene(Frame frame,Actor caster,Actor target,Event event,Anchor anchor){
        int shake(){return frame.motion==null?0:frame.motion.camera*2;}
        void background(BattleCanvas panel){
            if(frame.motion!=null&&frame.motion.dim>0)
                panel.shade(-panel.inset(),-panel.topInset(),CanvasPanel.W+2*panel.inset(),panel.stadium?CanvasPanel.H+2*panel.topInset():481,
                        0x101630,(int)(frame.motion.dim*165));
        }
        boolean actor(Graphics2D g,int seat,boolean attacking){
            if(frame.motion==null||seat!=event.from()&&seat!=event.to())return false;
            boolean self=seat==event.from();
            Actor a=self?caster:target;
            Pose pose=self?frame.motion.caster:frame.motion.target;
            var sprite=GameArt.battleFrame(pose.copy?target.species:a.species,a.ally,attacking);
            if(pose.light!=1){
                var tint=new BufferedImage(sprite.getWidth(),sprite.getHeight(),BufferedImage.TYPE_INT_ARGB);
                Graphics2D layer=tint.createGraphics();
                layer.drawImage(sprite,0,0,null);
                layer.setComposite(AlphaComposite.SrcAtop.derive(Math.min(.88f,Math.abs(1-pose.light))));
                layer.setColor(pose.light>1?Color.WHITE:Color.BLACK);
                layer.fillRect(0,0,tint.getWidth(),tint.getHeight());
                layer.dispose();
                sprite=tint;
            }
            int w=Math.round(a.size*pose.width),h=Math.round(a.size*pose.height);
            int x=a.x-w/2+pose.dx*(a.ally?3:-3),y=a.y()-h/2+pose.dy*3;
            Composite old=g.getComposite();
            g.setComposite(AlphaComposite.SrcOver.derive(pose.alpha));
            if(pose.left!=0)g.drawImage(sprite,x+pose.left*3,y,w,h,null);
            if(pose.right!=0)g.drawImage(sprite,x+pose.right*3,y,w,h,null);
            g.setComposite(old);
            g.drawImage(sprite,x,y,w,h,null);
            return true;
        }
        void overlay(Graphics2D g,int inset){
            if(frame.motion!=null){
                Motion m=frame.motion;
                if(m.alpha>0){
                    var old=g.getComposite();
                    g.setComposite(AlphaComposite.SrcOver.derive(m.alpha));
                    int x=caster.x+(m.copyX-64)*(caster.ally?3:-3);
                    g.drawImage(GameArt.battleFrame(target.species,caster.ally,false),x-caster.size/2,
                            caster.foot-caster.size+(m.copyY-108)*3,caster.size,caster.size,null);
                    g.setComposite(old);
                }
            }
            var sprite=frame.sprite;
            if(sprite==null)return;
            if(event.moveId()==76&&coversField()){
                // The flash fills the field. Its narrowing shaft stays vertical on the
                // target. Only the outer flash margins change width between seats.
                sunlight(g,inset);
            }else if(inset>0&&coversField()){
                g.drawImage(sprite,fieldTransform(inset),null);
            }else{
                g.drawImage(inset>0?localSprite(frame):sprite,transform(),null);
            }
        }
        private void sunlight(Graphics2D g,int inset){
            int left=-inset,right=CanvasPanel.W+inset;
            int height=inset>0?CanvasPanel.H+BattleCanvas.MARGIN_Y:481;
            // x=188 is the centre of the column in the original 256-pixel atlas.
            // Give the middle 80 columns a constant scale, even at the far left seat.
            int radius=inset>0?160:130;
            int[] source={0,148,228,256};
            int[] dest={left,target.x-radius,target.x+radius,right};
            for(int i=0;i<3;i++){
                int w=dest[i+1]-dest[i];
                Graphics2D strip=(Graphics2D)g.create();
                strip.clipRect(dest[i],0,w,height);
                var tx=AffineTransform.getTranslateInstance(dest[i],0);
                tx.scale((double)w/(source[i+1]-source[i]),height/144.);
                tx.translate(frame.x-source[i],frame.y);
                strip.drawImage(frame.sprite,tx,null);
                strip.dispose();
            }
        }
        boolean coversField(){
            if(frame.anchor!=Anchor.AUTO)return frame.anchor==Anchor.FIELD;
            if(anchor==Anchor.FIELD)return true;
            // These source clips include full-screen speed lines, flashes or
            // rays. Keep them flat, including their transparent intro/outro.
            return switch(event.moveId()){
                case 38,76,200,318,344,366,429,466 -> true;
                default -> false;
            };
        }
        AffineTransform fieldTransform(int inset){
            var tx=new AffineTransform();
            boolean reverse=anchor!=Anchor.FIELD&&!caster.ally;
            // 镜光射击从近侧向远侧扩散，换边时一并反转纵向。日光束始终从上方落下。
            boolean flipY=reverse&&event.moveId()==429;
            int height=inset>0?CanvasPanel.H+BattleCanvas.MARGIN_Y:481;
            tx.translate(reverse?CanvasPanel.W+inset:-inset,flipY?height:0);
            tx.scale((reverse?-1:1)*(CanvasPanel.W+2*inset)/256.0,(flipY?-height:height)/144.0);
            tx.translate(frame.x,frame.y);
            return tx;
        }
        AffineTransform transform(){
            Anchor mode=frame.anchor==Anchor.AUTO?anchor:frame.anchor;
            var tx=new AffineTransform();
            boolean self=event.from()==event.to();
            int direction=caster.ally?1:-1;
            if(mode==Anchor.FIELD){
                tx.scale(CanvasPanel.W/256.0,481/144.0);
            }else if(!self&&(mode==Anchor.PATH||mode==Anchor.BEAM||mode==Anchor.JET)){
                boolean beam=mode==Anchor.BEAM,jet=mode==Anchor.JET;
                double startX=caster.x+direction*caster.size*(jet?.15:beam?.26:0);
                double startY=caster.y()-caster.size*(jet?.08:beam?.12:0);
                // 水流喷射按新版水束实际起止点对齐，避免两端相距较远时水束脱离目标。
                double x0=jet?74:beam?88:64, y0=jet?111:beam?113:108;
                double x1=jet?190:192, y1=jet?63:54;
                double dx=direction*(target.x-startX),dy=target.y()-startY;
                double scale=Math.hypot(dx,dy)/Math.hypot(x1-x0,y1-y0);
                tx.translate(startX,startY);
                tx.scale(direction,1);
                tx.rotate(Math.atan2(dy,dx));
                tx.scale(scale,Math.min(scale,(caster.size+target.size)/156.0));
                tx.rotate(Math.atan2(y0-y1,x1-x0));
                tx.translate(-x0,-y0);
            }else{
                boolean source=mode==Anchor.CASTER||
                        (mode!=Anchor.TARGET&&(self||frame.x+frame.sprite.getWidth()/2<128));
                Actor a=source?caster:target;
                tx.translate(a.x,a.y());
                double scale=a.size/68.0;
                double x=source?64:192, y=source?108:54;
                // 近排下方有旁白框，远排上方有标题栏。只缩放整个片段，不逐帧改变大小。
                if(event.moveId()==449){
                    x=188;y=72;
                    scale=Math.min(a.size/84.0,Math.min(a.y()-60,456-a.y())/44.0);
                }else if(event.moveId()==313&&source){
                    scale=Math.min(scale,Math.min((a.y()-60)/68.0,(456-a.y())/32.0));
                }
                tx.scale(direction*scale,scale);
                tx.translate(-x,-y);
            }
            tx.translate(frame.x,frame.y);
            return tx;
        }
    }
}
