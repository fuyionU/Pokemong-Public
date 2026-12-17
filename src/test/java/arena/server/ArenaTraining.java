package arena.server;

import arena.model.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import static arena.model.Format.*;

/** 无界面的自我对战。训练和留出集按完整对局分开，不触碰玩家房间或存档。 */
public final class ArenaTraining {
    static final Format[] FORMATS={DPP,PLATINUM,BW1_OU,BW_OU,UXIE,GBU,VGC09,VGC10,VGC11,VGC12,VGC13,BW_DOU,VGC};
    record Game(Format format,String a,String b,int winner,int turns,List<double[]> positions,int[] observed){}
    private static Player make(List<Loadout> members,int side,Format f,Scout scout,Random random){
        var p=new Player("P"+side,s->{});
        p.slot=side;
        List<Integer> selected=f.select()?Strategy.select(f,members,scout,random):
                IntStream.range(0,f.pick).boxed().toList();
        for(int j:selected)p.party.add(new Player.Member(members.get(j)));
        p.active=0;
        return p;
    }
    static Game play(int index,long seed,PositionValue model,int searchSide){
        Format f=FORMATS[index%FORMATS.length];
        var options=Tactics.forFormat(f);
        Random random=new Random(seed);
        int a=random.nextInt(options.size()),b=(a+1+random.nextInt(options.size()-1))%options.size();
        var left=options.get(a);var right=options.get(b);
        return play(f,random,model,searchSide,List.of(left.members(),right.members()),left.key(),right.key());
    }
    static Game play(Format f,Random random,PositionValue model,int searchSide,List<List<Loadout>> teams,String left,String right){
        return play(f,random,model,searchSide,teams,left,right,null);
    }
    interface Observer {
        void turn(IntentFrame[] start,int[] resolved);
    }
    static Game play(Format f,Random random,PositionValue model,int searchSide,List<List<Loadout>> teams,String left,String right,Observer trace){
        var minds=new Scout[]{new Scout(),new Scout()};
        Random[] bots={new Random(random.nextLong()),new Random(random.nextLong())};
        Player[] seats=new Player[f.vgc()?4:2];
        for(int side=0;side<2;side++){
            var publicTeam=f.preview?teams.get(1-side).stream().map(Loadout::species).toList():List.<Integer>of();
            minds[side].start(f,publicTeam,1);
            seats[side]=make(teams.get(side),side,f,minds[side],bots[side]);
            if(f.vgc())seats[side+2]=seats[side].secondPosition();
        }
        var battle=new Battle(seats,random,new ArrayList<>());
        battle.format=f;battle.weather.start(Climate.Setup.DEFAULT);
        var samples=new ArrayList<double[]>();
        double[] temperature={.12+random.nextDouble()*.18,.12+random.nextDouble()*.18};
        int turns=0;
        while(turns<80&&!battle.eliminated(0)&&!battle.eliminated(1)&&battle.losingSide<0){
            battle.refresh();
            if(Arrays.stream(seats).anyMatch(Player::needsReplacement)){
                var entering=new ArrayList<Player>();
                for(var p:seats)if(p.needsReplacement()){
                    var view=Forecast.observe(battle,seats[p.team()],minds[p.team()],turns);
                    int reserve=Strategy.reserve(view.seats[p.slot],view);
                    if(reserve>=0)p.order=Player.Order.swap(reserve);
                }
                for(var p:seats)if(!p.alive()&&p.order!=null){
                    p.swap();p.order=null;battle.deploy(p);entering.add(p);
                }
                if(entering.isEmpty())throw new AssertionError("无法补位");
                battle.weather.entrants(entering);
                continue;
            }
            turns++;
            battle.events.clear();
            var before=Scout.capture(seats);
            IntentFrame[] start=null;
            if(trace!=null){
                start=new IntentFrame[seats.length];
                for(var p:seats)if(p.alive())start[p.slot]=IntentFrame.capture(battle,p.slot,minds[1-p.team()],turns);
            }
            for(int side=0;side<2;side++){
                var view=Forecast.observe(battle,seats[side],minds[side],turns);
                if(side==searchSide||searchSide>=2){
                    boolean neural=searchSide==side||searchSide==3+side;
                    var selected=Search.plan(view,side,minds[side],bots[side],model,searchSide==2?3:f.vgc()?8:16,neural);
                    for(int j=side;j<seats.length;j+=2)if(seats[j].alive()&&seats[j].order==null)seats[j].order=selected[j];
                }else{
                    for(int j=side;j<seats.length;j+=2){
                        var p=view.seats[j];
                        if(!p.alive()||p.order!=null)continue;
                        var choices=Strategy.options(view,p,minds[side]);
                        p.order=Strategy.sample(choices,bots[side],temperature[side]).order();
                        seats[j].order=p.order;
                    }
                }
            }
            for(var p:seats)p.lastDamage=0;
            battle.play(battle.active().toList(),turns);
            for(var p:seats)if(!p.alive())p.order=null;
            var after=Scout.capture(seats);
            for(int j=0;j<2;j++)minds[j].resolve(j,turns,before,after,battle.events);
            if(trace!=null)trace.turn(start,minds[0].history.played[0]);
            else if(!battle.eliminated(0)&&!battle.eliminated(1))samples.add(PositionValue.features(battle));
        }
        int winner=battle.losingSide>=0?1-battle.losingSide:
                battle.eliminated(0)==battle.eliminated(1)?2:battle.eliminated(0)?1:0;
        int[] observed=minds[0].observations;
        for(int k=0;k<observed.length;k++)observed[k]+=minds[1].observations[k];
        return new Game(f,left,right,winner,turns,samples,observed);
    }
    static double loss(List<Game> games,double[] weights){
        double total=0;int n=0;
        for(var g:games)for(var x:g.positions){
            double logit=PositionValue.dot(weights,x)*(g.winner==0?1:-1);
            total+=Math.log1p(Math.exp(-logit));n++;
        }
        return total/n;
    }
    static double[] fit(List<Game> games,boolean doubles){
        var pool=games.stream().filter(g->g.format.vgc()==doubles&&g.winner!=2).toList();
        int n=pool.size()*9/10;
        var train=pool.subList(0,n);var test=pool.subList(n,pool.size());
        double[] w=new double[PositionValue.N];
        // 逐批交叉熵梯度，轻量 L2 正则。每局完整分配到一个集合，留出集不参与拟合。
        for(int epoch=0;epoch<18;epoch++){
            for(int j=0;j<n;j+=32){
                double[] grad=new double[w.length];int count=0;
                for(var g:train.subList(j,Math.min(j+32,n)))for(var x:g.positions){
                    double error=(g.winner==0?1:0)-1/(1+Math.exp(-PositionValue.dot(w,x)));
                    for(int k=0;k<w.length;k++)grad[k]+=error*x[k];
                    count++;
                }
                if(count>0)for(int k=0;k<w.length;k++)w[k]+=.25/(1+epoch*.15)*(grad[k]/count-.002*w[k]);
            }
        }
        double[] base=new double[w.length];base[1]=1;
        System.out.printf(Locale.ROOT,"%s fit=%d held=%d positions=%d/%d held logloss HP=%.6f learned=%.6f%n",
                doubles?"doubles":"singles",train.size(),test.size(),train.stream().mapToInt(g->g.positions.size()).sum(),
                test.stream().mapToInt(g->g.positions.size()).sum(),loss(test,base),loss(test,w));
        return w;
    }
    static String prior(List<Game> games,boolean dual){
        var pool=games.stream().filter(g->g.format.vgc()==dual&&g.winner!=2).toList();
        long[] n=new long[5];
        for(var g:pool.subList(0,pool.size()*9/10))for(int k=0;k<5;k++)n[k]+=g.observed[k];
        System.out.println("observations="+Arrays.toString(n));
        return row(new double[]{(n[1]+1.)/(n[0]+2),(n[3]+1.)/(n[2]+2),(n[4]+1.)/(n[0]+n[2]+2)});
    }
    static String row(double[] weights){
        return Arrays.stream(weights).mapToObj(w->String.format(Locale.ROOT,"%.8f",w)).collect(Collectors.joining(" "));
    }
    public static void main(String[] args)throws Exception{
        int count=Integer.parseInt(args[0]);
        long seed=Long.parseLong(args[1]);
        long begin=System.nanoTime();
        var teacher=args.length>3?PositionValue.load(Files.newInputStream(Path.of(args[3]))):null;
        var games=IntStream.range(0,count).parallel().mapToObj(i->play(i,seed+1000003L*i,teacher,teacher==null?-1:2)).toList();
        var teams=new TreeSet<String>();
        for(var g:games){teams.add(g.a);teams.add(g.b);}
        System.out.printf("seed=%d games=%d draws/cap=%d turns=%d teams=%d seconds=%.2f%n",
                seed,count,games.stream().filter(g->g.winner==2).count(),games.stream().mapToInt(Game::turns).sum(),
                teams.size(),(System.nanoTime()-begin)*1e-9);
        for(var f:FORMATS)System.out.printf("%s %d%n",f,games.stream().filter(g->g.format==f).count());
        var rows=List.of(PositionValue.FEATURES,row(fit(games,false)),row(fit(games,true)),prior(games,false),prior(games,true));
        rows.forEach(System.out::println);
        Files.write(Path.of(args[2]),rows);
    }
}
