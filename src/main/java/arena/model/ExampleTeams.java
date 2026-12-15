package arena.model;

import java.util.*;

/** 试打名单不写入个人仓库。座位顺序 A1 B1 A2 B2。 */
public final class ExampleTeams {
    private ExampleTeams(){}
    private static Loadout set(int dex,int item,int... edits){
        Loadout b=Loadout.defaults(Roster.byDex(dex)).equip(item);
        for(int i=0;i<edits.length;i+=2)b=b.put(edits[i],edits[i+1]);
        return b;
    }
    public static List<Loadout> forSeat(Format f,int seat){
        if(f==Format.FREE)throw new IllegalArgumentException("请先选择赛制");
        boolean flash=f==Format.FLASH;
        var rows=List.of(
            List.of(set(392,flash?268:275,3,252),set(260,158),set(212,233)),
            List.of(set(468,158,0,266,3,182),set(143,157),set(272,268)),
            List.of(set(376,184,3,182),set(f==Format.DPP?448:373,270),set(121,268)),
            List.of(set(437,234,3,433),set(f==Format.VGC09?448:248,189),set(94,275,3,182)));
        if(f.multi())return List.copyOf(rows.get(seat).subList(0,f.register));
        List<Loadout> result=new ArrayList<>();
        for(int i=0;i<3;i++)for(int j=seat;j<4;j+=2)result.add(rows.get(j).get(i));
        return List.copyOf(result);
    }
}
