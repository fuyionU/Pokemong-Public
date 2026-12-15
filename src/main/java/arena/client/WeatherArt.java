package arena.client;

import arena.model.Weather;
import java.awt.*;
import static arena.client.CanvasPanel.*;

/** 粒子位置只依赖播放时钟，既不消耗战斗随机数，也不随帧率改变速度。 */
final class WeatherArt {
    private WeatherArt(){}
    static int accent(Weather weather){
        return switch(weather){
            case SUN -> 0xffb267;
            case RAIN -> 0x89ceff;
            case SAND -> 0xffdb7a;
            case HAIL -> 0x9bf8ff;
            case FOG -> 0xd4e3fa;
            case CLEAR -> CYAN;
        };
    }
    static void badge(CanvasPanel ui, Weather.Sky sky){badge(ui,sky,687);}
    static void badge(CanvasPanel ui, Weather.Sky sky,int x){
        var w=sky.weather();
        int color=sky.suppressed()?BattleHud.MUTED:BattleHud.PINE;
        ui.slab(x,8,151,43,BattleHud.HOVER);
        ui.art("weather/"+w.art,x+7,14,48,30);
        ui.fit(w.label,x+63,21,17,80,color);
        String time=sky.turns()==0?"永久":sky.turns()+" 回合";
        ui.fit((sky.suppressed()?"屏蔽 · ":"")+time,x+63,39,14,81,sky.suppressed()?BattleHud.RUST:BattleHud.TEXT);
    }
    static void details(CanvasPanel ui,Weather.Sky sky){
        var w=sky.weather();
        String text=switch(w){
            case SUN -> "火系伤害 ×1.5，水系 ×0.5。日光束无需蓄力，不会新陷入冰冻。";
            case RAIN -> "水系伤害 ×1.5，火系 ×0.5。打雷跳过常规命中判定。";
            case SAND -> "岩石系特防 ×1.5。岩石、钢、地面系外通常每回合损失 1/16 HP。";
            case HAIL -> "暴风雪跳过常规命中判定。非冰系通常每回合损失 1/16 HP。";
            case FOG -> "标准命中率 ×0.6。必中、一击必杀除外。清除浓雾可驱散。";
            default -> "";
        };
        // Expand within the header. Do not cover either team's HP or the turn timer.
        ui.rect(0,0,468,59,BattleHud.PAPER);
        ui.bold(w.label,12,15,18,BattleHud.PINE);
        String time=sky.suppressed()?"气闸或无关天气生效中，天气效果暂停":
                sky.turns()==0?"持续到被替换或清除":"剩余 "+sky.turns()+" 回合，包含本回合";
        ui.fit(time,105,15,16,354,sky.suppressed()?BattleHud.RUST:BattleHud.MUTED);
        ui.fit(text,12,42,16,450,BattleHud.TEXT);
    }
    static void draw(CanvasPanel ui,Weather w,long nanos,int top,int bottom){
        if(w==Weather.CLEAR)return;
        var g=(Graphics2D)ui.g.create();
        if(ui instanceof BattleCanvas battle&&battle.stadium){
            g.translate(-battle.inset(),0);
            g.scale((W+2.*battle.inset())/W,1.);
        }
        g.clipRect(0,top,W,bottom-top);
        // 以三倍像素绘制，最远处的水滴和砂砾更小、速度更慢。
        g.scale(3,Math.max(3.,bottom/170.0));
        double s=nanos/1e9;
        switch(w){
            case SUN -> sunlight(g,s);
            case RAIN -> rain(g,s);
            case SAND -> sand(g,s);
            case HAIL -> hail(g,s);
            case FOG -> fog(g,s);
            default -> {}
        }
        g.dispose();
    }
    private static void wash(Graphics2D g,int high,int low){
        g.setPaint(new GradientPaint(0,18,new Color(high,true),0,160,new Color(low,true)));
        g.fillRect(0,0,375,175);
    }
    private static int loop(double x,int limit){return (int)(x-limit*Math.floor(x/limit));}
    private static void sunlight(Graphics2D g,double s){
        wash(g,0x7affad45,0x28ffcd4d);
        int swing=(int)(7*Math.sin(s*1.1));
        for(int i=0;i<8;i++){
            int x=61*i+swing;
            int width=i%3==1?25:9;
            g.setPaint(new GradientPaint(0,13,new Color(255,251,191,97),0,158,new Color(255,246,160,4)));
            g.fillPolygon(new int[]{x,x+width,x-80+width*2,x-80},new int[]{0,0,170,170},4);
        }
        for(int i=0;i<24;i++){
            int x=loop(i*137+4*Math.sin(s+i),374),y=loop(i*43-s*(5+i%4),170);
            int alpha=(int)(108+92*Math.sin(i*3+s*2));
            g.setColor(new Color(255,252,185,alpha));
            g.fillRect(x,y,1,1);
            if(alpha>180){g.fillRect(x-1,y,3,1);g.fillRect(x,y-1,1,3);}
        }
    }
    private static void rain(Graphics2D g,double s){
        wash(g,0x8630497d,0x39204579);
        for(int i=0;i<105;i++){
            int d=1+i%3;
            double depth=124+(i*17)%50;
            double h=loop(i*79+s*(77+d*24),200);
            int x=loop(i*131-h*.32,382)-4,y=(int)h;
            g.setColor(new Color(184,231,255,65+d*32));
            if(h<depth)g.drawLine(x,y,x+d,y-3*d);
            else if(h-depth<14){
                int r=(int)(h-depth)/3+1;
                g.drawOval(x-r,(int)depth,2*r,1);
            }
        }
    }
    private static void sand(Graphics2D g,double s){
        wash(g,0x58ffc36b,0x8ac87c36);
        for(int i=0;i<138;i++){
            int d=i%3+1;
            int x=loop(i*163-s*(79+28*d),400)-10;
            int y=loop(i*61+6*Math.sin(i+x*.022+s*2),171);
            g.setColor(new Color(i%2==0?0xb5ffe9a0:0x9983481c,true));
            g.fillRect(x,y,d,1);
            if(d==3){
                g.setColor(new Color(255,237,179,97));
                g.drawLine(x+4,y,x+10+i%9,y-1);
            }
        }
    }
    private static void hail(Graphics2D g,double s){
        wash(g,0x8c254263,0x535b92c1);
        for(int i=0;i<63;i++){
            int r=i%3==0?2:1;
            double depth=115+(i*41)%58;
            double h=loop(i*97+s*(90+r*21),200);
            if(h>depth+22)continue;
            double bounce=(h-depth)/22;
            int y=(int)(h<depth?h:depth-36*bounce*(1-bounce));
            int x=loop(i*153-h*.17,379)-2;
            g.setColor(new Color(0x986587b0,true));g.fillRect(x-r,y-r,2*r+1,2*r+1);
            g.setColor(new Color(0xcfbbecff,true));g.fillRect(x-r,y,2*r+1,1);g.fillRect(x,y-r,1,2*r+1);
            g.setColor(Color.WHITE);g.fillRect(x-r+1,y-r+1,r,r);
        }
    }
    private static void fog(Graphics2D g,double s){
        wash(g,0x99cbd8eb,0x87edf7fc);
        for(int i=0;i<16;i++){
            int x=loop(i*163+s*(i%2==0?11:-7),580)-180;
            int y=(int)(i*10+5*Math.sin(i+s*.6));
            g.setColor(new Color(249,252,255,65));
            g.fillRect(x,y,143,4);
            g.fillRect(x+24,y-4,85,4);
            g.fillRect(x+41,y-7,32,3);
            g.fillRect(x+61,y+4,112,2);
        }
    }
}
