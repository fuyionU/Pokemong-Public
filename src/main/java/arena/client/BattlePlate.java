package arena.client;

import arena.model.Roster;
import arena.model.State.Unit;
import java.awt.Color;
import java.awt.Rectangle;

import static arena.client.BattleHud.*;

/** 两个窗口共用左侧单打状态栏。双打沿用各席的锚点并压缩读数。 */
final class BattlePlate {
    private BattlePlate(){}
    static final int TOP=17, ALLY=438, WIDTH=510, HEIGHT=146, BAND=34;
    static final int GREEN=0x49c77c, AMBER=0xffb62e, RED=0xfa5142, TRACE=0xfff2c6;
    static Rectangle bounds(BattleCanvas ui,boolean ally){
        return new Rectangle(-ui.inset(),ally?ALLY:TOP,WIDTH,HEIGHT);
    }
    static int health(int hp,int max){
        return hp<=0?0:hp*2>max?GREEN:hp*5>max?AMBER:RED;
    }
    static int fill(int hp,int max,int width){
        if(hp<=0 || max<=0)return 0;
        return Math.min(width,Math.max(3,(int)Math.round((double)hp*width/max)));
    }
    // 斜切仅改变外观，每个横截面上十格等宽。剩余值不舍入到整格。
    private static void rail(BattleCanvas ui,int x,int y,int w,int h,int offset,int rgb){
        if(w<=0)return;
        ui.g.setColor(new Color(rgb));
        ui.g.fillPolygon(new int[]{x+offset,x+offset+w,x+w,x},new int[]{y,y,y+h,y+h},4);
    }
    static void gauge(BattleCanvas ui,int x,int y,int w,boolean small,int hp,int max,int before){
        int high=small?12:18,skew=small?3:5,edge=small?3:4,pad=small?27:36;
        int value=fill(hp,max,w),trace=fill(before,max,w),bar=health(hp,max);
        rail(ui,x-pad,y-edge,w+pad+edge,high+2*edge,skew+2,DEEP);
        ui.bold("HP",x-pad+8,y+high/2,small?16:22,PAPER);
        rail(ui,x,y,w,high,skew,0x414947);
        if(trace>value)rail(ui,x,y,trace,high,skew,TRACE);
        rail(ui,x,y,value,high,skew,bar);
        rail(ui,x+skew-1,y,value,small?2:4,1,bar==GREEN?0x90e9a8:bar==AMBER?0xffdc66:0xff9780);
        for(int i=1;i<10;i++)rail(ui,x+Math.round(i*w/10f)-1,y,small?1:2,high,skew,DEEP);
    }
    private static void number(BattleCanvas ui,int hp,int max,int right,int cy,boolean compact){
        int fs=compact?18:24,n=compact?22:36;
        String total=String.valueOf(max);
        int x=right-ui.g.getFontMetrics(CanvasPanel.font(fs,true)).stringWidth(total);
        ui.bold(total,x,cy+2,fs,0x414946);
        x-=compact?12:18;
        ui.bold("/",x,cy+2,fs,MUTED);
        String current=String.valueOf(hp);
        ui.bold(current,x-(compact?2:5)-ui.g.getFontMetrics(CanvasPanel.font(n,true)).stringWidth(current),cy,n,
                health(hp,max)==RED?0xbe291c:DEEP);
    }
    private static String tag(Unit u){
        return !u.online()?"离线":!u.alive()?"倒下":!u.current().status().isBlank()?u.current().status():u.locked()?"锁定":"";
    }
    private static void statusTag(BattleCanvas ui,Unit u,int x,int cy,int fg){
        String tag=tag(u), image=GameArt.statusKey(tag);
        if(image!=null)ui.art(image,x,cy-14,64,28);
        else if(!tag.isEmpty())ui.fit(tag,x,cy,18,64,fg);
    }
    static void single(BattleCanvas ui,Unit u,boolean ally,int slide,boolean selected,int trace){
        Rectangle r=bounds(ui,ally);
        int x=r.x+slide,y=r.y,w=r.width;
        int hp=u.online()?u.hp():0,max=u.current().maxHp();
        int top=y+BAND;
        // 斜边、双线及页签各自留出投影，数字所在行保持纯白。
        BattleGlyph.cut(ui,x,top+5,w,112,0,47,0x131715);
        BattleGlyph.cut(ui,x,top,w,112,0,47,DEEP);
        BattleGlyph.cut(ui,x,top,w-10,106,0,45,ACCENT);
        BattleGlyph.cut(ui,x,top,w-8,102,0,44,PAPER);
        BattleGlyph.cut(ui,x+w-46,top,56,112,47,47,ACCENT);
        BattleGlyph.cut(ui,x+w-33,top,51,112,47,47,PAPER);
        for(int j=0;j<4;j++)for(int i=0;i<11;i++){
            int k=3+Math.min(j,3-j)*2;
            ui.rect(x+307+i*14+(j%2)*7,top+j*11+2,k,k,0xe6efdf);
        }
        int tab=tag(u).isEmpty()?321:399;
        BattleGlyph.cut(ui,x,y,tab,BAND,0,15,DEEP);
        ui.bold(Roster.seat(u.seat()),x+32,y+17,20,ACCENT);
        ui.fit(u.name(),x+67,y+17,20,99,PAPER);
        ui.balls(u,x+174,y+16,16,22,!ally,false);
        statusTag(ui,u,x+309,y+17,ACCENT);
        int bx=x+457-GameArt.typeWidth(u.pet());
        String name=u.pet().shortName();
        int size=33;
        while(size>14&&ui.g.getFontMetrics(CanvasPanel.font(size,true)).stringWidth(name)>bx-x-112)size--;
        ui.bold(name,x+34,top+27,size,DEEP);
        int lx=x+48+ui.g.getFontMetrics(CanvasPanel.font(size,true)).stringWidth(name);
        ui.bold("Lv.50",lx,top+29,20,0x434b46);
        GameArt.types(ui,u.pet(),bx,top+27);
        gauge(ui,x+66,top+61,247,false,hp,max,trace);
        number(ui,hp,max,x+453,top+70,false);
        if(selected){
            BattleGlyph.cut(ui,x,top,12,102,0,0,ACCENT);
            BattleGlyph.arrow(ui,x+16,top+28,DEEP);
        }
    }
    static void pair(BattleCanvas ui,Unit u,boolean ally,int x,int y,boolean selected,int trace){
        int hp=u.online()?u.hp():0,max=u.current().maxHp();
        BattleGlyph.cut(ui,x,y+3,250,96,0,10,DEEP);
        BattleGlyph.cut(ui,x,y,250,96,0,10,selected?ACCENT:DEEP);
        BattleGlyph.cut(ui,x+3,y+3,244,60,0,7,PAPER);
        int badge=x+236-GameArt.typeWidth(u.pet());
        ui.fit(u.pet().shortName(),x+10,y+20,21,badge-x-14,TEXT);
        GameArt.types(ui,u.pet(),badge,y+20);
        gauge(ui,x+36,y+42,105,true,hp,max,trace);
        number(ui,hp,max,x+233,y+48,true);
        ui.balls(u,x+17,y+78,16,18,!ally,false);
        ui.bold(Roster.seat(u.seat()),x+124,y+78,18,selected?DEEP:ACCENT);
        statusTag(ui,u,x+161,y+78,selected?DEEP:PAPER);
    }
}
