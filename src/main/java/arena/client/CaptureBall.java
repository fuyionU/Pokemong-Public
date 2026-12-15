package arena.client;

import java.awt.*;
import java.awt.image.BufferedImage;

/** 两个半球的正交投影。以球半径为单位，X 向右，Y 向上，Z 朝向相机。 */
final class CaptureBall {
    // 每个半球直接投影到 16 格直径的像素网格上。用整格描边和有限色阶表现体积。
    private static final int R=8, STEPS=12, WIDTH=4*R, HEIGHT=4*R;
    private static final int CX=R+2, CY=HEIGHT-R-2;
    private static final int INK=0x453351;
    private static final BufferedImage[] frames=new BufferedImage[STEPS+1];
    private static final int SPIN=24;
    private static final BufferedImage[] turning=new BufferedImage[SPIN];
    private CaptureBall(){}

    /** Complete the tumble before the latch opens. The light stays in world space. */
    static void throwing(Graphics2D g,int x,int y,int diameter,boolean ally,double t){
        double turn=Math.min(1,t/.78);
        int frame=(int)Math.round(turn*SPIN)%SPIN;
        if(frame==0){
            double f=Math.max(0,(t-.78)/.22);
            draw(g,x,y,diameter,ally,f*f*(3-2*f));
            return;
        }
        if(turning[frame]==null)turning[frame]=render(0,-2*Math.PI*frame/SPIN);
        blit(g,turning[frame],x,y,diameter,ally);
    }

    static void draw(Graphics2D g,int x,int y,int diameter,boolean mirror,double opening){
        int i=Math.max(0,Math.min(STEPS,(int)Math.round(opening*STEPS)));
        if(frames[i]==null)frames[i]=render(i/(double)STEPS,0);
        blit(g,frames[i],x,y,diameter,mirror);
    }
    private static void blit(Graphics2D g,BufferedImage ball,int x,int y,int diameter,boolean mirror){
        int sign=mirror?-1:1;
        g.drawImage(ball,x-sign*Math.round(diameter*CX/(2f*R)),y-Math.round(diameter*CY/(2f*R)),
                sign*diameter*2,diameter*2,null);
    }
    private static BufferedImage render(double open,double roll){
        // 视角略微俯视球口。铰链位于球后侧，球盖绕它翻起。
        double pitch=.17+.23*open+.20*Math.sin(roll),up=Math.cos(pitch),tilt=Math.sin(pitch);
        double sin=Math.sin(roll),cos=Math.cos(roll);
        double angle=open*1.22,s=Math.sin(angle),c=Math.cos(angle);
        double hx=.80,hy=.60*tilt,hz=-.60*up;
        var bottom=new Half(0,0,0,-up*sin,-up*cos,-tilt,false);
        var top=new Half(hx*(1-c),hy*(1-c)+up*s,hz*(1-c)+tilt*s,
                hx*s+up*sin,hy*s+up*c*cos,hz*s+tilt*c,true);
        BufferedImage img=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_ARGB);
        var depth=new double[WIDTH*HEIGHT];
        java.util.Arrays.fill(depth,-10);
        bottom.paint(img,depth,open);
        top.paint(img,depth,open);
        // 球盖和下半球共用的转轴，藏在外壳之后。
        if(open>.08){
            int px=CX+(int)Math.round(hx*R),py=CY-(int)Math.round(hy*R);
            for(int v=-1;v<=1;v++)for(int u=-1;u<=1;u++){
                int k=(py+v)*WIDTH+px+u;
                if(depth[k]>hz+.12)continue;
                depth[k]=hz;
                img.setRGB(px+u,py+v,0xff000000|INK);
            }
        }
        // 外轮廓不做抗锯齿，保留一格宽的台阶。四邻域避免圆角变成方角。
        for(int j=1;j<HEIGHT-1;j++)for(int i=1;i<WIDTH-1;i++){
            int k=j*WIDTH+i;
            if(depth[k]==-10&&(depth[k-1]>-10||depth[k+1]>-10||depth[k-WIDTH]>-10||depth[k+WIDTH]>-10))
                img.setRGB(i,j,0xff000000|INK);
        }
        // 扣件吸附到像素网格，翻盖时明暗会变化，轮廓始终保持 6×6。
        int buttonX=CX-1-(int)Math.round(tilt*R*sin);
        int buttonY=CY+(int)Math.round(tilt*R*cos);
        for(int j=-3;j<3;j++)for(int i=-3;i<3;i++){
            int d=Math.abs(2*i+1)+Math.abs(2*j+1);
            if(d>8)continue;
            int color=d>4?INK:j<0?0xfff2d5:0xbbb7c9;
            if(open>.35&&d==2)color=0xffb898;
            img.setRGB(buttonX+i,buttonY+j,0xff000000|color);
        }
        return img;
    }
    private record Half(double cx,double cy,double cz,double nx,double ny,double nz,boolean lid){
        void paint(BufferedImage img,double[] depth,double open){
            for(int j=0;j<HEIGHT;j++)for(int i=0;i<WIDTH;i++){
                double x=(i+.5-CX)/R-cx,y=(CY-j-.5)/R-cy;
                double rr=x*x+y*y;
                if(rr>1)continue;
                double z=Math.sqrt(1-rr);
                double height=x*nx+y*ny+z*nz;
                int color;
                if(height<0){
                    // 视线先落在开口平面上时，绘制凹槽、内环和收束器。
                    if(nz>=0)continue;
                    z=-(x*nx+y*ny)/nz;
                    double radius=Math.sqrt(rr+z*z);
                    if(radius>1)continue;
                    color=interior(radius,open);
                }else{
                    color=shell(x,y,z,height);
                }
                int k=j*WIDTH+i;
                if(z+cz<depth[k])continue;
                depth[k]=z+cz;
                img.setRGB(i,j,0xff000000|color);
            }
        }
        private int interior(double r,double open){
            if(r>.76)return INK;
            if(r>.40)return lid?0x894458:0x98718a;
            return open>.4?0xffbd9f:0xcf7883;
        }
        private int shell(double x,double y,double z,double height){
            double light=-.46*x+.58*y+.67*z;
            if(height<.145)return INK;
            if(lid){
                double shine=-.34*x+.49*y+.802*z;
                if(shine>.971)return 0xffdfbe;
                if(shine>.91)return 0xff8f7c;
                return light<.20?0x913452:light<.56?0xc44356:0xec5755;
            }
            return light<.02?0x8989aa:light<.32?0xb6b7d0:0xf3ede2;
        }
    }
}
