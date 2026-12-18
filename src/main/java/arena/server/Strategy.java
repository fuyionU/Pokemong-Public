package arena.server;

import arena.model.*;
import arena.model.Roster.*;
import java.util.*;
import static arena.model.Training.Stat.*;

/** 先按对位和战术作用提出候选，后续在同一组可能的对手行动下比较。 */
final class Strategy {
    private Strategy(){}
    record Option(Player.Order order,double score) {}
    static boolean weak(int from,int to){
        var p=Roster.get(from);var q=Roster.get(to);
        return p.element().percent(q)>100||p.secondary()!=null&&p.secondary().percent(q)>100;
    }
    static List<Integer> select(Format f,List<Loadout> party,Scout scout,Random rng){
        var result=new ArrayList<Integer>();
        double[] scores=new double[party.size()];
        for(int i=0;i<scores.length;i++){
            var mon=party.get(i);
            double v=(i<2?.7:i<4?.26:0)+rng.nextDouble()*.45;
            for(int enemy:scout.lineup()){
                double w=scout.led(enemy)?1.3:.35;
                if(weak(mon.species(),enemy))v+=w;
                if(weak(enemy,mon.species()))v-=w;
            }
            scores[i]=v;
        }
        if(f.vgc()){
            double best=Double.NEGATIVE_INFINITY;
            for(int i=0;i<scores.length;i++)for(int j=i+1;j<scores.length;j++){
                var a=party.get(i);var b=party.get(j);
                double value=scores[i]+scores[j]+pair(a,b)+pair(b,a)+(i==0&&j==1?1.15:0);
                if(value>best){best=value;result.clear();result.add(i);result.add(j);}
            }
        }
        while(result.size()<f.pick){
            int chosen=-1;
            long restricted=result.stream().filter(i->f.restricted(party.get(i).species())).count();
            for(int j=0;j<scores.length;j++){
                if(result.contains(j)||restricted>=2&&f.restricted(party.get(j).species()))continue;
                if(chosen<0||scores[j]>scores[chosen])chosen=j;
            }
            result.add(chosen);
        }
        return List.copyOf(result);
    }
    private static double pair(Loadout a,Loadout b){
        var other=Roster.get(b.species());
        int ability=b.profile().ability(other);
        if(a.ids().contains(433)&&(b.ids().contains(252)||b.ids().contains(266)||b.ids().contains(476)))return 1.4;
        if(a.ids().contains(89)&&(other.has(Element.FLY)||ability==26))return .65;
        if(a.ids().contains(57)&&(ability==87||ability==11))return 1;
        if(a.profile().ability(Roster.get(a.species()))==2&&ability==33)return 1.4;
        return 0;
    }
    static double hp(Player p){return (double)p.current().hp/p.maxHp();}
    static int reserve(Player p,Battle b){
        var field=b.active().filter(q->q.team()!=p.team()).toList();
        double best=-1e9;int id=-1;
        for(var m:p.party){
            if(!p.reserve(m.species)||p.partner!=null&&m.species==p.partner.claimed())continue;
            double value=(double)m.hp/m.build.stat(HP);
            var species=Roster.get(m.species);
            if(b.side(p).rocks)value-=Element.ROCK.percent(species)/400.;
            for(var q:field){
                if(weak(m.species,q.displayed()))value+=1.5;
                if(weak(q.displayed(),m.species))value-=1.5;
                if(m.build.stat(SPEED)>b.speed(q))value+=.25;
            }
            if(value>best){best=value;id=m.species;}
        }
        return id;
    }
    static List<Option> options(Battle b,Player p,Scout scout){
        if(!p.alive()||p.order!=null)return List.of();
        var out=new ArrayList<Option>();
        int reserve=reserve(p,b);
        int threats=0;
        for(var q:b.seats)if(q.team()!=p.team()&&q.alive()&&weak(q.displayed(),p.displayed()))threats++;
        boolean stuck=p.exhausted();
        for(int i=0;i<p.current().moves.size();i++){
            if(stuck?i!=0:!p.usable(i))continue;
            var m=stuck?Roster.STRUGGLE:p.current().moves.get(i);
            int replacement=Battle.pivot(m.id())||p.item()==HeldItem.EJECT_BUTTON?reserve:-1;
            for(var q:b.seats){
                // 伤害评分按打击对手计算，不能把打伤同伴也当成收益。
                if(m.category()!=Category.STATUS&&p.team()==q.team())continue;
                if(!q.alive()||!m.canTarget(p==q,p.team()==q.team())&&
                    !(m.id()==270&&p==q&&!b.hasPartner(p)))continue;
                double v=score(b,p,q,m,threats);
                if(m.area()){
                    for(var t:b.seats)if(t!=p&&t!=q&&t.alive()){
                        if(t.team()!=p.team())v+=.8*score(b,p,t,m,threats);
                        else if(m.includesPartner(b.format))v-=.72*hit(b,p,t,m);
                    }
                }
                out.add(new Option(new Player.Order(i,q.slot,replacement),v));
                if(m.area())break;
            }
        }
        if(!p.trapped&&reserve>=0){
            for(int id:p.reserves()){
                if(p.partner!=null&&p.partner.claimed()==id)continue;
                double v=(id==reserve?.08:-.25)+(threats>0?.47:-.18)-scout.consecutiveSwitches*.35;
                out.add(new Option(Player.Order.swap(id),v));
            }
        }
        out.sort(Comparator.comparingDouble(Option::score).reversed());
        return out;
    }
    static double hit(Battle b,Player p,Player q,Move m){
        if(m.category()==Category.STATUS)return 0;
        if(m.id()==252&&p.v.turns>0)return -1;
        double ratio=b.percent(p,q,m.type())*.01;
        if(ratio==0)return 0;
        boolean physical=m.category()==Category.PHYSICAL;
        int power=switch(m.id()){
            case 216->102;case 360->80;case 67,447->85;case 323,284->(int)(150*hp(p));
            case 333->76;case 512->p.item()==0||p.item()==556?110:55;
            default->m.power()<=0?60:m.power();
        };
        double raw=22.*power*p.stat(physical?ATTACK:SPECIAL)/q.stat(physical?DEFENSE:RESIST)/50+2;
        raw*=ratio*b.weather.effective().damage(m.type())*(p.has(m.type())?1.5:1);
        if(p.item()==270)raw*=1.3;
        if(p.item()==(physical?220:297))raw*=1.5;
        if(p.ability()==101&&power<=60)raw*=1.5;
        int acc=b.weather.effective().accuracy(m);
        double chance=acc==0?1:acc*.01;
        double damage=Math.min(1,raw*.925/q.maxHp());
        boolean fast=m.priority()>0||m.priority()==0&&(b.speed(p)>b.speed(q))==(b.trick==0);
        return chance*(Math.min(damage,hp(q))+(damage>=hp(q)?(fast?.85:.55):0));
    }
    private static double score(Battle b,Player p,Player q,Move m,int threats){
        var side=b.sides[1-p.team()];
        int id=m.id();
        double life=hp(p);
        if(m.category()!=Category.STATUS){
            double value=hit(b,p,q,m);
            if(id==252&&value>0)value+=.65;
            if(id==229&&(b.side(p).rocks||b.side(p).spikes>0||b.side(p).toxic>0))value+=.85;
            if(id==120||id==153)value-=life*.7;
            if(id==196&&value>0)value+=.14;
            if(Battle.pivot(id)&&value>0)value+=.13;
            return value;
        }
        return switch(id){
            case 446->side.rocks?-1:.82;
            case 191->side.spikes>=3?-1:.63;
            case 390->side.toxic>=2?-1:.47;
            case 14,349,483,347,74,417,339->Arrays.stream(p.stages).max().orElse(0)>=3?-.6:life*.76-.13*threats;
            case 433->{
                double slower=0;
                for(var t:b.seats)if(t.alive())slower+=(t.team()==p.team()?-1:1)*b.speed(t);
                yield (b.trick>0?-slower:slower)>0?.86:-.6;
            }
            case 366->b.side(p).wind>0?-1:.81;
            case 86,92,261,147,79,95,464->!q.current().status.isEmpty()||q.v.sub>0?-.9:id==147?.96:.5;
            case 182,197->p.v.guardChain>0?-.65:b.hasPartner(p)&&threats>0?.58:.08;
            case 105,135,355,303,235,234,236,208->life>.82?-.75:1.05-life;
            case 164->life<=.30||p.v.sub>0?-1:.38;
            case 240,241,258,201->b.weather.effective()==Weather.byMove(id)?-1:b.weather.effective()==Weather.CLEAR?.36:.8;
            case 476,266,270->b.hasPartner(p)?.48:-1;
            case 46,18->Arrays.stream(q.stages).sum()>1?.9:side.spikes>0||side.rocks?.44:.08;
            case 269->q.v.taunt>0?-.8:.36;
            case 73->q.v.seed>=0||q.has(Element.LEAF)?-.5:.5;
            case 150,100->-1;
            default->.21;
        };
    }
    static Option sample(List<Option> choices,Random rng,double temperature){
        if(choices.isEmpty())throw new IllegalStateException("无可选行动");
        double best=-Double.MAX_VALUE;Option winner=null;
        for(var c:choices){
            double value=c.score()-temperature*Math.log(-Math.log(Math.max(1e-12,rng.nextDouble())));
            if(value>best){best=value;winner=c;}
        }
        return winner;
    }
}
