import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * 原创像素画的源文件。仅用于重新导出 src/main/resources/art 里的 PNG，运行游戏无需调用。
 * 坐标以像素为单位；先画剪影，再叠加暗部、高光和轮廓。
 */
public class PixelWorkshop {
    static BufferedImage image;
    static Graphics2D g;
    static final int INK=0x211938, WHITE=0xfff6de, GOLD=0xffca4a, ORANGE=0xff8234, RED=0xde3f3d,
        DARKRED=0x872e50, IVORY=0xffdfa6, BLUE=0x3985ef, AQUA=0x64ebee, NAVY=0x3746a6,
        DARKBLUE=0x252360, GREEN=0x69c34c, LIME=0xc1ed63, FOREST=0x238259, TEAL=0x13505a,
        BROWN=0x834453, TAN=0xc5764e;
    static void start(int w,int h) {
        image = new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        g=image.createGraphics();
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    }
    static void save(String id) throws Exception {
        g.dispose(); ImageIO.write(image,"png",new File("src/main/resources/art/"+id+".png"));
    }
    static void color(int c){g.setColor(new Color(c));}
    static void rect(int c,int x,int y,int w,int h){color(c);g.fillRect(x,y,w,h);}
    static void oval(int c,int x,int y,int w,int h){color(c);g.fillOval(x,y,w,h);}
    static void ball(int c,int x,int y,int w,int h){oval(INK,x-2,y-2,w+4,h+4);oval(c,x,y,w,h);}
    static Polygon path(int... points){
        Polygon p=new Polygon();
        for(int i=0;i<points.length;i+=2)p.addPoint(points[i],points[i+1]);return p;
    }
    static void shape(int c,int... points){color(c);g.fillPolygon(path(points));}
    static void edge(int c,int... points){shape(c,points);color(INK);g.drawPolygon(path(points));}
    static Random rng = new Random(508);
    static int mix(int a,int b,double t) {
        int rgb=0;
        for(int s=0;s<=16;s+=8)rgb|=((int)(((a>>s)&255)*(1-t)+((b>>s)&255)*t))<<s;
        return rgb;
    }
    static void pine(int x,int y,int h,int c) {
        rect(c,x-1,y-h,2,h);
        for(int a=0;a<4;a++){
            int w=h*(3+a)/22;
            int top=y-h+a*h/5;
            shape(c,x,top,x-w,top+h*2/5,x,top+h/3,x+w,top+h*2/5);
        }
    }
    static void sky() throws Exception {
        start(560,350);
        int[] keys={0x211952,0x5641a1,0x9766d5,0xf28baf,0xffbd87,0xffdf9c,0xe88db0,0x796dd0,0x35458c,0x172451};
        int[] ys={0,44,88,133,166,190,191,232,278,350};
        for(int i=1;i<ys.length;i++)for(int y=ys[i-1];y<ys[i];y++)
            rect(mix(keys[i-1],keys[i],(double)(y-ys[i-1])/(ys[i]-ys[i-1])),0,y,560,1);
        for(int i=0;i<200;i++){
            int x=rng.nextInt(560),y=rng.nextInt(115);
            rect(0xffe4de,x,y,1,1);
            if(i%17==0){rect(WHITE,x-1,y,3,1);rect(WHITE,x,y-2,1,5);}
        }
        for(int i=0;i<21;i++){
            int x=rng.nextInt(610)-30,y=47+rng.nextInt(130);
            int c=mix(0x6952a8,0xffaaa0,y/180.),light=mix(c,0xffddb0,0.58);
            for(int k=0;k<12;k++){
                int dx=x+rng.nextInt(96)-48,w=rng.nextInt(30)+8,h=rng.nextInt(17)+2;
                oval(c,dx,y-h,w,h*2);
                if(k%4==0)rect(light,dx-13,y+3+rng.nextInt(7),w,1);
            }
            rect(c,x-62,y-2,134,8);rect(light,x-49,y+7,109,2);
        }
        for(int r=54;r>=32;r--)oval(mix(0xffdb91,0xf7ac98,(r-32)/22.),280-r,166-r,r*2,r*2);
        oval(0xfff8c0,249,135,62,62);
        rect(0xffbd8d,236,172,56,2);rect(0xffbd8d,262,180,63,2);
        for(int i=0;i<3;i++){
            int base=192+i*6, c=new int[]{0xbd729e,0x765da7,0x494889}[i];
            for(int x=-50;x<590;x+=17) {
                int h=(int)((rng.nextInt(42)+18)*Math.min(1,Math.abs(280-x)/135.));
                if(Math.abs(280-x)<35)continue;
                shape(c,x-75,base,x-20,base-h*2/3,x,base-h,x+26,base-h/3,x+70,base);
                if(i==2)for(int p=0;p<15;p++)pine(x+p-7,base-h+12,rng.nextInt(17)+4,c);
            }
        }
        for(int i=0;i<950;i++){
            int x=rng.nextInt(560),y=rng.nextInt(110)+193;
            int c=Math.abs(x-280)<rng.nextInt(16+(y-193)/2)+5 ? (rng.nextBoolean()?0xffeaac:0xffb697):
                mix(0xf296c6,0x4c65bc,(y-193)/110.);
            rect(c,x,y,rng.nextInt(19)+1,1);
        }
        for(int side=0;side<2;side++){
            for(int x=0;x<125;x+=3){
                int y=176+x/2+rng.nextInt(16);
                rect(0x202452,x,y,6,265-y);
                pine(x,y,12+rng.nextInt(53),0x202452);
            }
            for(int x=0;x<245;x+=3){
                int y=236+x/3+rng.nextInt(21);
                rect(0x161b40,x,y,6,350-y);
                pine(x,y+1,rng.nextInt(30)+9,0x161b40);
            }
            g.translate(560,0);g.scale(-1,1);
        }
        save("dusk");
    }
    static void island() throws Exception {
        start(230,82);
        oval(0x171738,1,10,228,65);
        for(int x=8;x<=215;x+=7){
            int h=28+rng.nextInt(26)-(int)(Math.abs(x-110)*.2);
            rect(0x201d46,x,26,8,h);
            rect(0x443164,x,26,2,h*3/4);
        }
        oval(0x111934,0,5,230,48);oval(0x2f5866,0,4,230,44);
        oval(0x7fbea1,0,3,230,41);oval(0x437888,1,5,228,36);
        oval(0x5da499,8,6,214,31);oval(0x70b49c,18,8,194,27);
        oval(0x9dd299,35,9,160,23);oval(0x76bba1,39,11,152,20);
        for(int i=0;i<280;i++){
            int x=rng.nextInt(220)+5,y=rng.nextInt(40)+3;
            if(Math.pow((x-115)/111.,2)+Math.pow((y-23)/19.,2)>1)continue;
            rect(rng.nextBoolean()?0xc6d991:0x509087,x,y,1+rng.nextInt(5),1);
        }
        for(int i=0;i<75;i++){
            int x=rng.nextInt(219)+5,y=(int)(45-14*Math.pow((x-115)/110.,2));
            rect(TEAL,x,y,2,rng.nextInt(10)+2);rect(FOREST,x,y-2,2,4);
            if(i%4==0)rect(i%8==0?GOLD:0xff81ae,x,y-4,2,2);
        }
        save("island");
    }
    // 战场近景用的背面帧。使用与侧面相同的 64 像素画布，角色朝向右上。
    static void trainers() throws Exception {
        for(int i=0;i<4;i++){
            int coat=new int[]{0x137ea1,0xe44254,0x8764bd,0xf89b2e}[i],
                dark=new int[]{0x194878,0x932d54,0x53448f,0xb54a28}[i],
                trim=new int[]{0x60eff0,0xff8760,0xe19afa,0xffe84a}[i],
                hair=i>=2?0x573555:0x442d4f,skin=0xffd8a1,shade=0xde8771;
            start(64,80);
            // 双脚与短靴
            edge(skin,26,48,34,48,30,62,27,73,20,72,24,60);
            shape(shade,26,49,33,50,31,56,25,55);
            edge(WHITE,21,63,29,64,27,73,20,72);
            edge(dark,21,69,27,70,28,77,13,77,14,74);
            shape(coat,21,70,25,71,25,74,16,75);
            rect(WHITE,14,76,13,1);
            edge(skin,35,49,43,47,46,57,53,54,55,59,43,65,39,62);
            shape(shade,36,51,43,49,44,54,39,57);
            edge(WHITE,48,55,53,53,56,60,51,62);
            edge(dark,52,54,55,51,60,56,58,65,55,65,55,60);
            shape(coat,54,54,56,53,58,56,57,61);
            // 发梢、挎包和扬起的围巾
            if(i%2==1){
                edge(hair,34,18,44,10,52,14,56,24,62,28,57,29,60,34,53,32,47,26,44,18);
                shape(0x92505c,45,13,51,15,54,24,49,21);
            }
            ball(dark,34,29,13,18);oval(coat,36,30,9,10);
            edge(GOLD,33,29,46,26,56,30,62,26,59,34,49,35);
            shape(ORANGE,36,30,49,32,59,33,52,35);
            edge(skin,39,30,47,39,54,34,54,30,57,29,60,33,57,38,48,46,44,45,36,36);
            shape(shade,43,40,48,43,55,38,48,45,45,44);
            edge(skin,23,34,14,29,10,16,6,13,8,7,13,7,15,12,14,17,18,25,25,27);
            shape(shade,12,18,17,27,24,29,23,33,16,28);
            edge(WHITE,21,26,29,25,40,28,45,35,40,39,40,47,22,46,24,36,18,33);
            edge(coat,19,25,28,25,30,33,33,39,35,27,40,28,45,35,40,38,42,46,24,46,24,35,18,33);
            shape(trim,20,27,26,27,29,38,25,34,20,31);
            shape(dark,27,41,34,40,39,34,41,46,26,46);
            edge(0x393357,24,43,41,43,46,53,36,54,33,49,30,55,19,52);
            shape(0x605789,24,46,31,45,27,51,21,51);rect(WHITE,28,44,4,2);
            edge(GOLD,23,26,29,24,38,26,36,31,27,33);
            shape(ORANGE,25,28,34,30,27,32);
            // 扬起帽檐，面朝左
            ball(hair,20,7,23,21);
            edge(skin,22,13,38,15,39,22,34,27,26,27,21,23,19,21);
            rect(shade,25,24,3,1);rect(INK,25,19,2,4);rect(INK,32,18,2,4);rect(WHITE,32,18,1,1);
            rect(0x8a3c53,27,24,3,1);rect(0xff9279,33,22,3,1);
            edge(hair,21,15,25,10,40,11,43,21,40,27,36,25,37,20,33,14,29,18,29,14,23,18);
            edge(coat,19,12,22,6,29,3,39,5,43,10,43,15,28,12);
            shape(WHITE,20,11,24,6,31,4,33,10,30,13);
            shape(trim,34,6,39,7,42,12,36,10);
            edge(dark,12,15,20,11,32,11,38,14,26,14,18,17);
            rect(WHITE,18,14,6,1);rect(coat,25,8,4,2);
            ball(WHITE,6,5,8,8);oval(RED,6,5,8,6);rect(INK,5,9,10,2);rect(WHITE,9,9,2,2);rect(WHITE,8,6,2,1);
            save("trainer"+i);
            start(64,64);
            // 近景背影
            edge(skin,39,50,50,44,51,32,49,27,51,22,55,19,60,23,61,29,57,34,58,48,48,57);
            shape(shade,54,34,57,32,57,48,48,55,46,52,54,46);
            ball(WHITE,47,18,10,10);oval(RED,47,18,10,7);rect(INK,46,23,12,2);rect(WHITE,51,23,2,2);rect(WHITE,49,19,3,2);
            edge(skin,51,31,49,26,52,24,54,27,58,25,59,29,56,32);
            edge(dark,13,39,31,35,43,38,51,45,47,56,42,55,44,64,3,64,4,51);
            shape(coat,14,41,32,37,42,40,49,45,45,53,38,48,34,63,7,64,6,51);
            shape(trim,37,40,43,42,48,46,46,49,40,45);
            edge(WHITE,44,52,49,44,53,45,49,55);
            edge(GOLD,18,38,7,35,1,39,9,41,4,45,17,44,29,40);
            edge(GOLD,16,31,38,31,40,38,32,42,18,39);
            shape(ORANGE,17,36,37,36,32,40,20,39);
            edge(skin,27,16,43,16,42,26,45,28,41,33,34,35,26,30);
            edge(hair,12,13,36,11,42,20,38,24,39,32,34,29,31,36,26,33,19,37,18,33,10,34,13,29,6,29,10,24,6,21);
            shape(0x76445d,10,20,36,19,29,25,25,23,17,27);
            edge(coat,9,19,10,11,15,5,25,2,36,4,43,10,44,19,31,17,16,21);
            shape(WHITE,32,4,39,7,43,12,43,18,35,17,34,10);
            shape(trim,12,13,16,6,26,3,32,5,21,7);
            shape(dark,10,16,32,13,35,17,12,20);
            edge(dark,34,16,45,16,53,19,46,21,36,20);
            rect(WHITE,15,15,11,2);rect(INK,18,16,5,2);
            edge(WHITE,27,39,32,39,37,47,36,63,30,63,31,49);
            ball(0x343455,2,42,28,28);oval(0x53648e,4,43,23,20);
            edge(dark,4,51,26,51,29,64,3,64);rect(coat,6,53,19,7);
            rect(GOLD,13,55,6,4);rect(WHITE,9,45,11,2);
            save("trainer"+i+"_back");
        }
    }
    public static void main(String[] args) throws Exception {
        if(args.length>0 && args[0].equals("trainers")){ trainers(); return; }
        sky();island();
    }
}
