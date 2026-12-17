package arena.server;

import arena.model.Roster;
import arena.model.Forms;
import arena.model.Format;
import java.time.LocalDateTime;
import arena.model.Loadout;
import arena.model.State;
import arena.model.Trainer;
import arena.model.Profile;
import arena.model.HeldItem;
import arena.model.Training.Stat;
import java.util.*;
import java.util.function.Consumer;

final class Player {
    final String name;
    Trainer trainer;
    final Consumer<String> send;
    int slot, active = -1;
    boolean online = true, ready, computer;
    Order order, followUp;
    // 双控的两个场位共用参赛名单，临时状态和行动仍按位置独立。
    Player partner;
    Player secondPosition(){
        Player other=new Player(name,ignored->{});
        other.slot=slot+2;
        other.trainer=trainer;
        other.party.addAll(party);
        other.active=1;
        partner=other;other.partner=this;
        return other;
    }
    int claimed(){
        if(order==null)return -1;
        return order.switching()?order.target():order.reserve();
    }
    boolean hidden, resting, flinched, protectedTurn, charging;
    boolean destinyBond;
    int lastDamage, lastAttacker;
    Roster.Category lastCategory;
    static final int ACC=6, EVA=7;
    final int[] stages = new int[8];
    Volatile v=new Volatile();
    int blocked;
    boolean trapped;
    Format format=Format.FREE;
    String conditions="";
    void stage(int i,int delta){stage(i,delta,false);}
    void stage(int i,int delta,boolean ignoreAbility){
        if(!ignoreAbility){
            if(ability()==86&&format.gen5Mechanics())delta*=2;
            if(ability()==126)delta=-delta;
        }
        stages[i]=Math.max(-6,Math.min(6,stages[i]+delta));
    }
    int effectiveStage(int i,boolean ignoreAbility){
        int n=stages[i];
        return !ignoreAbility&&!format.gen5Mechanics()&&ability()==86?Math.max(-6,Math.min(6,2*n)):n;
    }
    boolean slowStart(){return ability()==112&&v.slowStartTurns<5;}
    boolean normalizes(int move){return ability()==96&&Roster.normalizable(move,format.gen5Mechanics());}
    int baseAbility(){return v.ability==0?current().build.profile().ability(originalPet()):v.ability;}
    int ability(){return v.suppressed?0:baseAbility();}
    boolean breaksAbility(){return ability()==104||ability()==163||ability()==164;}
    int item(){return v.magicRoom||v.embargo>0||ability()==103?0:current().item;}
    HeldItem held(){return HeldItem.get(item());}
    void hold(int item){
        if(item!=0){v.unburden=false;current().harvest=0;}
        else if(current().item!=0&&ability()==84)v.unburden=true;
        current().item=item;
        v.choice=-1;
        v.repeats=0;
    }
    boolean has(Roster.Element type){
        boolean usual=v.changedType==null?pet().has(type):v.changedType==type;
        if(!v.roost)return usual;
        if(type==Roster.Element.FLY)return false;
        // 单飞行在白金暂时无属性，黑白暂时为一般。变色、浸水等改属性后按新属性。
        boolean monoFly=v.changedType!=null?v.changedType==Roster.Element.FLY:
                pet().element()==Roster.Element.FLY&&pet().secondary()==null;
        return usual||monoFly&&format.gen5Mechanics()&&type==Roster.Element.NORMAL;
    }
    void boost(Stat stat, int change) {
        stage(stat.ordinal(),change);
    }
    int neutral(Stat stat){
        if(stat==Stat.HP)return maxHp();
        Member m=current();
        Stat raw=v.powerTrick&&stat==Stat.ATTACK?Stat.DEFENSE:v.powerTrick&&stat==Stat.DEFENSE?Stat.ATTACK:stat;
        if(v.shared[raw.ordinal()]>0)return v.shared[raw.ordinal()];
        return (m.copied==null?m.build:m.copied).training().value(originalPet(),raw);
    }
    int stat(Stat stat){return stat(stat,false);}
    int stat(Stat stat,boolean ignoreStages){return stat(stat,ignoreStages,false);}
    int stat(Stat stat,boolean ignoreStages,boolean ignoreAbility){
        if(stat==Stat.HP)return maxHp();
        int base=neutral(stat);
        int n=ignoreStages?0:effectiveStage(stat.ordinal(),ignoreAbility);
        int value=n>=0?base*(2+n)/2:base*2/(2-n);
        if((stat==Stat.ATTACK||stat==Stat.SPEED)&&slowStart())value/=2;
        if (stat==Stat.SPEED && ability()!=95 && current().status.equals("麻痹")) value/=4;
        if (stat==Stat.ATTACK && ability()!=62 && current().status.equals("灼伤")) value/=2;
        return Math.max(1,ItemEffects.stat(this,stat,value));
    }
    private void clearField() {
        Arrays.fill(stages,0);
        v=new Volatile();blocked=0;trapped=false;conditions="";
        hidden=resting=flinched=protectedTurn=charging=false;
        destinyBond=false;
        lastDamage=0;
        followUp=null;
    }
    record Order(int move, int target,int reserve) {
        Order(int move,int target){this(move,target,-1);}
        static Order swap(int species) { return new Order(-1, species); }
        boolean switching() { return move < 0; }
    }

    // 仓库中的每个编号只有一只。同行队伍的顺序独立于正在出战的位置。
    static final class Member {
        Loadout build;
        int item,consumed,harvest,mimicSlot=-1,mimicPP;
        List<Roster.Move> moves;
        Loadout copied;
        private int[] originalPP;
        int species;
        // 跨换人保留的本局形态。保留出战键，使已提交的换人指令仍有效。
        int battleForm=-1;
        int moveSlot(int id){
            for(int i=0;i<moves.size();i++)if(moves.get(i).id()==id)return i;
            return -1;
        }
        int appearance(){return copied!=null?copied.species():battleForm<0?species:battleForm;}
        private java.time.LocalDate flowerDay;
        boolean expired(LocalDateTime now){
            return flowerDay!=null&&(!Forms.daylight(now)||!now.toLocalDate().equals(flowerDay));
        }
        boolean land(){
            if(species!=Roster.byKey("shaymin-sky")||battleForm>=0)return false;
            flowerDay=null;
            battleForm=Roster.byDex(492);
            return true;
        }
        boolean externalSleep;
        void cure(){
            status="";externalSleep=false;poison=initialSleep=sleep=0;
        }
        Member fresh(){
            Member m=new Member(build);
            m.flowerDay=flowerDay;
            return m;
        }
        int sleep,initialSleep,poison;
        int hp;
        int[] pp;
        String status;
        Member(int species) { this(Loadout.defaults(species)); }
        Member(Loadout build) {
            this.build=build;
            species=build.species();
            restore();
        }
        void revert(){
            if(mimicSlot>=0){
                pp[mimicSlot]=mimicPP;
                mimicSlot=-1;
                moves=build.moves();
            }
            if(copied==null)return;
            copied=null;
            moves=build.moves();
            pp=originalPP;
            originalPP=null;
        }
        void restore() {
            revert();
            if(battleForm==Roster.byDex(492)){
                build=Forms.change(build,battleForm);
                species=build.species();
            }
            battleForm=-1;
            moves=build.moves();
            item=build.profile().item();consumed=harvest=0;
            status = ""; externalSleep=false;initialSleep=sleep=poison=0;
            hp = build.stat(Stat.HP);
            pp = moves.stream().mapToInt(Roster.Move::uses).toArray();
        }
        State.Member view(int blocked,boolean trapped,String conditions,boolean suppressed,int weatherForm,State.FieldTraits traits) {
            var ids=moves.stream().map(Roster.Move::id).toList();
            return new State.Member(build,hp,status,Arrays.stream(pp).boxed().toList(),copied,
                    ids.equals((copied==null?build:copied).ids())?List.of():ids,blocked,trapped,conditions,item,suppressed,weatherForm>=0||copied!=null?weatherForm:battleForm,0,traits);
        }
    }
    boolean transform(Player other){
        Member m=current(), target=other.current();
        if(m.copied!=null||target.copied!=null||m.mimicSlot>=0)return false;
        v.choice=-1;
        m.copied=Forms.change(target.build,target.appearance());
        v.changedType=other.v.changedType;
        v.ability=other.baseAbility();
        v.slowStartTurns=0;
        m.moves=target.moves;
        m.originalPP=m.pp;
        m.pp=new int[m.moves.size()];
        Arrays.fill(m.pp,5);
        System.arraycopy(other.stages,0,stages,0,stages.length);
        return true;
    }
    final List<Member> party = new ArrayList<>();

    Player(String name, Consumer<String> send) { this.name = name; this.send = send; trainer=Trainer.fromNameplate(name); }
    int count() { return party.size(); }
    private int position(int species) {
        for (int i = 0; i < count(); i++) if (party.get(i).species == species) return i;
        return -1;
    }
    void edit(String action, int species) {
        if (ready) throw new IllegalArgumentException("请先取消准备");
        int pos = position(species);
        if (action.equals("PICK")) {
            if(Roster.get(species).isForm())throw new IllegalArgumentException("请通过形态条件触发");
            if(party.stream().anyMatch(m->Roster.get(m.species).dex()==Roster.get(species).dex()))
                throw new IllegalArgumentException("这只精灵已在同行队伍中");
            if (count() >= Roster.LIMIT) throw new IllegalArgumentException("同行队伍最多 6 只");
            party.add(new Member(species));
        } else {
            if (pos < 0) throw new IllegalArgumentException("这只精灵不在同行队伍中");
            Member member = party.remove(pos);
            if (action.equals("LEAD")) party.add(0, member);
        }
        active = party.isEmpty() ? -1 : 0;
    }
    void configure(String data){configure(data,new Forms(),LocalDateTime.now());}
    void configure(String data,Forms forms,LocalDateTime now) {
        if(ready)throw new IllegalArgumentException("请先取消准备");
        var builds=Loadout.party(data);
        if(builds.stream().map(b->Roster.get(b.species()).dex()).distinct().count()!=builds.size())
            throw new IllegalArgumentException("同一图鉴编号只能上场一只");
        var next=builds.stream().map(b->forms.validate(b,now)).map(Member::new).toList();
        party.clear();
        party.addAll(next);
        for(var m:party)if(m.species==Roster.byKey("shaymin-sky"))m.flowerDay=now.toLocalDate();
        active=party.isEmpty()?-1:0;
    }
    void cure(){
        party.forEach(Member::cure);
        v.nightmare=false;
    }
    void reset() {
        partner=null;format=Format.FREE;
        party.forEach(Member::restore);
        active = party.isEmpty()?-1:0;
        clearField();
        ready = false;
        order = null;
    }
    boolean reserve(int species){
        int pos=position(species);
        return pos>=0&&pos!=active&&(partner==null||pos!=partner.active)&&party.get(pos).hp>0;
    }
    List<Integer> reserves(){
        return party.stream().map(m->m.species).filter(this::reserve).toList();
    }
    void requestSwap(int species) {
        if(alive()&&trapped)throw new IllegalArgumentException("当前无法普通换人");
        if(!reserve(species))throw new IllegalArgumentException("请选择存活的后备精灵");
        order = Order.swap(species);
    }
    void swap() {
        switchTo(order.target());
    }
    void switchTo(int species){
        if(current().battleForm>=0&&(Roster.get(current().species).dex()==555||Roster.get(current().species).dex()==648))
            current().battleForm=-1;
        current().revert();
        current().poison=0;
        active = position(species);
        if(format.blackWhite()&&current().sleep>0)current().sleep=current().initialSleep;
        clearField();
    }
    boolean needsReplacement() {
        if(!online||alive()||active<0)return false;
        if(partner==null)return totalHp()>0;
        // 两席同时倒下但只剩一个后备时只补第一席。
        int available=reserves().size();
        return available>0&&(partner.alive()||slot<partner.slot||available>1);
    }
    Member current() { return party.get(active); }
    boolean alive() { return online && active >= 0 && current().hp > 0; }
    int totalHp() { return online ? party.stream().mapToInt(m -> m.hp).sum() : 0; }
    int team() { return slot % 2; }
    int maxHp() { return current().build.stat(Stat.HP); }
    Roster.Species pet(){return v.weatherForm<0?originalPet():Roster.get(v.weatherForm);}
    Roster.Species originalPet() { return Roster.get(current().appearance()); }
    boolean usable(int i){return current().pp[i]>0&&(blocked&(1<<i))==0;}
    boolean exhausted(){
        for(int i=0;i<current().pp.length;i++)if(usable(i))return false;
        return true;
    }
    Roster.Move move() {
        if(v.forced!=null)return v.forced;
        return exhausted() && !hidden && !charging ? Roster.STRUGGLE : current().moves.get(order.move());
    }
    Order automatic(int enemy) {
        for (int i=0;i<current().pp.length;i++) if (usable(i))
            return new Order(i,current().moves.get(i).ally()?slot:enemy);
        return new Order(0,enemy);
    }
    void disguise(){
        if(ability()!=149)return;
        for(int i=party.size()-1;i>=0;i--)if(party.get(i).hp>0){
            if(i!=active)v.illusion=party.get(i).appearance();
            break;
        }
    }
    int displayed(){return ability()==149&&v.illusion>=0?v.illusion:Roster.byKey(pet().art());}
    String tag() { return Roster.seat(slot) + " " + Roster.get(displayed()).name(); }
    State.Unit view() {
        boolean normal=active>=0&&ability()==96;
        var traits=new State.FieldTraits(v.changedType,normal,normal&&!format.gen5Mechanics());
        return new State.Unit(slot, name, online, ready, order != null, active,
                party.stream().map(m->m==current()?m.view(blocked,trapped,conditions,m.item!=item(),v.weatherForm,traits):m.view(0,false,"",false,-1,State.FieldTraits.NONE)).toList(),
                0,needsReplacement(),trainer);
    }
}
