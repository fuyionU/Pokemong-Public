package arena.server;

import arena.model.Roster;
import arena.model.Format;
import arena.model.ExampleTeams;
import arena.model.State;
import arena.model.Trainer;
import arena.model.Forms;
import arena.model.Loadout;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** 单机练习同样经由 Room 校验指令。电脑只填自己的座位，不读写任何玩家存档。 */
public final class PracticeMatch implements AutoCloseable {
    private final ScheduledExecutorService game=Executors.newSingleThreadScheduledExecutor(r->{
        var thread=new Thread(r,"practice-room");
        thread.setDaemon(true);
        return thread;
    });
    private final Room room;
    private static final PositionValue VALUE=PositionValue.load();
    private volatile State snapshot;
    public record Lineup(String party,String journal){}
    private Lineup rival;
    /** 只在单人对练的整个系列赛结束后提供电脑报名表。 */
    public Lineup finishedRival(){
        var last=snapshot;
        return last!=null&&last.phase()==State.Phase.END&&!last.contest().continuing()?rival:null;
    }
    private final Consumer<String> errors;

    public record FieldTraining(Loadout burmy,String journal,Forms.Terrain terrain){
        public FieldTraining {
            if(Roster.get(burmy.species()).dex()!=412)throw new IllegalArgumentException("需要结草儿出场");
            Forms.decode(journal).validate(burmy,java.time.LocalDateTime.now());
        }
    }
    public PracticeMatch(int players,Consumer<State> output,Consumer<String> errors){
        this(players,output,errors,null);
    }
    public PracticeMatch(int players,Consumer<State> output,Consumer<String> errors,FieldTraining training){
        this(players,output,errors,training,"星旅人");
    }
    public PracticeMatch(int players,Consumer<State> output,Consumer<String> errors,FieldTraining training,String trainer){
        this(players,output,errors,training,trainer,Format.FREE);
    }
    public PracticeMatch(int players,Consumer<State> output,Consumer<String> errors,FieldTraining training,String trainer,Format format){
        this(players,output,errors,training,trainer,format,Trainer.fromNameplate(trainer));
    }
    public PracticeMatch(int players,Consumer<State> output,Consumer<String> errors,FieldTraining training,
                         String trainer,Format format,Trainer avatar){
        this(players,output,errors,training,trainer,format,avatar,ThreadLocalRandom.current().nextLong());
    }
    public PracticeMatch(int players,Consumer<State> output,Consumer<String> errors,FieldTraining training,
                         String trainer,Format format,Trainer avatar,long teamSeed){
        this(players,output,errors,training,trainer,format,avatar,teamSeed,null);
    }
    public PracticeMatch(int players,Consumer<State> output,Consumer<String> errors,FieldTraining training,
                         String trainer,Format format,Trainer avatar,long teamSeed,Lineup chosen){
        Player human=new Player(trainer,packet->{
            snapshot=State.decode(packet);
            if(snapshot.phase()!=State.Phase.LOBBY)output.accept(snapshot);
        });
        if(chosen!=null){
            if(training!=null)throw new IllegalArgumentException("场地练习使用指定队伍");
            var party=Loadout.party(chosen.party());
            if(party.isEmpty()||format!=Format.FREE&&party.size()!=format.register)
                throw new IllegalArgumentException("请按当前赛制组队 · "+format.roster());
            String issue=format.check(party);
            if(!issue.isEmpty())throw new IllegalArgumentException(issue);
            human.configure(chosen.party(),Forms.decode(chosen.journal()),java.time.LocalDateTime.now());
        }
        if(!Trainer.PLAYERS.contains(avatar))throw new IllegalArgumentException("请先选择玩家角色");
        if(!format.fits(players))throw new IllegalArgumentException("练习人数不符");
        if(training!=null&&players!=2)throw new IllegalArgumentException("场地练习仅限单打");
        room=new Room("00000",players,System::nanoTime,java.time.LocalDateTime::now,training);
        room.series.format=format;
        this.errors=errors;
        game.execute(()->{
            // 电脑对手的构筑只依赖赛制和独立随机数。
            var rng=new java.util.Random(teamSeed);
            var opponent=training!=null||format==Format.FREE&&players==4?
                    java.util.List.<Loadout>of():opponent(format,rng);
            if(players==2&&!opponent.isEmpty())
                rival=new Lineup(Loadout.encodeParty(opponent),Tactics.formsFor(opponent).encode());
            int[][] teams={{448,131,196,212,6,405},{59,359,350},{395,94},{282,389}};
            var npcs=new java.util.ArrayList<>(Trainer.RIVALS);
            java.util.Collections.shuffle(npcs);
            npcs.removeIf(t->t.label.equalsIgnoreCase(trainer));
            Trainer[] cast={avatar,npcs.get(0),Trainer.PROFESSOR_JUNIPER,npcs.get(1)};
            for(int i=0;i<players;i++){
                String name=i==0?trainer:cast[i].label;
                if(i!=0&&name.equalsIgnoreCase(trainer))name="搭档"+name;
                Player p=i==0?human:new Player(name,packet->{});
                p.trainer=cast[i];
                p.computer=i!=0;
                room.join(p);
                if(i==0&&chosen!=null){
                    // 自选队已在启动前通过校验。搭档从两份示例名单中避开重复编号。
                    room.command(p,new String[]{"READY","1"});
                    continue;
                }
                if(i==2&&chosen!=null&&format.multi()){
                    var members=java.util.stream.Stream.of(2,0)
                            .flatMap(seat->ExampleTeams.forSeat(format,seat).stream())
                            .filter(b->human.party.stream().noneMatch(m->Roster.get(m.species).dex()==Roster.get(b.species()).dex()))
                            .limit(format.register).toList();
                    p.configure(Loadout.encodeParty(members));
                }else if(format.multi()&&i%2==1){
                    // 四人练习的两位对手从同一组合各带一半。两位首发分属不同场位。
                    var part=new java.util.ArrayList<Loadout>();
                    for(int j=i/2;part.size()<format.register;j+=2)part.add(opponent.get(j));
                    Tactics.register(p,part);
                }else if(i==1&&!opponent.isEmpty())Tactics.register(p,opponent);
                else if(format!=Format.FREE)p.configure(Loadout.encodeParty(ExampleTeams.forSeat(format,i)));
                else if(training==null)for(int dex:teams[i])p.edit("PICK",Roster.byDex(dex));
                else if(i==0)room.command(p,new String[]{"TEAM",training.burmy.encode(),training.journal});
                else p.edit("PICK",Roster.byDex(129));
                room.command(p,new String[]{"READY","1"});
            }
        });
        game.scheduleWithFixedDelay(()->{
            try{tick();}
            catch(IllegalArgumentException e){errors.accept(e.getMessage());}
        },250,280,TimeUnit.MILLISECONDS);
    }
    static java.util.List<Loadout> opponent(Format format,java.util.Random rng){
        if(format==Format.FREE)return TeamBuilder.build(Format.GBU,rng).subList(0,3);
        return TeamBuilder.build(format.multi()?Format.VGC11:format,rng);
    }
    private void tick(){
        room.expire(System.nanoTime());
        if(snapshot==null)return;
        var phase=snapshot.phase();
        if(phase==State.Phase.LOBBY){
            for(var t:room.trainers)if(!t.ready)room.command(t,new String[]{"READY","1"});
            return;
        }
        // 只依据界面快照的锁定标记排定提交时间。决策视图在进入回合时已冻结。
        if(phase==State.Phase.BATTLE&&snapshot.self().alive()&&!snapshot.self().locked())return;
        for(int i=1;i<room.trainers.length;i++)if(automate(room,room.trainers[i]))return;
    }

    /** Submit at most one legal action for the specified computer seat. */
    static boolean automate(Room room,Player owner){
        var phase=room.phase();
        if(phase==State.Phase.END){
            if(!room.series.more(room.trainers)||room.series.confirmed.contains(owner))return false;
            room.command(owner,new String[]{"NEXT",""+room.series.serial});
            return true;
        }
        if(phase==State.Phase.SELECT){
            if(room.series.locked(owner))return false;
            var party=owner.party.stream().map(m->m.build).toList();
            var picks=Strategy.select(room.series.format,party,room.scout(owner),room.scout(owner).random);
            String choice=picks.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
            room.command(owner,new String[]{"SELECT",""+room.series.serial,choice});
            return true;
        }
        Player p=room.focus(owner);
        if(p.order!=null)return false;
        String turn=""+room.round();
        if(phase==State.Phase.REPLACE&&p.needsReplacement()){
            var view=room.forecast(owner);
            int target=Strategy.reserve(view.seats[p.slot],view);
            if(target<0)return false;
            submit(room,owner,p,"REPLACE",turn,""+p.active,""+target);
            return true;
        }
        if(phase!=State.Phase.BATTLE||!p.alive())return false;
        var scout=room.scout(owner);
        var order=scout.pending;
        scout.pending=null;
        if(order==null||scout.pendingRound!=room.round()||p==owner){
            var plan=Search.plan(room.forecast(owner),owner.slot,scout,scout.random,VALUE);
            order=plan[p.slot];
            if(p==owner&&owner.partner!=null){
                scout.pending=plan[owner.partner.slot];scout.pendingRound=room.round();
            }
        }
        if(order.switching())submit(room,owner,p,"SWAP",turn,""+order.target());
        else if(order.reserve()>=0)submit(room,owner,p,"ACT",turn,""+order.move(),""+order.target(),""+order.reserve());
        else submit(room,owner,p,"ACT",turn,""+order.move(),""+order.target());
        return true;
    }
    private static void submit(Room room,Player trainer,Player p,String... action){
        if(room.series.format==Format.FREE){room.command(trainer,action);return;}
        String[] args=new String[action.length+3];
        args[0]="PLAY";args[1]=""+room.series.serial;args[2]=""+p.slot;
        System.arraycopy(action,0,args,3,action.length);
        room.command(trainer,args);
    }
    public void send(String frame){
        game.execute(()->{
            try{room.command(room.seats[0],frame.split("\t"));}
            catch(IllegalArgumentException e){errors.accept(e.getMessage());}
        });
    }
    @Override public void close(){game.shutdownNow();}
}
