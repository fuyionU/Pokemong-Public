package arena.client;

import arena.model.Roster;
import arena.model.Roster.*;
import arena.model.State;
import arena.model.State.*;
import java.awt.Shape;
import java.util.List;
import static arena.client.CanvasPanel.*;

/** 战场上的信息层。只读快照，所有命令由 ArenaPanel 处理。 */
final class BattleHud {
    static final int PAPER=0xffffff, TEXT=0x000000, MUTED=0x50564f, PINE=0x284c34,
            DEEP=0x101411, ACCENT=0xffde44, RULE=0xc8d0c6, HOVER=0xedf4e8, RUST=0xac3518;
    static final int SLOT=258, TOP=524, SLOT_H=103, BADGE_Y=34, EFFECT_Y=69;
    private final BattleCanvas ui;
    private long now;
    private final Spring focus=new Spring(), sheet=new Spring();
    private final Counter turnNumber=new Counter(), secondsLeft=new Counter();
    private int slide;
    int slide(){return slide;}
    private final class Counter {
        private String old,visible;
        private long changed;
        void draw(String text,int x,int y,int size,int color,boolean animate){
            if(!text.equals(visible)){
                old=visible;visible=text;changed=now;
            }
            double t=Math.min(1,Math.max(0,(now-changed)/170_000_000.));
            if(!animate||t>=1||old==null){ui.bold(text,x,y,size,color);return;}
            Shape clip=ui.g.getClip();
            int h=size+6;
            ui.g.clipRect(x-2,y-h/2,Math.max(old.length(),text.length())*size,h);
            int dy=(int)(h*Math.pow(1-t,3));
            ui.bold(old,x,y+dy-h,size,color);
            ui.bold(text,x,y+dy,size,color);
            ui.g.setClip(clip);
        }
    }

    // 欠阻尼二阶系统的解析解。快速改选时保留原位置和速度，不积累动画队列。
    static final class Spring {
        private double value,velocity;
        private long time;
        private boolean started;
        void reset(){started=false;}
        double follow(double goal,long nanos){
            if(!started||nanos<time||nanos-time>350_000_000){
                value=goal;velocity=0;started=true;
            }else{
                double t=(nanos-time)/1e9,a=value-goal,b=(velocity+25*a)/19;
                double c=Math.cos(19*t),s=Math.sin(19*t),k=Math.exp(-25*t);
                double offset=k*(a*c+b*s);
                value=goal+offset;
                velocity=-25*offset+19*k*(b*c-a*s);
            }
            time=nanos;
            return value;
        }
    }
    final MoveRibbon ribbon;
    BattleHud(BattleCanvas ui){this.ui=ui;ribbon=new MoveRibbon(ui);}
    void reset(){focus.reset();ribbon.reset();secondsLeft.visible=null;}
    void begin(long nanos){now=nanos;}
    void sheetMotion(boolean open){
        slide=(int)Math.round(sheet.follow(open?0:14,now));
    }

    void clock(State state,Playback playback,long deadline){
        boolean playing=playback.active();
        int turn=playing?playback.round:state.round();
        turnNumber.draw("第 "+turn+" 回合",478,31,21,PAPER,turn>1);
        if(playing)ui.bold("结算中",609,31,18,ACCENT);
        else if(state.phase()==Phase.REPLACE)ui.bold("补位中",609,31,18,ACCENT);
        else if(state.phase()==Phase.BATTLE){
            if(state.remainingMs()==State.NO_TIMER)ui.bold("选招中",609,31,18,ACCENT);
            else{
                long t=Math.max(0,(deadline-System.nanoTime()+999_999_999)/1_000_000_000);
                if(state.format().vgc())t=Math.min(60,t);
                secondsLeft.draw(t+" s",609,31,19,t>10?ACCENT:0xff8a78,true);
            }
        }
    }
    void target(int x,int y,int width,int height,boolean active){
        BattleGlyph.target(ui,x,y,width,height,active,now);
    }
    void base(int y){
        int left=-ui.inset(),width=W-2*left;
        ui.rect(left,y,width,H-y+ui.topInset(),PAPER);
        ui.rect(left,y,width,1,RULE);
        ui.rect(left,y,width,4,ACCENT);
        if(y==520)wind(840,528,188,58);
    }
    void wind(int x,int y,int w,int h){ui.art("starbrook/breeze",x,y,w,h);}
    void line(int x,int y,int w){ui.rect(x,y,w,1,RULE);}
    void button(String label,int x,int y,int w,int h,boolean primary,Runnable run){
        tab(null,label,x,y,w,h,primary,run);
    }
    void tab(GameArt.Menu icon,String label,int x,int y,int w,int h,boolean primary,Runnable run){
        boolean over=ui.hot(x,y,w,h,run);
        int bg=primary?TEXT:over?HOVER:PAPER;
        ui.slab(x,y,w,h,primary?TEXT:over?PINE:RULE);
        ui.slab(x+1,y+1,w-2,h-2,bg);
        int size=icon==null?20:17;
        int space=icon==null?0:30;
        while(size>12&&ui.g.getFontMetrics(font(size,true)).stringWidth(label)>w-space-10)size--;
        if(icon!=null)ui.menu(icon,x+(w-ui.g.getFontMetrics(font(size,true)).stringWidth(label)-space)/2,y+h/2);
        ui.center(label,x+(w+space)/2,y+h/2,size,primary?PAPER:TEXT);
    }
    void overlay(GameArt.Menu icon,int x,int y,int w,int h,String caption,String hint,String back,Runnable close){
        ui.clearHits();ui.shade(0,0,W,H,DEEP,160-3*slide);
        BattleGlyph.sheet(ui,x,y,w,h);
        ui.menu(icon,x+27,y+44);
        ui.bold(caption,x+62,y+43,24,TEXT);
        int start=x+88+24*caption.length();
        ui.fit(hint,start,y+44,17,x+w-187-start,PINE);
        tab(GameArt.Menu.BACK,back,x+w-160,y+23,134,40,false,close);
        line(x+26,y+78,w-52);
    }
    void toast(String s){
        int width=Math.min(1060,64+s.length()*18);
        BattleGlyph.sheet(ui,(W-width)/2,8,width,47);
        ui.fit(s,(W-width)/2+30,32,18,width-60,TEXT);
    }

    // 回放只显示当前事件。伤害和恢复取当前事件的变化量，不预先揭示命中结果。
    void narration(String label,String message,Event event,Unit target,Move move,boolean skipped){
        int x=-ui.inset(),right=W+ui.inset(),y=ui.pairedCourt?456:H+ui.topInset()-94;
        ui.rect(x,y,right-x,94,DEEP);
        ui.rect(x,y,right-x,4,ACCENT);
        BattleGlyph.cut(ui,x,y,178,94,0,38,ACCENT);
        BattleGlyph.chevron(ui,x+22,y+48,1,DEEP);
        BattleGlyph.chevron(ui,x+39,y+48,1,DEEP);
        if(move!=null)GameArt.moveType(ui,move,x+72,y+48);
        else ui.fit(label,x+65,y+48,18,76,DEEP);
        int limit=right-94;
        if(target!=null&&event!=null&&event.change()!=0){
            int badge=limit-317;
            BattleGlyph.cut(ui,badge,y+16,317,64,25,25,PAPER);
            ui.g.drawImage(GameArt.partyIcon(target.appearance()),badge+22,y+13,64,64,null);
            ui.fit(target.pet().shortName(),badge+88,y+48,21,99,DEEP);
            ui.fit((event.change()>0?"+":"")+event.change()+" HP",badge+193,y+48,25,96,event.change()>0?PINE:RUST);
            limit=badge-15;
        }
        int start=x+191, width=limit-start, size=32;
        while(size>23&&ui.g.getFontMetrics(font(size,true)).stringWidth(message)>width)size--;
        var lines=wrap(message,width,size);
        while(lines.size()*(size+5)>82&&size>10)lines=wrap(message,width,--size);
        int cy=y+48-(lines.size()-1)*(size+5)/2;
        for(String part:lines){
            int at=move==null?-1:part.lastIndexOf(move.name());
            if(at<0)ui.bold(part,start,cy,size,PAPER);
            else{
                var fm=ui.g.getFontMetrics(font(size,true));
                String prefix=part.substring(0,at);
                ui.bold(prefix,start,cy,size,PAPER);
                int nameX=start+fm.stringWidth(prefix);
                ui.bold(move.name(),nameX,cy,size,ACCENT);
                ui.bold(part.substring(at+move.name().length()),nameX+fm.stringWidth(move.name()),cy,size,PAPER);
            }
            cy+=size+5;
        }
        if(!skipped){
            ui.bold("快进",right-78,y+48,18,PAPER);
            BattleGlyph.arrow(ui,right-31,y+48,ACCENT);
        }
    }
    private List<String> wrap(String message,int width,int size){
        var fm=ui.g.getFontMetrics(font(size,true));
        var lines=new java.util.ArrayList<String>();
        int start=0,used=0;
        for(int i=0;i<message.length();){
            int cp=message.codePointAt(i);
            int n=fm.charWidth(cp);
            if(used+n>width){lines.add(message.substring(start,i));start=i;used=0;}
            used+=n;
            i+=Character.charCount(cp);
        }
        lines.add(message.substring(start));
        return lines;
    }

    static int left(int i){return 24+271*i;}
    void moves(State state,int selected,boolean enabled,int highlighted){
        Member member=state.self().current();
        if(!enabled)focus.reset();
        int cursor=(int)Math.round(focus.follow(left(selected),now));
        var moves=member.moves();
        boolean struggle=member.struggle();
        for(int i=0;i<4;i++){
            if(enabled&&left(i)==cursor)continue;
            slot(state,member,state.sky().effective(),moves,i,struggle,enabled,false,highlighted);
        }
        if(!enabled)return;
        // 反色层只沿水平方向移动。图标始终使用原色，点击区固定于四个槽位。
        ui.rect(cursor,TOP,SLOT,SLOT_H,TEXT);
        ui.rect(cursor,TOP+SLOT_H-4,SLOT,4,ACCENT);
        BattleGlyph.cut(ui,cursor,TOP,16,25,0,12,ACCENT);
        Shape clip=ui.g.getClip();
        ui.g.clipRect(cursor+5,TOP+7,SLOT-10,SLOT_H-14);
        for(int i=0;i<4;i++){
            if(Math.abs(left(i)-cursor)<SLOT)slot(state,member,state.sky().effective(),moves,i,struggle,true,true,highlighted);
        }
        ui.g.setClip(clip);
        if(Math.abs(cursor-left(selected))<7)BattleGlyph.chevron(ui,cursor+SLOT-34,TOP+19,1,ACCENT);
    }
    private void matchups(State state,int id,int highlighted,boolean inverse){
        var targets=state.matchups();
        int width=targets.size()==2?(SLOT-24)/2:SLOT-20;
        for(int i=0;i<targets.size();i++){
            var target=targets.get(i);
            if(id>=target.moves().size()||target.moves().get(id)==Effectiveness.NONE)continue;
            String seat=state.size()==4?Roster.seat(target.seat()):"";
            matchup(left(id)+10+i*(width+4),TOP+EFFECT_Y,width,seat,target.moves().get(id),highlighted==target.seat(),inverse);
        }
    }
    private static String effectText(Effectiveness effect){
        return switch(effect){
            case SUPER -> "效果绝佳";
            case NORMAL -> "有效果";
            case RESISTED -> "效果不好";
            case IMMUNE -> "无效";
            case NONE -> "";
        };
    }
    private static int effectColor(Effectiveness effect){
        return switch(effect){case SUPER->PINE;case NORMAL->MUTED;default->RUST;};
    }
    private void matchup(int x,int y,int width,String seat,Effectiveness effect,boolean highlighted,boolean inverse){
        String label=effectText(effect);
        int color=effectColor(effect);
        if(inverse)color=PAPER;
        ui.rect(x,y-3,width,highlighted?3:1,highlighted?GOLD:inverse?0x686868:RULE);
        if(highlighted)ui.rect(x,y+24,width,2,GOLD);
        int size=seat.isEmpty()?18:16;
        int textWidth=ui.g.getFontMetrics(font(size,true)).stringWidth(label);
        int start=x+(width-textWidth-18-(seat.isEmpty()?0:21))/2;
        if(!seat.isEmpty()){
            ui.bold(seat,start,y+13,16,inverse?PAPER:TEXT);
            start+=21;
        }
        BattleGlyph.effect(ui,start,y+6,effect,color);
        ui.bold(label,start+18,y+13,size,color);
    }
    // 回放中保留本回合的四格，不能透露下一只精灵，也不注册选招热区。
    void replaySlots(Member member,arena.model.Weather weather){
        base(456);
        var moves=member.moves();
        for(int i=0;i<4;i++)slot(null,member,weather,moves,i,member.struggle(),false,false,-1);
    }
    private void slot(State state,Member member,arena.model.Weather weather,List<Move> moves,int id,boolean struggle,
                      boolean act,boolean inverse,int highlighted){
        // 回放的前 94 像素留给旁白，等待期间也不绘制选招详情。
        int x=left(id),y=act?TOP:553;
        if(id>=member.pp().size()){
            if(!inverse)ui.rect(x,y,SLOT,SLOT_H,HOVER);
            ui.center("空招式槽",x+SLOT/2,y+SLOT_H/2,18,inverse?RULE:MUTED);
            return;
        }
        Move m=id==0&&struggle?Roster.STRUGGLE:moves.get(id);
        m=MoveDetails.battleMove(m,weather,member);
        boolean usable=act&&(member.usable(id)||m==Roster.STRUGGLE);
        if(!inverse){
            boolean over=usable&&ui.hovering(x,y,SLOT,SLOT_H);
            ui.rect(x,y,SLOT,SLOT_H,over?PINE:RULE);
            ui.rect(x+1,y+1,SLOT-2,SLOT_H-2,over?HOVER:PAPER);
        }
        int fg=inverse?PAPER:usable?TEXT:MUTED;
        ui.fit(m.name(),x+16,y+18,23,208,fg);
        GameArt.moveType(ui,m,x+15,y+BADGE_Y+14);
        ui.art(GameArt.categoryKey(m.category()),x+84,y+BADGE_Y,64,28);

        int pp=m==Roster.STRUGGLE?-1:member.pp().get(id);
        int max=member.copied()==null&&member.build().ids().get(id)==m.id()?m.uses():5;
        ui.fit(pp<0?"PP 不限":"PP "+pp+"/"+max,x+160,y+BADGE_Y+14,18,88,fg);
        if(usable)matchups(state,id,highlighted,inverse);
        else if(act&&pp>0)ui.center("本回合受限",x+SLOT/2,y+EFFECT_Y+13,18,MUTED);
    }

    // 1120×700 的逻辑画布，乘车窗口另外有左右各 80、上下各 10 像素。
    // 外缘跟随窗口，角色、技能特效和两种输入仍使用同一坐标系。
    static final int MOVE_Y=324, MOVE_H=68, MOVE_STEP=76, MOVE_W=505;
    static final int SWAP_X=32, KEYS_Y=642, WEATHER_X=530;
    static java.awt.Rectangle courtSlot(int i,int inset,boolean selected){
        int width=MOVE_W+i*16+(selected?32:0);
        return new java.awt.Rectangle(W+inset-width,MOVE_Y+i*MOVE_STEP,width,MOVE_H);
    }
    void duelHeader(State state,Playback playback,long deadline,String room){
        var sky=playback.active()?playback.sky:state.sky();
        if(sky.weather()!=arena.model.Weather.CLEAR){
            WeatherArt.badge(ui,sky,WEATHER_X);
        }else if(room!=null){
            BattleGlyph.cut(ui,WEATHER_X,13,151,38,15,15,DEEP);
            ui.center(room,WEATHER_X+75,32,18,PAPER);
        }
        int x=726+ui.inset(), y=8, w=W+ui.inset()-x;
        BattleGlyph.cut(ui,x,y,30,50,21,21,ACCENT);
        BattleGlyph.cut(ui,x+14,y,w-14,50,21,0,DEEP);
        int turn=playback.active()?playback.round:state.round();
        turnNumber.draw("第 "+turn+" 回合",x+43,y+25,22,PAPER,turn>1);
        String phase=playback.active()?"结算中":state.phase()==Phase.REPLACE?"补位中":
                state.phase()==Phase.END?"已结束":state.remainingMs()==State.NO_TIMER?"选招中":null;
        int timer=x+171;
        if(phase!=null)ui.bold(phase,timer,y+25,22,ACCENT);
        else{
            long t=Math.max(0,(deadline-System.nanoTime()+999_999_999)/1_000_000_000);
            secondsLeft.draw(String.format(java.util.Locale.ROOT,"%02d:%02d",t/60,t%60),timer,y+25,25,t>10?ACCENT:0xff8774,true);
        }
    }
    void settingsButton(boolean duel,Runnable open){
        int x=duel?W+ui.inset()-122:986,y=duel?8:6;
        ui.rect(x-6,y+12,2,26,0x6b706b);
        boolean over=ui.hot(x,y,116,50,open);
        if(over)BattleGlyph.cut(ui,x,y+6,116,38,12,12,ACCENT);
        BattleGlyph.gear(ui,x+33,y+25,over?DEEP:ACCENT);
        ui.center("设置",x+76,y+25,20,over?DEEP:PAPER);
    }
    private void key(String key,String text,int x,int w,Runnable run){
        boolean over=ui.hot(x,KEYS_Y,w,46,run);
        int size=key.length()==1?27:58;
        ui.slab(x,KEYS_Y+8,size,31,run==null?MUTED:ACCENT);
        if(!over)ui.slab(x+2,KEYS_Y+10,size-4,25,DEEP);
        ui.center(key,x+size/2,KEYS_Y+22,18,over?DEEP:run==null?RULE:ACCENT);
        ui.bold(text,x+size+8,KEYS_Y+23,20,over?ACCENT:run==null?RULE:PAPER);
    }
    void shadeKeys(){
        int left=-ui.inset(),bottom=H+ui.topInset();
        var paint=ui.g.getPaint();
        ui.g.setPaint(new java.awt.GradientPaint(0,504,new java.awt.Color(DEEP,true),
                0,bottom,new java.awt.Color(0xef060807,true)));
        ui.g.fillRect(left,504,W-2*left,bottom-504);
        ui.g.setPaint(paint);
    }
    void court(State state,int selected,boolean enabled,String hint,java.util.function.IntConsumer choose,
               Runnable swap,Runnable log,Runnable confirm,boolean aiming){
        int base=SWAP_X-ui.inset(),right=W+ui.inset();
        var member=state.self().current();
        var moves=member.moves();
        // 选中行向左伸出，右侧徽章、PP 和相性始终对齐。
        Move current=null;
        for(int i=0;i<4;i++){
            int pick=i;
            boolean empty=i>=member.pp().size();
            boolean struggle=i==0&&member.struggle();
            boolean usable=enabled&&!empty&&(struggle||member.usable(i));
            boolean on=usable&&selected==i;
            var r=courtSlot(i,ui.inset(),on);
            int x=r.x,y=r.y,cy=y+MOVE_H/2;
            boolean hover=usable&&ui.hot(x+14,y,r.width-14,r.height,()->choose.accept(pick));
            BattleGlyph.cut(ui,x,y+4,r.width,MOVE_H,29,0,DEEP);
            BattleGlyph.cut(ui,x,y,r.width,MOVE_H,29,0,on?ACCENT:0xcad7ce);
            BattleGlyph.cut(ui,x+2,y,r.width-2,MOVE_H-4,27,0,on?0x090d0b:hover?HOVER:usable?PAPER:0xe3e8e3);
            BattleGlyph.cut(ui,x,y,37,MOVE_H,29,29,on?ACCENT:hover?PINE:0xa8bfae);
            if(on){
                for(int k=0;k<2;k++){
                    int mark=x-49+k*17;
                    BattleGlyph.chevron(ui,mark+3,cy+2,1,DEEP);
                    BattleGlyph.chevron(ui,mark,cy-1,1,ACCENT);
                }
            }
            ui.bold(""+(i+1),x+38,cy-2,23,on?ACCENT:MUTED);
            if(empty){ui.bold("空招式槽",x+70,cy-2,22,MUTED);continue;}
            var m=MoveDetails.battleMove(struggle?Roster.STRUGGLE:moves.get(i),state.sky().effective(),member);
            if(on)current=m;
            int fg=on?PAPER:usable?TEXT:MUTED;
            int images=right-305;
            ui.fit(m.name(),x+70,cy-2,29,images-x-80,fg);
            GameArt.moveType(ui,m,images,cy-2);
            ui.art(GameArt.categoryKey(m.category()),images+68,cy-16,64,28);
            ui.rect(right-152,y+11,2,42,on?0x717a74:0xb4bdb7);
            int max=member.copied()==null&&member.build().ids().get(i)==m.id()?m.uses():5;
            String pp=struggle?"PP 不限":"PP "+member.pp().get(i)+"/"+max;
            var results=state.matchups();
            var effect=!usable||results.isEmpty()||i>=results.get(0).moves().size()?Effectiveness.NONE:results.get(0).moves().get(i);
            boolean two=effect!=Effectiveness.NONE||enabled&&!usable;
            ui.center(pp,right-80,two?y+18:cy-2,21,fg);
            if(!usable&&enabled)ui.center(member.pp().get(i)==0?"PP 耗尽":"本回合受限",right-80,y+46,17,RUST);
            else if(effect!=Effectiveness.NONE)affinity(right-80,y+47,effect,on);
        }
        // 给第四格的双箭头留空，即使状态文字很长也不能伸入技能列表。
        int limit=right-650;
        String conditions=conditions(state);
        int space=limit-base;
        int hintWidth=conditions.isBlank()?space:Math.min(space*2/3,ui.g.getFontMetrics(font(25,true)).stringWidth(hint));
        ui.fit(hint,base+2,614,25,hintWidth,DEEP);
        ui.fit(hint,base,612,25,hintWidth,PAPER);
        int start=base+hintWidth+14;
        String extra=conditions.isBlank()?"":status(conditions,start,612,limit-start,ACCENT);
        footer(state,current,swap,log,enabled?confirm:null,aiming,extra);
    }
    private String conditions(State state){
        String text=state.self().current().conditions(),weather=state.sky().condition();
        return !weather.isBlank()&&text.startsWith(weather)?text.substring(weather.length()).stripLeading():text;
    }
    private String status(String text,int x,int y,int width,int color){
        var fm=ui.g.getFontMetrics(font(14,true));
        if(fm.stringWidth(text)<=width){
            ui.fit(text,x,y,16,width,color);
            return "";
        }
        // 状态过多时留在自己的区域，完整列表放在效果页之后。
        int end=text.length();
        while(end>0&&fm.stringWidth(text.substring(0,end)+"…")>width)end--;
        ui.bold(text.substring(0,end).stripTrailing()+"…",x,y,14,color);
        return "场上状态  "+text;
    }
    void pairedFooter(State state,Move move,Runnable swap,Runnable log,Runnable confirm,boolean aiming){
        String extra=status(conditions(state),425,503,298,PAPER);
        footer(state,move,swap,log,confirm,aiming,extra);
    }
    private void footer(State state,Move move,Runnable swap,Runnable log,Runnable confirm,boolean aiming,String extra){
        boolean pair=state.size()==4;
        int base=SWAP_X-ui.inset(),right=W+ui.inset();
        var member=state.self().current();
        boolean item=!pair&&member.itemId()!=0;
        int gap=item?88:106;
        if(pair)ui.rect(-ui.inset(),634,W+2*ui.inset(),H+ui.topInset()-634,DEEP);
        key("Q","换人",base,gap-4,swap);
        key("L","记录",base+gap,gap-4,log);
        key("Enter",aiming?"确认":"选目标",base+2*gap,132,confirm);
        if(item){
            int x=base+314;
            GameArt.item(ui,member.item(),x,646,36);
            ui.fit(member.item().name(),x+40,665,17,108,member.suppressed()?RULE:PAPER);
        }
        if(move==null){
            BattleGlyph.cut(ui,right-447,634,447,49,22,0,DEEP);
            ui.center("等待本回合结算",right-223,658,21,ACCENT);
            return;
        }
        int pageX=base+(item?466:365);
        int w=Math.min(644,right-pageX-129);
        ribbon.draw(state,move,right-w,pair?634:630,w,pair?66+ui.topInset():66+ui.topInset()/2,extra);
        String counter=ribbon.counter();
        if(!counter.isEmpty()){
            key("V",ribbon.hint()+counter,pageX,123,ribbon::next);
            ui.hot(right-w+MoveRibbon.LEFT,666,w-MoveRibbon.LEFT,30,ribbon::next);
        }
    }
    private void affinity(int x,int y,Effectiveness effect,boolean on){
        String text=effectText(effect);
        int left=x-10-ui.g.getFontMetrics(font(18,true)).stringWidth(text)/2;
        int color=on?effect==Effectiveness.SUPER?0xa6f1a8:effect==Effectiveness.NORMAL?PAPER:0xffab93:effectColor(effect);
        BattleGlyph.effect(ui,left,y-7,effect,color);
        ui.bold(text,left+20,y,18,color);
    }
    void courtResult(String title,String line,String primary,String secondary,Runnable first,Runnable second,Runnable log){
        int x=W+ui.inset()-552;
        BattleGlyph.cut(ui,x,357,552,228,52,0,DEEP);
        BattleGlyph.cut(ui,x+49,357,503,5,2,0,ACCENT);
        ui.fit(title,x+74,403,31,449,ACCENT);
        ui.fit(line,x+74,452,20,451,PAPER);
        if(first!=null)button(primary,x+74,502,215,52,false,first);
        if(second!=null)button(secondary,x+304,502,196,52,false,second);
        key("L","记录",SWAP_X-ui.inset(),99,log);
    }
}
