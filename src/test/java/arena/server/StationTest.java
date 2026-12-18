package arena.server;

import arena.model.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static arena.server.TcpTest.require;
import static java.util.concurrent.TimeUnit.SECONDS;

public final class StationTest {
    private static void issue(Station s,Station.Guest g,String command){
        s.command(g,command.split(" ",-1));
    }
    private static void reject(Runnable r){
        try{r.run();throw new AssertionError("指令应被拒绝");}catch(IllegalArgumentException expected){}
    }
    private static void platform(Station s,Station.Guest g){
        issue(s,g,"POS 0 9.646 -21.24 0");
    }
    private static void desk(Station s,Station.Guest g){
        issue(s,g,"ARRIVE");
        reject(()->issue(s,g,"READY 1"));
        reject(()->issue(s,g,"POS 17 .05 10 0"));
        reject(()->issue(s,g,"POS NaN .05 0 0"));
        issue(s,g,"POS 0 .05 1.3 0");
    }
    private static void soloTraining(){
        for(var f:List.of(Format.FREE,Format.DPP,Format.BW_OU,Format.VGC13)){
            var time=new AtomicLong(100);
            var station=new Station("12345",time::get);
            var views=new ArrayList<State>();
            var p=station.join("hilbert",s->{if(s.startsWith("STATE"))views.add(State.decode(s));});
            platform(station,p);issue(station,p,"BOARD");
            time.addAndGet(SECONDS.toNanos(10));desk(station,p);
            if(f!=Format.FREE)issue(station,p,"FORMAT "+f);
            var party=ExampleTeams.forSeat(f==Format.FREE?Format.PLATINUM:f,0);
            issue(station,p,"TEAM "+Loadout.encodeParty(party));
            issue(station,p,"READY 1");
            var view=views.get(views.size()-1);
            if(f.select()){
                require(view.phase()==State.Phase.SELECT&&view.at(1).party().size()==6);
                require(!view.self().locked()&&view.at(1).locked());
                require(views.stream().filter(s->s.phase()==State.Phase.SELECT).allMatch(s->s.at(1).locked()));
                if(f==Format.BW_OU)require(view.at(1).party().stream().noneMatch(m->m.pet().dex()==612));
                issue(station,p,"SELECT 1 "+(f.pick==4?"0,1,2,3":"0,1,2,3,4,5"));
                // 不需要等下一次 station.tick，玩家确认后就能开战。
            }
            view=views.get(views.size()-1);
            require(view.phase()==State.Phase.BATTLE&&view.round()==1);
            if(f==Format.FREE)require(view.at(1).remaining()==3&&view.at(1).pet().dex()!=59);
            for(int i=0;i<(f.vgc()?2:1);i++){
                var actor=views.get(views.size()-1).self();
                int target=actor.current().moves().get(0).ally()?actor.seat():1;
                issue(station,p,(f==Format.FREE?"":"PLAY 1 "+actor.seat()+" ")+"ACT 1 0 "+target);
            }
            for(int i=0;i<2;i++)station.tick(time.addAndGet(SECONDS.toNanos(1)));
            require(views.stream().anyMatch(v->v.round()>1||v.phase()==State.Phase.REPLACE));
        }
        System.out.println("PASS 单人专列自由、白金、黑白单打及双控的电脑构筑、选出与首回合");
    }
    private static void timing(){
        var time=new AtomicLong(100);
        var s=new Station("12345",time::get);
        var a=s.join("hilda",msg->{});
        var snapshots=new ArrayList<State>();
        var b=s.join("cheren",msg->{if(msg.startsWith("STATE"))snapshots.add(State.decode(msg));});
        var c=s.join("bianca",msg->{});
        var d=s.join("hilbert",msg->{});
        reject(()->issue(s,a,"BOARD"));
        for(var g:List.of(a,b,c,d))platform(s,g);
        issue(s,a,"BOARD");
        reject(()->issue(s,a,"BOARD"));
        time.addAndGet(SECONDS.toNanos(4));
        issue(s,b,"BOARD");
        time.addAndGet(SECONDS.toNanos(1));
        issue(s,c,"BOARD");
        time.addAndGet(SECONDS.toNanos(60));
        s.tick(time.get());
        require(a.queueIndex==-1&&b.player==null);
        reject(()->issue(s,b,"DEPART"));
        reject(()->issue(s,d,"DEPART"));
        reject(()->issue(s,a,"ARRIVE"));
        issue(s,a,"DEPART");
        reject(()->issue(s,d,"BOARD"));
        require(d.player==null&&a.player.slot==0&&b.player.slot==1&&c.player.slot==2);
        reject(()->issue(s,b,"ARRIVE"));
        time.addAndGet(SECONDS.toNanos(9));
        for(var g:List.of(a,b,c))desk(s,g);
        reject(()->issue(s,b,"FORMAT PARTNERS"));
        reject(()->issue(s,a,"FORMAT VGC"));
        issue(s,a,"FORMAT PARTNERS");
        String computer=snapshots.get(snapshots.size()-1).at(3).name();
        issue(s,a,"PAIR "+computer);
        require(c.player.slot==3&&snapshots.get(snapshots.size()-1).at(2).name().equals(computer));
        for(var g:List.of(a,b,c)){
            issue(s,g,"TEAM "+Loadout.encodeParty(ExampleTeams.forSeat(Format.PARTNERS,g.player.slot)));
            issue(s,g,"READY 1");
        }
        reject(()->issue(s,b,"PAIR RANDOM"));
        issue(s,a,"SELECT 1 0,1");
        issue(s,b,"SELECT 1 0,1");
        issue(s,c,"SELECT 1 0,1");
        s.tick(time.get());
        require(a.player.count()==2&&b.player.count()==2&&c.player.count()==2);
        time.addAndGet(SECONDS.toNanos(12));
        issue(s,d,"BOARD");
        time.addAndGet(SECONDS.toNanos(10));
        s.tick(time.get());
        desk(s,d);
        require(d.player.slot==0&&d.trip!=a.trip);
        reject(()->issue(s,d,"PAIR RANDOM"));
        issue(s,d,"TEAM magikarp:150,33,175,340");
        issue(s,d,"READY 1");
        issue(s,d,"ACT 1 0 0");
        s.tick(time.addAndGet(SECONDS.toNanos(1)));
        issue(s,d,"RETURN");
        require(d.player==null&&d.atPlatform()&&a.player.count()==2);
        reject(()->issue(s,b,"SURRENDER 1 0 SOLO"));
        issue(s,a,"SURRENDER 1 0 SOLO"); // 分队后仅 A 队由电脑补位
        State result=snapshots.get(snapshots.size()-1);
        require(result.phase()==State.Phase.END&&result.winner()==1&&result.contest().winsB()==1);
        System.out.println("PASS 专列长时等候、房主直接出发、拒绝抢发、位置与权限、三人搭档及独立下一班");
    }
    private static void boardingOrder(){
        var time=new AtomicLong(0);
        var s=new Station("12345",time::get);
        var maps=new ArrayList<String>();
        var a=s.join("hilda",maps::add);
        var b=s.join("cheren",msg->{});
        var c=s.join("bianca",msg->{});
        var d=s.join("hilbert",msg->{});
        for(String pos:List.of("0 9.646 -19.10","1.8 9.646 -21.30","0 9.646 -21.80","0 8.646 -18.50","4.71 8.046 -17","1 8.046 -17.7","0 8.046 -15.9")){
            issue(s,a,"POS "+pos+" 0");
            reject(()->issue(s,a,"BOARD"));
        }
        issue(s,a,"POS -4.6 9.646 -21.55 0");
        issue(s,b,"POS .7 8.646 -19.10 0");
        issue(s,c,"POS 1.6 9.646 -21.55 0");
        issue(s,d,"POS -1.6 9.646 -21.55 0");
        for(var g:List.of(a,b,d))issue(s,g,"BOARD");
        require(a.queueIndex<0);
        time.addAndGet(SECONDS.toNanos(2));
        issue(s,c,"BOARD");
        require(Station.TRAIN_CAPACITY==4&&a.player!=null&&a.player.slot==0);
        require(c.queueIndex==0&&d.queueIndex==1&&b.queueIndex==2&&a.queueIndex==3);
        require(maps.get(maps.size()-1).endsWith(",0,2000,1,0"));
        s.leave(c);
        var replacement=s.join("bianca",msg->{});
        platform(s,replacement);
        reject(()->issue(s,replacement,"BOARD"));
        require(replacement.trip==null);
        require(d.queueIndex==1&&a.queueIndex==3);
        time.addAndGet(SECONDS.toNanos(8));
        reject(()->issue(s,a,"ARRIVE"));
        System.out.println("PASS 站台两翼和台阶、拒绝错误高度、满四人发车、同距按编号、掉线不得插队");
    }
    private static void waiting(){
        var time=new AtomicLong(0);
        var s=new Station("12345",time::get);
        var maps=new ArrayList<String>();
        var a=s.join("hilda",maps::add);
        var b=s.join("cheren",msg->{});
        var c=s.join("bianca",msg->{});
        issue(s,b,"POS -4.7 8.046 -16 0");
        issue(s,c,"POS 0 8.246 -18.40 0");
        issue(s,c,"BOARD");
        require(maps.get(maps.size()-1).endsWith(",-1,-1,1"));
        issue(s,c,"UNBOARD");
        require(c.trip==null&&maps.get(maps.size()-1).startsWith("MAP1\t12345\t0\t-1\t0\t"));
        issue(s,b,"BOARD");
        issue(s,c,"BOARD");
        issue(s,b,"UNBOARD");
        require(maps.get(maps.size()-1).endsWith(",-1,-1,1"));
        issue(s,b,"BOARD");
        var d=s.join("hilbert",msg->{});
        s.leave(c);
        require(maps.get(maps.size()-1).split("\t")[6].endsWith(",-1,-1,1"));
        s.leave(a);
        require(b.player==null);
        s.leave(d);
        require(b.queueIndex==0&&b.player.slot==0);
        issue(s,b,"UNBOARD");
        require(b.queueIndex==0);
        System.out.println("PASS 桥面和下级台阶、取消准备、转交房主、中途加入与离线后人齐发车");
    }
    private static void drop(){
        var time=new AtomicLong(0);
        var s=new Station("12345",time::get);
        var a=s.join("hilda",msg->{});
        var b=s.join("hilda",msg->{});
        for(var g:List.of(a,b)){platform(s,g);issue(s,g,"BOARD");}
        time.addAndGet(SECONDS.toNanos(12));
        for(var g:List.of(a,b)){
            desk(s,g);
            issue(s,g,"TEAM magikarp:150,33,175,340");
        }
        issue(s,b,"READY 1");
        s.leave(a);
        require(!b.player.ready&&b.player.slot==0&&b.player.count()==1);
        issue(s,b,"FORMAT FREE");
        issue(s,b,"READY 1");
        issue(s,b,"ACT 1 0 0");
        require(s.join("hilbert",msg->{}).id==0);
        System.out.println("PASS 同角色入场、房主断线、补位与重新开战");
    }
    private static void pairing(){
        var time=new AtomicLong(0);
        var s=new Station("12345",time::get);
        var states=new ArrayList<State>();
        var guests=new ArrayList<Station.Guest>();
        for(int i=0;i<4;i++)guests.add(s.join("hilda",msg->{
            if(msg.startsWith("STATE"))states.add(State.decode(msg));
        }));
        var host=guests.get(0);
        var guest=guests.get(1);
        for(var g:guests){platform(s,g);issue(s,g,"BOARD");}
        time.addAndGet(SECONDS.toNanos(10));
        reject(()->issue(s,host,"PAIR RANDOM"));
        for(var g:guests){
            issue(s,g,"ARRIVE");
            reject(()->issue(s,g,"PAIR RANDOM"));
            issue(s,g,"POS 0 .05 1.3 0");
            issue(s,g,"TEAM magikarp:150,33,175,340");
        }
        reject(()->issue(s,host,"PAIR"));
        reject(()->issue(s,host,"PAIR "+host.player.name));
        reject(()->issue(s,host,"PAIR 无效"));
        issue(s,guest,"PAIR "+host.player.name);
        require(host.player.slot==3&&guest.player.slot==1);
        reject(()->issue(s,host,"READY 1 "+guests.get(2).player.name));
        issue(s,host,"READY 1 "+guest.player.name);
        reject(()->issue(s,guest,"PAIR RANDOM"));
        reject(()->issue(s,guest,"PAIR "+guests.get(2).player.name));
        issue(s,host,"READY 0");
        for(int i=0;i<12;i++){
            states.clear();
            issue(s,guest,"PAIR RANDOM");
            require(states.size()==4&&guests.stream().map(g->g.player.slot).distinct().count()==4);
            for(var view:states){
                require(view.setup().host()==host.player.slot&&view.self().party().size()==1);
                for(var g:guests)require(view.at(g.player.slot).name().equals(g.player.name));
            }
        }
        issue(s,host,"FORMAT PARTNERS");
        reject(()->issue(s,guest,"FORMAT FREE"));
        s.leave(host);
        require(guest.player.slot==0&&states.get(states.size()-1).setup().host()==0);
        s.leave(guests.get(2));
        reject(()->issue(s,guest,"PAIR RANDOM"));
        System.out.println("PASS 接待处分队、重名搭档、换席保留房主、开始锁定、过期确认、随机同步与离场降为单打");
    }
    private static State until(TcpTest.Client c,State.Phase phase)throws IOException{
        for(int i=0;i<256;i++){
            var msg=c.read();
            if(msg.startsWith("ERROR"))throw new AssertionError(msg);
            if(msg.startsWith("STATE")){
                var s=State.decode(msg);
                if(s.phase()==phase)return s;
            }
        }
        throw new AssertionError("未进入 "+phase);
    }
    public static void main(String[] args)throws Exception{
        soloTraining();timing();boardingOrder();waiting();drop();pairing();
        try(var server=new ServerMain(InetAddress.getByName("127.0.0.1"),0)){
            new Thread(()->{try{server.serve();}catch(IOException e){throw new UncheckedIOException(e);}}).start();
            int port=server.port();
            try(var a=new TcpTest.Client(port);var b=new TcpTest.Client(port);var c=new TcpTest.Client(port);
                var d=new TcpTest.Client(port);var extra=new TcpTest.Client(port)){
                a.reject("STATION elesa NEW");
                a.send("STATION hilbert NEW");
                String code=a.read().split("\t")[1];
                var clients=List.of(a,b,c,d);
                for(int i=1;i<4;i++){
                    var client=clients.get(i);
                    client.send("STATION "+Trainer.PLAYERS.get(i).key+" "+code);
                    require(client.read().split("\t").length==6+i);
                }
                extra.reject("STATION hilbert "+code);
                extra.reject("JOIN 外部 "+code);
                a.reject("BOARD");
                for(var client:clients){
                    client.socket.setSoTimeout(9000);
                    client.send("POS 0 9.646 -21.24 0");
                    client.send("BOARD");
                    // Wait for this train assignment before admitting the next rider.
                    String marker=clients.indexOf(client)+","+Trainer.PLAYERS.get(clients.indexOf(client)).key+",1,1,";
                    if(client!=d)while(!client.read().contains(marker)){}
                }
                for(var client:clients){
                    var lobby=until(client,State.Phase.LOBBY);
                    require(lobby.size()==4&&lobby.me()==clients.indexOf(client));
                }
                Thread.sleep(9150);
                for(var client:clients){
                    client.send("ARRIVE");
                    client.send("POS 0 0.05 1.2 0");
                }
                b.send("PAIR 斗也_1");
                for(var client:clients){
                    State lobby;
                    do{lobby=until(client,State.Phase.LOBBY);}while(lobby.setup().host()!=3);
                    require(lobby.at(1).name().equals("斗子_2")&&lobby.at(3).name().equals("斗也_1"));
                    var trained=Loadout.parse("magikarp:150,33,175,340")
                            .train(Training.DEFAULT.withEv(Training.Stat.SPEED,4*(clients.indexOf(client)+1)));
                    client.send("TEAM "+trained.encode());
                    client.send("READY 1 "+lobby.at(lobby.me()^2).name());
                }
                for(var client:clients){
                    var battle=until(client,State.Phase.BATTLE);
                    int id=clients.indexOf(client);
                    require(battle.units().size()==4&&battle.self().trainer()==Trainer.PLAYERS.get(id));
                    require(battle.me()==new int[]{3,1,2,0}[id]);
                    require(battle.self().current().build().training().used()==4*(id+1));
                    client.send("ACT 1 0 "+battle.me());
                }
                for(var client:clients){
                    State s;
                    do{s=until(client,State.Phase.BATTLE);}while(s.round()==1);
                    require(s.round()==2);
                    client.send("RETURN");
                }
                System.out.println("PASS 四人大厅 TCP、第五人拒绝、同班到达、四端真实行动及回站");
            }
        }
    }
}
