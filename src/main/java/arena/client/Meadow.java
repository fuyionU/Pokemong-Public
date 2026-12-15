package arena.client;

import arena.model.State;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.*;
import java.io.IOException;
import java.util.Locale;
import java.util.Random;

/** 仅在 Swing 事件线程使用。缓存每个场景的单打、双打构图。 */
final class Meadow {
    private Meadow() {}
    record Scene(BufferedImage field) {}
    private static final Scene[][] CACHE=new Scene[State.BACKGROUND_COUNT][2];
    // 旧版草原保留为图片丢失时的后备背景。
    static final BufferedImage FIELD=landscape();

    static Scene scene(int id,boolean doubles){
        Scene[] versions=CACHE[id-1];
        int mode=doubles?1:0;
        if(versions[mode]==null)versions[mode]=compose(load(id),doubles);
        return versions[mode];
    }
    // 高清构图中直接使用地面和投影，单打、双打共享光照底图。
    private static final Scene[] HD=new Scene[State.BACKGROUND_COUNT];
    static Scene hd(int id){
        if(HD[id-1]==null){
            var art=CanvasPanel.readImage(String.format(Locale.ROOT,"landscapes/%02d",id));
            var field=Diorama.develop(art);
            HD[id-1]=new Scene(field);
        }
        return HD[id-1];
    }
    private static BufferedImage load(int id){
        String path=String.format(Locale.ROOT,"/art/backgrounds/%02d.png",id);
        try(var in=Meadow.class.getResourceAsStream(path)){
            BufferedImage img=in==null?null:ImageIO.read(in);
            if(img!=null && img.getWidth()==160 && img.getHeight()==100)return img;
        }catch(IOException e){
            System.err.println(e.getMessage());
        }
        System.err.println("无法加载 160×100 背景 "+path+"，使用备用草原");
        return FIELD;
    }
    private static Scene compose(BufferedImage art,boolean doubles){
        // 先在原始像素网格上绘制站台，最后由画布以最近邻方式放大。
        BufferedImage img=new BufferedImage(160,100,BufferedImage.TYPE_INT_RGB);
        var g=img.createGraphics();
        g.drawImage(art,0,0,160,100,null);
        int ground=img.getRGB(80,57);
        if(doubles){
            stage(g,80,30,80,16,ground);
            stage(g,-9,54,98,20,ground);
        }else{
            stage(g,87,33,66,14,ground);
            stage(g,-9,56,95,21,ground);
        }
        g.dispose();
        return new Scene(img);
    }

    static int mix(int a,int b,double t){
        int rgb=0;
        for(int shift=0;shift<=16;shift+=8){
            int x=(a>>shift)&255,y=(b>>shift)&255;
            rgb|=(int)Math.round(x+(y-x)*t)<<shift;
        }
        return rgb;
    }
    private static void color(Graphics2D g,int c){g.setColor(new Color(c));}
    private static BufferedImage landscape(){
        var img=new BufferedImage(280,175,BufferedImage.TYPE_INT_RGB);
        var g=img.createGraphics();
        Random r=new Random(1808);
        int[] y={0,22,42,52,54,60,78,110,145,175};
        int[] c={0x499cd1,0x7dd1e5,0xb1ebef,0xfffbd7,0xe8fa9e,0xb6ed79,0x87dc7d,0x50c28c,0x329b83,0x246880};
        for(int i=1;i<y.length;i++)for(int j=y[i-1];j<y[i];j++){
            int k=mix(c[i-1],c[i],(double)(j-y[i-1])/(y[i]-y[i-1]));
            color(g,k);g.drawLine(0,j,279,j);
            for(int n=0;n<4;n++){
                color(g,mix(k,n%2==0?0xffffff:0x09889d,.05));
                g.fillRect(r.nextInt(310)-30,j,6+r.nextInt(37),1);
            }
        }
        // 云底的冷色台阶与明亮的云沿。
        for(int[] cloud:new int[][]{{2,26,37},{61,18,23},{114,31,34},{196,14,20},{248,29,30},{172,39,17}}){
            int x=cloud[0],h=cloud[1],w=cloud[2];
            for(int layer=0;layer<2;layer++){
                color(g,layer==0?0xb7e7f0:0xe7fbf5);
                int b=h-2*layer;
                g.fillRect(x-w,b-1,w*2,2);
                for(int j=0;j<6;j++){
                    int a=w/4+r.nextInt(w/3),left=x-w+j*w/3;
                    int height=j==2||j==3?8+r.nextInt(5):2+r.nextInt(5);
                    g.fillRoundRect(left,b-height,a,height,7,7);
                }
            }
            color(g,0xf5fff5);g.fillRect(x-w-4,h+2,w,1);g.fillRect(x+w-7,h,w/2,1);
        }
        for(int layer=0;layer<3;layer++){
            for(int x=0;x<280;x++){
                double t=x/24.0+layer*3;
                int top=(int)(46+layer*4-5*Math.cos(t)-2*Math.sin(2.1*t)+6*Math.sin(x*Math.PI/280));
                top=Math.min(54,top+r.nextInt(2));
                color(g,new int[]{0x8dd9d5,0x72c8b7,0x62bca0}[layer]);
                g.drawLine(x,top,x,54);
                if(layer==2&&r.nextInt(3)==0){
                    int h=r.nextInt(6);
                    g.fillRect(x,top-h,1,h);g.fillRect(x-1,top-h/2,3,h/2);
                }
            }
        }
        for(int i=0;i<380;i++){
            int x=r.nextInt(280),h=55+r.nextInt(100);
            int base=img.getRGB(x,h);
            color(g,mix(base,i%3==0?0x168068:0xfff998,.14+r.nextDouble()*.14));
            g.fillRect(x,h,2+r.nextInt(9),1);
            if(i%4==0){g.fillRect(x+2,h-1,1,1);g.fillRect(x+4,h-2,1,2);}
            if(i%15==0){color(g,i%2==0?0xfff497:0xe6fff6);g.fillRect(x,h-1,2,1);}
        }
        g.dispose();
        return img;
    }
    private static void stage(Graphics2D g,int x,int y,int w,int h,int ground){
        int low=mix(ground,0x141734,.47), light=mix(ground,0xfff7df,.45);
        color(g,low);
        g.fillOval(x,y+1,w,h);
        color(g,light);
        g.fillOval(x,y,w,h-1);
        color(g,mix(ground,low,.42));
        g.fillOval(x+2,y+1,w-4,h-3);
        color(g,mix(ground,light,.42));
        g.fillOval(x+5,y+2,w-10,h-5);
        color(g,mix(ground,light,.16));
        g.fillOval(x+12,y+3,w-24,h-7);
    }
    static BufferedImage blur(BufferedImage img,int radius){
        int w=2*radius+1;
        float[] weights=new float[w];float sum=0;
        for(int i=0;i<w;i++){weights[i]=(float)Math.exp(-Math.pow(i-radius,2)/16);sum+=weights[i];}
        for(int i=0;i<w;i++)weights[i]/=sum;
        for(Kernel k:new Kernel[]{new Kernel(w,1,weights),new Kernel(1,w,weights)})
            img=new ConvolveOp(k,ConvolveOp.EDGE_NO_OP,null).filter(img,null);
        return img;
    }
}
