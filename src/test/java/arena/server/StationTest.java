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
    private static void timing(){
        var time=new AtomicLong(100);
        var s=new Station("12345",time::get);
        var a=s.join("hilda",msg->{});
        var b=s.join("cheren",msg->{});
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
        time.incrementAndGet();
        reject(()->issue(s,d,"BOARD"));
        require(d.player==null&&a.player.slot==0&&b.player.slot==1&&c.player.slot==2);
        reject(()->issue(s,b,"ARRIVE"));
        time.addAndGet(SECONDS.toNanos(9));
        for(var g:List.of(a,b,c))desk(s,g);
        reject(()->issue(s,b,"FORMAT PARTNERS"));
        reject(()->issue(s,a,"FORMAT VGC"));
        issue(s,a,"FORMAT PARTNERS");
        for(var g:List.of(a,b,c)){
            issue(s,g,"TEAM "+Loadout.encodeParty(ExampleTeams.forSeat(Format.PARTNERS,g.player.slot)));
            issue(s,g,"READY 1");
        }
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
        issue(s,d,"TEAM magikarp:150,33,175,340");
        issue(s,d,"READY 1");
        issue(s,d,"ACT 1 0 0");
        s.tick(time.addAndGet(SECONDS.toNanos(1)));
        issue(s,d,"RETURN");
        require(d.player==null&&d.atPlatform()&&a.player.count()==2);
        System.out.println("PASS 专列首人起算、恰好五秒、逾时一纳秒、位置与权限、三人搭档及独立下一班");
    }
    private static void boardingOrder(){
        var time=new AtomicLong(0);
        var s=new Station("12345",time::get);
        var maps=new ArrayList<String>();
        var a=s.join("hilda",maps::add);
        var b=s.join("cheren",msg->{});
        var c=s.join("bianca",msg->{});
        var d=s.join("hilbert",msg->{});
        for(String pos:List.of("0 9.646 -19.10","1.8 9.646 -21.30","0 9.646 -21.80","0 8.246 -18.50")){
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
        require(c.queueIndex==0&&d.queueIndex==1&&b.queueIndex==2&&a.queueIndex==3);
        require(maps.get(maps.size()-1).endsWith(",0,2000,1"));
        s.leave(c);
        require(d.queueIndex==1&&a.queueIndex==3);
        time.addAndGet(SECONDS.toNanos(8));
        reject(()->issue(s,a,"ARRIVE"));
        System.out.println("PASS 站台两翼和台阶、拒绝错误高度、按门距排队、同距按编号、掉线不改队列");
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
        timing();boardingOrder();drop();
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
                    while(!client.read().contains(marker)){}
                }
                for(var client:clients){
                    var lobby=until(client,State.Phase.LOBBY);
                    require(lobby.size()==4&&lobby.me()==clients.indexOf(client));
                }
                Thread.sleep(4150);
                for(var client:clients){
                    client.send("ARRIVE");
                    client.send("POS 0 0.05 1.2 0");
                    var trained=Loadout.parse("magikarp:150,33,175,340")
                            .train(Training.DEFAULT.withEv(Training.Stat.SPEED,4*(clients.indexOf(client)+1)));
                    client.send("TEAM "+trained.encode());
                    client.send("READY 1");
                }
                for(var client:clients){
                    var battle=until(client,State.Phase.BATTLE);
                    require(battle.units().size()==4&&battle.self().trainer()==Trainer.PLAYERS.get(battle.me()));
                    require(battle.self().current().build().training().used()==4*(battle.me()+1));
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
