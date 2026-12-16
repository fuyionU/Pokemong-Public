package arena.client;

import arena.model.*;
import arena.model.State.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.sound.sampled.AudioSystem;

public final class BattleAudioTest {
    static final List<BattleAudio.Sound> log=new ArrayList<>();
    static final BattleAudio director=new BattleAudio(log::add);
    static final Playback replay=new Playback();
    static final long start=4_000_000_000L;
    static void check(boolean value,String label){if(!value)throw new AssertionError(label+" "+log);}
    static long count(String key){return log.stream().filter(e->e.name().equals(key)).count();}
    static State sample(int seats,int me){
        var units=new ArrayList<Unit>();
        int[] dex={448,59,395,282};
        for(int seat=0;seat<seats;seat++){
            var build=Loadout.defaults(Roster.byDex(dex[seat]));
            var member=new Member(build,build.stat(Training.Stat.HP),"",List.of(1,1,1,1));
            units.add(new Unit(seat,"test",true,true,false,0,List.of(member)));
        }
        return new State("00000",seats,Phase.BATTLE,1,-1,-1,me,List.copyOf(units),List.of());
    }
    static void resource(String key,int channels)throws Exception{
        try(var r=BattleAudioTest.class.getResourceAsStream("/audio/"+key+".wav")){
            check(r!=null,key);
            try(var sound=AudioSystem.getAudioInputStream(new BufferedInputStream(r))){
                check(sound.getFrameLength()>0&&sound.getFormat().getChannels()==channels&&sound.getFormat().getSampleRate()==22050,key);
            }
        }
    }
    static String[] rows(String name)throws Exception{
        try(var data=BattleAudioTest.class.getResourceAsStream("/audio/"+name+".tsv")){
            return new String(data.readAllBytes(),StandardCharsets.UTF_8).split("\n");
        }
    }
    public static void main(String[] args)throws Exception{
        var cries=new HashSet<String>();
        for(int i=0;i<Roster.ALL.size();i++)if(Roster.get(i).dex()<=Roster.PLATINUM_DEX)cries.add(BattleAudio.cryKey(i));
        check(cries.size()==494&&BattleAudio.cryKey(Roster.byKey("shaymin-sky")).equals("cry/492-sky"),"叫声");
        for(String cry:cries)resource(cry,1);
        Set<String> effects=new HashSet<>();
        int n=0,voice=0,follow=0;
        for(var row:rows("moves")){
            var f=row.split("\t");
            check(Integer.parseInt(f[0])==++n,"招式顺序");
            for(String k:f[2].split(",")){
                if(k.equals("cry"))voice++;
                else if(k.equals("follow"))follow++;
                else effects.add(k);
            }
        }
        check(n==467&&voice==5&&follow==2&&effects.size()==262,"招式声音");
        for(String key:effects)resource("fx/"+key,1);
        for(String row:rows("music"))resource("music/"+row.split("\t")[0],2);
        System.out.println("PASS 467 招、262 条招式序列、557 个原有形态、494 条叫声及背景音乐");
        for(int size:new int[]{2,4})for(int me=0;me<size;me++){
            State s=sample(size,me);
            log.clear();director.snapshot(null,s,true);
            for(int ms=0;ms<4500;ms+=15)director.advance(s,replay,start,ms,-1,-1);
            check(count("fx/DP_NAGERU")==2&&count("fx/DP_BOWA")==2,"抛球");
            for(var u:s.units()){
                String key=BattleAudio.cryKey(u.appearance());
                check(count(key)==1&&log.stream().filter(v->v.name().equals(key)).findFirst().orElseThrow().pan()*(u.seat()%2==me%2?-1:1)>0,"阵营");
            }
        }
        State s=sample(2,0);
        log.clear();director.snapshot(null,s,true);
        director.advance(s,replay,start,0,-1,-1);
        director.advance(s,replay,start,-1,9800,-1);
        director.advance(s,replay,start,-1,9750,-1);
        check(count("fx/DP_NAGERU")==0&&count("fx/DP_BEEP")==1,"跳过开场、计时去重");
        for(Feedback f:Feedback.values()){
            var e=new Event(1,0,-1,"",Kind.DAMAGE,0).withFeedback(f);
            var packet=new State("00000",2,Phase.BATTLE,2,-1,-1,0,s.units(),List.of(e));
            check(State.decode(packet.encode()).events().equals(packet.events()),"反馈字段编解码");
            replay.begin(s,List.of(e),start);
            log.clear();director.advance(s,replay,start+250_000_000,-1,-1,-1);
            check(log.isEmpty(),"扣血前静音");
            for(int i=0;i<5;i++)director.advance(s,replay,start+260_000_000,-1,-1,-1);
            check(log.size()==(f==Feedback.NONE?0:1),"反馈去重 "+f);
            for(var snd:log)resource(snd.name(),1);
        }
        log.clear();
        replay.begin(s,List.of(new Event(1,0,-s.self().hp()+1,"")),start);
        for(int i=0;i<8;i++)director.advance(s,replay,start+600_000_000,-1,-1,-1);
        check(count("fx/DP_HINSI")==1&&log.size()==1,"红血只响一次");
        log.clear();
        MoveFx.prepare(245).join();
        replay.begin(s,List.of(new Event(0,1,0,"",Kind.ACTION,s.self().species(),245)),start);
        for(int i=0;i<=1500;i+=10)director.advance(s,replay,start+i*1_000_000L,-1,-1,-1);
        check(count("fx/DP_W013B")==1&&count("fx/DP_030")==1&&count("fx/DP_W104")==2,"神速分段");
        var end=new State("00000",2,Phase.END,2,0,0,0,s.units(),List.of());
        director.advance(end,replay,start+1_500_000_000L,-1,-1,-1);
        check(count("music/win")==0,"播放中不抢奏");
        replay.clear();
        for(int i=0;i<10;i++)director.advance(end,replay,start,-1,-1,-1);
        check(count("music/win")==1,"结束只响一次");
        System.out.println("PASS 单双打双方声像、计时、命中与状态去重、红血、神速、结算顺序");
    }
}
