package arena.client;

import arena.model.Roster;
import arena.model.State;
import arena.model.State.Surrender;
import arena.model.State.Unit;
import java.util.function.IntConsumer;

import static arena.client.BattleGlyph.*;
import static arena.client.BattleHud.*;
import static arena.client.CanvasPanel.*;
import static arena.client.GameArt.Menu.*;

/** 对战设置和确认框共用选招栏的斜边、反色焦点和黄色指针。 */
final class BattleDialogs {
    private static final int WIDTH=600, LEFT=(W-WIDTH)/2, RIGHT=LEFT+WIDTH;
    private static final int ALERT=0xff8070;
    private final BattleCanvas ui;

    BattleDialogs(BattleCanvas ui){this.ui=ui;}

    private int frame(String title,GameArt.Menu icon,int height){
        int slide=ui.hud.slide(),y=(H-height)/2+slide;
        ui.clearHits();
        ui.shade(0,0,W,H,DEEP,154-3*slide);
        ui.rect(LEFT,y,WIDTH,height-20,DEEP);
        cut(ui,LEFT,y+height-20,WIDTH,25,0,25,DEEP);
        ui.rect(LEFT+4,y+60,WIDTH-8,height-82,PAPER);
        cut(ui,LEFT+4,y+height-22,WIDTH-8,18,0,18,PAPER);
        cut(ui,LEFT,y,200,60,0,26,ACCENT);
        cut(ui,LEFT+180,y,33,60,26,26,ACCENT);
        if(icon==null)gear(ui,LEFT+34,y+30,DEEP);
        else ui.g.drawImage(icon.icon(),LEFT+16,y+12,36,36,null);
        ui.bold(title,LEFT+62,y+30,26,DEEP);
        return y;
    }

    // 两个选项的热区不随焦点位移，键盘确认只作用于带黄色指针的一项。
    private void choice(int x,int y,String label,boolean selected,Runnable action){
        int w=276,h=62;
        boolean over=ui.hot(x+6,y,w-12,h,action);
        int edge=selected?ACCENT:over?PINE:RULE;
        int fill=selected?DEEP:over?HOVER:PAPER;
        cut(ui,x,y+3,w,h,22,22,selected?DEEP:RULE);
        cut(ui,x,y,w,h,22,22,edge);
        cut(ui,x+3,y+2,w-6,h-6,20,20,fill);
        if(selected){
            chevron(ui,x+30,y+30,1,ACCENT);
            chevron(ui,x+46,y+30,1,ACCENT);
        }
        ui.center(label,x+w/2,y+30,24,action==null?MUTED:selected?PAPER:DEEP);
    }
    private void choices(int y,String left,String right,boolean second,Runnable firstAction,Runnable secondAction){
        ui.rect(LEFT+4,y-16,WIDTH-8,1,RULE);
        choice(LEFT+22,y,left,!second,firstAction);
        choice(RIGHT-298,y,right,second,secondAction);
    }

    // 每格一秒。发起人和队友使用相同的时间刻度和最后五秒警示色。
    private void countdown(int x,int cy,long seconds,boolean compact){
        int color=seconds<=5?ALERT:ACCENT;
        int step=compact?7:8,h=compact?6:16,skew=compact?3:6;
        for(int i=0;i<State.VOTE_SECONDS;i++)
            cut(ui,x+i*step,cy-h/2,step+skew-2,h,skew,skew,i<seconds?color:0x414947);
        int end=x+State.VOTE_SECONDS*step;
        ui.center(seconds+" 秒",end+(compact?33:46),cy,compact?19:26,color);
    }
    void waiting(long seconds){
        ui.menu(FLAG,192,23);
        ui.bold("等待队友投票",222,23,18,PAPER);
        countdown(196,44,seconds,true);
    }

    private void portrait(Unit mate,int top){
        var clip=ui.g.getClip();
        ui.g.clipRect(LEFT+4,top,166,110);
        cut(ui,LEFT+4,top,160,110,0,46,0xffed94);
        for(int row=0;row<10;row++)for(int col=0;col<13;col++){
            int x=col*12+(row%2)*6;
            if(x<148-row*5)ui.rect(LEFT+8+x,top+row*12,5,5,0xffdc4d);
        }
        cut(ui,LEFT+109,top,54,110,46,46,ACCENT);
        BattleIntro.face(ui,mate.trainer(),LEFT+79,top+229,240,0);
        ui.g.setClip(clip);
    }
    void vote(Unit mate,long seconds,boolean agree,Runnable no,Runnable yes){
        int y=frame("投降投票",FLAG,280);
        ui.bold("已同意",LEFT+226,y+30,18,PAPER);
        ui.bold("1/2",LEFT+289,y+30,22,ACCENT);
        if(seconds>=0)countdown(LEFT+340,y+30,seconds,false);
        portrait(mate,y+60);
        cut(ui,LEFT+179,y+78,57,32,12,12,DEEP);
        ui.center(Roster.seat(mate.seat()),LEFT+207,y+94,20,ACCENT);
        ui.fit(mate.name()+" 提议投降",LEFT+248,y+94,26,WIDTH-266,DEEP);
        ui.text(seconds<0?"同意后我方本局判负。":"同意后我方本局判负，超时默认拒绝。",LEFT+179,y+137,20,MUTED);
        choices(y+186,"拒绝投降","同意投降",agree,seconds==0?null:no,seconds==0?null:yes);
    }

    void leave(String question,String detail,boolean selected,Runnable cancel,Runnable leave){
        int y=frame("离开对战",BACK,280);
        ui.bold(question,LEFT+34,y+94,26,DEEP);
        ui.fit(detail,LEFT+34,y+136,19,WIDTH-68,MUTED);
        choices(y+186,"取消","确认离开",selected,cancel,leave);
    }

    void settings(int selected,Surrender vote,long seconds,String destination,IntConsumer choose,Runnable close){
        boolean active=vote!=Surrender.NONE;
        int y=frame("对战设置",null,active?310:238);
        boolean over=ui.hot(RIGHT-132,y+8,116,44,close);
        if(over)cut(ui,RIGHT-132,y+8,116,44,15,15,ACCENT);
        ui.bold("Esc",RIGHT-109,y+30,18,over?DEEP:ACCENT);
        ui.bold("返回",RIGHT-68,y+30,19,over?DEEP:PAPER);
        row(RULES,"规则","查看对战手册",y+80,selected==0,()->choose.accept(0));
        row(BACK,"离开",destination,y+152,selected==1,()->choose.accept(1));
        if(active){
            String hint=switch(vote){
                case TEAM -> "发起投票，需队友同意";
                case WAITING -> seconds<0?"等待队友同意":"等待队友同意  ·  "+seconds+" 秒";
                default -> "立即认输，结束本局";
            };
            row(FLAG,vote==Surrender.WAITING?"撤回投降":"投降",hint,y+224,selected==2,()->choose.accept(2));
        }
    }
    private void row(GameArt.Menu icon,String label,String hint,int y,boolean selected,Runnable run){
        int x=LEFT+22,w=WIDTH-44;
        boolean over=ui.hot(x+6,y,w-12,60,run);
        cut(ui,x,y,w,62,24,24,selected?ACCENT:over?PINE:RULE);
        cut(ui,x+2,y+2,w-4,selected?55:58,22,22,selected?DEEP:over?HOVER:PAPER);
        ui.menu(icon,x+34,y+30);
        ui.bold(label,x+76,y+30,23,selected?PAPER:icon==FLAG?RUST:DEEP);
        ui.fit(hint,x+205,y+30,18,276,selected?ACCENT:MUTED);
        if(selected)chevron(ui,x+w-62,y+30,1,ACCENT);
        else arrow(ui,x+w-56,y+30,PINE);
    }
}
