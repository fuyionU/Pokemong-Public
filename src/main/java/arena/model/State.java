package arena.model;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/** 服务器发给某一位玩家的不可变快照。消息由 DataStream 的 UTF 长度前缀分帧。 */
public record State(String code, int size, Phase phase, int round, long remainingMs,
                    int winner, int me, List<Unit> units, List<Event> events, int backgroundId,
                    Climate.Setup setup, Weather.Sky sky, List<Matchup> matchups, Contest contest) {
    public static final int VOTE_SECONDS=20;
    public enum Surrender { NONE, SOLO, TEAM, WAITING, REQUEST }
    /** serial 对每局递增。me 是本次要操作的位置，64 中一个连接可轮流指挥同侧两席。 */
    public record Contest(Format format,int serial,int game,int winsA,int winsB,boolean continuing,
                          boolean confirmed,int reserved,boolean undo,long gameMs,Surrender surrender,int voteId,long voteMs) {
        public static final Contest FREE=new Contest(Format.FREE,0,1,0,0,false,false,-1,false,-1,Surrender.NONE,0,NO_TIMER);
        public String score(){return "第 "+game+" 局    A "+winsA+" – "+winsB+" B";}
    }
    public Format format(){return contest.format();}
    public State(String code,int size,Phase phase,int round,long remainingMs,int winner,int me,
                 List<Unit> units,List<Event> events,int backgroundId,Climate.Setup setup,Weather.Sky sky,List<Matchup> matchups){
        this(code,size,phase,round,remainingMs,winner,me,units,events,backgroundId,setup,sky,matchups,Contest.FREE);
    }
    public State(String code,int size,Phase phase,int round,long remainingMs,int winner,int me,
                 List<Unit> units,List<Event> events,int backgroundId,Climate.Setup setup,Weather.Sky sky){
        this(code,size,phase,round,remainingMs,winner,me,units,events,backgroundId,setup,sky,List.of());
    }
    public State(String code,int size,Phase phase,int round,long remainingMs,int winner,int me,
                 List<Unit> units,List<Event> events,int backgroundId){
        this(code,size,phase,round,remainingMs,winner,me,units,events,backgroundId,
                Climate.Setup.DEFAULT,Weather.Sky.CLEAR_SKY);
    }
    public static final int BACKGROUND_COUNT=20;
    public static final String GAME_NAME="Pokémong";
    public static final String VERSION="v2.3 · 对战系统";
    private static final String PROTOCOL="STATE20";

    // 准备阶段尚未抽图。对战与结算均使用同一张编号为 01–20 的本地图片。
    public State {
        if ((phase == Phase.LOBBY || phase == Phase.SELECT) ? backgroundId != 0 : backgroundId < 1 || backgroundId > BACKGROUND_COUNT)
            throw new IllegalArgumentException("战场编号有误");
    }

    // 离线预览可省略场景，固定使用第一张图。
    public State(String code, int size, Phase phase, int round, long remainingMs,
                 int winner, int me, List<Unit> units, List<Event> events) {
        this(code,size,phase,round,remainingMs,winner,me,units,events,phase==Phase.LOBBY||phase==Phase.SELECT?0:1);
    }
    public static final long NO_TIMER=-1;
    public static final int OPENING_MS=4500;
    public static final int TEXT_MS=1800;
    public enum Phase { LOBBY, SELECT, BATTLE, REPLACE, END }
    public enum Effectiveness { NONE, IMMUNE, RESISTED, NORMAL, SUPER }
    /** 收件人当前招式对一个在场对手的效果，按招式槽排列。NONE 表示不显示提示。 */
    public record Matchup(int seat,List<Effectiveness> moves) {}
    /** 临时属性与一般皮肤。只在对战快照中传输，保留原配置、真实招式编号和 PP。 */
    public record FieldTraits(Roster.Element type,boolean normalize,boolean classic){
        public static final FieldTraits NONE=new FieldTraits(null,false,false);
        // STATE20 的招式位图低四位为禁用槽，高位附带临时效果。旧端只读取低四位。
        int flags(){return (normalize?16:0)|(classic?32:0)|(type==null?0:(type.ordinal()+1)<<6);}
        static FieldTraits read(int flags){
            if(flags>>>4==0)return NONE;
            int element=flags>>>6;
            return new FieldTraits(element==0?null:Roster.Element.values()[element-1],(flags&16)!=0,(flags&32)!=0);
        }
        public Roster.Move apply(Roster.Move m){
            if(!normalize||!Roster.normalizable(m.id(),!classic)||m.type()==Roster.Element.NORMAL)return m;
            String help=m.help();
            if(m.type()!=null&&help.startsWith(m.type().label))help=Roster.Element.NORMAL.label+help.substring(m.type().label.length());
            return new Roster.Move(m.name(),m.effect(),m.power(),m.priority(),m.uses(),help,m.id(),Roster.Element.NORMAL,m.category(),m.accuracy());
        }
    }
    // 变身临时复制外形、招式和非 HP 能力。原始配置决定 HP 上限。
    public record Member(Loadout build, int hp, String status, List<Integer> pp, Loadout copied,
                         List<Integer> actual,int blocked,boolean trapped,String conditions,
                         int itemId,boolean suppressed,int weatherForm,int publicMax,FieldTraits traits) {
        public Member(Loadout build,int hp,String status,List<Integer> pp,Loadout copied,
                      List<Integer> actual,int blocked,boolean trapped,String conditions,int itemId,boolean suppressed,int weatherForm,int publicMax){
            this(build,hp,status,pp,copied,actual,blocked,trapped,conditions,itemId,suppressed,weatherForm,publicMax,FieldTraits.NONE);
        }
        public Member(Loadout build,int hp,String status,List<Integer> pp,Loadout copied,
                      List<Integer> actual,int blocked,boolean trapped,String conditions,int itemId,boolean suppressed,int weatherForm){
            this(build,hp,status,pp,copied,actual,blocked,trapped,conditions,itemId,suppressed,weatherForm,0);
        }
        /** 只带可见外观、血量和状态。其余值用公开图鉴预设，隐藏实际配置。 */
        public static Member shown(int species,int hp,int max,String status,String note){
            Loadout plain=Loadout.defaults(species);
            return new Member(plain,hp,status,java.util.Collections.nCopies(plain.ids().size(),0),null,List.of(),
                    0,false,note,0,false,-1,max);
        }
        public int appearance(){return weatherForm<0?activeBuild().species():weatherForm;}
        public Member withForm(int form){
            return new Member(build,hp,status,pp,copied,actual,blocked,trapped,conditions,itemId,suppressed,form,publicMax,traits);
        }
        public HeldItem item(){return HeldItem.get(itemId);}
        public Member {
            HeldItem.get(itemId);
        }
        public Member(Loadout build,int hp,String status,List<Integer> pp,Loadout copied){
            this(build,hp,status,pp,copied,List.of(),0,false,"",build.itemId(),false,-1);
        }
        public boolean usable(int i){return pp.get(i)>0&&(blocked&(1<<i))==0;}
        public boolean struggle(){
            for(int i=0;i<pp.size();i++)if(usable(i))return false;
            return true;
        }
        public Member(Loadout build,int hp,String status,List<Integer> pp){this(build,hp,status,pp,null);}
        public Member(int species,int hp,String status,List<Integer> pp){this(Loadout.defaults(species),hp,status,pp);}
        public int species(){return build.species();}
        public int maxHp(){return publicMax>0?publicMax:build.stat(Training.Stat.HP);}
        public Loadout activeBuild(){return copied==null?build:copied;}
        public List<Roster.Move> moves(){
            var moves=actual.isEmpty()?activeBuild().moves():actual.stream().map(id->Roster.moveFor(pet().dex(),id)).toList();
            if(pet().dex()==493||!suppressed&&(Forms.plate(itemId)||Forms.drive(itemId))){
                var held=suppressed?HeldItem.NONE:item();
                moves=moves.stream().map(m->held.applyPlate(m,pet())).toList();
            }
            return traits.normalize()?moves.stream().map(traits::apply).toList():moves;
        }
        public Roster.Species pet() { return Roster.get(appearance()); }
    }
    public record Unit(int seat, String name, boolean online, boolean ready, boolean locked,
                       int active, List<Member> party, int hidden, boolean needsReplacement,Trainer trainer) {
        public Unit(int seat,String name,boolean online,boolean ready,boolean locked,int active,List<Member> party,
                    int hidden,boolean needsReplacement){
            this(seat,name,online,ready,locked,active,party,hidden,needsReplacement,Trainer.fromNameplate(name));
        }
        public Unit(int seat,String name,boolean online,boolean ready,boolean locked,int active,List<Member> party){
            this(seat,name,online,ready,locked,active,party,0,online&&active>=0&&party.get(active).hp()==0&&party.stream().anyMatch(m->m.hp()>0));
        }
        public Member current() { return party.get(active); }
        public int species() { return current().species(); }
        public int appearance() { return current().appearance(); }
        public int hp() { return current().hp(); }
        public List<Integer> pp() { return current().pp(); }
        public Roster.Species pet() { return current().pet(); }
        public boolean alive() { return online && active >= 0 && hp() > 0; }
        public long remaining() { return online ? hidden+party.stream().filter(m -> m.hp > 0).count() : 0; }

    }
    public enum Kind {
        TEXT(0), ACTION(440), DAMAGE(600), HEAL(520), FAINT(1620), DEPLOY(480), WEATHER(380), FORM(380);
        public final int animationMs;
        Kind(int animationMs){this.animationMs=animationMs;}
    }
    /** Actual outcome, independent of the local text and the pre-turn matchup preview. */
    public enum Feedback {
        NONE, HIT_WEAK, HIT, HIT_STRONG, UP, DOWN, SLEEP, POISON, BURN, FREEZE, PARALYSIS,
        CONFUSED, LOVE, ITEM, BERRY, SEED, NIGHTMARE, CURSE, SUBSTITUTE;
        public static Feedback hit(int percent){
            return percent<=0?NONE:percent<100?HIT_WEAK:percent>100?HIT_STRONG:HIT;
        }
    }
    public record Event(int from,int to,int change,String text,Kind kind,int species,int moveId,Weather.Sky sky,
                        int entryHp,int entryMax,String entryStatus,Feedback feedback) {
        public Event(int from,int to,int change,String text,Kind kind,int species,int moveId,Weather.Sky sky,
                     int entryHp,int entryMax,String entryStatus){
            this(from,to,change,text,kind,species,moveId,sky,entryHp,entryMax,entryStatus,Feedback.NONE);
        }
        public Event withFeedback(Feedback result){
            return new Event(from,to,change,text,kind,species,moveId,sky,entryHp,entryMax,entryStatus,result);
        }
        public Event(int from,int to,int change,String text,Kind kind,int species,int moveId,Weather.Sky sky){
            this(from,to,change,text,kind,species,moveId,sky,0,0,"");
        }
        public Event(int from,int to,int change,String text,Kind kind,int species,int moveId){
            this(from,to,change,text,kind,species,moveId,null);
        }
        public Event(int from,int to,int change,String text,Kind kind,int species){
            this(from,to,change,text,kind,species,0);
        }
        public Event(int from,int to,int change,String text){
            this(from,to,change,text,change<0?Kind.DAMAGE:change>0?Kind.HEAL:Kind.TEXT,-1);
        }
        public String narration(int me){
            if(kind!=Kind.FAINT&&kind!=Kind.DEPLOY)return text;
            String who=to==me?"我方":to%2==me%2?"队友":"对手";
            String name=Roster.get(species).name();
            return kind==Kind.FAINT?who+"的"+name+"倒下了！":who+"派出了"+name+"！";
        }
    }
    public Unit at(int seat) {
        for (Unit u : units) if (u.seat == seat) return u;
        return null;
    }
    public Unit self() { return at(me); }
    public String narrate(Event event){
        // 双控时第二席同样属于自己，视角切换不能改变出场和退场归属。
        int perspective=format().vgc()&&event.to()>=0&&event.to()%2==me%2?event.to():me;
        return event.narration(perspective);
    }
    public String mode() { return format().vgc()?"64":size == 2 ? "1v1" : "2v2"; }
    public String encode() {
        StringJoiner frame = new StringJoiner("\t");
        frame.add(PROTOCOL).add(code).add("" + size).add(phase.name()).add("" + round)
                .add("" + remainingMs).add("" + winner).add("" + me).add("" + backgroundId).add("" + units.size())
                .add(setup.map().name()).add(setup.date().toString()).add(""+setup.host()).add(sky.encode());
        frame.add(contest.format.name()).add(""+contest.serial).add(""+contest.game)
                .add(""+contest.winsA).add(""+contest.winsB).add(bit(contest.continuing))
                .add(bit(contest.confirmed)).add(""+contest.reserved).add(bit(contest.undo)).add(""+contest.gameMs)
                .add(contest.surrender.name()).add(""+contest.voteId).add(""+contest.voteMs);
        for (Unit u : units) {
            frame.add("" + u.seat).add(u.name).add(bit(u.online)).add(bit(u.ready))
                    .add(bit(u.locked)).add("" + u.active).add("" + u.party.size()).add(""+u.hidden).add(bit(u.needsReplacement)).add(u.trainer.name());
            for (Member m : u.party) {
                frame.add(m.build.encode()+(m.copied==null?"":"~"+m.copied.encode())).add("" + m.hp).add(m.status);
                frame.add(String.join(",",m.actual.stream().map(Object::toString).toList()))
                        .add(""+(m.blocked|m.traits.flags())).add(bit(m.trapped)).add(m.conditions).add(""+m.itemId).add(bit(m.suppressed)).add(""+m.weatherForm).add(""+m.publicMax);
                // 线上始终保留四个 PP 字段，空槽不进入配招。
                for (int i=0;i<4;i++) frame.add(i<m.pp.size()?""+m.pp.get(i):"0");
            }
        }
        frame.add(""+matchups.size());
        for(var target:matchups)
            frame.add(""+target.seat).add(String.join(",",target.moves.stream().map(Enum::name).toList()));
        for (Event e : events)
            frame.add("" + e.from).add("" + e.to).add("" + e.change).add(e.text).add(e.kind.name()).add(""+e.species).add(""+e.moveId).add(e.sky==null?"":e.sky.encode()).add(""+e.entryHp).add(""+e.entryMax).add(e.entryStatus).add(e.feedback.name());
        return frame.toString();
    }
    private static String bit(boolean value) { return value ? "1" : "0"; }
    private static int num(String s) { return Integer.parseInt(s); }
    public static State decode(String frame) {
        String[] t = frame.split("\t", -1);
        boolean legacy=t[0].equals("STATE16");
        boolean hasVoteClock=t[0].equals(PROTOCOL);
        boolean hasVote=hasVoteClock||t[0].equals("STATE19");
        boolean hasTrainer=hasVote||t[0].equals("STATE18");
        if (!legacy&&!t[0].equals("STATE17")&&!hasTrainer) throw new IllegalArgumentException("版本不兼容");
        int size=num(t[2]),me=num(t[7]),backgroundId = num(t[8]), n = num(t[9]), k = 14;
        var setup=new Climate.Setup(Climate.valueOf(t[10]),java.time.MonthDay.parse(t[11]),num(t[12]));
        var sky=Weather.Sky.decode(t[13]);
        Contest contest=new Contest(Format.parse(t[k++]),num(t[k++]),num(t[k++]),num(t[k++]),num(t[k++]),
                t[k++].equals("1"),t[k++].equals("1"),num(t[k++]),t[k++].equals("1"),Long.parseLong(t[k++]),
                hasVote?Surrender.valueOf(t[k++]):Surrender.NONE,hasVote?num(t[k++]):0,
                hasVoteClock?Long.parseLong(t[k++]):NO_TIMER);
        List<Unit> units = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int start = k, active = num(t[k+5]), count = num(t[k+6]);
            if (count < 0 || count > Roster.LIMIT || (count == 0 ? active != -1 : active < 0 || active >= count))
                throw new IllegalArgumentException("队伍数据有误");
            k += 9;
            Trainer trainer=hasTrainer?Trainer.valueOf(t[k++]):Trainer.fromNameplate(t[start+1]);
            List<Member> party = new ArrayList<>();
            for (int j = 0; j < count; j++, k += 15) {
                String[] forms=t[k].split("~",2);
                Loadout build=Loadout.parse(forms[0]), copied=forms.length==1?null:Loadout.parse(forms[1]);
                List<Integer> actual=t[k+3].isEmpty()?List.of():java.util.Arrays.stream(t[k+3].split(",")).map(Integer::valueOf).toList();
                int slots=actual.isEmpty()?(copied==null?build:copied).ids().size():actual.size();
                List<Integer> pp=List.of(num(t[k+11]), num(t[k+12]), num(t[k+13]), num(t[k+14]));
                int flags=num(t[k+4]);
                party.add(new Member(build,num(t[k+1]),t[k+2],pp.subList(0,slots),copied,actual,flags&15,t[k+5].equals("1"),t[k+6],num(t[k+7]),t[k+8].equals("1"),num(t[k+9]),num(t[k+10]),FieldTraits.read(flags)));
            }
            units.add(new Unit(num(t[start]), t[start+1], t[start+2].equals("1"), t[start+3].equals("1"),
                    t[start+4].equals("1"), active, List.copyOf(party),num(t[start+7]),t[start+8].equals("1"),trainer));
        }
        int count=num(t[k++]);
        if(count<0||count>size/2)throw new IllegalArgumentException("招式预览目标数量有误");
        List<Matchup> matchups=new ArrayList<>();
        for(int i=0;i<count;i++){
            int seat=num(t[k++]);
            var moves=java.util.Arrays.stream(t[k++].split(",")).map(Effectiveness::valueOf).toList();
            if(seat<0||seat>=size||seat%2==me%2||moves.size()>4)
                throw new IllegalArgumentException("招式预览数据有误");
            matchups.add(new Matchup(seat,moves));
        }
        List<Event> events = new ArrayList<>();
        while (k < t.length) {
            events.add(new Event(num(t[k]), num(t[k+1]), num(t[k+2]), t[k+3],Kind.valueOf(t[k+4]),num(t[k+5]),num(t[k+6]),
                    t[k+7].isEmpty()?null:Weather.Sky.decode(t[k+7]),num(t[k+8]),num(t[k+9]),t[k+10],legacy?Feedback.NONE:Feedback.valueOf(t[k+11])));
            k += legacy?11:12;
        }
        State state = new State(t[1], size, Phase.valueOf(t[3]), num(t[4]),
                Long.parseLong(t[5]), num(t[6]), me, List.copyOf(units), List.copyOf(events), backgroundId,setup,sky,List.copyOf(matchups),contest);
        if (state.self() == null) throw new IllegalArgumentException("玩家不在房间内");
        return state;
    }
}
