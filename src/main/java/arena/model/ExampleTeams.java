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
        if(f.blackWhite())return unova(f,seat);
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
    private static List<Loadout> unova(Format f,int seat){
        boolean first=seat==0;
        if(f==Format.VGC11)return first?
                List.of(set(639,275,2,157,3,182),set(547,158,0,202,2,366),set(635,270,2,53,3,182),
                        set(591,157,0,202,2,476,3,147),set(593,297,2,94),set(534,268,1,157,3,182)):
                List.of(set(620,275,2,252,3,369),set(609,270,2,433,3,182),set(642,158,0,85,1,86,3,182),
                        set(560,157,2,157,3,182),set(598,234,2,86,3,182),set(612,287,2,157));
        if(f.vgc())return first?
                List.of(set(392,275,3,252),set(376,184,3,182),set(635,270,2,53,3,182),
                        set(591,158,0,202,2,476,3,147),set(639,157,2,157,3,182),set(593,297,2,94)):
                List.of(set(248,189,0,157,3,182),set(642,158,0,85,1,86,3,182),set(560,157,2,157,3,182),
                        set(609,275,2,433,3,182),set(212,220,1,369),set(598,234,2,86,3,182));
        var rain=set(186,158,3,182);
        rain=rain.equip(rain.profile().withAlternate(2));
        return first?
                List.of(rain,set(598,234,2,86),set(381,297,3,85),set(212,220,1,369),set(639,275,3,14),set(635,270,3,53)):
                List.of(set(248,157),set(637,270,2,202,3,94),set(121,297,3,85),set(376,184),
                        set(612,287,3,157),set(534,158,1,157));
    }
}
