package arena.server;

import arena.model.*;
import arena.model.Roster.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static arena.model.Training.Stat.*;

/** 赛前构筑。入口没有 Room、玩家名单或存档参数。以赛制内样本为个体池，比较不同的六人组合。 */
final class TeamBuilder {
    private TeamBuilder(){}
    static final String FEATURES="physical special bulk speed coverage weakStack resistance priority setup " +
            "hazard spin recovery guard spread support control rain sun trick pairing restricted";
    static final int N=FEATURES.split(" ").length;
    private static final Map<Format,List<Loadout>> POOL=new EnumMap<>(Format.class);
    static {
        for(var f:Format.values())POOL.put(f,Tactics.forFormat(f).stream().flatMap(t->t.members().stream()).distinct().toList());
    }
    private static class Learned {
        static final double[][] WEIGHTS=load();
        private static double[][] load(){
            try(var in=new BufferedReader(new InputStreamReader(
                    TeamBuilder.class.getResourceAsStream("/arena-builder.txt"),StandardCharsets.UTF_8))){
                if(!FEATURES.equals(in.readLine()))throw new IOException("构筑模型字段不匹配");
                double[][] weights=new double[2][];
                for(int i=0;i<2;i++){
                    weights[i]=Arrays.stream(in.readLine().split(" ")).mapToDouble(Double::parseDouble).toArray();
                    if(weights[i].length!=N||Arrays.stream(weights[i]).anyMatch(x->!Double.isFinite(x)))
                        throw new IOException("构筑模型参数不完整");
                }
                return weights;
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
    private static int ability(Loadout m){return m.profile().ability(Roster.get(m.species()));}
    private static boolean has(Loadout m,int id){return m.ids().contains(id);}
    private static double lead(Loadout m,Format f){
        if(f.vgc())return has(m,252)||has(m,433)||has(m,366)||has(m,476)||has(m,266)?.95:.0;
        return (has(m,446)||has(m,191)?.7:0)+(has(m,269)||has(m,369)||has(m,252)?.5:0);
    }
    private static double synergy(Loadout a,Loadout b){
        int other=ability(b);
        if((ability(a)==2||has(a,240))&&(other==33||other==87||other==44||has(b,87)))return 1;
        if((ability(a)==70||has(a,241))&&(other==34||has(b,76)||has(b,257)))return 1;
        if(has(a,433)&&(has(b,252)||has(b,476)||has(b,266)||b.stat(SPEED)<90))return 1;
        if(has(a,89)&&(Roster.get(b.species()).has(Element.FLY)||other==26))return .7;
        if(has(a,57)&&(other==87||other==11))return .8;
        if(has(a,366)&&(has(b,157)||has(b,323)||has(b,257)))return .6;
        return 0;
    }
    /** 取一个合法样本的部分核心或从空队开始，补位不沿用原队顺序。 */
    static List<Loadout> draft(Format f,Random rng){
        var pool=POOL.get(f);
        if(pool.isEmpty())return List.of();
        var books=Tactics.forFormat(f);
        var options=new ArrayList<>(pool);
        var team=new ArrayList<Loadout>();
        for(int tries=0;tries<10;tries++){
            team.clear();Collections.shuffle(options,rng);
            if(rng.nextBoolean())team.addAll(books.get(rng.nextInt(books.size())).members().subList(0,2));
            for(var candidate:options){
                team.add(candidate);
                if(!f.check(team).isEmpty())team.remove(team.size()-1);
                if(team.size()==f.register)break;
            }
            if(team.size()==f.register)break;
        }
        if(team.size()!=f.register){
            team.clear();
            team.addAll(books.get(rng.nextInt(books.size())).members());
        }
        double best=-1;
        int first=0,second=1;
        for(int i=0;i<team.size();i++)for(int j=i+1;j<team.size();j++){
            var a=team.get(i);var b=team.get(j);
            double v=lead(a,f)+lead(b,f)+rng.nextDouble()*.8;
            if(f.vgc())v+=synergy(a,b)+synergy(b,a);
            if(v>best){first=i;second=j;best=v;}
        }
        Collections.swap(team,0,first);Collections.swap(team,1,second);
        if(!f.vgc()&&lead(team.get(1),f)>lead(team.get(0),f))Collections.swap(team,0,1);
        return List.copyOf(team);
    }
    static double[] features(Format f,List<Loadout> team){
        double[] x=new double[N];
        var attacks=EnumSet.noneOf(Element.class);
        int rain=0,sun=0,room=0,wet=0,hot=0,slow=0;
        for(var m:team){
            int a=ability(m);
            boolean physical=false,special=false;
            for(var move:m.moves()){
                if(move.category()!=Category.STATUS){
                    if(move.type()!=null)attacks.add(move.type());
                    if(move.category()==Category.PHYSICAL)physical=true;else special=true;
                    if(move.priority()>0)x[7]++;
                    if(move.area())x[13]++;
                }
                switch(move.id()){
                    case 14,349,347,483,74,417->x[8]++;
                    case 191,390,446->x[9]++;
                    case 229->x[10]++;
                    case 105,135,303,355,235,236->x[11]++;
                    case 182,197->x[12]++;
                    case 252,266,476,270->x[14]++;
                    case 86,196,366,433->x[15]++;
                }
            }
            if(physical)x[0]+=m.stat(ATTACK)/150.;
            if(special)x[1]+=m.stat(SPECIAL)/150.;
            x[2]+=(double)m.stat(HP)*(m.stat(DEFENSE)+m.stat(RESIST))/40000;
            x[3]+=m.stat(SPEED)*(m.itemId()==287?1.5:1)/150.;
            if(a==2||has(m,240))rain++;
            if(a==70||has(m,241))sun++;
            if(a==33||a==44||a==87||has(m,87)||has(m,323))wet++;
            if(a==34||has(m,76)||has(m,257))hot++;
            if(has(m,433))room++;
            if(m.stat(SPEED)<95)slow++;
            if(f.restricted(m.species()))x[20]++;
            if(f.vgc())for(var n:team)if(n!=m)x[19]+=synergy(m,n)*.5;
        }
        for(var type:Element.values()){
            if(type==Element.MYSTERY)continue;
            if(attacks.stream().anyMatch(t->t.against(type)>100))x[4]+=.33;
            int weak=0,resist=0;
            for(var m:team){
                int e=type==Element.GROUND&&ability(m)==26?0:type.percent(Roster.get(m.species()));
                if(e>100)weak++;
                if(e<100)resist++;
            }
            x[5]+=Math.max(0,weak-2)*.5;
            if(resist>0)x[6]+=.33;
        }
        x[16]=rain>0?wet:0;x[17]=sun>0?hot:0;x[18]=room>0?slow:0;
        return x;
    }
    static List<Loadout> build(Format f,Random rng){
        var roster=roster(f,rng);
        return roster.isEmpty()?roster:SetPlanner.plan(f,roster,rng,false);
    }
    static List<Loadout> roster(Format f,Random rng){
        if(POOL.get(f).isEmpty())return List.of();
        double[] weights=Learned.WEIGHTS[f.vgc()?1:0];
        List<Loadout> best=null;
        double max=Double.NEGATIVE_INFINITY;
        for(int i=0;i<32;i++){
            var team=draft(f,rng);
            var x=features(f,team);
            double score=PositionValue.dot(weights,x);
            // 小样本胜率之外保留基本的队形要求。相近构筑之间允许随机探索。
            score+=.10*(x[4]+x[6])-.16*x[5]+.13*Math.min(3,x[16]+x[17]+x[18]);
            if(f.vgc())score+=.16*Math.min(4,x[19])+.16*Math.min(2,x[15]+x[14]);
            if(f==Format.VGC10)score-=Math.max(0,2-x[20])*1.5;
            if(!f.vgc()&&f.pick==6&&x[9]==0)score-=.35;
            score+=rng.nextDouble()*.55;
            if(score>max){best=team;max=score;}
        }
        return best;
    }
}
