package arena.client;

import arena.server.ServerMain;
import java.net.InetAddress;
import javax.swing.SwingUtilities;
import java.awt.AlphaComposite;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.Deflater;
import static arena.client.CanvasPanel.W;
import static arena.client.CanvasPanel.H;

/**
 * Godot owns the window and the court. Keep the normal ArenaPanel, event
 * queue and PracticeMatch, painting just their transparent layer on demand.
 * stdin: lines of input followed by FRAME. stdout: little-endian byte count
 * and deflated straight RGBA. --sound prefixes each frame with a length and ASCII cue batch. -1 means preparing, 0 means leave the court.
 */
public final class StarbrookBattle {
    private static final int WIDTH=W+2*BattleCanvas.MARGIN_X, HEIGHT=H+2*BattleCanvas.MARGIN_Y;
    private final ArenaPanel panel=new ArenaPanel();
    private final BufferedImage image=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_ARGB);
    private final int[] pixels=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
    private final ByteBuffer rgba=ByteBuffer.allocate(WIDTH*HEIGHT*4);
    private final byte[] packet=new byte[WIDTH*HEIGHT*4+8192];
    private final Deflater zipper=new Deflater(Deflater.BEST_SPEED);
    private int status;
    private final StringBuilder sounds=new StringBuilder();
    private boolean soundFrames,station;
    // 仅本机地图与 Java 画布通信。房间和其他玩家不会收到搜索词。
    private final boolean nativeSearch=Boolean.getBoolean("starisles.nativeSearch");
    private byte[] metadata,cues;

    private StarbrookBattle(String key,String host,int port,String code){
        station=soundFrames=true;
        panel.station(key,host,port,code);
        panel.soundTo(s->sounds.append(s.line()));
    }

    private StarbrookBattle(String trainer,boolean withAudio){
        soundFrames=withAudio;
        panel.arrive(trainer);
        if(withAudio)panel.soundTo(s->sounds.append(s.line()));
    }

    private String searchInfo(){
        if(!nativeSearch||!panel.showStationFrame())return "";
        var field=panel.search.isVisible()?panel.search:panel.itemSearch.isVisible()?panel.itemSearch:null;
        if(field==null)return "";
        boolean box=field==panel.search;
        var r=box?ArenaPanel.BOX_SEARCH:ArenaPanel.ITEM_SEARCH;
        String value=java.util.Base64.getEncoder().encodeToString(field.getText().getBytes(StandardCharsets.UTF_8));
        return "FIELD\t"+(box?"BOX":"ITEM")+"\t"+r.x+"\t"+r.y+"\t"+r.width+"\t"+r.height+"\t"+value+"\n";
    }
    private void input(String line){
        if(station&&nativeSearch&&line.startsWith("SEARCH ")){
            String[] parts=line.split(" ",3);
            if(parts.length!=3)return;
            var field=switch(parts[1]){
                case "BOX" -> panel.search;
                case "ITEM" -> panel.itemSearch;
                default -> null;
            };
            if(field!=null&&field.isVisible()){
                String value=new String(java.util.Base64.getDecoder().decode(parts[2]),StandardCharsets.UTF_8);
                if(!field.getText().equals(value))field.setText(value);
            }
            return;
        }
        if(station&&line.startsWith("CMD ")){panel.stationInput(line.substring(4));return;}
        String[] a=line.split(" ");
        long now=System.currentTimeMillis();
        switch(a[0]){
            case "TYPE" -> panel.typeCode(Integer.parseInt(a[1]));
            case "KEY" -> {
                int code=Integer.parseInt(a[1]);
                // A tap includes release, even if the game loses focus.
                for(var k:panel.getKeyListeners()){
                    k.keyPressed(new KeyEvent(panel,KeyEvent.KEY_PRESSED,now,0,code,KeyEvent.CHAR_UNDEFINED));
                    k.keyReleased(new KeyEvent(panel,KeyEvent.KEY_RELEASED,now,0,code,KeyEvent.CHAR_UNDEFINED));
                }
            }
            case "MOVE","CLICK","RIGHT","DRAG" -> {
                int x=Integer.parseInt(a[1]), y=Integer.parseInt(a[2]);
                boolean click=a[0].equals("CLICK")||a[0].equals("RIGHT");
                int button=a[0].equals("RIGHT")?MouseEvent.BUTTON3:MouseEvent.BUTTON1;
                if(station&&click&&!nativeSearch)panel.typeAt(x,y);
                if(a[0].equals("DRAG")){
                    panel.dispatchEvent(new MouseEvent(panel,MouseEvent.MOUSE_DRAGGED,now,MouseEvent.BUTTON1_DOWN_MASK,x,y,0,false));
                    return;
                }
                panel.dispatchEvent(new MouseEvent(panel,click?MouseEvent.MOUSE_PRESSED:MouseEvent.MOUSE_MOVED,
                        now,0,x,y,click?1:0,false,click?button:MouseEvent.NOBUTTON));
                if(click&&(!station||a[0].equals("RIGHT")))panel.dispatchEvent(new MouseEvent(panel,MouseEvent.MOUSE_RELEASED,now,0,x,y,1,false,button));
            }
            case "UP" -> panel.dispatchEvent(new MouseEvent(panel,MouseEvent.MOUSE_RELEASED,now,0,
                    Integer.parseInt(a[1]),Integer.parseInt(a[2]),1,false,MouseEvent.BUTTON1));
            case "WHEEL" -> panel.dispatchEvent(new MouseWheelEvent(panel,MouseEvent.MOUSE_WHEEL,now,0,
                    0,0,0,false,MouseWheelEvent.WHEEL_UNIT_SCROLL,1,Integer.parseInt(a[1])));
            default -> throw new IllegalArgumentException("Invalid input");
        }
    }

    private void paint(String[] events){
        boolean changed=false;
        if(!panel.waitingForMatch())for(String event:events){
            if(panel.departed())break;
            if(station&&!event.startsWith("CMD ")&&!panel.showStationFrame())continue;
            // Another player's TEAM can invalidate hit regions between two frames.
            // Rebuild them on the EDT before dispatching a station click.
            if((station||changed)&&(event.startsWith("CLICK ")||event.startsWith("RIGHT ")))renderLayer();
            input(event);
            if(!event.startsWith("MOVE "))changed=true;
        }
        if(panel.departed()){status=0;return;}
        if(panel.waitingForMatch()||station&&!panel.showStationFrame()){status=-1;return;}
        status=1;
        renderLayer();
    }
    private void renderLayer(){
        var g=image.createGraphics();
        try{
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(0,0,WIDTH,HEIGHT);
            g.setComposite(AlphaComposite.SrcOver);
            g.translate(BattleCanvas.MARGIN_X,BattleCanvas.MARGIN_Y);
            panel.render(g);
            if(station&&!nativeSearch)panel.renderFields(g);
        }finally{g.dispose();}
    }

    private int compress(){
        rgba.clear();
        for(int pixel:pixels)rgba.putInt(Integer.rotateLeft(pixel,8));
        zipper.reset();
        zipper.setInput(rgba.array());
        zipper.finish();
        int n=zipper.deflate(packet);
        if(!zipper.finished())throw new IllegalStateException("Frame too large");
        return n;
    }

    private void serve() throws Exception {
        var in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
        var out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(FileDescriptor.out)));
        var queue=new java.util.ArrayList<String>();
        try{
            for(String line;(line=in.readLine())!=null;){
                if(line.equals("QUIT"))break;
                if(!line.equals("FRAME")){
                    if(queue.size()<128)queue.add(line);
                    continue;
                }
                var events=queue.toArray(String[]::new);
                queue.clear();
                SwingUtilities.invokeAndWait(()->{
                    paint(events);
                    if(station)metadata=(searchInfo()+panel.stationStatus()).getBytes(StandardCharsets.UTF_8);
                    if(soundFrames){
                        cues=sounds.toString().getBytes(StandardCharsets.US_ASCII);
                        sounds.setLength(0);
                    }
                });
                int n=status==1?compress():status;
                if(station){
                    out.writeInt(Integer.reverseBytes(metadata.length));out.write(metadata);
                }
                if(soundFrames){
                    out.writeInt(Integer.reverseBytes(cues.length));out.write(cues);
                }
                out.writeInt(Integer.reverseBytes(n));
                if(n>0)out.write(packet,0,n);
                out.flush();
                if(n==0)break;
            }
        }finally{
            zipper.end();
            SwingUtilities.invokeAndWait(panel::leave);
        }
    }

    public static void main(String[] args)throws Exception{
        String trainer=args.length==0?"星旅人":args[0];
        var game=new StarbrookBattle[1];
        boolean station=args.length==5&&args[1].equals("--station");
        // The single-player option needs no external daemon. It uses the same TCP protocol.
        try(ServerMain local=station&&args[4].equals("SOLO")?new ServerMain(InetAddress.getLoopbackAddress(),0):null){
            if(local!=null){
                new Thread(()->{
                    try{local.serve();}catch(IOException ex){ex.printStackTrace();}
                },"local-station").start();
            }
            SwingUtilities.invokeAndWait(()->game[0]=station
                    ?new StarbrookBattle(trainer,local!=null?InetAddress.getLoopbackAddress().getHostAddress():args[2],
                        local!=null?local.port():Integer.parseInt(args[3]),local!=null?"NEW":args[4])
                    :new StarbrookBattle(trainer,args.length>1&&args[1].equals("--sound")));
            game[0].serve();
        }
    }
}
