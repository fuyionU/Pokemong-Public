package arena.server;

import arena.model.*;
import arena.model.Roster.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static arena.model.Training.Stat.*;

/** 在物种和特性确定后独立优化招式、道具、性格、努力值。整个过程只接收我方报名表。 */
final class SetPlanner {
    private SetPlanner(){}
    static final String FEATURES="stab coverage accuracy priority fast bulk physical special boost " +
            "utility recovery pivot field guard spread scarf damageItem longevity sash tempo usage speedTier pressure firstStrike strongItem";
    static final int N=FEATURES.split(" ").length;
    private static class Learned {
        static final double[][] W=load();
        static double[][] load(){
            try(var in=new BufferedReader(new InputStreamReader(
                    SetPlanner.class.getResourceAsStream("/arena-sets.txt"),StandardCharsets.UTF_8))){
                if(!FEATURES.equals(in.readLine()))throw new IOException("个体模型字段不符");
                var weights=new double[2][];
                for(int i=0;i<2;i++){
                    weights[i]=Arrays.stream(in.readLine().split(" ")).mapToDouble(Double::parseDouble).toArray();
                    if(weights[i].length!=N||Arrays.stream(weights[i]).anyMatch(x->!Double.isFinite(x)))
                        throw new IOException("个体模型参数不完整");
                }
                return weights;
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
    private static double power(Move m){
        return switch(m.id()){
            case 360,67,447 -> 85;
            case 333 -> 76;
            case 216 -> 102;
            case 323,284 -> 131;
            case 512 -> 105;
            case 69,101 -> 65;
            case 120,153 -> 80;
            case 63,76,126,143,200,264,307,308,315,338,370,416,434,439 -> Math.min(110,m.power());
            default -> m.power();
        };
    }
    private static boolean protect(int id){return id==182||id==197;}
    private static boolean essential(int id){
        return switch(id){case 433,366,266,476,252,229,446,191,240,241,483,349,14,347,147,105,135,355,303,235,236,418,245->true;default->false;};
    }
    private static boolean strategic(int id){
        return essential(id)||protect(id)||switch(id){
            case 73,86,92,105,135,164,261,269,303,355,270,46,18,113,115,390,235,236,219 -> true;
            default->false;
        };
    }
    private static final Set<Integer> CONDITIONAL=Set.of(13,19,37,63,68,76,80,90,91,117,120,130,136,138,
            143,150,153,165,173,179,192,205,214,218,222,248,252,264,291,301,307,308,338,340,353,363,374,
            376,387,389,416,439,459,467,485,500,507,514,515,518,519,520,546,553,554);
    private record Ranked(int id,double rating){}
    private static List<Integer> moves(Format f,Loadout seed,Random r,boolean rain,boolean sun){
        int id=seed.species();
        var pet=Roster.get(id);
        var usage=TournamentUsage.of(f,id);
        var candidates=new ArrayList<Ranked>();
        var pool=Roster.pool(id);
        for(var move:pool.values()){
            int m=move.id();
            if(f.bannedMove(m)||!f.gen5Mechanics()&&m>467)continue;
            boolean original=seed.ids().contains(m),status=move.category()==Category.STATUS;
            double human=usage.frequency(m),score;
            if(status){
                if(!original&&!strategic(m)&&human<.15)continue;
                if(!f.vgc()&&(m==266||m==476||m==270||m==366))continue;
                if(!original&&(m==433||m==240||m==241||m==147))continue;
                if(m==14&&pet.attack()<pet.specialAttack()||m==347&&pet.attack()>pet.specialAttack())continue;
                score=original?1.20:.62;
                if(original&&essential(m))score+=.57;
                if(f.vgc()&&protect(m))score+=original?.45:.46;
                if(!f.vgc()&&(m==446||m==229||m==191))score+=.18;
            }else{
                boolean phys=move.category()==Category.PHYSICAL;
                double stat=(phys?pet.attack():pet.specialAttack())/(double)Math.max(pet.attack(),pet.specialAttack());
                if(!original&&(CONDITIONAL.contains(m)&&human<.15||power(move)<60&&move.priority()<=0&&human<.1))continue;
                if(m==252&&!f.vgc()&&!original)continue;
                double p=power(move)*(move.accuracy()==0?1:move.accuracy()*.01);
                score=Math.min(1.16,p*.011)*stat+(pet.has(move.type())?.44:0)+(original?.38:0);
                if(move.priority()>0)score+=.34;
                if(f.vgc()&&move.area())score+=.15;
                if(Battle.pivot(m))score+=.24;
                if(m==87&&rain||m==76&&sun)score+=.25;
                if(m==76&&!sun)score-=.8;
            }
            score+=Math.min(.77,human*1.28)+r.nextDouble()*.89;
            if(pet.art().equals("rotom-wash")&&m==56)score+=10;
            candidates.add(new Ranked(m,score));
        }
        candidates.sort(Comparator.comparingDouble(Ranked::rating).reversed());
        var selected=new LinkedHashSet<Integer>();
        var types=EnumSet.noneOf(Element.class);
        int support=0;
        int supportLimit=seed.moves().stream().filter(z->z.category()==Category.STATUS).count()>=3?3:2;
        for(var c:candidates){
            var m=pool.get(c.id);
            if(m.category()==Category.STATUS){
                if(support>=supportLimit||protect(m.id())&&selected.stream().anyMatch(SetPlanner::protect))continue;
                support++;
            }else if(m.type()!=null&&!types.add(m.type())&&m.priority()<=0&&!Battle.pivot(m.id()))continue;
            selected.add(m.id());
            if(selected.size()==seed.ids().size())break;
        }
        for(int m:seed.ids())if(selected.size()<seed.ids().size())selected.add(m);
        return List.copyOf(selected);
    }
    private static int item(Format f,Loadout seed,List<Move> moves,Set<Integer> taken,Random r,boolean slow){
        var pet=Roster.get(seed.species());
        int ability=seed.profile().ability(pet),physical=0,special=0;
        boolean trick=false,acrobatics=false,fling=false;
        for(var m:moves){
            if(m.category()==Category.PHYSICAL)physical++;
            if(m.category()==Category.SPECIAL)special++;
            if(m.id()==271)trick=true;
            if(m.id()==512)acrobatics=true;
            if(m.id()==374)fling=true;
        }
        var usage=TournamentUsage.of(f,seed.species());
        double best=-1e6;
        int result=seed.itemId();
        for(var held:HeldItem.ALL){
            int i=held.id();
            if(f.bannedItem(i)||taken.contains(i)||!held.matches(pet.dex()))continue;
            double value=switch(i){
                case 220 -> physical==4||trick&&physical>=2?.87:-10;
                case 297 -> special==4||trick&&special>=2?.87:-10;
                case 287 -> !slow&&(physical+special==4||trick)?.90:-10;
                case 234 -> f.vgc()?.39:.78;
                case 158 -> f.vgc()?.86:.43;
                case 157 -> .58;
                case 270 -> physical+special>=3?.88:.40;
                case 275 -> pet.defense()+pet.specialDefense()<208?.79:.27;
                case 268 -> physical+special>=3?.6:.18;
                case 281 -> pet.has(Element.POISON)?.85:-10;
                case 273 -> ability==62?1.2:-10;
                case 272 -> ability==90?1.6:-10;
                case 278 -> slow&&fling?1.12:-10;
                case 215 -> slow&&i==seed.itemId()?.94:-10;
                case 540 -> pet.defense()>110?.52:.1;
                case 541 -> Element.GROUND.percent(pet)>100&&!pet.levitates()?.8:-10;
                case 538 -> 1.32;
                default -> {
                    if(HeldItem.gem(i)&&moves.stream().anyMatch(m->m.category()!=Category.STATUS&&m.type()==held.boost()))
                        yield acrobatics&&i==556?2.5:.65;
                    if(i>=184&&i<=200&&held.type()!=null&&held.type().percent(pet)>100)yield .43;
                    yield i==seed.itemId()?.42:-10;
                }
            };
            if(value<0)continue;
            double score=value+(seed.itemId()==i?.17:0)+.36*usage.frequency(-i)+r.nextDouble()*.74;
            if(score>best){best=score;result=i;}
        }
        return result;
    }
    // Lv.50、31 IV 下首个有效档为 4，随后每 8 点一个档。分配给 3 或 5 项，合计 508。
    private static Training train(Species pet,List<Move> moves,boolean slow,Random r){
        int phys=0,spec=0;
        for(var m:moves){
            if(m.category()==Category.PHYSICAL)phys++;
            if(m.category()==Category.SPECIAL)spec++;
        }
        double bulk=(slow||phys+spec<3)?1.48:.66;
        double[] priority={bulk,.05+Math.sqrt(phys),bulk*.76,.05+Math.sqrt(spec),bulk*.76,
                slow?.01:pet.speed()>=89?1.62:.59};
        for(int j=0;j<6;j++)priority[j]*=.8+.44*r.nextDouble();
        int down=slow?5:phys==0?1:spec==0?3:priority[2]>priority[4]?4:2;
        var stats=new ArrayList<>(List.of(0,1,2,3,4,5));
        stats.remove(Integer.valueOf(down));
        stats.sort(Comparator.comparingDouble(i->-priority[i]));
        int up=stats.stream().filter(i->i!=0).findFirst().orElseThrow();
        int nature=Training.NATURES.stream().filter(n->n.up()!=null&&n.up().ordinal()==up&&n.down().ordinal()==down)
                .findFirst().orElseThrow().id();
        if(r.nextDouble()<.6){
            int[] spread=new int[6];
            spread[stats.get(0)]=spread[stats.get(1)]=252;
            spread[stats.get(2)]=4;
            return new Training(nature,Arrays.stream(spread).boxed().toList());
        }
        int width=priority[stats.get(4)]<.1?3:5;
        int[] ev=new int[6];
        for(int k=0;k<width;k++)ev[stats.get(k)]=4;
        int units=(508-4*width)/8;
        int investment=r.nextBoolean()?31:18+r.nextInt(14);
        ev[stats.get(0)]+=8*investment;units-=investment;
        for(int step=0;step<units;step++){
            int pick=-1;double best=-1;
            for(int k=0;k<width;k++){
                int j=stats.get(k);
                if(ev[j]>=252)continue;
                double merit=priority[j]*(.55+r.nextDouble()*.8);
                if(merit>best){best=merit;pick=j;}
            }
            ev[pick]+=8;
        }
        return new Training(nature,Arrays.stream(ev).boxed().toList());
    }
    private static Loadout propose(Format f,Loadout seed,List<Loadout> team,Random r){
        boolean rain=false,sun=false,room=false;
        var taken=new HashSet<Integer>();
        for(var m:team){
            if(m.species()!=seed.species()&&f.uniqueItems)taken.add(m.itemId());
            int ability=m.profile().ability(Roster.get(m.species()));
            rain|=ability==2||m.ids().contains(240);
            sun|=ability==70||m.ids().contains(241);
            room|=m.ids().contains(433);
        }
        var pet=Roster.get(seed.species());
        var ids=r.nextDouble()<.18?seed.ids():moves(f,seed,r,rain,sun);
        var moves=ids.stream().map(Roster.pool(seed.species())::get).toList();
        boolean slow=room&&pet.speed()<=100||ids.contains(360);
        var t=r.nextDouble()<.18?seed.training():train(pet,moves,slow,r);
        var b=new Loadout(seed.species(),ids,t,seed.profile()).equip(item(f,seed,moves,taken,r,slow));
        return f.problem(b).isEmpty()?b:seed;
    }
    static double[] features(Format f,Loadout b){
        double[] x=new double[N];
        var pet=Roster.get(b.species());
        var coverage=EnumSet.noneOf(Element.class);
        var usage=TournamentUsage.of(f,b.species());
        int item=b.itemId();
        for(var m:b.moves()){
            x[20]+=usage.frequency(m.id());
            if(m.category()!=Category.STATUS){
                double acc=m.accuracy()==0?1:m.accuracy()*.01;
                if(m.type()!=null)coverage.add(m.type());
                int category=m.category()==Category.PHYSICAL?6:7;
                double strength=power(m)*acc*b.stat(category==6?ATTACK:SPECIAL)/15000.;
                if(pet.has(m.type())){strength*=1.5;x[0]=Math.max(x[0],strength);}
                x[category]=Math.max(x[category],strength);
                x[2]+=1-acc;
                if(m.priority()>0)x[3]++;
                if(m.area())x[14]++;
            }
            int kind=HumanPolicy.kind(m.id());
            if(kind==HumanPolicy.SETUP)x[8]++;
            if(kind==HumanPolicy.SUPPORT)x[9]++;
            if(kind==HumanPolicy.RECOVER&&!protect(m.id()))x[10]++;
            if(kind==HumanPolicy.PIVOT)x[11]++;
            if(m.id()==446||m.id()==191||m.id()==229)x[12]++;
            if(protect(m.id()))x[13]++;
            if(m.id()==252||m.id()==86||m.id()==196||m.id()==433||m.id()==366)x[19]++;
        }
        x[1]=coverage.size();
        x[4]=b.stat(SPEED)/150.;
        x[5]=b.stat(HP)*(b.stat(DEFENSE)+b.stat(RESIST))/40000.;
        x[15]=item==287?1:0;
        x[16]=item==270||item==297||item==220||HeldItem.gem(item)?1:0;
        x[17]=item==158||item==234||item==281?1:0;
        x[18]=item==275?1:0;
        benchmark(f,b,x);
        return x;
    }
    private record Target(Species pet,int hp,int def,int spdef,int speed,int ability){}
    private static final Map<Format,List<Target>> TARGETS=new EnumMap<>(Format.class);
    static {
        for(var f:Format.values()){
            var foes=Tactics.forFormat(f).stream().flatMap(t->t.members().stream()).distinct().map(b->{
                var pet=Roster.get(b.species());
                return new Target(pet,b.stat(HP),b.stat(DEFENSE),b.stat(RESIST),
                        b.stat(SPEED)*(b.itemId()==287?3:2)/2,b.profile().ability(pet));
            }).toList();
            TARGETS.put(f,foes);
        }
    }
    // 与相同赛制的公开样本比较先手线、有效打击及先手击倒机会，不查询本次对手。
    private static void benchmark(Format f,Loadout b,double[] x){
        var pet=Roster.get(b.species());
        var attacks=b.moves();
        int spd=b.stat(SPEED)*(b.itemId()==287?3:2)/2,atk=b.stat(ATTACK),spa=b.stat(SPECIAL);
        int item=b.itemId(),ability=b.profile().ability(pet);
        var field=TARGETS.get(f);
        for(var foe:field){
            double fast=spd==foe.speed?.5:spd>foe.speed?1:0;
            x[21]+=fast;
            double best=0,first=0;
            for(var m:attacks){
                if(m.category()==Category.STATUS||m.type()==null||m.id()==120||m.id()==153||m.id()==252)continue;
                if(m.type()==Element.GROUND&&foe.ability==26&&ability!=104)continue;
                if(m.type()==Element.FIRE&&foe.ability==18||m.type()==Element.WATER&&(foe.ability==11||foe.ability==87))continue;
                boolean phys=m.category()==Category.PHYSICAL;
                double power=power(m);
                if(ability==101&&power<=60)power*=1.5;
                if(item==270)power*=1.3;
                if(item==(phys?220:297)||HeldItem.gem(item)&&b.item().boost()==m.type())power*=1.5;
                double hit=(22*power*(phys?atk:spa)/(phys?foe.def:foe.spdef)/50+2)*.925/foe.hp;
                hit*=m.type().percent(foe.pet)/100.*(pet.has(m.type())?1.5:1);
                double chance=m.accuracy()>0?m.accuracy()*.01:1;
                best=Math.max(best,Math.min(1.05,hit)*chance);
                first=Math.max(first,(m.priority()>0?1:fast)*Math.min(1,hit)*chance);
            }
            x[22]+=best;x[23]+=first;
        }
        for(int i=21;i<=23;i++)x[i]*=4./field.size();
        x[24]=item==157||item==275||item==234||item==158||item==270||b.item().choice()?1:0;
    }
    static List<Loadout> plan(Format f,List<Loadout> draft,Random rng,boolean explore){
        var team=new ArrayList<>(draft);
        for(int i=0;i<team.size();i++){
            var seed=team.get(i);
            var best=seed;double score=Double.NEGATIVE_INFINITY;
            int attempts=explore?1:10;
            for(int n=0;n<attempts;n++){
                var b=!explore&&n==0?seed:propose(f,seed,team,rng);
                team.set(i,b);
                if(!f.check(team).isEmpty())continue;
                if(explore){best=b;break;}
                var x=features(f,b);
                double merit=PositionValue.dot(Learned.W[f.vgc()?1:0],x);
                merit+=.12*x[0]+.08*x[20]+.025*x[1]-.20*x[2]+.13*rng.nextDouble();
                merit+=.36*x[22]+.25*x[23]+.19*x[5]+.08*x[3];
                if(b.stat(SPEED)<seed.stat(SPEED)&&seed.training().ev(SPEED)==252&&b.itemId()!=287)merit-=.28;
                if(b.itemId()==275||b.itemId()==158)merit+=.12;
                if(b.itemId()==234||b.itemId()==281)merit+=.08;
                if(b.item().choice()&&!b.ids().contains(271))merit-=.10;
                for(int move:seed.ids())if(essential(move)&&!b.ids().contains(move))merit-=.35;
                if(f.vgc()&&x[13]>0)merit+=.1;
                if(f.vgc()&&x[14]>0)merit+=.15;
                if(x[0]==0&&x[9]<2)merit-=.35;
                if(merit>score){best=b;score=merit;}
            }
            team.set(i,best);
        }
        return List.copyOf(team);
    }
}
