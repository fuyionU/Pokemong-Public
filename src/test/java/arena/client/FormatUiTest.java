package arena.client;

import arena.model.*;
import arena.server.ServerMain;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import static arena.client.UiTest.*;
import static arena.model.State.Phase.*;

/** 使用真实窗口事件、TCP 收发和无窗口绘制来检查赛制与同一训练师的左右场位。 */
public final class FormatUiTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    private static void waitFor(BooleanSupplier done)throws Exception{
        long stop=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
        while(System.nanoTime()<stop){
            var result=new java.util.concurrent.atomic.AtomicBoolean();
            SwingUtilities.invokeAndWait(()->result.set(done.getAsBoolean()));
            if(result.get())return;
            Thread.sleep(20);
        }
        throw new AssertionError("界面未进入预期状态 "+get(0));
    }
    private static void init(){
        for(int i=0;i<4;i++){
            panels[i]=new ArenaPanel();panels[i].setSize(1120,700);
            panels[i].selectedTrainer=Trainer.PLAYERS.get(i);
        }
    }
    private static void choose(int i,int count){
        for(int j=0;j<count;j++)click(i,135+(j%3)*354,369+(j/3)*122);
        if(i==0)save("format-select-"+get(0).format());
        click(i,948,628);
    }
    private static void squads()throws Exception{
        var team=new TeamStore("练习者");
        team.toggle(Roster.byDex(25));team.toggle(Roster.byDex(6));team.write();
        SwingUtilities.invokeAndWait(()->{
            panels[0].name.setText(team.name);
            click(0,382,654);click(0,839,237);save("team-slots");
            check(!panels[0].search.isVisible());
            click(0,868,266);
            click(0,1047,293);
            click(0,839,237);click(0,855,266);save("team-confirm");
            click(0,386,396);click(0,745,266);
            check(panels[0].search.isVisible());
            panels[0].chooseFormat(Format.BW_DOU);
            click(0,800,32);
            check(panels[0].search.isVisible()&&!panels[0].waitingForMatch());
            panels[0].chooseFormat(Format.FREE);
            save("team-loaded");click(0,800,32);
        });
        waitFor(()->get(0)!=null&&get(0).phase()==BATTLE);
        check(get(0).self().party().size()==2&&team.open(0).size()==1&&team.open(1).size()==2);
        SwingUtilities.invokeAndWait(()->panels[0].leave());
        var out=new LinkedBlockingQueue<State>();
        var errors=new LinkedBlockingQueue<String>();
        try(var match=new arena.server.PracticeMatch(2,out::add,errors::add,null,team.name,Format.PLATINUM)){
            for(int i=1;i<=2;i++){
                State state;
                do{state=out.poll(6,TimeUnit.SECONDS);check(state!=null);}while(state.phase()!=BATTLE);
                check(match.finishedRival()==null);
                match.send("SURRENDER\t"+state.contest().serial()+"\t0\tSOLO");
                do{state=out.poll(6,TimeUnit.SECONDS);check(state!=null);}while(state.phase()!=END);
                if(i==1){
                    check(match.finishedRival()==null&&state.contest().continuing());
                    match.send("NEXT\t"+state.contest().serial());
                }
            }
            var rival=match.finishedRival();
            check(rival!=null&&errors.isEmpty());
            var collected=TeamStore.collected(team.name,rival.party(),rival.journal());
            collected.saveAs(6,false);
            check(team.open(6).size()==6&&team.open(6).encode().equals(rival.party()));
        }
        var partners=Loadout.encodeParty(ExampleTeams.forSeat(Format.PARTNERS,2));
        out.clear();
        try(var match=new arena.server.PracticeMatch(4,out::add,errors::add,null,team.name,
                Format.PARTNERS,Trainer.HILBERT,1L,new arena.server.PracticeMatch.Lineup(partners,new Forms().encode()))){
            var first=out.poll(6,TimeUnit.SECONDS);
            check(first!=null&&first.phase()==SELECT&&match.finishedRival()==null&&errors.isEmpty());
        }
        System.out.println("PASS 配队存档界面、取消覆盖、带队实战、打完系列赛才可收藏电脑报名队");
    }
    private static void practice()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            click(0,835,375);
            click(0,448,75);
            for(int i=0;i<7;i++){
                click(0,154+i%2*237,170+i/2*64);
                save("format-bw-"+i);
                click(0,932,150);save("format-bw-bans-"+i);
                click(0,932,150);
            }
            click(0,305,75);click(0,134,254);
            check(!panels[0].name.isVisible());save("format-menu");
            click(0,639,612);
        });
        waitFor(()->get(0)!=null&&get(0).phase()==SELECT);
        SwingUtilities.invokeAndWait(()->{
            check(get(0).format()==Format.VGC);
            check(!get(0).self().locked()&&get(0).at(1).locked());
            save("format-prelocked");
            choose(0,4);
        });
        waitFor(()->get(0).phase()==BATTLE);
        SwingUtilities.invokeAndWait(()->{
            check(get(0).size()==4);
            click(0,510,505);save("format-vgc");
            click(0,710,170);
        });
        waitFor(()->get(0).me()==2&&get(0).contest().undo());
        SwingUtilities.invokeAndWait(()->{
            save("format-second");click(0,1019,500);
        });
        waitFor(()->get(0).me()==0&&!get(0).contest().undo());
        SwingUtilities.invokeAndWait(()->{
            click(0,832,502);save("format-reserves");click(0,669,266);
            check(get(0).me()==0);click(0,316,369);
        });
        waitFor(()->get(0).me()==2);
        SwingUtilities.invokeAndWait(()->{
            check(get(0).contest().reserved()==get(0).self().party().get(2).species());
            click(0,712,171);
        });
        waitFor(()->get(0).round()>=2||get(0).phase()==REPLACE);
        SwingUtilities.invokeAndWait(()->{
            check(get(0).at(0).active()==2);panels[0].leave();
        });
        for(var f:Format.values())if(f!=Format.FREE&&f!=Format.VGC){
            SwingUtilities.invokeAndWait(()->{
                if(f==Format.BW1_OU){
                    panels[0].showFormats();click(0,455,76);click(0,650,610);
                }else panels[0].trial(f);
            });
            waitFor(()->get(0)!=null&&get(0).format()==f);
            if(f.select()){
                SwingUtilities.invokeAndWait(()->{
                    check(!get(0).self().locked());
                    check(get(0).units().stream().filter(u->u.seat()!=0).allMatch(State.Unit::locked));
                    choose(0,f.pick);
                });
                waitFor(()->get(0).phase()==BATTLE);
            }
            SwingUtilities.invokeAndWait(()->{
                check(get(0).phase()==BATTLE);click(0,515,350);render(panels[0]);panels[0].leave();
            });
        }
        System.out.println("PASS 白金与黑白规则库切换、十六套练习、两席指挥、撤回和共享换人");
    }
    private static void network(int port,Format format)throws Exception{
        int count=format.multi()?4:2;
        SwingUtilities.invokeAndWait(()->{
            panels[0].chooseFormat(format);
            panels[0].launchLocal("队长",port,count,null,room->{
                for(int i=1;i<count;i++)panels[i].launchLocal("选手"+i,port,count,room,null);
            });
        });
        waitUntil(s->s.phase()==LOBBY&&s.format()==format&&s.units().size()==count&&
                s.units().stream().allMatch(u->u.trainer()==Trainer.PLAYERS.get(u.seat())),count);
        SwingUtilities.invokeAndWait(()->{for(int i=0;i<count;i++)click(i,935,240);});
        waitUntil(s->s.self().party().size()==format.register,count);
        SwingUtilities.invokeAndWait(()->{
            save("format-lobby-"+format);
            for(int i=0;i<count;i++){
                for(var u:get(i).units())check(u==get(i).self()||u.party().isEmpty());
                click(i,850,635);
            }
        });
        waitUntil(s->s.phase()==SELECT,count);
        SwingUtilities.invokeAndWait(()->{
            check(get(0).units().stream().noneMatch(State.Unit::locked));
            for(int i=0;i<count;i++)choose(i,format.pick);
        });
        waitUntil(s->s.phase()==BATTLE,count);
        SwingUtilities.invokeAndWait(()->{
            for(int i=0;i<count;i++){
                click(i,300,430);
                check(get(i).at((get(i).me()+1)%2).party().size()==1);
                for(var u:get(i).units())check(u.trainer()==Trainer.PLAYERS.get(u.seat()%count));
                if(get(i).self().current().moves().get(0).ally())click(i,147+266*(get(i).me()/2),350);else click(i,710,170);
            }
        });
        if(format.vgc()){
            waitUntil(s->s.me()>=2&&s.contest().undo(),count);
            SwingUtilities.invokeAndWait(()->{
                for(int i=0;i<count;i++)click(i,710,170);
            });
        }
        waitUntil(s->s.round()>1||s.phase()==REPLACE||s.phase()==END,count);
        SwingUtilities.invokeAndWait(()->{
            for(int i=0;i<count;i++)panels[i].leave();
        });
        System.out.println("PASS TCP + Swing "+format+" 选队、秘密选出、数据隔离与首回合");
    }
    public static void main(String[] args)throws Exception{
        var saves=java.nio.file.Files.createTempDirectory("starisles-formats");
        System.setProperty("starisles.saves",saves.toString());
        if(args.length>0){folder=new File(args[0]);folder.mkdirs();}
        SwingUtilities.invokeAndWait(FormatUiTest::init);
        practice();
        try(var server=new ServerMain(InetAddress.getByName("127.0.0.1"),0)){
            new Thread(()->{try{server.serve();}catch(IOException e){throw new UncheckedIOException(e);}}).start();
            network(server.port(),Format.VGC);
            network(server.port(),Format.PARTNERS);
            network(server.port(),Format.BW_OU);
            network(server.port(),Format.VGC11);
            network(server.port(),Format.BW_DOU);
        }finally{
            SwingUtilities.invokeAndWait(()->{for(var p:panels)p.leave();});
        }
        try(var files=java.nio.file.Files.list(saves)){check(files.findAny().isEmpty());}
        try{squads();}
        finally{
            try(var files=java.nio.file.Files.list(saves)){for(var f:files.toList())java.nio.file.Files.delete(f);}
            java.nio.file.Files.delete(saves);
        }
    }
}
