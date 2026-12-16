package arena.server;

import arena.model.State;
import arena.model.Loadout;
import arena.model.Roster;
import arena.model.Training;
import java.io.*;
import java.net.*;
import java.util.function.Predicate;
import static arena.model.State.Phase.*;

/** 不依赖 Swing 的套接字集成测试。仅绑定本机临时端口。 */
public class TcpTest {
    static final class Client implements AutoCloseable {
        final Socket socket;
        final DataInputStream in;
        final DataOutputStream out;
        Client(int port)throws IOException{
            socket=new Socket("127.0.0.1",port);
            socket.setSoTimeout(4000);in=new DataInputStream(socket.getInputStream());
            out=new DataOutputStream(socket.getOutputStream());
        }
        void send(String str)throws IOException{out.writeUTF(str.replace(' ','\t'));out.flush();}
        String read()throws IOException{
            String msg;
            while((msg=in.readUTF()).equals("PING"))send("PONG");
            return msg;
        }
        State latest;
        State until(Predicate<State> done)throws IOException{
            while(true){
                String msg=read();
                if(msg.startsWith("STATE"))latest=State.decode(msg);
                else throw new AssertionError(msg);
                if(done.test(latest))return latest;
            }
        }
        void reject(String command)throws IOException{
            send(command);while(!read().startsWith("ERROR\t")){}
        }
        public void close()throws IOException{socket.close();}
    }
    static void require(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        try(ServerMain s=new ServerMain(InetAddress.getByName("127.0.0.1"),0)){
            new Thread(()->{try{s.serve();}catch(IOException e){throw new UncheckedIOException(e);}}).start();
            int port=s.port();
            HiddenAbilityTest.network(port);
            OrdinaryAbilityTest.network(port);
            UnovaTest.network(port,2);UnovaTest.network(port,4);
            try(Client a=new Client(port);Client b=new Client(port);Client c=new Client(port);Client d=new Client(port)){
                a.reject("CREATE A 3");
                a.send("CREATE 小林 2");State start=a.until(v->true);String code=start.code();
                b.reject("JOIN 小林 "+code);
                b.send("JOIN 小周 "+code);
                b.until(v->v.units().size()==2);
                c.reject("JOIN 小刘 "+code);
                c.send("CREATE 小林 4");
                State second=c.until(v->true);
                require(!second.code().equals(code));
                require(start.phase()==LOBBY && b.latest.phase()==LOBBY && second.phase()==LOBBY);
                c.send("TRAINER cheren");c.send("SEAT 2");c.until(v->v.me()==2&&v.setup().host()==2&&v.self().trainer()==arena.model.Trainer.CHEREN);
                d.send("JOIN 小陈 "+second.code());d.until(v->v.me()==0);
                a.reject("TRAINER skyla");
                a.send("TRAINER hilda");b.send("TRAINER bianca");
                a.until(v->v.self().trainer()==arena.model.Trainer.HILDA);
                b.until(v->v.at(0).trainer()==arena.model.Trainer.HILDA&&v.self().trainer()==arena.model.Trainer.BIANCA);
                a.reject("READY 1");a.send("TEAM magikarp:150,33,175,340");b.send("TEAM smeargle:82,98,406,349");
                a.send("READY 1");a.reject("TRAINER hilbert");b.send("READY 1");
                int scene=a.until(v->v.phase()==BATTLE).backgroundId();
                require(start.backgroundId()==0 && scene==b.until(v->v.phase()==BATTLE).backgroundId());
                require(a.latest.at(1).trainer()==arena.model.Trainer.BIANCA&&b.latest.at(0).trainer()==arena.model.Trainer.HILDA);
                System.out.println("PASS TCP 昵称与角色独立、准备后锁定、禁止使用 NPC 身份");
                require(a.latest.matchups().get(0).seat()==1&&b.latest.matchups().get(0).seat()==0);
                require(a.latest.matchups().get(0).moves().get(0)==State.Effectiveness.NONE
                        &&b.latest.matchups().get(0).moves().get(0)==State.Effectiveness.NORMAL);
                System.out.println("PASS TCP 各端按自己的招式与对手接收效果预览");
                a.reject("ACT 1 0 1");a.send("ACT 1 0 0");
                a.reject("ACT 1 2 1");
                b.send("ACT 1 0 0");
                State x=a.until(v->v.round()==2);
                require(x.backgroundId()==scene);
                require(x.events().stream().anyMatch(e->e.kind()==State.Kind.DAMAGE&&e.feedback()==State.Feedback.HIT));
                System.out.println("PASS TCP 固定伤害携带实际命中标记");
                a.reject("ACT 1 0 1");
                for(int r=2;r<=3;r++){
                    a.send("ACT "+r+" 0 0");b.send("ACT "+r+" 0 0");
                }
                x=a.until(v->v.phase()==END);State y=b.until(v->v.phase()==END);
                require(x.backgroundId()==scene && y.backgroundId()==scene);
                require(x.winner()==1&&x.units().equals(y.units())&&x.events().equals(y.events()));
                a.send("BACK");require(a.until(v->v.phase()==LOBBY).backgroundId()==0);
                b.until(v->v.phase()==LOBBY);
                for(State state:new State[]{a.latest,b.latest}){
                    require(state.units().stream().allMatch(u->!u.ready()&&u.party().size()==1&&u.hp()==u.current().maxHp()));
                }
                a.send("READY 1");b.send("READY 1");
                int next=a.until(v->v.phase()==BATTLE).backgroundId();
                require(next!=scene && next==b.until(v->v.phase()==BATTLE).backgroundId());
                b.close();
                State result=a.until(v->v.phase()==END);
                require(result.winner()==0 && result.backgroundId()==next);
                System.out.println("PASS TCP 同房背景同步，重赛换图 "+scene+" -> "+next);
                a.send("BACK");require(a.until(v->v.phase()==LOBBY).units().size()==1);
                for(int i=20;i<26;i++)c.send("PICK "+i);
                c.until(v->v.self().party().size()==6);
                c.reject("PICK 0");c.reject("PICK 25");
                var training=new Training(16,java.util.List.of(100,100,100,100,10,100));
                var party=java.util.stream.IntStream.range(0,6).mapToObj(i->Loadout.defaults(i).train(training).equip(270+i)).toList();
                String full="TEAM "+Loadout.encodeParty(party);
                require(full.length()>256);
                c.send(full);
                for(Client client:new Client[]{c,d}){
                    var state=client.until(v->v.at(2)!=null&&v.at(2).party().size()==6
                            &&v.at(2).current().build().training().equals(training));
                    for(int i=0;i<6;i++){
                        var member=state.at(2).party().get(i);
                        require(member.build().equals(party.get(i))&&member.itemId()==270+i&&member.hp()==member.maxHp());
                    }
                }
                c.reject("TEAM ditto:144:1:252,252,7,0,0,0");
                c.reject("TEAM ditto:144:1:0,0,0,0,0,0:999");
                var forms=java.util.List.of("rotom","rotom-heat","rotom-wash","rotom-frost","rotom-fan","rotom-mow")
                        .stream().map(k->Loadout.defaults(Roster.byKey(k)).train(training).equip(270)).toList();
                c.reject("TEAM "+Loadout.encodeParty(forms));
                c.reject("TEAM "+forms.get(1).encode());
                c.reject("PICK "+Roster.byKey("rotom-heat"));
                c.reject("TEAM "+Loadout.defaults(Roster.byKey("castform-sunny")).encode());
                var visits=new arena.model.Forms();
                for(var v:java.util.List.of(arena.model.Forms.Visit.SECRET_KEY,arena.model.Forms.Visit.CLEARED,arena.model.Forms.Visit.ROOM))
                    visits.visit(v,true);
                visits.investigate(arena.model.Forms.Appliance.OVEN,true);
                c.reject("TEAM "+forms.get(2).encode()+" "+visits.encode());
                c.send("TEAM "+forms.get(1).encode()+" "+visits.encode());
                for(Client client:new Client[]{c,d}){
                    var state=client.until(v->v.at(2).party().size()==1&&v.at(2).current().species()==Roster.byKey("rotom-heat"));
                    require(state.at(2).current().build().equals(forms.get(1))&&state.at(2).pet().types().equals("电/火"));
                }
                c.reject("TEAM rotom-heat:56,85,247,86");
                System.out.println("PASS TCP 双端同步已触发的形态，拒绝未触发形态、重复编号和跨形态招式");
                c.send("READY 1");require(c.until(v->v.self().ready()).phase()==LOBBY);
                c.reject("TEAM ditto:144:1:252,252,6,0,0,0");
                c.send("READY 0");
                require(c.until(v->!v.self().ready()).self().party().size()==1);
                c.close();
                State remaining=d.until(v->v.units().size()==1);
                require(remaining.at(2)==null&&remaining.setup().host()==remaining.me());
                System.out.println("PASS TCP 直接编队、房主换座与移交、准备锁定和取消准备");
                System.out.println("PASS TCP: 1v1 完整战斗、双端一致、双房隔离、满员/重名、换座、重赛和断线判胜");
            }
        }
    }
}
