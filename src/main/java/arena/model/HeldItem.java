package arena.model;

import arena.model.Roster.*;
import java.util.*;

/** 编号沿用白金与黑白的道具索引。0 只表示空槽。 */
public record HeldItem(int id,String name,String english,String usage,String description,Element boost,
                       int fling,Element type,int power) {
    public static final HeldItem NONE=new HeldItem(0,"未携带","","","",null,0,null,0);
    public static final HeldItem HONEY=new HeldItem(94,"甜甜蜜","Honey","赛后采集","采蜜获得的本局纪念品。",null,0,null,0);
    private static final Map<Integer,HeldItem> INDEX=new LinkedHashMap<>();
    private static final Map<Integer,HeldItem> REWARDS=new HashMap<>();
    public boolean rewardOnly(){return REWARDS.containsKey(id);}
    public static final int EVIOLITE=538,FLOAT_STONE=539,ROCKY_HELMET=540,AIR_BALLOON=541,
            RED_CARD=542,RING_TARGET=543,BINDING_BAND=544,ABSORB_BULB=545,CELL_BATTERY=546,EJECT_BUTTON=547;
    public static boolean gem(int id){return id>=548&&id<=564;}
    public static boolean unova(int id){return Forms.drive(id)||id>=EVIOLITE&&id<=564;}
    private static final BitSet EVOLVABLE=new BitSet();
    public static final List<HeldItem> ALL;
    static {
        for(String[] row:Roster.rows("gen5-evolvable"))EVOLVABLE.set(Integer.parseInt(row[0]));
        for(String source:List.of("held","drives","unova-items"))for(String[] f:Roster.rows(source)){
            int id=Integer.parseInt(f[0]);
            var item=new HeldItem(id,f[1],f[2],f[3],f[4],element(f[5]),
                    Integer.parseInt(f[6]),element(f[7]),Integer.parseInt(f[8]));
            if(id<=0||INDEX.put(id,item)!=null)throw new IllegalStateException("携带道具编号冲突");
        }
        ALL=List.copyOf(INDEX.values());
        REWARDS.put(HONEY.id,HONEY);
        for(String[] f:Roster.rows("pickup")){
            int id=Integer.parseInt(f[0]);
            var item=new HeldItem(id,f[1],f[2],"赛后捡拾","捡拾获得的本局纪念品。",null,0,null,0);
            if(INDEX.containsKey(id)||REWARDS.put(id,item)!=null)throw new IllegalStateException("捡拾道具编号冲突");
        }
    }
    private static Element element(String s){return s.equals("-")?null:Element.valueOf(s);}
    public boolean berry(){return type!=null;}
    public static HeldItem get(int id){
        if(id==0)return NONE;
        if(REWARDS.containsKey(id))return REWARDS.get(id);
        HeldItem item=INDEX.get(id);
        if(item==null)throw new IllegalArgumentException("未知携带道具");
        return item;
    }
    public boolean choice(){return id==220||id==287||id==297;}
    public boolean trainingWeight(){return id==215||id>=289&&id<=294;}
    public boolean implemented(){
        if(trainingWeight())return true;
        return switch(id){
            case 219,228,280 -> false;
            default -> usage.equals("对战效果");
        };
    }
    public boolean matches(int dex){
        return switch(id){
            case EVIOLITE -> EVOLVABLE.get(dex);
            case 112 -> dex==487;
            case 116,117,118,119 -> dex==649;
            case 135 -> dex==483;
            case 136 -> dex==484;
            case 225 -> dex==380||dex==381;
            case 226,227 -> dex==366;
            case 236 -> dex==25;
            case 256 -> dex==113;
            case 257,274 -> dex==132;
            case 258 -> dex==104||dex==105;
            case 259 -> dex==83;
            default -> true;
        };
    }
    public Element driveType(){
        return switch(id){
            case 116 -> Element.WATER;
            case 117 -> Element.ELECTRIC;
            case 118 -> Element.FIRE;
            case 119 -> Element.ICE;
            default -> null;
        };
    }
    public Move applyPlate(Move m,Species user){
        if(m.id()!=449&&m.id()!=546)return m;
        Element kind=m.id()==546?(driveType()==null?m.type():driveType()):
                Forms.plate(id)?boost:user.dex()==493?user.element():m.type();
        if(kind==m.type())return m;
        return new Move(m.name(),m.effect(),m.power(),m.priority(),m.uses(),
                kind.label+"  特殊 "+m.power()+" · "+m.accuracy()+"%",m.id(),kind,m.category(),m.accuracy());
    }
}
