package arena.server;
import arena.model.*;
import java.util.*;
class Stress {
    static State s;
    static Random rng=new Random(46);
    static <T> T any(List<T> list){return list.get(rng.nextInt(list.size()));}
    static int choose(List<Player> list){return any(list).slot;}
    static void round(Room r){
        if(s.phase()==State.Phase.REPLACE){
            for(Player p:r.seats)if(p.needsReplacement()&&p.order==null){
                r.command(p,("REPLACE "+s.round()+" "+p.active+" "+any(p.reserves())).split(" "));return;
            }
        }else{
            for(Player p:r.seats)if(p.alive()&&p.order==null){
                if(!p.trapped&&!p.reserves().isEmpty()&&rng.nextInt(15)==0){
                    r.command(p,("SWAP "+s.round()+" "+any(p.reserves())).split(" "));return;
                }
                int slot=0;
                if(!p.exhausted())do{slot=rng.nextInt(p.current().moves.size());}while(!p.usable(slot));
                var m=p.exhausted()?Roster.STRUGGLE:p.current().moves.get(slot);
                var choices=Arrays.stream(r.seats).filter(q->q.alive()&&m.canTarget(p==q,p.team()==q.team())).toList();
                int target=choices.isEmpty()?p.slot:choose(choices);
                r.command(p,("ACT "+s.round()+" "+slot+" "+target).split(" "));return;
            }
        }
        throw new AssertionError("stalled");
    }
    public static void main(String[] args){
        int dog=Roster.byDex(235),count=0;
        var forms=java.util.stream.IntStream.range(0,Roster.ALL.size())
                .filter(i->Roster.get(i).isForm()).boxed().toList();
        var hidden=java.util.stream.IntStream.range(0,Roster.ALL.size())
                .filter(i->Profile.hiddenFor(Roster.get(i))!=0).boxed().toList();
        boolean useHidden=args.length>0&&args[0].equals("--hidden");
        boolean useOrdinary=args.length>0&&args[0].equals("--ordinary");
        record Slot(int species,int alternate){}
        var ordinary=new ArrayList<Slot>();
        for(int key=0;key<Roster.ALL.size();key++){
            ordinary.add(new Slot(key,0));
            int second=Profile.alternateFor(Roster.get(key));
            if(second!=0)ordinary.add(new Slot(key,second));
        }
        for(int i=0;i<1800;i++){
            Room r=new Room("12345",i%3==0?2:4);
            r.random.setSeed(i);
            try{
                for(int j=0;j<r.seats.length;j++){
                    int n=j;
                    Player p=new Player("p"+j,msg->{if(n==0)s=State.decode(msg);});
                    r.join(p);
                    var sets=new ArrayList<Loadout>();
                    var lead=ordinary.get((i+j*7)%ordinary.size());
                    int form=useOrdinary?lead.species():useHidden?hidden.get((i+j*7)%hidden.size()):forms.get((i+j*7)%forms.size());
                    int last=i%2==0?Roster.byDex(151):Roster.byDex(25);
                    for(int species:List.of(form,form==dog?Roster.byDex(132):dog,form==last?Roster.byDex(1):last)){
                        var pool=new ArrayList<>(Roster.pool(species).keySet());Collections.shuffle(pool,rng);
                        var ids=new LinkedHashSet<Integer>();
                        for(int key:pool)if(Roster.added(key)&&ids.size()<3)ids.add(key);
                        for(int key:pool)if(ids.size()<4)ids.add(key);
                        var profile=Profile.defaults(species);
                        sets.add(new Loadout(species,List.copyOf(ids)).equip(new Profile(profile.gender(),rng.nextInt(256),any(Profile.CHOICES).id(),
                                useHidden?Profile.hiddenFor(Roster.get(species)):useOrdinary&&species==form?lead.alternate():0)));
                    }
                    // 压测直接注入资源表的所有形态，包括不可编队的测试数据。
                    sets.forEach(b->p.party.add(new Player.Member(b)));
                    p.active=0;
                    r.command(p,new String[]{"READY","1"});
                }
                for(int k=0;s.phase()!=State.Phase.END&&k<300;k++){
                    round(r);count++;
                    for(var p:r.seats)if(p.current().hp<0||p.current().hp>p.maxHp()||Arrays.stream(p.current().pp).anyMatch(v->v<0))throw new AssertionError("hp/pp");
                }
                if(s.phase()!=State.Phase.END)throw new AssertionError("stuck");
            }catch(Throwable ex){System.out.println("match "+i+" "+s.round()+" "+s.phase());for(var p:r.seats)if(p!=null)System.out.println(p.current().build+" "+p.order);throw ex;}
        }
        System.out.println("PASS 1800 matches with "+(useOrdinary?ordinary.size()+" ordinary slots":useHidden?hidden.size()+" hidden slots":forms.size()+" forms")+", "+count+" commands");
    }
}
