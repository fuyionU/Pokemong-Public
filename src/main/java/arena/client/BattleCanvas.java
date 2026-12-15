package arena.client;

import arena.model.State.Unit;
import arena.model.Roster;
import java.awt.*;
import java.awt.image.BufferedImage;

/** 战斗共用的像素图形。坐标均以逻辑画布为准。 */
abstract class BattleCanvas extends CanvasPanel {
    static final int EDGE=0x142034, MINT=0x76ffbe, SNOW=0xfffdf3;
    // 队伍栏使用平面图标。场上的投球和回收共用 CaptureBall。
    private static final int[] BALL_WIDTH={4,8,10,12,14,14,16,16,16,16,14,14,12,10,8,4};
    private static final BufferedImage EMPTY=makeBall(false), FILLED=makeBall(true);
    private static BufferedImage makeBall(boolean full){
        BufferedImage out=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int a=Math.min(x,15-x),b=Math.min(y,15-y);
            if(a<8-BALL_WIDTH[y]/2)continue;
            int rgb=0x101421;
            if(a==8-BALL_WIDTH[y]/2||b==8-BALL_WIDTH[x]/2)rgb=0x101421;
            else if(a==9-BALL_WIDTH[y]/2||b==9-BALL_WIDTH[x]/2)rgb=y<8?0xffffff:0xc5cbd6;
            else if(!full)rgb=0x030408;
            else if(a>=6&&b>=6&&a+b>=13)rgb=0xffffff;
            else if(a<5||b<5||a+b<11){
                if(y<7)rgb=(x<7&&y==4)?0xffb3a5:y<5?0xff423e:0xdd1d38;
                if(y>8)rgb=y>11?0xcad9ea:0xffffff;
            }
            out.setRGB(x,y,0xff000000|rgb);
        }
        return out;
    }
    void ballIcon(int cx,int cy,int size,boolean full){
        g.drawImage(full?FILLED:EMPTY,cx-size/2,cy-size/2,size,size,null);
    }
    void balls(Unit u,int x,int y,int size,int step,boolean reverse,boolean opening){
        for(int i=0;i<Roster.LIMIT;i++){
            int cx=x+step*(reverse?Roster.LIMIT-1-i:i);
            boolean filled=u.online()&&(i<u.party().size()?u.party().get(i).hp()>0:i<u.party().size()+u.hidden());
            ballIcon(cx,y,size,filled);
            if(!opening&&filled&&i==u.active())rect(cx-size/3,y+size/2+1,size*2/3,2,GOLD);
        }
    }
    void outline(String text,int x,int y,int size,int color){
        int d=size>=30?3:size>=22?2:1;
        for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)
            if(i!=0||j!=0)bold(text,x+i*d,y+j*d,size,EDGE);
        bold(text,x,y,size,color);
    }
    final BattleHud hud=new BattleHud(this);
    boolean hd=true,bridge;
    // 星涧驿在同一窗口的底层渲染三维场地。
    static final int MARGIN_X=80,MARGIN_Y=10;
    boolean stadium,pairedCourt;
    int inset(){return stadium?MARGIN_X:0;}
    int topInset(){return stadium?MARGIN_Y:0;}
    @Override void shade(int x,int y,int w,int h,int rgb,int alpha){
        if(stadium&&x==0&&y==0&&w==W&&h==H)
            super.shade(-MARGIN_X,-MARGIN_Y,W+2*MARGIN_X,H+2*MARGIN_Y,rgb,alpha);
        else super.shade(x,y,w,h,rgb,alpha);
    }
    void field(int id,boolean doubles){
        if(stadium)return;
        if(hd){
            var bg=bridge?NightBridge.field():Meadow.hd(id).field();
            g.drawImage(bg,0,0,null);
            // 高清场地的旧画面止于 540。保持站位不变，只延展最下方的虚焦地面。
            int end=bg.getHeight();
            if(!doubles&&end<H)g.drawImage(bg,0,end-64,W,H,0,end-64,W,end,null);
        }
        else g.drawImage(Meadow.scene(id,doubles).field(),0,0,W,H,null);
    }
    // 切角底板，指向被标记的精灵。
    private void ribbon(int x,int y,int w,int h,boolean ally,int color){
        for(int offset=0;offset<h;offset+=3){
            int inset=3*(offset/3);
            rect(x+(ally?inset:0),y+offset,w-inset,Math.min(3,h-offset),color);
        }
    }
    void openingRow(Unit u,boolean ally,boolean doubles,int y,int slide){
        int size=doubles?32:48,step=doubles?38:57;
        int x=ally?W-475+slide:-slide;
        int accent=ally?MINT:GOLD;
        int start=x+(ally?64:40);
        ribbon(x,y+size/2+5,475,15,ally,EDGE);
        ribbon(x+(ally?40:0),y+size/2+8,435,4,ally,ally?0x49cddd:0xf6ac55);
        String name=Roster.seat(u.seat())+"  "+u.name();
        outline(name,start,y-size/2-22,doubles?24:36,SNOW);
        int first=start+size/2;
        balls(u,first,y,size,step,!ally,true);
        outline((u.party().size()+u.hidden())+"/6",start+step*6+10,y,24,accent);
    }
    private static double smooth(double t){
        t=Math.max(0,Math.min(1,t));
        return t*t*(3-2*t);
    }
    private void glow(int x,int y,int r,double opacity){
        if(opacity<=0||r<1)return;
        var previous=g.getPaint();
        g.setPaint(new RadialGradientPaint(x,y,r,new float[]{0,.48f,1},
                new Color[]{new Color(255,234,214,(int)(155*opacity)),
                        new Color(255,165,164,(int)(101*opacity)),new Color(240,125,157,0)}));
        g.fillOval(x-r,y-r,2*r,2*r);
        g.setPaint(previous);
    }
    /** 球盖完全打开后光扇从精灵一侧收拢，球口与扇尖使用同一个锚点。 */
    void recall(Unit u,int x,int foot,int size,boolean ally,boolean pair,double f){
        int cy=foot-size/2;
        int diameter=pair?38:48;
        int bx=x+(ally?-1:1)*(pair?88:153),by=Math.min(415,foot-diameter/2-4);
        if(stadium&&ally&&!pair)by=Math.min(by,BattlePlate.ALLY-diameter/2-14);
        double alpha=smooth(f/.18)*(1-smooth((f-.91)/.09));
        double open=smooth((f-.13)/.20)*(1-smooth((f-.74)/.15));
        double fold=smooth((f-.37)/.31);
        double light=smooth(f/.29)*(1-smooth((f-.51)/.18));
        double drawIn=smooth((f-.51)/.26);
        double energy=smooth((f-.28)/.13)*(1-smooth((f-.70)/.08));
        Composite old=g.getComposite();
        if(fold<1){
            int w=Math.max(1,(int)(size*(1-.91*fold)));
            int px=x+(int)((bx-x)*drawIn),py=cy+(int)((by-cy)*drawIn);
            g.setComposite(AlphaComposite.SrcOver.derive((float)(1-fold)));
            duelPet(u.appearance(),px,py+w/2,w,ally,false,false);
            g.setComposite(old);
        }
        glow(x,cy,(int)(size*(.59-.3*fold)),light);
        if(alpha>0){
            int d=(int)Math.round(diameter*(.80+.20*alpha));
            g.setColor(new Color(0,23,42,(int)(65*alpha)));
            g.fillOval(bx-d/2,by+d/2-2,d,Math.max(4,d/6));
            g.setComposite(AlphaComposite.SrcOver.derive((float)alpha));
            CaptureBall.draw(g,bx,by,d,ally,open);
            g.setComposite(old);
        }
        if(energy>0){
            fan(bx,by,x,cy,size,energy,drawIn,f);
            double core=smooth((f-.42)/.16)*(1-smooth((f-.71)/.07));
            int px=(int)(x+(bx-x)*drawIn),py=(int)(cy+(by-cy)*drawIn);
            glow(px,py,(int)(size*(.25-.18*drawIn)),core);
            if(core>0){
                g.setComposite(AlphaComposite.SrcOver.derive((float)(.86*core)));
                star(px,py,(int)(13-7*drawIn),0xfff2da);
                g.setComposite(old);
            }
            glow(bx,by,diameter/2,energy*.82);
        }
        double pulse=1-Math.abs(f-.885)/.063;
        if(pulse>0){
            g.setComposite(AlphaComposite.SrcOver.derive((float)(pulse*.9)));
            star(bx+(ally?1:-1)*diameter/4,by-diameter/3,(int)(diameter*.19*pulse),SNOW);
            g.setComposite(old);
        }
    }
    private void fan(int bx,int by,int x,int y,int size,double power,double in,double f){
        Graphics2D fx=(Graphics2D)g.create();
        fx.translate(bx,by);
        fx.rotate(Math.atan2(y-by,x-bx));
        double length=(Math.hypot(x-bx,y-by)+size*.23)*(1-in);
        if(length<1){fx.dispose();return;}
        double spread=Math.min(.64,Math.atan(size*.54/(Math.hypot(x-bx,y-by)+size*.23)));
        // 由外向内绘制带弧形边缘的半透明光层，保留场景轮廓。
        for(int layer=0;layer<9;layer++){
            double a=spread*(1.03-layer*.092);
            double r=length*(1-layer*.015);
            var path=new java.awt.geom.Path2D.Double();
            path.moveTo(0,-3);
            for(int k=-16;k<=16;k++){
                double t=a*k/16;
                path.lineTo(r*Math.cos(t),r*Math.sin(t));
            }
            path.lineTo(0,3);path.closePath();
            int strength=(int)((layer==0?49:36)*power);
            fx.setPaint(new GradientPaint(0,0,new Color(255,243,209,(int)(strength*1.35)),
                    (float)r,0,new Color(255,68+18*layer,124+9*layer,strength)));
            fx.fill(path);
        }
        fx.setStroke(new BasicStroke(3));
        for(int ring=0;ring<3;ring++){
            double t=(ring/3.0+1.0-(f*2.6)%1)%1;
            int rad=(int)(length*t),degrees=(int)Math.toDegrees(spread*.90);
            fx.setColor(new Color(255,227,198,(int)(110*power*Math.sin(t*Math.PI))));
            fx.drawArc(-rad,-rad,2*rad,2*rad,-degrees,2*degrees);
        }
        // 固定相位让每个星点随扇面连续向内移动。
        for(int i=0;i<28;i++){
            double a=spread*Math.sin(i*19.39)*.98;
            double phase=(i*.618+2-f*2.4)%1;
            double r=length*phase;
            int px=(int)(Math.cos(a)*r),py=(int)(Math.sin(a)*r);
            int radius=i%4==0?4:2;
            fx.setColor(new Color(255,248,213,(int)(210*power*Math.sin(Math.PI*phase))));
            fx.fillRect(px-radius,py-1,radius*2,2);
            fx.fillRect(px-1,py-radius,2,radius*2);
        }
        fx.dispose();
    }
}
