package arena.server;

import arena.model.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 本机练习专用。队伍的前两位是推荐首发，选出时仍按已公开的对阵信息比较。 */
record Tactics(String key,Set<Format> formats,String title,String plan,List<Loadout> members) {
    static final List<Tactics> ALL=load();
    static List<Tactics> forFormat(Format f){
        return ALL.stream().filter(t->t.formats.contains(f)).toList();
    }
    static Forms formsFor(List<Loadout> members){
        var forms=new Forms();
        if(members.stream().anyMatch(b->b.species()==Roster.byKey("rotom-wash"))){
            for(var v:List.of(Forms.Visit.SECRET_KEY,Forms.Visit.CLEARED,Forms.Visit.ROOM))forms.visit(v,true);
            forms.investigate(Forms.Appliance.WASHER,true);
        }
        return forms;
    }
    static void register(Player p,List<Loadout> members){
        p.configure(Loadout.encodeParty(members),formsFor(members),java.time.LocalDateTime.now());
    }
    private static List<Integer> numbers(String s){
        return Arrays.stream(s.split(",")).map(Integer::valueOf).toList();
    }
    private static Loadout parse(String row){
        var c=row.split(" ");
        int id=Character.isDigit(c[0].charAt(0))?Roster.byDex(Integer.parseInt(c[0])):Roster.byKey(c[0]);
        var base=Profile.defaults(id);
        int ability=Integer.parseInt(c[2]);
        var hidden=Profile.hiddenSlot(Roster.get(id));
        int gender=hidden!=null&&hidden.id()==ability&&hidden.maleOnly()?1:base.gender();
        return new Loadout(id,numbers(c[5]),new Training(Integer.parseInt(c[3]),numbers(c[4])),
                new Profile(gender,255,Integer.parseInt(c[1]),ability));
    }
    private static List<Tactics> load(){
        var out=new ArrayList<Tactics>();
        try(var reader=new BufferedReader(new InputStreamReader(
                Tactics.class.getResourceAsStream("/arena-teams.txt"), StandardCharsets.UTF_8))){
            var lines=reader.lines().filter(x->!x.isBlank()&&!x.startsWith("#")).iterator();
            while(lines.hasNext()){
                var h=lines.next().split(" ",4);
                if(!h[0].startsWith("@"))throw new IllegalStateException(h[0]);
                var formats=EnumSet.noneOf(Format.class);
                for(String f:h[1].split(","))formats.add(Format.valueOf(f));
                var party=new ArrayList<Loadout>();
                for(int i=0;i<6;i++){
                    String row=lines.next();
                    try{party.add(parse(row));}
                    catch(RuntimeException e){throw new IllegalStateException(h[0]+" "+row,e);}
                }
                for(var f:formats){
                    String error=f.check(party);
                    if(f.register!=party.size()||!error.isEmpty())
                        throw new IllegalStateException(h[0]+" "+f+" "+error);
                }
                out.add(new Tactics(h[0].substring(1),Set.copyOf(formats),h[2],h[3],List.copyOf(party)));
            }
            return List.copyOf(out);
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
}
