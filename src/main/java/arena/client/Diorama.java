package arena.client;

import java.awt.*;
import java.awt.image.*;
import java.util.HashMap;
import java.util.Map;
import static java.lang.Math.*;

/** 战场的景深、亮部扩散和局部光照。静态层按图缓存，动画只合成小贴片。 */
final class Diorama {
    private Diorama(){}
    private static BufferedImage scale(BufferedImage src,int w,int h){
        var img=new BufferedImage(w,h, BufferedImage.TYPE_INT_RGB);
        var g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src,0,0,w,h,null);g.dispose();
        return img;
    }
    private static int[] pixels(BufferedImage im){return ((DataBufferInt)im.getRaster().getDataBuffer()).getData();}
    private static double unit(double v){return min(1,max(0,v));}
    private static int byteValue(double v){return (int)min(255,max(0,v));}
    private static int rgb(double r,double g,double b){return byteValue(r)<<16|byteValue(g)<<8|byteValue(b);}
    private static BufferedImage soft(BufferedImage src,int factor){
        int w=src.getWidth(),h=src.getHeight();
        var small=scale(src,w/factor,h/factor);
        var blur=Meadow.blur(small,2);
        return scale(blur,w,h);
    }
    static BufferedImage develop(BufferedImage art){
        int w=1120,h=540;
        var image=scale(art,w,h);
        int[] base=pixels(image);
        var highlights=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        int[] lights=pixels(highlights);
        for(int i=0;i<base.length;i++){
            int c=base[i],r=c>>16&255,g=c>>8&255,b=c&255;
            double amount=unit((max(r,max(g,b))+.3*g-259)/59.);
            lights[i]=rgb(amount*r,amount*g,amount*b);
        }
        int[] distant=pixels(soft(image,3)), halo=pixels(soft(highlights,9));
        for(int y=0,i=0;y<h;y++){
            double depth=unit((217-y)/126.)*.85+unit((y-396)/88.);
            for(int x=0;x<w;x++,i++){
                double xf=x/(double)w-.5, yf=y/(double)h-.5;
                double edge=unit((xf*xf+yf*yf-.14)*3.1);
                int c=Meadow.mix(base[i],distant[i],unit(depth));
                double shade=(1-.4*edge)*(.94+.08*(1-depth));
                double light=.32;
                int bloom=halo[i];
                double r=(c>>16&255)*shade+(bloom>>16&255)*light;
                double g=(c>>8&255)*shade+(bloom>>8&255)*light;
                double b=(c&255)*shade+(bloom&255)*light;
                double cool=unit(1-(r+g+b)/430.);
                base[i]=rgb(r*(1-.15*cool)+4,g*(1-.12*cool)+3,b+cool*14);
            }
        }
        return image;
    }
    private static final Map<Integer,BufferedImage> GLOWS=new HashMap<>();
    private static BufferedImage glow(int color){
        var img=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB_PRE);
        for(int y=0;y<128;y++)for(int x=0;x<128;x++){
            double d=hypot(x-63.5,y-63.5)/64;
            double v=pow(max(0,1-d),2);
            img.setRGB(x,y,((int)(255*v)<<24)|color);
        }
        return img;
    }
    static void shine(Graphics2D g,double x,double y,int rx,int ry,int rgb,double alpha){
        if(alpha<=0)return;
        Composite save=g.getComposite();
        g.setComposite(AlphaComposite.SrcOver.derive((float)unit(alpha)));
        g.drawImage(GLOWS.computeIfAbsent(rgb,Diorama::glow),(int)x-rx,(int)y-ry,rx*2,ry*2,null);
        g.setComposite(save);
    }
    // 每张战场的环境色取自场景，暖色粉尘、夜光孢子、花瓣及火星沿各自轨迹运动。
    private static final int[] TINT={0xffefa5,0xffb3d6,0x8afbc5,0x9edaff,0xffb03d,0xfff8ca,
            0xa4edff,0x77fffb,0xffbd78,0xff7929,0xd7b6ff,0xb7dfff,0xf7fff2,0x96d6c1,0xffb54f,0xffba6e,
            0xf893ff,0x88cdff,0xe2b3ff,0xffbaba};
    static void fieldLight(Graphics2D g,int id,double t){
        int tint=TINT[id-1];
        boolean hot=id==10||id==16;
        boolean leaf=id==2||id==5||id==14;
        double y=210+6*sin(t*.7);
        shine(g,768,y+54,390,87,tint,.16);
        shine(g,240,434,401,132,tint,.16);
        for(int i=0;i<35;i++){
            double age=(i*.717+t*(.035+(i%5)*.014))%1;
            double x=(i*137+52*sin(5*age+i)+1180+97*age)%1180-30;
            double h=leaf?50+310*age:hot?337-240*age:325-246*age;
            double a=sin(age*PI)*(.48+.27*sin(t*1.85+i));
            if(i%4==0||hot)shine(g,x,h,14,14,tint,a*.8);
            g.setColor(new Color(tint|((int)(245*a)<<24),true));
            int width=leaf?3+(int)(4*abs(cos(t+i))):1+i%3;
            g.fillRect((int)x,(int)h,width,leaf?3:width);
        }
    }
}
