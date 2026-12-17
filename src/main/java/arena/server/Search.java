package arena.server;

import arena.model.*;
import java.util.*;
import static arena.server.Player.Order;
import static arena.server.Strategy.Option;

/** 双方同时选招。一个样本里的对手意图和随机种子固定，对所有候选行动一视同仁。 */
final class Search {
    private Search(){}
    private record Candidate(Order[] orders,double prior){}
    private record Response(Order[] orders,long seed){}
    private static List<Candidate> combinations(Battle b,int owner,Scout memory){
        int side=owner%2;
        var plans=new ArrayList<Candidate>();
        plans.add(new Candidate(new Order[b.seats.length],0));
        for(int i=side;i<b.seats.length;i+=2){
            var p=b.seats[i];
            if(!p.alive()||p.order!=null||p.partner==null&&i!=owner)continue;
            var choices=Strategy.options(b,p,memory);
            var next=new ArrayList<Candidate>();
            for(var c:plans)for(var o:choices){
                var a=o.order();
                Order mate=i>=2?c.orders[i-2]:null;
                if(p.partner!=null&&mate!=null&&claim(mate)>=0&&claim(mate)==claim(a)){
                    // 同一名后备不能被两席预订。第二个转场招仍可合法使用，按引擎规则结算。
                    if(a.switching())continue;
                    a=new Order(a.move(),a.target());
                }
                var pair=c.orders.clone();pair[i]=a;
                double prior=c.prior+o.score();
                if(mate!=null&&!mate.switching()&&!a.switching()){
                    var left=b.seats[i-2];
                    var one=move(left,mate);var two=move(p,a);
                    if(one.includesPartner(b.format)&&guard(two)||two.includesPartner(b.format)&&guard(one))prior+=.9;
                    if(cover(one,two)||cover(two,one))prior+=.8;
                    if(one.id()==two.id()&&one.category()==Roster.Category.STATUS&&
                            (a.target()==mate.target()||one.id()==433))prior-=1;
                }
                next.add(new Candidate(pair,prior));
            }
            plans=next;
        }
        plans.sort(Comparator.comparingDouble(Candidate::prior).reversed());
        // 双打保留最佳组合，同时给各场位的冷门招式和换人至少一次评估机会。
        if(plans.size()<=20)return plans;
        var selected=new ArrayList<Candidate>();
        var seen=new HashSet<String>();
        for(var c:plans){
            boolean fresh=false;
            for(int i=side;i<c.orders.length;i+=2){
                var o=c.orders[i];if(o!=null)fresh|=seen.add(i+"/"+o.move()+"/"+o.target());
            }
            if(fresh||selected.size()<12)selected.add(c);
        }
        return selected;
    }
    private static int claim(Order a){return a.switching()?a.target():a.reserve();}
    private static Roster.Move move(Player p,Order o){
        return p.exhausted()?Roster.STRUGGLE:p.current().moves.get(o.move());
    }
    private static boolean guard(Roster.Move m){return m.id()==182||m.id()==197;}
    private static boolean cover(Roster.Move a,Roster.Move b){
        return (a.id()==252||a.id()==266||a.id()==476)&&(b.id()==433||b.id()==366||b.id()==164);
    }
    private static Order predict(Battle b,Player p,Scout memory,Random rng,PositionValue.Prior prior,
                                 IntentNetwork.Prediction prediction){
        if(prediction!=null||b.seats.length==2)return byIntent(b,p,memory,rng,prediction);
        var attacks=new ArrayList<Option>();var switches=new ArrayList<Option>();var guards=new ArrayList<Option>();
        for(var o:Strategy.options(b,p,memory)){
            if(o.order().switching())switches.add(o);
            else if(guard(move(p,o.order())))guards.add(o);
            else attacks.add(o);
        }
        boolean danger=false;
        for(var q:b.seats)if(q.alive()&&q.team()!=p.team()&&Strategy.weak(q.displayed(),p.displayed()))danger=true;
        if(!switches.isEmpty()&&(rng.nextDouble()<memory.swapChance(danger,danger?prior.threatened():prior.normal())||(attacks.isEmpty()&&guards.isEmpty())))
            return Strategy.sample(switches,rng,.15).order();
        if(!guards.isEmpty()&&(attacks.isEmpty()||rng.nextDouble()<memory.protectChance(prior.guard())*(danger?1.5:.65)))
            return guards.get(0).order();
        return Strategy.sample(attacks,rng,.19).order();
    }
    // 真人模型预测意图。按当前推测的可用行动重新分配概率，同类中再比较招式收益。
    private static Order byIntent(Battle b,Player p,Scout memory,Random rng,IntentNetwork.Prediction prediction){
        double[] probabilities;
        if(prediction==null)probabilities=HumanPolicy.predict(b,p,memory);
        else{
            boolean danger=false;
            for(var q:b.seats)if(q.team()!=p.team()&&q.alive()&&Strategy.weak(q.displayed(),p.displayed()))danger=true;
            probabilities=memory.personalize(danger,prediction.intent());
        }
        var groups=new ArrayList<List<Option>>();
        for(int i=0;i<HumanPolicy.K;i++)groups.add(new ArrayList<>());
        var usage=TournamentUsage.of(b.format,p.displayed());
        for(var o:Strategy.options(b,p,memory)){
            int id=o.order().switching()?0:move(p,o.order()).id();
            var group=groups.get(HumanPolicy.kind(id));
            // 只在推测的合法招式间使用第二个输出。对面没亮过的招式仍可能猜错。
            double tendency=prediction==null||id==0?0:.085*Math.log1p(80*prediction.moves()[id]);
            group.add(new Option(o.order(),o.score()+.14*usage.frequency(id)+tendency));
        }
        double total=0;
        for(int k=0;k<groups.size();k++){
            var group=groups.get(k);
            if(group.isEmpty()){probabilities[k]=0;continue;}
            if(group.get(0).score()<0&&k!=HumanPolicy.SWITCH)probabilities[k]*=.08;
            total+=probabilities[k];
        }
        double pick=rng.nextDouble()*total;
        for(int k=0;k<groups.size();k++){
            pick-=probabilities[k];
            if(pick<0)return Strategy.sample(groups.get(k),rng,.18).order();
        }
        return Strategy.options(b,p,memory).get(0).order();
    }
    private static Response reply(Battle view,int owner,Scout memory,Random rng,PositionValue.Prior prior,
                                  IntentNetwork.Prediction[] predictions){
        int side=owner%2;
        var b=Forecast.fork(view,rng.nextLong());
        var orders=new Order[b.seats.length];
        for(var p:b.seats)if(p.alive()&&p.order==null){
            if(p.team()!=side)p.order=orders[p.slot]=predict(b,p,memory,rng,prior,predictions[p.slot]);
            else if(p.partner==null&&p.slot!=owner)
                p.order=orders[p.slot]=Strategy.sample(Strategy.options(b,p,memory),rng,.22).order();
        }
        return new Response(orders,rng.nextLong());
    }
    private static double simulate(Battle view,int side,Candidate c,Response r,Scout memory,PositionValue value){
        var b=Forecast.fork(view,r.seed);
        for(var p:b.seats)if(p.alive()&&p.order==null){
            p.order=c.orders[p.slot]!=null?c.orders[p.slot]:r.orders[p.slot];
        }
        b.play(b.active().toList(),b.round);
        if(b.losingSide>=0)return b.losingSide==side?-16:16;
        double first=value.evaluate(b,side);
        if(b.eliminated(0)||b.eliminated(1)||b.active().count()<b.seats.length)return first;
        // 再算一回合，给强化、换入、空间和保护后的反击计入后续收益。
        b.refresh();
        for(var p:b.seats){
            p.lastDamage=0;
            if(p.order==null)p.order=Strategy.options(b,p,memory).get(0).order();
        }
        b.play(b.active().toList(),b.round+1);
        if(b.losingSide>=0)return b.losingSide==side?-12:12;
        return first*.58+value.evaluate(b,side)*.42;
    }
    static Order[] plan(Battle view,int ownerSlot,Scout memory,Random rng,PositionValue model){
        return plan(view,ownerSlot,memory,rng,model,view.seats.length==2?16:8,true);
    }
    // 旧预测器仅用于生成独立的训练对局和复现对照。
    static Order[] plan(Battle view,int ownerSlot,Scout memory,Random rng,PositionValue model,int n,boolean neural){
        int side=ownerSlot%2;
        var plans=combinations(view,ownerSlot,memory);
        if(plans.isEmpty())throw new IllegalStateException("没有可用的行动组合");
        if(plans.size()==1)return plans.get(0).orders;

        var predictions=new IntentNetwork.Prediction[view.seats.length];
        if(neural)for(var foe:view.seats)if(foe.alive()&&foe.team()!=side)
            predictions[foe.slot]=IntentNetwork.predict(IntentFrame.capture(view,foe.slot,memory,view.round));
        var responses=new Response[n];
        for(int j=0;j<n;j++)responses[j]=reply(view,ownerSlot,memory,rng,model.prior(view.seats.length>2),predictions);
        Candidate pick=null;
        double best=Double.NEGATIVE_INFINITY;
        for(var c:plans){
            double sum=0,low=Double.POSITIVE_INFINITY;
            for(var r:responses){
                double score=simulate(view,side,c,r,memory,model);
                low=Math.min(low,score);sum+=score;
            }
            double utility=.90*sum/n+.10*low+.22*c.prior;
            for(int i=side;i<c.orders.length;i+=2){
                var o=c.orders[i];
                if(o!=null&&o.switching())utility-=.08+.35*memory.consecutiveSwitches;
            }
            // 差距很小时混合行动，明显亏损的行动不会被随机噪声抬到第一位。
            utility+=.12*rng.nextDouble();
            if(utility>best){best=utility;pick=c;}
        }
        return pick.orders;
    }
}
