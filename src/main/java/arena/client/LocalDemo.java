package arena.client;

import arena.server.ServerMain;
import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/** 单机联调。独立 JVM 启动服务器，按顺序连接 2 或 4 个真人操作窗口。 */
public final class LocalDemo {
    static Process server;
    static int count,port;
    static arena.model.Format format;
    static final AtomicInteger windows=new AtomicInteger();

    public static void main(String[] args) throws Exception {
        count=args.length>0&&args[0].equals("2")?2:4;
        format=args.length>1?arena.model.Format.parse(args[1]):
                count==2?arena.model.Format.PLATINUM:arena.model.Format.PARTNERS;
        if(!format.fits(count))throw new IllegalArgumentException("赛制与本机人数不符");
        String executable=File.separatorChar=='\\'?"java.exe":"java";
        String java=Path.of(System.getProperty("java.home"),"bin",executable).toString();
        server=new ProcessBuilder(java,"-cp",System.getProperty("java.class.path"),
                ServerMain.class.getName(),"0","127.0.0.1").redirectError(ProcessBuilder.Redirect.INHERIT).start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::destroy));
        BufferedReader log=server.inputReader();
        String line=log.readLine();
        if(line==null)throw new IOException("演示服务器启动失败");
        System.out.println(line);
        port=Integer.parseInt(line.substring(line.lastIndexOf(' ')+1));
        Thread reader=new Thread(()->log.lines().forEach(System.out::println));
        reader.setDaemon(true);reader.start();
        SwingUtilities.invokeLater(()->next(0,null));
    }
    static void next(int i,String code){
        if(i>=count)return;
        Rectangle area=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int w=area.width/2, h=Math.min(area.height/(count/2),w*700/1120+29);
        int top=area.y+(area.height-h*count/2)/2;
        Rectangle bounds=new Rectangle(area.x+(i%2)*w,top+(i/2)*h,w,h);
        String name=new String[]{"晨风","晚霞","青禾","星野"}[i];
        windows.incrementAndGet();
        ArenaPanel panel=ClientMain.open("本机联调  "+name,bounds,()->{
            if(windows.decrementAndGet()==0)server.destroy();
        });
        panel.selectedTrainer=arena.model.Trainer.PLAYERS.get(i);
        panel.chooseFormat(format);
        panel.launchLocal(name,port,count,code,room->next(i+1,room));
    }
}
