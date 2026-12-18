package arena.server;

import arena.model.Roster;
import arena.model.Format;
import arena.model.Forms;
import java.time.LocalDateTime;
import arena.model.Roster.*;
import arena.model.State;
import arena.model.Climate;
import arena.model.Weather;
import java.time.MonthDay;
import arena.model.State.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.stream.Stream;

/** 房间是全部游戏规则的唯一执行者。所有方法都由同一个游戏线程调用。 */
final class Room {
    static final int TURN_SECONDS = 40, BASE_ROUNDS = 30;
    final Random random = new Random();
    final String code;
    final Player[] trainers;
    Player[] seats;
    final Series series=new Series();
    private long gameDeadline;
    private Battle battle;
    private final Map<Player,Scout> scouts=new IdentityHashMap<>();
    Scout scout(Player p){return scouts.computeIfAbsent(p,k->new Scout());}
    // 回合开始就保存隔离视图。后续点击、提交与撤回不会重建它。补位需要反映己方已占用的后备。
    private final Map<Player,Battle> openingViews=new IdentityHashMap<>();
    private void captureOpening(){
        openingViews.clear();
        if(phase==Phase.BATTLE)for(var entry:scouts.entrySet())
            openingViews.put(entry.getKey(),Forecast.observe(battle,entry.getKey(),entry.getValue(),round));
    }
    Battle forecast(Player owner){
        if(phase==Phase.BATTLE)return Objects.requireNonNull(openingViews.get(owner),"电脑缺少回合开始视图");
        return Forecast.observe(battle,owner,scout(owner),round);
    }
    private Phase phase = Phase.LOBBY;
    private int round, winner = -1;
    private int backgroundId;
    private Player host;
    private final Player[] proposer=new Player[2];
    private final int[] voteId=new int[2];
    private final long[] voteDeadline=new long[2];
    private Climate map=Climate.STANDARD;
    private MonthDay date=MonthDay.now();
    private Climate.Setup setup(){return new Climate.Setup(map,date,host==null?-1:host.slot);}
    private final LongSupplier clock;
    private final java.util.function.Supplier<LocalDateTime> gameTime;
    private final PracticeMatch.FieldTraining training;
    private long deadline;
    private boolean counting;
    private final List<Event> events = new ArrayList<>();

    Room(String code,int size){this(code,size,System::nanoTime);}
    Room(String code,int size,LongSupplier clock){this(code,size,clock,LocalDateTime::now,null);}
    Room(String code,int size,LongSupplier clock,java.util.function.Supplier<LocalDateTime> gameTime,
         PracticeMatch.FieldTraining training){
        this.clock=clock;
        this.gameTime=gameTime;
        this.training=training;
        require(size == 2 || size == 4, "模式只能是 1v1 或 2v2");
        this.code = code;
        trainers=seats=new Player[size];
    }
    private Stream<Player> players() { return Arrays.stream(seats).filter(Objects::nonNull); }
    Phase phase(){return phase;}
    int round(){return round;}
    boolean empty() { return Arrays.stream(trainers).filter(Objects::nonNull).noneMatch(p -> p.online); }
    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }
    private int index(String arg, int limit) {
        int i = Integer.parseInt(arg);
        require(i >= 0 && i < limit, "选项超出范围");
        return i;
    }

    void join(Player p) {
        require(phase == Phase.LOBBY, "对局已开始，请换个房间");
        require(players().noneMatch(q -> q.name.equalsIgnoreCase(p.name)), "昵称已被使用");
        for (int i = 0; i < seats.length; i++) {
            if (seats[i] != null) continue;
            p.slot = i;
            seats[i] = p;
            if(host==null)host=p;
            broadcast();
            return;
        }
        throw new IllegalArgumentException("房间已满");
    }

    // 接待处分队只移动训练师，房主身份、连接和报名队伍都跟随本人。
    void pair(Player requester,String target){
        require(phase==Phase.LOBBY&&series.game==1&&trainers.length==4&&players().count()==4,
                "只能在 2v2 开赛前分队");
        require(players().noneMatch(q->q.ready),"请先让所有人取消开始，再调整分队");
        var order=Arrays.asList(trainers);
        if(target.equals("RANDOM")){
            Collections.shuffle(order,random);
        }else{
            Player mate=players().filter(q->q!=requester&&q.name.equals(target)).findFirst()
                    .orElseThrow(()->new IllegalArgumentException("请选择同场的其他训练家"));
            Collections.swap(order,requester.slot^2,mate.slot);
        }
        for(int i=0;i<trainers.length;i++)trainers[i].slot=i;
        broadcast();
    }

    private boolean everyoneReady(){return Arrays.stream(trainers).allMatch(q->q!=null&&q.ready);}
    private void configureFormat(Player p,String name){
        require(p==host,"只有房主可以调整赛制");
        require(series.game==1&&players().noneMatch(q->q.ready),"系列赛开始前且全员取消准备后可调整");
        Format next=Format.parse(name);
        require(next.fits(trainers.length),"赛制与房间人数不符");
        series.format=next;
        if(next!=Format.FREE)map=Climate.STANDARD;
    }
    private void prepare(Player p,String[] args){
        require(args.length==2||args.length==3&&args[0].equals("TEAM"),"对战准备指令不正确");
        switch(args[0]){
            case "FORMAT" -> configureFormat(p,args[1]);
            case "CLIMATE" -> {
                require(series.format==Format.FREE,"竞技赛制使用标准天气");
                require(p==host,"只有房主可以调整地图天气");
                require(players().noneMatch(q->q.ready),"请先让所有人取消准备");
                map=Climate.values()[index(args[1],Climate.values().length)];
                date=MonthDay.now();
            }
            case "TEAM" -> p.configure(args[1],args.length==3?Forms.decode(args[2]):new Forms(),gameTime.get());
            case "PICK", "DROP", "LEAD" -> p.edit(args[0],index(args[1],Roster.ALL.size()));
            case "TRAINER" -> {
                require(!p.ready && series.game==1,"请在首局准备前选择角色");
                p.trainer=arena.model.Trainer.playable(args[1]);
            }
            case "SEAT" -> {
                int dest=index(args[1],trainers.length);
                require(series.game==1&&!p.ready&&trainers[dest]==null,"只能在未准备时换到空位");
                trainers[p.slot]=null;p.slot=dest;trainers[dest]=p;
            }
            case "READY" -> {
                require(p.count()>0,"请先从仓库中选择至少一只精灵");
                boolean ready=index(args[1],2)==1;
                if(ready)series.validate(p,trainers);
                p.ready=ready;
                if(everyoneReady())beginGame();
            }
            default -> throw new IllegalArgumentException("当前还在房间内");
        }
    }
    private void beginGame(){
        series.begin(trainers);
        for(var p:trainers)if(p.computer){
            List<Integer> preview=new ArrayList<>();
            if(series.format.preview)for(var other:trainers)if(other.team()!=p.team())
                for(var m:series.view(p,other,Phase.SELECT).party())preview.add(m.species());
            var memory=scout(p);
            memory.start(series.format,preview,series.game);
            // 游戏线程先锁定所有电脑的完整选出，再开放玩家输入并发送首帧。
            if(series.format.select()){
                var party=p.party.stream().map(m->m.build).toList();
                series.choose(p,Strategy.select(series.format,party,memory,memory.random));
            }
        }
        winner=-1;round=0;events.clear();date=MonthDay.now();
        if(series.format.select()&&!Arrays.stream(trainers).allMatch(series::locked)){
            phase=Phase.SELECT;
            deadline=clock.getAsLong()+TimeUnit.SECONDS.toNanos(90);
        }else startBattle();
    }
    private void startBattle(){
        series.deploy(trainers);
        if(series.format.vgc()){
            seats=new Player[]{trainers[0],trainers[1],trainers[0].secondPosition(),trainers[1].secondPosition()};
        }
        int previous=backgroundId;
        do {backgroundId=ThreadLocalRandom.current().nextInt(1,State.BACKGROUND_COUNT+1);}
        while(backgroundId==previous&&State.BACKGROUND_COUNT>1);
        phase=Phase.BATTLE;round=1;counting=false;
        battle=new Battle(seats,random,events);
        battle.format=series.format;
        battle.weather.start(setup());
        battle.refresh();
        captureOpening();
        if(series.format.vgc()){
            gameDeadline=clock.getAsLong()+TimeUnit.MILLISECONDS.toNanos(State.OPENING_MS+900000L);
            startClock(State.OPENING_MS);
        }
    }
    private void clearSeries(){
        series.clear();
        scouts.clear();
    }
    private void resetRoom(boolean next){
        seats=trainers;
        phase=Phase.LOBBY;winner=-1;round=0;battle=null;openingViews.clear();
        counting=false;gameDeadline=0;events.clear();date=MonthDay.now();
        series.restore(trainers);
        if(!next)clearSeries();
        else series.game++;
        for(var q:trainers)if(q!=null&&!q.online)trainers[q.slot]=null;
        if(host==null||!host.online)host=players().findFirst().orElse(null);
        if(next&&series.format.select())beginGame();
    }
    private void selection(Player p,String[] args){
        require(args.length==3&&args[0].equals("SELECT")&&Integer.parseInt(args[1])==series.serial,"请提交本局选出");
        series.choose(p,Arrays.stream(args[2].split(",",-1)).map(Integer::parseInt).toList());
        if(players().allMatch(series::locked))startBattle();
    }
    private boolean required(Player p){return phase==Phase.REPLACE?p.needsReplacement():p.alive();}
    // 每个连接只可操作自己尚未填写的场位。先填左侧，第一份意图允许撤销。
    Player focus(Player trainer){
        if(trainer.partner==null||phase==Phase.END)return trainer;
        if(required(trainer)&&trainer.order==null)return trainer;
        var right=trainer.partner;
        if(required(right)&&right.order==null)return right;
        return required(trainer)?trainer:right;
    }
    private void action(Player p,String[] args){
        if(phase==Phase.REPLACE){
            require(args.length==4&&args[0].equals("REPLACE"),"请等待训练师选择出战精灵");
            require(p.needsReplacement()&&p.order==null,"当前无需选择出战精灵");
            require(Integer.parseInt(args[1])==round&&Integer.parseInt(args[2])==p.active,"补位选择已过期");
            requestSwap(p,args[3]);
            return;
        }
        boolean swap=args.length==3&&args[0].equals("SWAP");
        require(swap||((args.length==4||args.length==5)&&args[0].equals("ACT")),"请提交本回合行动");
        require(Integer.parseInt(args[1])==round,"回合已过期");
        require(p.alive()&&p.order==null,"本回合无法再次行动");
        if(swap){requestSwap(p,args[2]);return;}
        int move=index(args[2],p.current().moves.size()),target=index(args[3],seats.length);
        Move m=p.exhausted()?Roster.STRUGGLE:p.current().moves.get(move);
        require(p.usable(move)||(move==0&&p.exhausted()),"招式受限或次数已用完");
        require(seats[target].alive()&&(m.canTarget(p.slot==target,p.team()==target%2)
                ||m.id()==270&&target==p.slot&&!battle.hasPartner(p)),"请选择有效目标");
        int reserve=-1;
        if(args.length==5){
            reserve=index(args[4],Roster.ALL.size());
            require((Battle.pivot(m.id())||p.item()==arena.model.HeldItem.EJECT_BUTTON)&&p.reserve(reserve),"后备精灵无效");
            checkClaim(p,reserve);
        }
        p.order=new Player.Order(move,target,reserve);
    }
    private void checkClaim(Player p,int species){
        require(p.partner==null||p.partner.claimed()!=species,"两个位置不能选择同一只后备");
    }
    private void requestSwap(Player p,String key){
        int reserve=index(key,Roster.ALL.size());
        checkClaim(p,reserve);
        p.requestSwap(reserve);
    }
    // 按真人训练师计票。双控的两个场位只属于一个连接，电脑和离线席位不参与。
    private Surrender surrenderState(Player p){
        if(p.computer||phase!=Phase.BATTLE&&phase!=Phase.REPLACE)return Surrender.NONE;
        if(trainers.length==2)return Surrender.SOLO;
        Player mate=trainers[p.slot^2];
        if(mate.computer||!mate.online)return Surrender.SOLO;
        Player from=proposer[p.team()];
        return from==null?Surrender.TEAM:from==p?Surrender.WAITING:Surrender.REQUEST;
    }
    private void surrender(Player p,String[] args){
        int team=p.team();
        require(args.length==4&&Integer.parseInt(args[1])==series.serial
                &&Integer.parseInt(args[2])==voteId[team],"投降请求已过期");
        Surrender status=surrenderState(p);
        String action=args[3];
        boolean allowed=switch(status){
            case SOLO -> action.equals("SOLO");
            case TEAM -> action.equals("START");
            case WAITING -> action.equals("CANCEL");
            case REQUEST -> action.equals("YES")||action.equals("NO");
            case NONE -> false;
        };
        require(allowed,"当前无法进行该投降操作");
        if(action.equals("SOLO")||action.equals("YES")){
            end(1-team,(team==0?"A":"B")+" 队投降，本局结束。");
            broadcast();
            return;
        }
        updateVote(p,action.equals("START"));
    }
    private void updateVote(Player p,boolean start){
        int team=p.team();
        proposer[team]=start?p:null;
        voteDeadline[team]=start?clock.getAsLong()+TimeUnit.SECONDS.toNanos(State.VOTE_SECONDS):0;
        voteId[team]++;
        // 未通过的投票仅同步给本队，不影响计时、行动和战斗旁白。
        sendState(p);
        sendState(trainers[p.slot^2]);
    }
    void command(Player p,String[] args){
        expire(clock.getAsLong());
        require(p.online&&p.slot<trainers.length&&trainers[p.slot]==p,"无效的训练师");
        if(args.length>0&&args[0].equals("SURRENDER")){
            surrender(p,args);
            return;
        }
        if(phase==Phase.LOBBY)prepare(p,args);
        else if(phase==Phase.SELECT)selection(p,args);
        else if(phase==Phase.END){
            if(series.more(trainers)){
                require(args.length==2&&args[0].equals("NEXT")&&Integer.parseInt(args[1])==series.serial,"请确认下一局");
                series.confirmed.add(p);
                if(Arrays.stream(trainers).allMatch(series.confirmed::contains))resetRoom(true);
            }else{
                require(args.length==1&&args[0].equals("BACK"),"对局已经结束");
                resetRoom(false);
            }
        }else{
            Player actor=focus(p);
            if(series.format!=Format.FREE){
                require(args.length>=4&&args[0].equals("PLAY")&&Integer.parseInt(args[1])==series.serial
                        &&Integer.parseInt(args[2])==actor.slot,"操作位置或对局已经变化");
                args=Arrays.copyOfRange(args,3,args.length);
                if(args[0].equals("UNDO")){
                    require(args.length==2&&Integer.parseInt(args[1])==round&&series.staged.remove(p),"无法撤销该行动");
                    p.order=null;
                    sendState(p);
                    return;
                }
            }
            action(actor,args);
            if(actor==p&&p.partner!=null&&required(p.partner)&&p.partner.order==null){
                series.staged.add(p);
                sendState(p);
                return;
            }
            series.staged.remove(p);
            if(allLocked())resolve();
            else if(phase==Phase.BATTLE&&!counting)startClock(0);
        }
        broadcast();
    }
    private boolean allLocked() {
        return players().filter(phase == Phase.REPLACE ? Player::needsReplacement : Player::alive)
                .allMatch(p -> p.order != null);
    }
    // 只有首条有效的行动才能启动计时。多人对战中后续的提交不延长截止时间。
    private void startClock(long presentationMs) {
        counting=true;
        deadline=clock.getAsLong()+TimeUnit.MILLISECONDS.toNanos(presentationMs+(series.format.vgc()?60000L:TURN_SECONDS*1000L));
    }
    void expire(long now) {
        // 与回合计时独立。处理指令前也会检查，到期的同意票不能结束本局。
        for(int team=0;team<proposer.length;team++){
            Player from=proposer[team];
            if(from!=null&&now-voteDeadline[team]>=0)updateVote(from,false);
        }
        if(landShaymin(gameTime.get())){captureOpening();broadcast();}
        if(phase==Phase.SELECT&&now-deadline>=0){startBattle();broadcast();return;}
        if((phase==Phase.BATTLE||phase==Phase.REPLACE)&&series.format.vgc()&&now-gameDeadline>=0){
            timeDecision();broadcast();return;
        }
        if (phase != Phase.BATTLE || !counting || now - deadline < 0) return;
        resolve();
        broadcast();
    }
    private boolean landShaymin(LocalDateTime now){
        boolean changed=false;
        for(Player p:seats)if(p!=null)for(var member:p.party)if(member.expired(now)&&member.land()){
            changed=true;
            if(phase==Phase.LOBBY||phase==Phase.SELECT)member.restore();
            else if(p.current()==member&&member.copied==null){
                p.v.changedType=null;
                events.add(new Event(p.slot,p.slot,0,"入夜了，谢米变回陆上形态。",Kind.FORM,member.battleForm));
            }
        }
        return changed;
    }
    void leave(Player p) {
        proposer[p.team()]=null;
        voteDeadline[p.team()]=0;
        p.online = false;
        p.order = null;
        if(p.partner!=null){p.partner.online=false;p.partner.order=null;}
        if(phase==Phase.SELECT){resetRoom(false);broadcast();return;}
        if (phase == Phase.LOBBY) {
            if(series.game>1)clearSeries();
            seats[p.slot] = null;
            if(p==host)host=players().findFirst().orElse(null);
        } else if (phase == Phase.BATTLE || phase == Phase.REPLACE) {
            events.add(new Event(p.slot, p.slot, 0, p.tag() + " 离线退场"));
            battle.weather.sync();
            battle.refresh();
            if (!finished() && allLocked()) resolve();
            else captureOpening();
        }
        broadcast();
    }

    /** 所有人都处于蓄力或休息状态时，自动推进下一轮。 */
    private void resolve() {
        counting=false;
        series.staged.clear();
        do {
            if (phase == Phase.REPLACE) {
                // 全员选好后才公开出战成员。补位不执行招式，也不重复结算回合末效果。
                var entering=new ArrayList<Player>();
                for (Player p : players().filter(Player::needsReplacement).toList()) {
                    p.swap();
                    p.order = null;
                    battle.deploy(p);
                    entering.add(p);
                }
                battle.weather.entrants(entering);
            } else {
                resolveTurn();
            }
            finishRound();
        } while (phase == Phase.BATTLE && allLocked());
        captureOpening();
        // 蓄力或休息会自动锁定下一轮。为其余玩家保留旁白播放时间。
        if(phase==Phase.BATTLE&&(series.format.vgc()||players().anyMatch(p->p.alive()&&p.order!=null)))
            startClock(events.size()*(long)State.TEXT_MS);
    }
    private void resolveTurn() {
        List<Player> order = new ArrayList<>(players().filter(Player::alive).toList());
        for (Player p : order) {
            p.lastDamage=0;
            if (p.order == null) {
                p.order = p.automatic(firstEnemy(p).orElseThrow().slot);
                events.add(new Event(p.slot, p.slot, 0, p.tag() + " 超时，自动行动"));
            }
        }
        var before=scouts.isEmpty()?null:Scout.capture(seats);
        int offset=events.size();
        battle.play(order,round);
        if(before!=null){
            var after=Scout.capture(seats);
            for(var entry:scouts.entrySet())
                entry.getValue().resolve(entry.getKey().team(),round,before,after,events.subList(offset,events.size()));
        }
        // 倒下成员的蓄力、休息等后续指令不能锁定补位选择。
        for (Player p : seats) if (!p.alive()) p.order = null;
    }
    private void finishRound() {
        if (finished()) return;
        battle.refresh();
        int limit = BASE_ROUNDS + 10 * (players().mapToInt(Player::count).max().orElse(1) - 1);
        if (!series.format.vgc()&&round >= limit) {
            int a = total(0), b = total(1);
            end(a == b ? 2 : (a > b ? 0 : 1), "已达回合上限，按队伍剩余生命判定");
        } else if (players().anyMatch(Player::needsReplacement)) {
            phase = Phase.REPLACE;
        } else {
            phase = Phase.BATTLE;
            round++;
        }
    }
    private Optional<Player> firstEnemy(Player p) {
        return players().filter(q -> q.team() != p.team() && q.alive()).findFirst();
    }
    private int total(int team) {
        return Arrays.stream(trainers).filter(p->p.team()==team).mapToInt(Player::totalHp).sum();
    }
    private void timeDecision(){
        long a=total(0),b=total(1);
        int cmp=Integer.compare(remaining(0),remaining(1));
        if(cmp==0)cmp=Long.compare(a*maximum(1),b*maximum(0));
        if(cmp==0)cmp=Long.compare(a,b);
        end(cmp==0?2:cmp>0?0:1,"15 分钟到，依次比较存活数、剩余 HP 比例和总量");
    }
    private int remaining(int team){return (int)trainers[team].party.stream().filter(m->m.hp>0).count();}
    private long maximum(int team){return trainers[team].party.stream().mapToLong(m->m.build.stat(arena.model.Training.Stat.HP)).sum();}
    private boolean finished() {
        if(battle.losingSide>=0){
            end(1-battle.losingSide,battle.lossReason);
            return true;
        }
        if (total(0)==0 && total(1)==0) end(2,"双方同时退场");
        else if (total(0) == 0) end(1, "A 队全员退场");
        else if (total(1) == 0) end(0, "B 队全员退场");
        return phase == Phase.END;
    }
    private void end(int team, String text) {
        if(team<2)series.wins[team]++;
        series.staged.clear();
        Arrays.fill(proposer,null);
        Arrays.fill(voteId,0);
        Arrays.fill(voteDeadline,0);
        winner = team;
        if(team>=0&&team<2&&battle!=null)
            for(var player:trainers)if(player!=null&&player.team()==team&&player.online)battle.abilities.rewards(player);
        phase = Phase.END;
        events.add(new Event(-1, -1, 0, text));
        // 只有指定场地的本机单打练习会携带训练记录。结草儿独自首发，提前退出没有 END。
        if(training!=null){
            var forms=Forms.decode(training.journal());
            var lead=seats[0].current();
            forms.afterBattle(training.terrain(),lead.species==training.burmy().species(),true);
            lead.battleForm=forms.species(412,0);
            if(lead.hp>0&&lead.battleForm!=lead.species)
                events.add(new Event(0,0,0,"结草儿换上了"+forms.cloak().label+"蓑衣！",Kind.FORM,lead.battleForm));
        }
    }

    private void sendState(Player trainer){
        Player p=focus(trainer);
        List<Unit> units=players().map(q->series.view(trainer,q,phase)).toList();
        long now=clock.getAsLong();
        long left=switch(phase){
            case LOBBY,END->0;
            case REPLACE->State.NO_TIMER;
            case SELECT->Math.max(0,(deadline-now)/1_000_000);
            case BATTLE->counting?Math.max(0,(deadline-now)/1_000_000):State.NO_TIMER;
        };
        int team=trainer.team();
        long voteMs=proposer[team]==null?State.NO_TIMER:Math.max(0,(voteDeadline[team]-now+999_999)/1_000_000);
        Contest info=new Contest(series.format,series.serial,series.game,
                series.wins[0],series.wins[1],phase==Phase.END&&series.more(trainers),series.confirmed.contains(trainer),
                p.partner==null?-1:p.partner.claimed(),series.staged.contains(trainer),
                series.format.vgc()&&battle!=null?Math.max(0,(gameDeadline-now)/1_000_000):-1,
                surrenderState(trainer),voteId[team],voteMs);
        trainer.send.accept(new State(code,seats.length,phase,round,left,winner,p.slot,units,List.copyOf(events),
                battle==null?0:backgroundId,setup(),battle==null?Weather.Sky.CLEAR_SKY:battle.weather.snapshot(),
                phase==Phase.BATTLE?battle.matchups(p):List.of(),info).encode());
    }
    private void broadcast(){
        for(var p:trainers)if(p!=null&&p.online)sendState(p);
        events.clear();
    }
}
