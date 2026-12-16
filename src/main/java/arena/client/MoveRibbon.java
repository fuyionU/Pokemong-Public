package arena.client;

import arena.model.Roster;
import arena.model.Roster.Category;
import arena.model.Roster.Move;
import arena.model.State;
import java.awt.FontMetrics;
import java.awt.font.FontRenderContext;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import static arena.client.BattleHud.*;
import static arena.client.CanvasPanel.font;

/** 选招时的固定双行栏。翻页只改变第二行，范围、风险和基础数值始终可见。 */
final class MoveRibbon {
    static final int SIZE=21, LEFT=48, RIGHT=16, WARNING=0xffab93;
    private static final String NUMBER="[+\\-−]?\\d+(?:[./～–]\\d+)*(?:%| ?(?:回合|次|级|倍|点|层|HP))?";
    private static final Pattern TOKEN=Pattern.compile("(?:"+NUMBER+"|[A-Za-z]+|\\X)[，。！？、；：）】」]*");
    private static final Pattern HIGHLIGHT=Pattern.compile(NUMBER+"|反伤|自身损失|自身承受|自身倒下|非接触|接触");
    private static final Pattern SELF=Pattern.compile("各?降低 \\d+ 级|"+HIGHLIGHT.pattern());
    private final BattleCanvas ui;
    private Move last;
    private String extra="";
    private FontRenderContext context;
    private int page,width;
    private List<String> pages=List.of();

    MoveRibbon(BattleCanvas ui){this.ui=ui;}
    void reset(){page=0;}
    void next(){if(!pages.isEmpty())page=(page+1)%pages.size();}
    String counter(){return pages.size()>1?(page+1)+"/"+pages.size():"";}
    String hint(){return page+1==pages.size()?"返回 ":"详情 ";}

    // 按实际字体宽度装入完整数值、单位和句末标点，优先在句号或逗号处换页。
    static List<String> paginate(String text,FontMetrics fm,int limit){
        var result=new ArrayList<String>();
        var tokens=TOKEN.matcher(text);
        int start=0;
        while(start<text.length()){
            int end=start,stop=start,sentence=start;
            tokens.region(start,text.length());
            while(tokens.find()){
                int candidate=tokens.end();
                if(fm.stringWidth(text.substring(start,candidate))>limit)break;
                end=candidate;
                if("。！？；".indexOf(text.charAt(end-1))>=0)sentence=end;
                else if("，、".indexOf(text.charAt(end-1))>=0)stop=end;
            }
            if(end==start){ // 超长的连续字母或数字也必须前进，不能丢字。
                do{end=text.offsetByCodePoints(end,1);}
                while(end<text.length()&&fm.stringWidth(text.substring(start,text.offsetByCodePoints(end,1)))<=limit);
            }else if(end<text.length()){
                if(sentence>start)end=sentence;
                else if(stop>start)end=stop;
            }
            String line=text.substring(start,end).strip();
            if(!line.isEmpty())result.add(line);
            start=end;
        }
        return result;
    }
    static List<String> content(Move move,FontMetrics fm,int limit){
        var lines=paginate(MoveDetails.battleEffect(move),fm,limit);
        if(move.category()!=Category.STATUS){
            String contact=Roster.contact(move.id())?"接触招式，可触发接触类特性。":"非接触招式，不触发接触类特性。";
            lines.addAll(paginate(contact,fm,limit));
        }
        return lines;
    }
    void draw(State state,Move move,int x,int top,int w,int h,String status){
        var fm=ui.g.getFontMetrics(font(SIZE,true));
        if(!move.equals(last)||!status.equals(extra)||width!=w||!fm.getFontRenderContext().equals(context)){
            if(!move.equals(last))reset();
            last=move;extra=status;width=w;context=fm.getFontRenderContext();
            pages=content(move,fm,w-LEFT-RIGHT);
            if(!extra.isEmpty())pages.addAll(paginate(extra,fm,w-LEFT-RIGHT));
            page=Math.min(page,pages.size()-1);
        }
        int cy=top+18,slant=h*2/5;
        BattleGlyph.cut(ui,x,top,slant+8,h,slant,slant,ACCENT);
        BattleGlyph.cut(ui,x+12,top,w-12,h,slant,0,DEEP);
        boolean alert=MoveDetails.partnerInRange(state,move);
        String scope=MoveDetails.scope(state,move);
        int tag=x+LEFT;
        int tagWidth=42+ui.g.getFontMetrics(font(18,true)).stringWidth(scope);
        BattleGlyph.cut(ui,tag,cy-13,tagWidth,26,10,10,alert?WARNING:ACCENT);
        BattleGlyph.effect(ui,tag+13,cy-7,alert?State.Effectiveness.RESISTED:State.Effectiveness.SUPER,DEEP);
        ui.bold(scope,tag+31,cy,18,DEEP);
        String power=move.category()==Category.STATUS||move.power()==0?"—":""+move.power();
        String accuracy=move.accuracy()==0?"免判定":move.accuracy()+"%";
        String priority=(move.priority()>0?"+":"")+move.priority();
        int start=tag+128,step=(x+w-RIGHT-start)/3;
        stat(start,cy,"威力",power);
        stat(start+step,cy,"命中",accuracy);
        stat(start+2*step+6,cy,"先制",priority);
        var clip=ui.g.getClip();
        ui.g.clipRect(tag,top+32,w-LEFT-RIGHT,h-32);
        effect(pages.get(page),tag,top+48,fm);
        ui.g.setClip(clip);
    }
    private void stat(int x,int y,String label,String value){
        ui.bold(label,x,y,19,PAPER);
        ui.bold(value,x+45,y,20,ACCENT);
    }
    private void effect(String line,int x,int y,FontMetrics fm){
        var parts=(line.startsWith("自身")?SELF:HIGHLIGHT).matcher(line);
        int start=0;
        while(parts.find()){
            ui.bold(line.substring(start,parts.start()),x+fm.stringWidth(line.substring(0,start)),y,SIZE,PAPER);
            String part=parts.group();
            boolean cost=part.startsWith("自身")||part.equals("反伤")||part.contains("降低");
            int color=cost?WARNING:ACCENT;
            ui.bold(part,x+fm.stringWidth(line.substring(0,parts.start())),y,SIZE,color);
            start=parts.end();
        }
        ui.bold(line.substring(start),x+fm.stringWidth(line.substring(0,start)),y,SIZE,PAPER);
    }
}
