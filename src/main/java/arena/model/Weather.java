package arena.model;

import arena.model.Roster.Element;
import arena.model.Roster.Move;
import static arena.model.Roster.Element.*;

/** 天气与招式、岩石、特性的对应关系。服务器和选招预览使用相同的修正。 */
public enum Weather {
    CLEAR("无天气", "", 0, 0, 0, NORMAL),
    SUN("大晴天", "sunny", 241, 284, 70, FIRE),
    RAIN("下雨", "rain", 240, 285, 2, WATER),
    SAND("沙暴", "sandstorm", 201, 283, 45, ROCK),
    HAIL("冰雹", "hail", 258, 282, 117, ICE),
    FOG("浓雾", "fog", 0, 0, 0, NORMAL);

    public final String label, art;
    public final int move, rock, ability;
    public final Element ballType;
    Weather(String label,String art,int move,int rock,int ability,Element ballType){
        this.label=label;this.art=art;this.move=move;this.rock=rock;this.ability=ability;this.ballType=ballType;
    }
    public static Weather byMove(int id){
        for(var w:values())if(w.move!=0&&w.move==id)return w;
        return CLEAR;
    }
    public static Weather byAbility(int id){
        for(var w:values())if(w.ability!=0&&w.ability==id)return w;
        return CLEAR;
    }
    public int recovery(int hp){return this==SUN?2*hp/3:this==CLEAR?hp/2:hp/4;}
    public int power(Move m){
        if(m.id()==311&&this!=CLEAR)return 2*m.power();
        if(m.id()==76&&this!=SUN&&this!=CLEAR)return m.power()/2;
        return m.power();
    }
    public int accuracy(Move m){
        if((m.id()==87||m.id()==542)&&this==SUN)return 50;
        if((m.id()==87||m.id()==542)&&this==RAIN||m.id()==59&&this==HAIL)return 0;
        return m.accuracy();
    }
    public static boolean oneHit(int id){return id==12||id==32||id==90||id==329;}
    public int adjustAccuracy(int id,int value){
        return this==FOG&&!oneHit(id)?value*6/10:value;
    }
    public double damage(Element type){
        if(this!=SUN&&this!=RAIN||type!=FIRE&&type!=WATER)return 1;
        return (this==SUN)==(type==FIRE)?1.5:.5;
    }
    public int form(int dex,int ability){
        if(dex==421)return Roster.byKey(this==SUN?"cherrim-sunny":"cherrim");
        if(dex!=351)return -1;
        if(ability!=59)return Roster.byDex(351);
        return Roster.byKey(switch(this){
            case SUN -> "castform-sunny";
            case RAIN -> "castform-rainy";
            case HAIL -> "castform-snowy";
            default -> "castform";
        });
    }

    /** turns 为 0 表示无时限。屏蔽不改变当前天气及其剩余回合。 */
    public record Sky(Weather weather,int turns,boolean suppressed) {
        public static final Sky CLEAR_SKY=new Sky(CLEAR,0,false);
        public Sky {
            if(turns<0||turns>8||weather==CLEAR&&(turns!=0||suppressed)||weather==FOG&&turns!=0)
                throw new IllegalArgumentException("天气状态有误");
        }
        public Weather effective(){return suppressed?CLEAR:weather;}
        // 同天气不刷新。白金的冰雹招式只检查限时冰雹，允许覆盖永久冰雹。
        public int duration(Weather next,int item){
            if(next.move==0||weather==next&&!(next==HAIL&&turns==0))return 0;
            return item==next.rock?8:5;
        }
        public String condition(){
            if(weather==CLEAR)return "";
            String label=weather==RAIN?"求雨":weather.label;
            return label+(turns>0?turns:"")+(suppressed?"(屏蔽)":"");
        }
        public String encode(){return weather.name()+","+turns+","+(suppressed?1:0);}
        public static Sky decode(String token){
            var parts=token.split(",",-1);
            if(parts.length!=3)throw new IllegalArgumentException("天气数据有误");
            return new Sky(valueOf(parts[0]),Integer.parseInt(parts[1]),parts[2].equals("1"));
        }
    }
}
