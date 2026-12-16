package arena.client;

import arena.model.State.Effectiveness;
import static arena.client.CanvasPanel.*;

/** 方格描边和指针。实际属性、状态、招式分类与菜单图标都由 GameArt 读取。 */
final class BattleGlyph {
    private BattleGlyph(){}

    // 横向切角。两端分别给出左上、右下削去的宽度。
    static void cut(CanvasPanel ui,int x,int y,int w,int h,int left,int right,int color){
        ui.g.setColor(new java.awt.Color(color));
        ui.g.fillPolygon(new int[]{x+left,x+w,x+w-right,x},new int[]{y,y,y+h,y+h},4);
    }
    static void chevron(CanvasPanel ui,int x,int y,int sign,int color){
        ui.g.setColor(new java.awt.Color(color));
        ui.g.fillPolygon(new int[]{x,x+10*sign,x+23*sign,x+10*sign,x,x+13*sign},
                new int[]{y-16,y-16,y,y+16,y+16,y},6);
    }
    static void sheet(CanvasPanel ui,int x,int y,int w,int h){
        step(ui,x,y+2,w,h,0x000000);
        step(ui,x,y,w,h,BattleHud.PAPER);
    }
    private static void step(CanvasPanel ui,int x,int y,int w,int h,int c){
        ui.rect(x+6,y,w-12,h,c);
        ui.rect(x+3,y+3,w-6,h-6,c);
        ui.rect(x,y+6,w,h-12,c);
    }
    private static final int[] GEAR={
        0b00001110000,0b01001110010,0b01111111110,0b00111111100,
        0b11110001111,0b11110001111,0b11110001111,
        0b00111111100,0b01111111110,0b01001110010,0b00001110000};
    static void gear(CanvasPanel ui,int x,int y,int color){
        for(int j=0;j<11;j++)for(int i=0;i<11;i++)
            if((GEAR[j]&(1<<i))!=0)ui.rect(x-11+i*2,y-11+j*2,2,2,color);
    }
    static void arrow(CanvasPanel ui,int x,int y,int c){
        for(int i=0;i<4;i++)ui.rect(x+i*3,y-10+i*3,3,21-6*i,c);
    }
    // 7 × 7 点阵，依次为三角、圆、双圈和叉。与属性徽章相同，按两倍绘制。
    private static final int[] TRIANGLE={8,20,20,34,34,65,127};
    private static final int[] RING={28,34,65,65,65,34,28};
    private static final int[] BULLSEYE={28,34,73,85,73,34,28};
    private static final int[] CROSS={65,34,20,8,20,34,65};
    static void effect(CanvasPanel ui,int x,int y,Effectiveness effect,int color){
        int[] rows=switch(effect){
            case RESISTED -> TRIANGLE;
            case NORMAL -> RING;
            case SUPER -> BULLSEYE;
            case IMMUNE -> CROSS;
            case NONE -> null;
        };
        if(rows==null)return;
        for(int j=0;j<7;j++)for(int i=0;i<7;i++)
            if((rows[j]&(1<<i))!=0)ui.rect(x+i*2,y+j*2,2,2,color);
    }
    static void advance(CanvasPanel ui,int x,int y){
        for(int k=0;k<2;k++)for(int j=-3;j<=3;j++)
            ui.rect(x+14*k-Math.abs(j)*3,y+j*3,6,3,k==0?BattleHud.MUTED:BattleHud.TEXT);
    }
    static void target(CanvasPanel ui,int x,int y,int width,int height,boolean active,long now){
        int r=width/2+(int)(Math.sin(now/170_000_000.)*3),b=height/2;
        for(int dx:new int[]{-1,1})for(int dy:new int[]{-1,1}){
            int xx=x+r*dx,yy=y+b*dy,n=active?21:15;
            for(int k=0;k<2;k++){
                int c=k==0?0x151530:active?WHITE:GOLD;
                ui.rect(xx-(dx>0?n:0)-1+k,yy+k-1,n+2-2*k,5-2*k,c);
                ui.rect(xx-1+k,yy-(dy>0?n:0)+k-1,5-2*k,n+2-2*k,c);
            }
        }
    }
}
