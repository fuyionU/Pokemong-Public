package arena.server;

import arena.model.State;
import java.io.*;
import java.net.InetAddress;
import java.util.concurrent.*;

/** 可选的真实时间验证。两名玩家都保持连接，第二人只回复心跳，不提交招式。 */
public class TurnClockTest {
    private static State waitForResult(TcpTest.Client c)throws IOException{
        return c.until(s->s.round()==2);
    }
    public static void main(String[] args)throws Exception{
        try(var server=new ServerMain(InetAddress.getByName("127.0.0.1"),0)){
            new Thread(()->{
                try {server.serve();}
                catch(IOException ex){throw new UncheckedIOException(ex);}
            }).start();
            try(var a=new TcpTest.Client(server.port());var b=new TcpTest.Client(server.port())){
                a.socket.setSoTimeout(9000);b.socket.setSoTimeout(9000);
                a.send("CREATE 晨风 2");
                b.send("JOIN 晚霞 "+a.until(s->true).code());
                b.until(s->s.units().size()==2);
                a.send("PICK 0");b.send("PICK 0");
                a.send("READY 1");b.send("READY 1");
                State begin=a.until(s->s.round()==1);
                TcpTest.require(begin.remainingMs()==State.NO_TIMER);
                b.until(s->s.round()==1);
                long start=System.nanoTime();
                a.send("ACT 1 0 1");
                State locked=a.until(s->s.self().locked());
                System.out.println("锁定时剩余 "+locked.remainingMs()+" ms");
                FutureTask<State> second=new FutureTask<>(()->waitForResult(b));
                new Thread(second).start();
                State result=waitForResult(a);
                long elapsed=System.nanoTime()-start;
                TcpTest.require(elapsed>=TimeUnit.SECONDS.toNanos(40));
                TcpTest.require(result.events().equals(second.get(2,TimeUnit.SECONDS).events()));
                TcpTest.require(result.events().stream().filter(e->e.text().contains("超时")).count()==1);
                TcpTest.require(result.events().get(0).from()==1);
                System.out.printf("PASS TCP 实测：锁定后 %.3f 秒收到结算，仅晚霞被代选。%n",elapsed/1e9);
            }
        }
    }
}
