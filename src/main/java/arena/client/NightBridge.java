package arena.client;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Random;
import static java.lang.Math.*;
import static arena.client.Meadow.mix;

/** 练习场。以 2 个逻辑像素为一格，按远城、河谷、栏墙、铺地的深度分别合成。 */
final class NightBridge {
    private final Random random=new Random(2419);
    private final BufferedImage art=new BufferedImage(560,270,BufferedImage.TYPE_INT_RGB);
    private final Graphics2D g=art.createGraphics();
    private static final int[][] LAMPS={{25,53},{206,38},{324,31},{462,26},{548,23}};
    private static class Cache {static final BufferedImage FIELD=new NightBridge().render();}
    static BufferedImage field(){return Cache.FIELD;}

    private int next(int n){return random.nextInt(n);}
    private void block(int x,int y,int w,int h,int color){
        g.setColor(new Color(color));g.fillRect(x,y,w,h);
    }
    private void stroke(int x,int y,int a,int b,int c){
        g.setColor(new Color(c));g.drawLine(x,y,a,b);
    }
    private void haze(int x,int y,int r,int h,int color,double a){Diorama.shine(g,x,y,r,h,color,a);}
    private void soften(int radius){
        g.drawImage(Meadow.blur(art,radius),0,0,null);
    }
    private void sky(){
        for(int y=0;y<125;y++)block(0,y,560,1,mix(0x101639,0x789bc1,min(1,y/93.)));
        haze(280,48,174,134,0x86d7ff,1);
        for(int i=0;i<242;i++){
            int x=next(560),y=next(82);
            block(x,y,1,1,mix(0x709dd3,0xfffbee,next(10)/10.));
            if(i%12==1)haze(x,y,6,6,0xa4dfff,.85);
        }
        int cx=277,cy=50;
        haze(cx,cy,63,63,0xdfffff,.92);
        for(int y=-18;y<=18;y++)for(int x=-18;x<=18;x++)
            if(hypot(x,y)<18)block(x+cx,y+cy,1,1,mix(0xfffeed,0xc3eeff,
                    max(0,.38*sin(x*.4+y*.2)*cos(.31*y)+next(8)/32.)));
        for(int i=0;i<37;i++){
            int x=next(640)-40,y=next(58)+10;
            for(int j=0;j<11;j++){
                g.setColor(new Color(176,207,251,12+next(24)));
                g.fillRect(x+next(26),y+next(6),7+next(52),1+next(2));
            }
        }
        for(int j=0;j<3;j++)for(int x=0;x<560;x++){
            double edge=abs(x-270)/290.;
            int y=(int)(87+13*j-edge*68+5*sin(x*.06+j)+4*sin(x*.17+j*2)+next(6));
            block(x,y,1,130,new int[]{0x5272a1,0x35517f,0x243c69}[j]);
        }
    }
    private void tower(int x,int y,int w,int height,int shade){
        int base=y-height,tip=base-w/2-next(w);
        int wall=mix(shade,0x93beec,.19),roof=mix(shade,0x0f1132,.42);
        block(x,base,w,height,wall);
        block(x,base,w/3,height,shade);
        block(x+w-2,base,2,height,mix(wall,0xc6daec,.32));
        for(int i=tip;i<=base;i++){
            int d=(int)((w*.57+1)*pow((i-tip)/(double)(base-tip),1.4));
            block(x+w/2-d,i,2*d+1,1,roof);
            block(x+w/2+d,i,1,1,wall);
        }
        block(x+w/2,tip-4,1,6,roof);
        if(w>11)block(x+w/2,tip-4,4,2,0xb6745d);
        block(x-1,base+2,w+2,1,shade);
        for(int i=x+2;i<x+w-1;i+=4)for(int j=base+5;j<y-2;j+=6){
            boolean lit=next(5)<2;
            block(i,j,2,3,lit?0xffc770:roof);
            if(lit)haze(i+1,j+1,7,7,0xff9231,.8);
        }
    }
    private void valley(){
        for(int i=0;i<78;i++){
            int x=next(560),y=111-abs(284-x)/9+next(9);
            tower(x,y,4+next(8),6+next(14),0x334875);
        }
        for(int[] t:new int[][]{{175,99,22,42},{202,97,13,52},{212,96,11,33},{188,110,24,40},
                {222,105,19,32},{237,102,10,19},{340,104,18,38},{356,102,13,47},{370,104,11,32}})
            tower(t[0],t[1],t[2],t[3],0x273761);
        haze(282,87,230,35,0x96dfff,.93);
        for(int y=96;y<165;y++){
            block(0,y,560,1,mix(0x5485ae,0x172247,(y-96)/69.));
            for(int i=0;i<88;i++){
                int x=next(560);
                block(x,y,1+next(9),1,abs(x-274)<next(28)?0x9be0f8:next(3)==0?0x527faf:0x335684);
            }
        }
        for(int i=-1;i<19;i++){
            int x=i*33,y=81+(int)(3*sin(x*.019));
            for(int j=0;j<33;j++){
                int h=(int)(22-sqrt(max(0,182-pow(j-16,2))));
                block(x+j,y,1,h,0x192449);
                block(x+j,y-1,1,1,0x8e9daa);
                block(x+j,y+h,1,1,0x49628c);
            }
            block(x-2,y-5,5,32,0x1f3054);
            block(x,y-8,2,3,0xffebac);
            haze(x+1,y-7,12,12,0xff9b46,1);
            for(int j=0;j<8;j++)block(x-3+next(6),y+24+next(12),next(5),1,0xd49571);
        }
        soften(2);
        haze(276,95,146,19,0x9bf4ff,.65);
        for(int j=0;j<200;j++){
            int x=next(610)-25;
            if(x>192&&x<354)continue;
            int h=5+next(45),y=135-abs(264-x)/7+next(18);
            int c=mix(0x0e122b,0x204b68,next(14)/16.);
            for(int i=0;i<h;i++){
                int d=i/6+next(3);
                block(x-d,y-h+i,d*2+1,1,c);
            }
        }
        soften(1);
    }
    private static int rim(int x){return 151-x/10;}
    private void stones(){
        // 投影到远消失点。每圈石条沿同一地面收窄，石缝和铜质镶线共享投影。
        int y=85;
        Polygon clip=new Polygon();
        for(int x=0;x<=560;x++)clip.addPoint(x,rim(x)-3);
        clip.addPoint(560,270);clip.addPoint(0,270);g.setClip(clip);
        while(y<270){
            int h=max(3,(y-50)/9),w=h*5;
            int x=-w+next(w);
            while(x<560){
                int end=x+w/2+next(w);
                int tile=mix(0x202342,0x4a557b,.24+next(22)/42.);
                for(int j=0;j<h;j++){
                    int a=x+(x-210)*j/(y-50),b=end+(end-210)*j/(y-50);
                    int color=j==0?0x15182f:j==1?mix(tile,0xb1c3e2,.32):tile;
                    block(a,y+j,b-a,1,color);
                    block(a,y+j,1,1,0x1c1c36);
                    if(j>0)block(a+1,y+j,1,1,mix(color,0x9ba9cd,.19));
                    if(j>1)for(int k=0;k<4;k++)block(a+next(b-a),y+j,1+next(6),1,mix(tile,next(2)==0?0xa7c7e8:0x11162b,.12));
                }
                x=end;
            }
            y+=h;
        }
        g.setClip(null);
        for(int x=0;x<560;x++)for(int y0=rim(x);y0<270;y0++){
            double r=hypot((x-284.)/181,(y0-165.)/54);
            int c=art.getRGB(x,y0);
            if(abs(r-1)<.013||abs(r-.94)<.007||abs(r-1.02)<.005)c=mix(c,0xd2b598,.48);
            double edge=min(1,pow(abs(x-268)/294.,3)+pow(max(0,y0-176)/100.,2));
            c=mix(c,0x0b0b22,edge*.79);
            double wet=max(0,1-abs(x-275+next(25)-12)/(16.+next(62)));
            c=mix(c,0x98d4ff,wet*(.09+next(18)*.01));
            art.setRGB(x,y0,c);
        }
        for(int x=0;x<560;x++){
            int y0=rim(x),h=11+(560-x)/56;
            block(x,y0,1,6,0x17192d);
            block(x,y0+7,1,1,0x82758a);
            block(x,y0+9,1,1,0x746779);
            for(int j=0;j<h;j++){
                int c=j==0||j==4||j==h-2?0x1a1a36:j==1||j==h-3?0x555675:j<4?0x38395b:0x252549;
                if((x+(j<h/2?1:13))%24==0)c=0x101328;
                block(x,y0-j,1,1,c);
            }
        }
    }
    private void lamp(int[] lamp){
        int x=lamp[0],y=rim(x),h=lamp[1],w=h/5;
        for(int i=-w*3;i<=w*3;i++)for(int j=0;j<h*2&&y+j<270;j++){
            double light=max(0,1-hypot(i/(w*3.),j/(h*1.8)));
            if(x+i>=0&&x+i<560&&light>0){
                int c=art.getRGB(x+i,y+j);
                art.setRGB(x+i,y+j,mix(c,0xff9e49,light*(.24+next(40)*.01)));
            }
        }
        int c=0x131329;
        block(x-w,y-h/2,w*2,h/2,c);
        for(int j=1;j<h/2;j++){
            block(x-w+1,y-j,w-2,1,j%(w+1)==0?0x181327:0x45415a);
            block(x,y-j,w-1,1,j%w==0?0x181327:0x28253e);
        }
        block(x-w-2,y-h/2,w*2+4,4,c);
        block(x-w-2,y-h/2,w*2+4,1,0xfbb35c);
        block(x-2,y-h,4,h/2,c);
        int cy=y-h*3/4;
        block(x-w/2-1,cy-w,w+3,w*2,c);
        block(x-w/2+1,cy-w+1,w-1,w*2-2,0xffbe49);
        block(x-1,cy-w+1,3,w*2-2,0xfffee0);
        for(int i=0;i<=w;i++)block(x-i,cy-2*w+i,i*2+1,1,c);
        block(x,cy-2*w-3,1,4,c);
        block(x-w,cy-w,2*w+1,1,0xf09a3d);
        haze(x,cy,5*w,6*w,0xfc6320,.69);
        haze(x,cy,2*w,3*w,0xffde62,.86);
        block(x-1,cy-w+2,3,w*2-4,0xffffca);
    }
    private BufferedImage render(){
        sky();valley();stones();
        for(int[] l:LAMPS)lamp(l);
        haze(390,132,127,32,0x90ccff,.38);
        haze(125,215,186,56,0x8cbaff,.38);
        g.dispose();
        BufferedImage field=new BufferedImage(1120,540,BufferedImage.TYPE_INT_RGB);
        var out=field.createGraphics();
        out.drawImage(art,0,0,1120,540,null);
        out.dispose();
        return field;
    }
    static void light(Graphics2D g,double t){
        for(int[] l:LAMPS){
            int x=l[0]*2,y=rim(l[0])*2-l[1]*3/2;
            double a=.27+.12*sin(5*t+x)+.08*sin(11*t+x);
            Diorama.shine(g,x,y,76,104,0xffb53d,a);
            Diorama.shine(g,x,rim(l[0])*2+11,60,19,0xffb251,a);
        }
        for(int i=0;i<58;i++){
            double phase=(i*.773+t*.082)%1;
            int x=(int)(i*119.6+sin(phase*4+i)*25+28*phase)%1120;
            int y=(int)(454-245*phase+47*sin(i*14.77));
            int r=i%7==0?3:2;
            double a=sin(phase*PI)*(.62+.37*sin(t*2+i));
            if(r==3)Diorama.shine(g,x,y,11,11,0xff9c32,a);
            g.setColor(new Color(255,222,141,(int)(max(0,a)*250)));
            g.fillRect(x,y,r,r);
        }
    }
}
