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
    private State snapshot;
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
        if(!Trainer.PLAYERS.contains(avatar))throw new IllegalArgumentException("请先选择玩家角色");
        if(!format.fits(players))throw new IllegalArgumentException("练习人数不符");
        if(training!=null&&players!=2)throw new IllegalArgumentException("场地练习仅限单打");
        room=new Room("00000",players,System::nanoTime,java.time.LocalDateTime::now,training);
        room.series.format=format;
        this.errors=errors;
        game.execute(()->{
            int[][] teams={{448,131,196,212,6,405},{59,359,350},{395,94},{282,389}};
            var npcs=new java.util.ArrayList<>(Trainer.RIVALS);
            java.util.Collections.shuffle(npcs);
            npcs.removeIf(t->t.label.equalsIgnoreCase(trainer));
            Trainer[] cast={avatar,npcs.get(0),Trainer.PROFESSOR_JUNIPER,npcs.get(1)};
            for(int i=0;i<players;i++){
                String name=i==0?trainer:cast[i].label;
                if(i!=0&&name.equalsIgnoreCase(trainer))name="搭档"+name;
                Player p=new Player(name,i==0?packet->{
                    snapshot=State.decode(packet);
                    if(snapshot.phase()!=State.Phase.LOBBY)output.accept(snapshot);
                }:packet->{});
                p.trainer=cast[i];
                p.computer=i!=0;
                room.join(p);
                if(format!=Format.FREE)p.configure(Loadout.encodeParty(ExampleTeams.forSeat(format,i)));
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
    private void tick(){
        room.expire(System.nanoTime());
        if(snapshot==null)return;
        var phase=snapshot.phase();
        if(phase==State.Phase.LOBBY){
            for(var t:room.trainers)if(!t.ready)room.command(t,new String[]{"READY","1"});
            return;
        }
        Player user=room.focus(room.trainers[0]);
        if(phase==State.Phase.BATTLE&&user.alive()&&user.order==null)return;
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
            var picks=new java.util.ArrayList<Integer>();
            for(int j=0;j<owner.count();j++)picks.add(j);
            if(room.series.game>1)java.util.Collections.shuffle(picks,room.random);
            String choice=picks.stream().limit(room.series.format.pick).map(String::valueOf)
                    .collect(java.util.stream.Collectors.joining(","));
            room.command(owner,new String[]{"SELECT",""+room.series.serial,choice});
            return true;
        }
        Player p=room.focus(owner);
        if(p.order!=null)return false;
        String turn=""+room.round();
        if(phase==State.Phase.REPLACE&&p.needsReplacement()){
            var target=p.reserves().stream().filter(v->p.partner==null||v!=p.partner.claimed()).findFirst();
            if(target.isEmpty())return false;
            submit(room,owner,p,"REPLACE",turn,""+p.active,""+target.get());
            return true;
        }
        if(phase!=State.Phase.BATTLE||!p.alive())return false;
        var enemies=java.util.Arrays.stream(room.seats).filter(u->u.team()!=p.team()&&u.alive()).toList();
        if(enemies.isEmpty())return false;
        int target=enemies.get(room.random.nextInt(enemies.size())).slot;
        var order=p.automatic(target);
        int count=p.current().moves.size();
        for(int j=0;j<count;j++){
            int index=(room.round()+p.slot+j)%count;
            if(!p.usable(index))continue;
            var m=p.current().moves.get(index);
            if(!m.canTarget(false,false)&&!m.canTarget(true,true))continue;
            order=new Player.Order(index,m.ally()?p.slot:target);
            break;
        }
        submit(room,owner,p,"ACT",turn,""+order.move(),""+order.target());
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
