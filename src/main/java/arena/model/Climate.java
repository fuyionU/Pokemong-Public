package arena.model;

import java.time.MonthDay;
import static arena.model.Weather.*;

/** 大厅的地图预设。只区分进入战斗后的效果，日期由服务器提供。 */
public enum Climate {
    STANDARD("标准对战",CLEAR),
    ROUTE_215("215 号道路",RAIN),
    ROUTE_217("217 号道路",HAIL),
    ROUTE_228("228 号道路",SAND),
    ROUTE_210("210 号道路北段",FOG),
    ROUTE_212("212 号道路南段",RAIN),
    ROUTE_213("213 号道路",CLEAR),
    ROUTE_216("216 号道路",HAIL),
    LAKE("睿智湖前",HAIL),
    SNOWPOINT("雪峰市",HAIL),
    DISTORTION_WORLD("毁坏的世界",CLEAR);

    public final String label;
    private final Weather normal;
    Climate(String label,Weather normal){this.label=label;this.normal=normal;}
    public String description(MonthDay date){
        int day=date.getMonthValue()*100+date.getDayOfMonth();
        return switch(this){
            case ROUTE_217 -> "暴风雪";
            case ROUTE_212 -> battle(date)==CLEAR?"多云":"雨天";
            case ROUTE_213 -> battle(date)==CLEAR?"晴朗或多云":"下雨";
            case ROUTE_216 -> switch(day){
                case 112 -> "小雪";
                case 227,229,911,1004,1014,1029,1122,1226,1231 -> "暴风雪";
                default -> "大雪";
            };
            case LAKE -> switch(day){
                case 101,112,227,229,807,910,1021,1124,1223 -> "小雪";
                default -> "大雪";
            };
            case SNOWPOINT -> battle(date)==CLEAR?"钻石尘":"小雪";
            default -> "";
        };
    }
    public Weather battle(MonthDay date){
        int day=date.getMonthValue()*100+date.getDayOfMonth();
        return switch(this){
            case ROUTE_212 -> day==430?CLEAR:RAIN;
            case ROUTE_213 -> switch(day){
                case 124,313,511,711,809,820,1018,1110,1202,1231 -> RAIN;
                default -> CLEAR;
            };
            case SNOWPOINT -> switch(day){
                case 112,227,229,315,331,422,430,902,920,1030 -> CLEAR;
                default -> HAIL;
            };
            default -> normal;
        };
    }
    public record Setup(Climate map,MonthDay date,int host) {
        public static final Setup DEFAULT=new Setup(STANDARD,MonthDay.of(1,1),0);
        public Weather initial(){return map.battle(date);}
    }
}
