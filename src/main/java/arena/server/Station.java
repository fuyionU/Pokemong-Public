package arena.server;

import arena.model.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import static java.util.concurrent.TimeUnit.*;
import static arena.model.State.Phase;

/** One map per invitation code. All operations run on ServerMain's game thread. */
final class Station {
    static final int TRAIN_CAPACITY=4;
    static final long NEXT_TRAIN=SECONDS.toNanos(20);
    private final String code;
    private final LongSupplier clock;
    private final List<Guest> guests=new ArrayList<>();
    private final List<Trip> trips=new ArrayList<>();
    private int serial;
    private Trip train;
    private long lastMap;
    private boolean dirty;

    Station(String code,LongSupplier clock){this.code=code;this.clock=clock;}
    boolean empty(){return guests.isEmpty();}
    private static void require(boolean ok,String reason){
        if(!ok)throw new IllegalArgumentException(reason);
    }
    static final class Guest {
        final int id;
        final Trainer avatar;
        final Consumer<String> send;
        double x=-23,y=.046,z=12;
        int frame=3;
        Trip trip;
        Player player;
        boolean arrived;
        long boarded;
        int queueIndex=-1;
        Guest(int id,Trainer avatar,Consumer<String> send){
            this.id=id;this.avatar=avatar;this.send=send;
        }
        void move(String[] args){
            require(args.length==5,"位置数据不完整");
            double a=Double.parseDouble(args[1]),b=Double.parseDouble(args[2]),c=Double.parseDouble(args[3]);
            int f=Integer.parseInt(args[4]);
            require(f>=0&&f<12,"朝向无效");
            if(arrived){
                // StarArc II: eight retaining walls inset by a 32 cm player radius.
                require(Math.abs(a)<=17.681&&Math.abs(c)<=10.681&&Math.abs(a)+Math.abs(c)<=25.549
                        &&Math.abs(b-.05)<.01&&Math.hypot(a,c)>=.799,"请留在竞技场内");
            }else{
                require(trip==null&&Math.abs(a)<=30&&b>=0&&b<=9.66&&Math.abs(c)<=22,"位置超出驿站");
            }
            x=a;y=b;z=c;frame=f;
        }
        boolean atPlatform(){
            // Same lamp clearance, stair nosing and tread heights as walkways.gd.
            if(z< -21.77||z> -16.00||Math.abs(x)>4.70)return false;
            if(z>=-17.60)return Math.abs(y-8.046)<.01;
            if(z> -21.50&&Math.abs(x)>.76)return false;
            double tread=Math.max(0,(-18.2-z+.05)*3);
            // POS is rounded to 0.1 mm; tolerate both soles right at a riser.
            return Math.abs(y-8.046-.2*Math.min(8,Math.ceil(tread-.0002)))<.01
                    ||Math.abs(y-8.046-.2*Math.min(8,Math.ceil(tread+.0002)))<.01;
        }
        double distanceToDoor(){
            return Math.hypot(x,z+22.46);
        }
    }
    Guest join(String key,Consumer<String> send){
        require(guests.size()<4,"联机大厅已满，最多 4 人");
        var avatar=Trainer.playable(key);
        int id=0;
        for(var other:guests)if(other.id==id)id++;
        Guest guest=new Guest(id,avatar,send);
        guests.add(id,guest);
        publish(clock.getAsLong());
        return guest;
    }
    void leave(Guest g){
        guests.remove(g);
        if(g.trip!=null)g.trip.drop(g);
        long now=clock.getAsLong();
        checkReady(now);
        publish(now);
    }
    void command(Guest g,String[] args){
        long now=clock.getAsLong();
        schedule(now);
        switch(args[0]){
            case "POS" -> {g.move(args);dirty=true;return;}
            case "BOARD" -> {
                require(g.trip==null&&g.atPlatform(),"请到站台车门前登车");
                if(train==null){train=new Trip(++serial,now);trips.add(train);}
                require(train.passengers.size()<TRAIN_CAPACITY,"本班列车已满，请等下一班");
                require(!train.sealed,"列车已开走，请等下一班");
                g.trip=train;g.boarded=now;
                train.passengers.add(g);
                checkReady(now);
            }
            case "UNBOARD", "DEPART" -> {
                require(train!=null&&g.trip==train,"请先在站台准备");
                // A final BOARD may have locked the list while this input was in flight.
                if(train.sealed)return;
                if(args[0].equals("DEPART")){
                    require(train.passengers.get(0)==g,"只有本班房主可以直接出发");
                    train.seal(now);
                }else{
                    train.drop(g);
                    checkReady(now);
                }
            }
            case "ARRIVE" -> {
                require(g.trip!=null&&!g.arrived&&g.trip.room!=null&&now-g.trip.dispatch>=SECONDS.toNanos(9),"列车尚未到站");
                g.arrived=true;
                g.x=(g.id%2==0?-1:1)*(g.id<2?.95:2.85);g.z=3.5;g.y=.05;g.frame=0;
            }
            case "RETURN" -> {
                require(g.trip!=null&&g.trip.sealed,"尚未乘车");
                g.trip.drop(g);
                g.x=landingX(g.id);g.y=9.646;g.z=-21.56;g.frame=3;
                g.send.accept("RETURNED");
            }
            default -> {
                require(g.trip!=null&&g.player!=null,"请先乘车前往竞技场");
                g.trip.command(g,args);
                return;
            }
        }
        publish(now);
    }
    private static double landingX(int id){
        return switch(id){case 1 -> -1.54; case 2 -> 1.54; case 3 -> -3.08; default -> 0;};
    }
    private void checkReady(long now){
        if(train==null||train.sealed)return;
        if(train.passengers.isEmpty())train=null;
        else if(train.passengers.size()==TRAIN_CAPACITY||guests.stream().allMatch(p->p.trip!=null))train.seal(now);
    }
    private void schedule(long now){
        if(train!=null&&train.sealed&&now-train.dispatch>=NEXT_TRAIN){train=null;dirty=true;}
    }
    void tick(long now){
        schedule(now);
        trips.removeIf(t->t!=train&&t.passengers.isEmpty());
        for(var t:trips)if(t.room!=null&&!t.passengers.isEmpty())t.tick(now);
        if(dirty||train!=null&&now-lastMap>=MILLISECONDS.toNanos(200))publish(now);
    }
    private void publish(long now){
        dirty=false;lastMap=now;
        long elapsed=train==null?-1:NANOSECONDS.toMillis(now-train.start);
        long delay=train==null||!train.sealed?-1:NANOSECONDS.toMillis(train.dispatch-train.start);
        var body=new StringBuilder();
        for(var p:guests){
            int group=p.trip==null?0:p.trip.id;
            body.append('\t').append(p.id).append(',').append(p.avatar.key).append(',').append(group)
                    .append(',').append(p.arrived?2:group==0?0:1).append(',').append(p.x)
                    .append(',').append(p.y).append(',').append(p.z).append(',').append(p.frame)
                    .append(',').append(group==0?0:NANOSECONDS.toMillis(p.boarded-p.trip.start))
                    .append(',').append(delay).append(',').append(p.queueIndex)
                    .append(',').append(train!=null&&!train.sealed&&train.passengers.get(0)==p?1:0);
        }
        for(var p:guests)p.send.accept("MAP1\t"+code+"\t"+p.id+"\t"+elapsed+"\t"+(train==null?0:train.id)+body);
    }

    /** Keep different trainloads isolated even if the next train leaves mid-match. */
    private final class Trip {
        final int id;
        final long start;
        final List<Guest> passengers=new ArrayList<>();
        Room room;
        Player bot;
        Format soloRoster;
        long botTick,dispatch;
        boolean sealed;

        Trip(int id,long start){this.id=id;this.start=start;}
        void seal(long now){
            // Freeze the walk order independently of the existing host and team seats.
            sealed=true;
            dispatch=now;
            var line=new ArrayList<>(passengers);
            line.sort(Comparator.comparingDouble(Guest::distanceToDoor).thenComparingInt(p->p.id));
            for(int i=0;i<line.size();i++)line.get(i).queueIndex=i;
            prepare();
        }
        void prepare(){
            int seats=passengers.size()<=2?2:4;
            var previous=room;
            room=new Room(code,seats,clock);
            if(previous!=null&&previous.series.format.fits(seats))room.series.format=previous.series.format;
            for(var g:passengers){
                // A new Room reuses the last validated registration, never in-battle HP.
                if(g.player==null){
                    String name=g.avatar.label+"_"+(g.id+1);
                    g.player=new Player(name,g.send);
                    g.player.trainer=g.avatar;
                }else g.player.reset();
                room.join(g.player);
            }
            bot=null;soloRoster=null;
            if(passengers.size()<seats){
                var rivals=Trainer.RIVALS;
                var npc=rivals.get(room.random.nextInt(rivals.size()));
                bot=new Player(npc.label,ignored->{});
                bot.trainer=npc;
                bot.computer=true;
                room.join(bot);
                configureBot();
            }
        }
        void configureBot(){
            if(bot==null)return;
            Format format=room.series.format;
            if(room.trainers.length==2){
                // 单人专列与独立练习共享构筑。即使玩家改队或重新准备，也不针对报名表重抽。
                if(soloRoster==format)return;
                var team=PracticeMatch.opponent(format,java.util.concurrent.ThreadLocalRandom.current());
                Tactics.register(bot,team);
                soloRoster=format;
                return;
            }
            if(format==Format.FREE){
                bot.configure("");
                for(int dex:new int[]{59,359,350})bot.edit("PICK",Roster.byDex(dex));
            }else{
                var team=ExampleTeams.forSeat(format,bot.slot);
                // A custom human partner might already use a species or an item on the sample team.
                if(format.multi()){
                    var partner=room.trainers[bot.slot^2];
                    var combined=new ArrayList<>(partner.party.stream().map(m->m.build).toList());
                    // A partner can still be editing an invalid registration.
                    // Its own READY will report that error before the bot can lock.
                    if(!format.check(combined).isEmpty())combined.clear();
                    int start=combined.size();
                    for(int i=0;i<team.size()+Roster.DEX_COUNT&&combined.size()<start+format.register;i++){
                        var next=i<team.size()?team.get(i):Loadout.defaults(Roster.byDex(i-team.size()+1));
                        combined.add(next);
                        if(!format.check(combined).isEmpty())combined.remove(combined.size()-1);
                    }
                    team=combined.subList(start,combined.size());
                }
                bot.configure(Loadout.encodeParty(team));
            }
        }
        void drop(Guest g){
            passengers.remove(g);
            var player=g.player;
            g.trip=null;g.player=null;g.arrived=false;g.queueIndex=-1;
            if(room==null||passengers.isEmpty())return;
            room.leave(player);
            if(room.phase()==Phase.LOBBY)prepare();
        }
        void command(Guest g,String[] args){
            String op=args[0];
            if(room.phase()==Phase.LOBBY){
                require(Set.of("READY","TEAM","FORMAT","CLIMATE","PAIR").contains(op),"请使用接待处菜单");
                // A registration is also sent when the server first assigns a seat.
                if(!op.equals("TEAM")){
                    require(g.arrived&&Math.hypot(g.x,g.z)<=2.061,"请到场地中央找接待员");
                    if(op.equals("PAIR")){
                        require(args.length==2,"请选择分队方式");
                        room.pair(g.player,args[1]);
                        configureBot();
                        g.send.accept("PAIRED\t"+(args[1].equals("RANDOM")?"随机":"自由"));
                        return;
                    }
                    if(op.equals("READY")&&args.length>=2&&args[1].equals("1")){
                        // The player may have pressed Start just before another client changed the teams.
                        if(args.length==3){
                            require(room.trainers.length==4&&room.trainers[g.player.slot^2].name.equals(args[2]),
                                    "分队已变化，请确认搭档后再开始");
                            args=new String[]{"READY","1"};
                        }
                        if(bot!=null)configureBot();
                    }
                }
            }else require(g.arrived,"请先抵达竞技场");
            room.command(g.player,args);
            if(room.phase()==Phase.LOBBY){
                if(Arrays.stream(room.trainers).anyMatch(Objects::isNull)){prepare();return;}
                if(op.equals("FORMAT"))configureBot();
                if(bot!=null&&!bot.ready&&passengers.stream().allMatch(p->p.player.ready)){
                    try{room.command(bot,new String[]{"READY","1"});}
                    catch(IllegalArgumentException e){
                        room.command(g.player,new String[]{"READY","0"});
                        throw e;
                    }
                }
            }
        }
        void tick(long now){
            room.expire(now);
            if(bot==null||now-botTick<MILLISECONDS.toNanos(260))return;
            botTick=now;
            if(room.phase()!=Phase.LOBBY)PracticeMatch.automate(room,bot);
        }
    }
}
