package arena.client;

import arena.model.*;
import arena.model.State.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

/** One director per viewport. Only revealed events and locally accepted inputs produce cues. */
final class BattleAudio {
    record Sound(String name,double gain,double pan,int limit,int loop){
        // The pipe is local, not part of the network protocol. Names come from the bundled tables.
        String line(){return name+" "+gain+" "+pan+" "+limit+" "+loop+"\n";}
    }
    private record Move(int window,String[] parts){}
    private static final Move[] MOVES=new Move[468];
    private static final Map<String,Integer> LOOPS=new HashMap<>();
    static {
        for(String[] row:table("moves"))MOVES[Integer.parseInt(row[0])]=new Move(Integer.parseInt(row[1]),row[2].split(","));
        for(String[] row:table("music"))LOOPS.put(row[0],Integer.valueOf(row[1]));
    }
    private static List<String[]> table(String name){
        try(var in=BattleAudio.class.getResourceAsStream("/audio/"+name+".tsv")){
            if(in==null)return List.of();
            return new String(in.readAllBytes(),StandardCharsets.UTF_8).lines().map(x->x.split("\t")).toList();
        }catch(IOException ex){return List.of();}
    }
    private final Consumer<Sound> output;
    private String song="";
    private long uiAt,redAt,cryAt;
    private int alerts,lastRound=-1,part,entrance;
    private int freeGames;
    private long eventSeq=-1;
    private boolean begun,red,finished;
    private Weather weather=Weather.CLEAR;
    private String weatherMove="";
    private final Map<String,Long> recent=new HashMap<>();
    BattleAudio(Consumer<Sound> output){this.output=output;}

    void music(String key){
        if(song.equals(key))return;
        song=key;
        output.accept(new Sound(key.isEmpty()?"stop":"music/"+key,.39,0,0,LOOPS.getOrDefault(key,-1)));
    }
    void clear(){
        output.accept(new Sound("clear",0,0,0,-1));
        song="";recent.clear();lastRound=-1;entrance=0;finished=false;
        alerts=0;weather=Weather.CLEAR;weatherMove="";eventSeq=-1;
    }
    private void fx(String key,double volume,double pan,int ms){
        if(key.isEmpty())return;
        output.accept(new Sound("fx/"+key,volume,pan,ms,-1));
    }
    void ui(String key){
        long now=System.nanoTime();
        if(uiAt!=0&&now-uiAt<60_000_000L&&key.equals("DP_SELECT"))return;
        uiAt=now;fx(key,.34,0,520);
    }
    void detail(int species){
        long now=System.nanoTime();
        if(cryAt!=0&&now-cryAt<220_000_000L)return;
        cryAt=now;cry(species,0,0);
    }
    static String cryKey(int species){
        var p=Roster.get(species);
        return "cry/"+(p.art().equals("shaymin-sky")?"492-sky":String.format(Locale.ROOT,"%03d",p.dex()));
    }
    private void cry(int species,double pan,int duration){
        if(Roster.get(species).dex()>Roster.PLATINUM_DEX)return; // 输入包没有合众叫声
        output.accept(new Sound(cryKey(species),.66,pan,duration,-1));
    }
    void snapshot(State old,State s,boolean opening){
        boolean newGame=old==null||old.contest().serial()!=s.contest().serial();
        if(newGame||old.phase()!=s.phase()||lastRound!=s.round()){
            alerts=0;lastRound=s.round();
        }
        if(s.phase()==Phase.LOBBY){
            if(old==null)ui("DP_PC_LOGIN");
            if(old==null||old.phase()!=Phase.LOBBY||old.setup().map()!=s.setup().map()){
                music(switch(s.setup().map()){
                    case ROUTE_215,ROUTE_210->"route";
                    case ROUTE_216,ROUTE_217,LAKE,SNOWPOINT->"snow";
                    case DISTORTION_WORLD->"distort";
                    default->"lobby";
                });
            }
            return;
        }
        if(s.phase()==Phase.SELECT){music("stage");return;}
        if(newGame||old.phase()==Phase.LOBBY||old.phase()==Phase.SELECT){
            finished=false;entrance=0;weatherMove="";recent.clear();
            music(s.format()!=Format.FREE?"frontier":++freeGames%2==0?"rival":"trainer");
            weather=s.sky().effective();
            if(!opening)weatherSound(weather);
        }
    }
    // These times are relative to the same 4.5 s clock that drives ArenaPanel.entrance.
    private static final double[] QUICK={.067,.40,.72,.84};
    private static final int[] ENTRY={0,580,
            BattleIntro.FOE_THROW,BattleIntro.FOE_OUT,BattleIntro.FOE_OUT+90,BattleIntro.FOE_OUT+210,
            BattleIntro.RELEASE,BattleIntro.PLAYER_OUT,BattleIntro.PLAYER_OUT+90,BattleIntro.PLAYER_OUT+210};
    private void entry(State s,long ms){
        while(entrance<ENTRY.length&&ms>=ENTRY[entrance]){
            int i=entrance++;
            if(ms-ENTRY[i]>270)continue; // stale sound after a stalled window
            if(i==0){fx("DP_TB_START",.42,0,340);continue;}
            if(i==1){weatherSound(weather);continue;}
            boolean ally=i>=6;
            int seat=(ally?s.me()%2:1-s.me()%2);
            double pan=ally?-.34:.34;
            int layer=(i-2)%4;
            if(layer==0)fx("DP_NAGERU",.51,pan,BattleIntro.FLIGHT);
            if(layer==1)fx("DP_BOWA",.35,pan,170);
            if(layer>=2){
                seat+=(layer-2)*2;
                if(seat<s.size()&&s.at(seat)!=null&&s.at(seat).alive())
                    cry(s.at(seat).appearance(),pan+(layer==3?.14:-.14),s.size()==4?830:1130);
            }
        }
    }
    private static String weatherKey(Weather w){
        return switch(w){
            case CLEAR->"";case SUN->"DP_W080";case RAIN->"DP_W240";
            case HAIL->"DP_W258";case FOG->"DP_W109";case SAND->"DP_W201";
        };
    }
    private void weatherSound(Weather w){
        String key=weatherKey(w);
        if(!key.equals(weatherMove))fx(key,.32,0,730);
        weatherMove="";
    }
    private void feedback(Feedback kind,double pan){
        String key=switch(kind){
            case HIT_WEAK->"DP_KOUKA_L";case HIT->"DP_KOUKA_M";case HIT_STRONG->"DP_KOUKA_H";
            case SLEEP->"DP_W173B";case POISON->"DP_W092D";case BURN->"DP_W172";case FREEZE->"DP_W258";
            case PARALYSIS->"DP_W085C";case CONFUSED->"DP_W146";case LOVE->"DP_W204";
            case UP->"DP_W287";case DOWN->"DP_W287B";case BERRY->"DP_W036";case ITEM->"DP_BT_001";
            case SEED->"DP_W152";case CURSE->"DP_032";case NIGHTMARE->"DP_W171";case SUBSTITUTE->"DP_061";
            case NONE->"";
        };
        if(key.isEmpty())return;
        boolean hit=kind==Feedback.HIT||kind==Feedback.HIT_WEAK||kind==Feedback.HIT_STRONG;
        long now=System.nanoTime();
        Long last=recent.put(key,now);
        if(last!=null&&now-last<(hit?90:330)*1_000_000L)return;
        fx(key,hit?.65:.42,pan,hit?1050:630);
    }
    private static double side(int seat,int me){return seat<0?0:seat%2==me%2?-.34:.34;}
    private void action(Playback p,Event e,double progress,double from,double to){
        int id=MoveFx.cue(e.moveId());
        if(id<1||id>=MOVES.length||MOVES[id]==null)return;
        Move move=MOVES[id];
        String[] keys=move.parts;
        boolean quick=id==245;
        int count=quick?4:keys.length;
        while(part<count){
            double at=quick?QUICK[part]:
                    id==85&&part==1?.60:part*.80/count;
            if(progress<at)return;
            String k=keys[Math.min(part++,keys.length-1)];
            if(progress-at>.36&&part<count)continue;
            int duration=(int)Math.max(95,(1-at)*move.window);
            if(k.equals("follow"))return;
            if(k.equals("cry")){
                cry(p.visible(e.from(),0).appearance(),from,duration);
                return;
            }
            if(k.equals(weatherKey(Weather.byMove(id))))weatherMove=k;
            double pan=Roster.move(e.moveId()).area()?0:part==1||quick&&part>2?from:to;
            fx(k,part==1?.50:.43,pan,duration);
        }
    }
    private void event(State s,Playback p,long now){
        Event e=p.event();
        if(eventSeq!=p.sequence()){
            eventSeq=p.sequence();begun=false;red=false;part=0;
            if(e.kind()==Kind.ACTION)weatherMove="";
        }
        double f=p.progress(now),pan=side(e.to(),s.me());
        if(e.kind()==Kind.ACTION){action(p,e,f,side(e.from(),s.me()),pan);return;}
        if(!begun){
            double at=switch(e.kind()){case DAMAGE,HEAL->.42;case FAINT->.37;default->0;};
            if(f<at)return;
            begun=true;
            switch(e.kind()){
                case WEATHER->{
                    Weather next=p.sky.effective();
                    if(next!=weather)weatherSound(next);
                    weather=next;
                }
                case FORM->fx("DP_KIRAN",.38,pan,350);
                case FAINT->fx("DP_POKE_DEAD3",.59,pan,840);
                case DEPLOY->fx("DP_BOWA",.42,pan,170);
                case HEAL->fx("DP_W071B",.44,pan,590);
                default->{}
            }
            feedback(e.feedback(),pan);
        }
        if(e.kind()==Kind.DEPLOY&&part==0&&f>=.22){
            part++;cry(p.visible(e.to(),0).appearance(),pan,1150);
        }
        if(!red&&e.kind()==Kind.DAMAGE&&(e.to()==s.me()||s.format().vgc()&&s.me()%2==e.to()%2)){
            Unit u=p.visible(e.to(),0);
            int max=u.current().maxHp(),after=u.hp()+e.change();
            if(after>0&&u.hp()*4>max&&after*4<=max&&p.visible(e.to(),f).hp()*4<=max){
                red=true;
                if(redAt==0||now-redAt>=1_200_000_000L){fx("DP_HINSI",.32,pan,500);redAt=now;}
            }
        }
    }
    void advance(State s,Playback p,long now,long openingMs,long remainingMs,long gameMs){
        if(s==null||s.phase()==Phase.LOBBY)return;
        if(openingMs>=0){entry(s,openingMs);return;}
        if(p.active()){event(s,p,now);return;}
        if(s.phase()==Phase.END){
            if(!finished){
                finished=true;
                music(s.winner()==s.me()%2?(s.format()==Format.FREE?"win":"trophy"):"");
            }
            return;
        }
        if(s.self().locked()||s.phase()==Phase.REPLACE||s.phase()==Phase.BATTLE&&!s.self().alive())return;
        long left=gameMs>=0?Math.min(remainingMs,gameMs):remainingMs;
        if(left<=0)return;
        int mask=left<=3000?3:left<=10000?1:0;
        if((alerts&mask)!=mask){alerts|=mask;fx(mask==3?"PL_TIMER04":"DP_BEEP",.38,0,660);}
    }
}
