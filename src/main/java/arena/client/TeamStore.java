package arena.client;

import arena.model.Loadout;
import arena.model.Forms;
import java.time.LocalDateTime;
import arena.model.Roster;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** 本机按昵称保存同行顺序、仓库配招和训练配置，不保存对局消耗。 */
final class TeamStore {
    final String name;
    static final int SLOTS=6;
    final int slot;
    private final Path original,platinum,v2,v2Forms,v21,file;
    private boolean preserve;
    Forms forms=new Forms();
    // 队伍和当前配置按全国编号索引。固定形态的其他个体仅存档，不占据第二个仓库位置。
    private final Map<Integer,Loadout> inactive=new TreeMap<>();
    private final Map<Integer,Loadout> sets=new TreeMap<>();
    private final List<Integer> order=new ArrayList<>();
    static final String CURRENT=".v2.2-forms.team";
    static Path directory(){
        return Path.of(System.getProperty("starisles.saves",
                Path.of(System.getProperty("user.home"),".starisles","teams").toString()));
    }
    TeamStore(String name){this(name,directory());}
    TeamStore(String name,Path base){this(name,base,0);}
    private TeamStore(String name,Path base,int slot){
        if(slot<0||slot>SLOTS)throw new IllegalArgumentException("队位不存在");
        this.name=name;
        this.slot=slot;
        // 昵称不允许 #，因此队位与主队不重名。沿用原有校验、导出和迁移流程。
        String owner=slot==0?name:name+"#"+slot;
        String key=HexFormat.of().formatHex(owner.getBytes(StandardCharsets.UTF_8));
        original=base.resolve(key+".team");
        platinum=base.resolve(key+".platinum.team");
        v2=base.resolve(key+".v2.team");
        v2Forms=base.resolve(key+".v2-557.team");
        v21=base.resolve(key+".v2.1-557.team");
        file=base.resolve(key+CURRENT);
    }
    TeamStore open(int number)throws IOException{
        var other=new TeamStore(name,file.getParent(),number);
        if(number!=0&&Files.notExists(other.file))return null;
        other.read();
        return other;
    }
    void saveAs(int number,boolean replace)throws IOException{
        if(number==0||size()==0)throw new IllegalArgumentException("请选择非空队伍和备用队位");
        var other=new TeamStore(name,file.getParent(),number);
        other.forms=Forms.decode(forms.encode());
        other.order.addAll(order);
        other.sets.putAll(sets);
        other.inactive.putAll(inactive);
        other.write(replace);
    }
    void removeSlot(int number)throws IOException{
        if(number==0||number==slot)throw new IllegalArgumentException("不能删除主队或使用中的队伍");
        Files.delete(new TeamStore(name,file.getParent(),number).file);
    }
    static TeamStore collected(String name,String party,String journal){
        var result=new TeamStore(name);
        result.forms=Forms.decode(journal);
        for(var build:Loadout.party(party)){
            result.apply(build,-1);
            result.toggle(build.species());
        }
        return result;
    }
    // 只在读取本机旧存档时跳过下架的成员。联机和其他未知配置仍严格校验。
    private static final Set<String> RETIRED=Set.of("ram","whale","deer","owl","otter","turtle");
    private static boolean retired(String token){
        int end=token.indexOf(':');
        return end>0&&RETIRED.contains(token.substring(0,end));
    }
    // v1.9.1 单独存白金编号。v1.10 将 PokéAPI 编号放在性别和亲密度之后。
    private static String importItem(String token){
        String[] fields=token.split(":",-1);
        if(fields.length!=5)return token;
        String[] parts=fields[4].split(",",-1);
        if(parts.length==1){
            int n=Integer.parseInt(parts[0]);
            if(n>=149&&n<=212)throw new IllegalArgumentException("旧道具版没有树果");
            return Loadout.parse(token.substring(0,token.lastIndexOf(':'))).equip(n).encode();
        }
        if(parts.length!=3)throw new IllegalArgumentException("旧版个人设定格式错误");
        int n=Integer.parseInt(parts[2]);
        if(n!=0){
            if((n<126||n>189)&&!Set.of(198,211,213,222,246,249,250,252,255,259,260,261,262).contains(n))
                throw new IllegalArgumentException("未知道具编号");
            parts[2]=Integer.toString(n+23);
        }
        fields[4]=String.join(",",parts);
        return String.join(":",fields);
    }
    void read()throws IOException{
        Path source=Files.exists(file)?file:Files.exists(v21)?v21:Files.exists(v2Forms)?v2Forms:
                Files.exists(v2)?v2:Files.exists(platinum)?platinum:original;
        if(Files.notExists(source))return;
        preserve=source.equals(file);
        try{
            List<String> lines=Files.readAllLines(source);
            if(lines.isEmpty())throw new IOException("队伍文件为空");
            boolean legacy=source.equals(original)||source.equals(platinum);
            String kept=String.join(";",Arrays.stream(lines.get(0).split(";",-1))
                    .filter(token->!retired(token)).map(t->legacy?importItem(t):t).toList());
            var party=Loadout.party(kept);
            var next=new TeamStore(name,file.getParent());
            if(source.equals(file)){
                if(lines.size()<2||!lines.get(1).startsWith("@forms "))throw new IOException("缺少形态记录");
                next.forms=Forms.decode(lines.get(1).substring(7));
            }
            // 同编号旧成员按原队伍顺序保留首位。旧版直接入队的形态不能充当触发记录。
            for(var build:party){
                int dex=dex(build.species());
                if(next.order.contains(dex))continue;
                next.order.add(dex);
                next.sets.put(dex,build);
            }
            for(int i=source.equals(file)?2:1;i<lines.size();i++){
                String token=lines.get(i);
                if(retired(token))continue;
                if(source.equals(file)&&token.startsWith("@keep ")){
                    var b=Loadout.parse(token.substring(6));
                    next.inactive.put(b.species(),b);
                    continue;
                }
                var build=Loadout.parse(legacy?importItem(token):token);
                int dex=dex(build.species());
                if(!next.order.contains(dex)&&(!next.sets.containsKey(dex)||!Roster.get(build.species()).isForm()))
                    next.sets.put(dex,build);
            }
            if(!next.order.contains(492))next.forms.land();
            var now=LocalDateTime.now();
            next.forms.landIfExpired(now);
            for(int d:List.of(585,586))if(next.inParty(d))next.forms.season(d,now);
            if(next.inParty(next.forms.fused()))throw new IllegalArgumentException("合体中的精灵重复入队");
            next.sets.replaceAll((dex,b)->{
                if(b.itemId()==Forms.ORB&&dex!=487)b=b.equip(0);
                if(dex==next.forms.fused())return b; // 组合中的另一只仍保留自己的配置
                return next.forms.validate(Forms.change(b,next.forms.species(dex,b.itemId())),now);
            });
            for(int dex:Forms.VARIABLE)if(!next.sets.containsKey(dex)&&next.forms.species(dex,0)!=Roster.byDex(dex))
                throw new IllegalArgumentException("缺少形态配置");
            forms=next.forms;
            sets.clear();sets.putAll(next.sets);
            inactive.clear();inactive.putAll(next.inactive);
            order.clear();order.addAll(next.order);
            preserve=false;
        }catch(IllegalArgumentException e){throw new IOException("队伍文件无效",e);}
    }
    void write()throws IOException{write(true);}
    private void write(boolean replace)throws IOException{
        Files.createDirectories(file.getParent());
        var lines=new ArrayList<String>();
        lines.add(encode());
        lines.add("@forms "+forms.encode());
        for(var build:sets.values())if(!order.contains(dex(build.species()))&&
                (Roster.get(build.species()).isForm()||!build.equals(Loadout.defaults(build.species()))))lines.add(build.encode());
        for(var b:inactive.values())lines.add("@keep "+b.encode());
        Path temp=Files.createTempFile(file.getParent(),"team-",".tmp");
        try{
            Files.write(temp,lines,StandardCharsets.UTF_8);
            if(preserve){
                Files.copy(file,file.resolveSibling(file.getFileName()+"."+System.currentTimeMillis()+".bak"));
                preserve=false;
            }
            if(!replace){Files.move(temp,file);return;}
            try{Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
    private static int dex(int id){return Roster.get(id).dex();}
    String encode(){return Loadout.encodeParty(order.stream().map(this::current).toList());}
    String command(){return "TEAM\t"+encode()+"\t"+forms.encode();}
    int size(){return order.size();}
    int at(int index){return current(order.get(index)).species();}
    int position(int id){return order.indexOf(dex(id));}
    boolean inParty(int dex){return order.contains(dex);}
    Loadout current(int dex){return sets.computeIfAbsent(dex,d->Loadout.defaults(Roster.byDex(d)));}
    int visible(int dex){
        var configured=sets.get(dex);
        return configured==null?Roster.byDex(dex):configured.species();
    }
    Loadout build(int id){return current(dex(id));}
    void toggle(int id){
        int dex=dex(id);
        if(id!=current(dex).species())throw new IllegalArgumentException("尚未触发该形态");
        if(order.remove(Integer.valueOf(dex))){
            if(dex==492){forms.land();syncForm(492);}
            return;
        }
        if(size()>=Roster.LIMIT)throw new IllegalArgumentException("队伍已满，请先移出一只精灵");
        if(forms.fused()==dex)throw new IllegalArgumentException("请先让酋雷姆分离");
        order.add(dex);
        if(dex==585||dex==586){forms.season(dex,LocalDateTime.now());syncForm(dex);}
    }
    void splice(int partner){
        if(!inParty(646))throw new IllegalArgumentException("请先让酋雷姆入队");
        int previous=forms.fused();
        if(partner==0){
            if(previous==0||size()>=Roster.LIMIT)throw new IllegalArgumentException("分离需要一个空位");
            forms.splice(0);
            order.add(previous);
        }else{
            if(!inParty(partner))throw new IllegalArgumentException("请让对应的龙也加入队伍");
            forms.splice(partner);
            order.remove(Integer.valueOf(partner));
        }
        syncForm(646);
    }
    void learnSword(){
        var b=current(647);
        if(!b.ids().contains(548))b=b.put(0,548);
        forms.grove(true);
        sets.put(647,Forms.change(b,forms.species(647,b.itemId())));
    }
    void apply(Loadout build,int position){
        int dex=dex(build.species());
        if(dex==647&&forms.visited(Forms.Visit.PLEDGE_GROVE)&&!build.ids().contains(548)){
            forms.grove(false);
            build=Forms.change(build,Roster.byDex(647));
        }
        var checked=forms.validate(Forms.equipped(build),LocalDateTime.now());
        if(position>=0&&position<size()&&order.remove(Integer.valueOf(dex)))order.add(position,dex);
        sets.put(dex,checked);
    }
    void syncForm(int dex){
        var before=current(dex);
        int id=forms.species(dex,before.itemId());
        if(id==before.species())return;
        var next=Forms.change(before,id);
        if(dex==201||dex==413||dex==422||dex==423||dex==550){
            inactive.put(before.species(),before);
            var individual=inactive.remove(id);
            next=individual==null?Loadout.defaults(id):individual;
        }else if(dex==479){
            // 脱离时还原被专属招式顶替的招式，其余三个槽位保留后续编辑。
            if(Roster.get(id).isForm())inactive.put(before.species(),before);
            else{
                var previous=inactive.remove(id);
                if(previous!=null){
                    int slot=before.ids().indexOf(Roster.get(before.species()).moves().get(0).id());
                    for(int move:previous.ids())if(slot>=0&&!before.ids().contains(move)){
                        if(!next.ids().contains(move))next=next.put(slot,move);
                        break;
                    }
                }
            }
        }
        sets.put(dex,next);
    }
}
