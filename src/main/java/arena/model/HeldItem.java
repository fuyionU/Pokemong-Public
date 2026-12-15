package arena.model;

import arena.model.Roster.*;
import java.util.*;

/** 编号来自白金道具表。0 只表示空槽。 */
public record HeldItem(int id,String name,String english,String usage,String description,Element boost,
                       int fling,Element type,int power) {
    public static final HeldItem NONE=new HeldItem(0,"未携带","","","",null,0,null,0);
    private static final Map<Integer,HeldItem> INDEX=new LinkedHashMap<>();
    public static final List<HeldItem> ALL;
    static {
        for(String[] f:Roster.rows("held")){
            int id=Integer.parseInt(f[0]);
            var item=new HeldItem(id,f[1],f[2],f[3],f[4],element(f[5]),
                    Integer.parseInt(f[6]),element(f[7]),Integer.parseInt(f[8]));
            if(id<=0||INDEX.put(id,item)!=null)throw new IllegalStateException("携带道具编号冲突");
        }
        ALL=List.copyOf(INDEX.values());
    }
    private static Element element(String s){return s.equals("-")?null:Element.valueOf(s);}
    public boolean berry(){return type!=null;}
    public static HeldItem get(int id){
        if(id==0)return NONE;
        HeldItem item=INDEX.get(id);
        if(item==null)throw new IllegalArgumentException("未知携带道具");
        return item;
    }
    public boolean choice(){return id==220||id==287||id==297;}
    public boolean trainingWeight(){return id==215||id>=289&&id<=294;}
    public boolean implemented(){
        if(trainingWeight())return true;
        return switch(id){
            case 219,228,280,286 -> false;
            default -> usage.equals("对战效果");
        };
    }
    public boolean matches(int dex){
        return switch(id){
            case 112 -> dex==487;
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
    public Move applyPlate(Move m,Species user){
        if(m.id()!=449)return m;
        Element kind=Forms.plate(id)?boost:user.dex()==493?user.element():m.type();
        if(kind==m.type())return m;
        return new Move(m.name(),m.effect(),m.power(),m.priority(),m.uses(),
                kind.label+"  特殊 "+m.power()+" · "+m.accuracy()+"%",m.id(),kind,m.category(),m.accuracy());
    }
}
