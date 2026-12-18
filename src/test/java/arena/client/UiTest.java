package arena.client;

import arena.server.ServerMain;
import arena.model.*;
import javax.swing.*;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;

/** 真实 TCP 与 Swing 事件测试。可在无显示器环境运行，参数是输出截图的目录。 */
public class UiTest {
    static ArenaPanel[] panels=new ArenaPanel[4];
    static File folder;
    static BufferedImage render(ArenaPanel panel){
        var image=new BufferedImage(1120,700,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();panel.doLayout();panel.paint(g);g.dispose();return image;
    }
    static void save(String label){save(label,0);}
    static void save(String label,int player){
        if(folder==null)return;
        try {ImageIO.write(render(panels[player]),"png",new File(folder,label+".png"));}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static void verifyArt(String key,int w,int h){
        var img=CanvasPanel.image(key);
        if(img.getWidth()!=w || img.getHeight()!=h)throw new AssertionError("素材尺寸不正确 "+key);
    }
    static int opaque(BufferedImage img){
        int count=0;
        for(int y=0;y<img.getHeight();y++)for(int x=0;x<img.getWidth();x++)
            if((img.getRGB(x,y)>>>24)!=0)count++;
        return count;
    }
    private static void checkWarehouseArt(){
        var canvas=new CanvasPanel(){@Override void draw(){}};
        var card=new BufferedImage(151,89,BufferedImage.TYPE_INT_ARGB);
        canvas.g=card.createGraphics();
        canvas.g.setBackground(new java.awt.Color(0,true));
        try{
            for(int id=0;id<Roster.ALL.size();id++){
                var pet=Roster.get(id);
                int previous=-1;
                for(int direction:new int[]{-1,1}){
                    // 取正弦的两个极值，检查渲染后的实际像素，包含透明边不对称的形态。
                    long now=Math.round((direction*Math.PI/2-id)*310_000_000.0);
                    canvas.g.clearRect(0,0,151,89);
                    GameArt.warehousePet(canvas,id,0,0,now);
                    int first=89;
                    for(int y=0;y<89;y++)for(int x=0;x<151;x++)if((card.getRGB(x,y)>>>24)!=0){
                        if(x<11||x>=57||y<6||y>=56)throw new AssertionError("仓库缩略图越界 "+pet.art());
                        first=Math.min(first,y);
                    }
                    if(first==89||previous>=0&&first-previous!=4)throw new AssertionError("仓库浮动异常 "+pet.art());
                    previous=first;
                }
                canvas.g.clearRect(0,0,151,89);
                GameArt.warehouseTypes(canvas,pet,0,0);
                if(opaque(card)==0)throw new AssertionError("仓库缺少属性徽章 "+pet.art());
                for(int y=0;y<89;y++)for(int x=0;x<151;x++)if((card.getRGB(x,y)>>>24)!=0){
                    boolean badge=x>=9&&x<61||pet.secondary()!=null&&x>=70&&x<122;
                    if(!badge||y<60||y>=83)throw new AssertionError("仓库属性徽章越界 "+pet.art());
                }
            }
        }finally{canvas.g.dispose();}
        System.out.println("PASS 全部 732 个仓库缩略图的浮动上下限、选框留白和属性徽章范围");
    }
    static void checkArt(){
        checkWarehouseArt();
        var unovaIcons=new java.util.HashSet<Integer>();
        for(var item:HeldItem.ALL)if(!item.berry()){
            String key="held/"+item.id();
            verifyArt(key,24,24);
            if(!HeldItem.unova(item.id()))continue;
            var image=CanvasPanel.image(key);
            int[] pixels=image.getRGB(0,0,24,24,null,0,24);
            if(opaque(image)<24||opaque(image)==576||!unovaIcons.add(java.util.Arrays.hashCode(pixels)))
                throw new AssertionError("合众图标为空、重复或背景不透明 "+key);
            var actual=new BufferedImage(24,24,BufferedImage.TYPE_INT_ARGB);
            var panel=new CanvasPanel(){@Override void draw(){}};
            panel.g=actual.createGraphics();
            try{GameArt.item(panel,item,0,0,24);}finally{panel.g.dispose();}
            for(int y=0;y<24;y++)for(int x=0;x<24;x++){
                int pixel=image.getRGB(x,y);
                if((pixel>>>24)==0)pixel=0;
                if(actual.getRGB(x,y)!=pixel)throw new AssertionError("携带物绘制与原图不符 "+key);
            }
        }
        if(unovaIcons.size()!=31)throw new AssertionError("合众携带物图标数量错误");
        var formIcons=new java.util.HashSet<Integer>();
        for(var pet:Roster.ALL){
            int index=Roster.byKey(pet.art());
            var head=GameArt.partyIcon(index);
            if(head.getWidth()!=32 ||head.getHeight()!=32 ||(head.getRGB(0,0)>>>24)!=0||opaque(head)<40)
                throw new AssertionError("队伍图标尺寸或背景错误 "+pet.name());
            if(pet.isForm()){
                int hash=java.util.Arrays.hashCode(head.getRGB(0,0,32,32,null,0,32));
                var base=GameArt.partyIcon(Roster.byDex(pet.dex()));
                if(!formIcons.add(hash)||hash==java.util.Arrays.hashCode(base.getRGB(0,0,32,32,null,0,32)))
                    throw new AssertionError("形态头像重复 "+pet.art());
            }
            for(int frame=0;frame<4;frame++){
                var image=GameArt.frame(index,frame>=2,frame%2==1);
                int count=opaque(image);
                if(image.getWidth()!=80||image.getHeight()!=80||count<60||count>=6000)
                    throw new AssertionError("空白或不透明战斗帧 "+pet.name()+" "+frame+" "+count);
            }
        }
        for(var e:Roster.Element.values())verifyArt(GameArt.typeKey(e),32,14);
        for(var c:Roster.Category.values())verifyArt(GameArt.categoryKey(c),32,14);
        var statuses=java.util.Map.of("灼伤","brn","中毒","psn","剧毒","tox","睡眠","slp",
                "冰冻","frz","麻痹","par","倒下","fnt");
        statuses.forEach((label,id)->{
            String key=GameArt.statusKey(label);
            if(!("ui/status_"+id).equals(key))throw new AssertionError("状态徽章映射错误 "+label);
            verifyArt(key,32,14);
        });
        if(GameArt.statusKey("")!=null||GameArt.statusKey("离线")!=null)
            throw new AssertionError("无状态或离线时不应显示状态徽章");
        verifyArt("ui/network_local_strip4",16,64);
        verifyArt("ui/lobby-echo",1672,941);
        for(var icon:GameArt.Menu.values()){
            var img=icon.icon();
            if(img.getRGB(0,0)!=0||img.getRGB(12,12)==0)
                throw new AssertionError("菜单图标切片错误 "+icon);
        }
        System.out.println("PASS 732 个队伍头像、2928 个战斗帧位置、属性、招式分类、状态和功能图标");
    }
    static void click(int i,int x,int y){
        var p=panels[i];render(p);
        p.dispatchEvent(new MouseEvent(p,MouseEvent.MOUSE_PRESSED,System.currentTimeMillis(),
                0,x,y,1,false,MouseEvent.BUTTON1));
    }
    static State get(int index){
        try {
            var field=ArenaPanel.class.getDeclaredField("state");
            field.setAccessible(true);return (State)field.get(panels[index]);
        }catch(Exception e){throw new AssertionError(e);}
    }
    static void waitUntil(java.util.function.Predicate<State> test,int n) throws Exception {
        long stop=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(System.nanoTime()<stop){
            var ok=new java.util.concurrent.atomic.AtomicBoolean(true);
            SwingUtilities.invokeAndWait(()->{
                for(int i=0;i<n;i++)if(get(i)==null||!test.test(get(i)))ok.set(false);
            });
            if(ok.get())return;
            Thread.sleep(25);
        }
        throw new AssertionError("Swing 操作超时 "+get(0));
    }
    static void checkPreparation(int count)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            for(int i=0;i<count;i++){
                var state=get(i);
                if(state.phase()!=State.Phase.LOBBY||state.self().ready()||!panels[i].search.isVisible())
                    throw new AssertionError("进房和赛后应直接进入未准备的编队界面");
            }
        });
    }
    private static void checkDoubles(){
        for(int viewer=0;viewer<4;viewer++){
            int lastRight=0;
            for(int side=0;side<2;side++)for(int col=0;col<2;col++){
                int seat=(viewer+side)%2+col*2;
                var slot=ArenaPanel.DoubleSlot.of(viewer,seat);
                if(slot.ally()!=(side==0)||slot.x()!=(side==0?147:707)+266*col)
                    throw new AssertionError("阵营或座位错误");
                int left=1120,right=0;
                for(int frame=0;frame<=100;frame++)for(int action=0;action<3;action++){
                    int dx=slot.offset(frame/100.0,action==1,action==2);
                    left=Math.min(left,slot.x()+dx-slot.size()/2);
                    right=Math.max(right,slot.x()+dx+slot.size()/2);
                }
                if(left<=lastRight||right>=1120)throw new AssertionError("精灵动作范围重叠或越界");
                lastRight=right;
            }
        }
        System.out.println("PASS 2v2: 四个视角的站位、出招与受击边界");
    }
    private static void checkScenes(){
        var fingerprints=new java.util.HashSet<Integer>();
        for(int id=1;id<=State.BACKGROUND_COUNT;id++){
            String path=String.format(java.util.Locale.ROOT,"/art/backgrounds/%02d.png",id);
            try(var stream=UiTest.class.getResourceAsStream(path)){
                if(stream==null)throw new AssertionError("缺少背景 "+path);
                var art=ImageIO.read(stream);
                if(art.getWidth()!=160 || art.getHeight()!=100)throw new AssertionError(path);
                int[] sky=art.getRGB(0,0,160,30,null,0,160);
                if(!fingerprints.add(java.util.Arrays.hashCode(sky)))throw new AssertionError("重复背景 "+path);
                var hd=Meadow.hd(id);
                if(hd.field().getWidth()!=1120||hd.field().getHeight()!=540||hd!=Meadow.hd(id))
                    throw new AssertionError("高清战场 "+path);
                for(boolean doubles:new boolean[]{false,true}){
                    var scene=Meadow.scene(id,doubles);
                    if(!java.util.Arrays.equals(sky,scene.field().getRGB(0,0,160,30,null,0,160))
                            ||scene!=Meadow.scene(id,doubles))throw new AssertionError("场景加载或缓存错误 "+path);
                }
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
        System.out.println("PASS 场景资源与单打、双打缓存，共 "+fingerprints.size()+" 张");
    }
    private static void previewTeams(){
        var panel=new ArenaPanel();
        panel.setSize(1120,700);
        int[][] groups={{9,19,11,10},{0,2,1,3},{2,0,3,1},{4,6,5,7},{20,9,15,13}};
        for(int i=0;i<groups.length;i++){
            var units=new java.util.ArrayList<State.Unit>();
            for(int seat=0;seat<4;seat++){
                int id=groups[i][seat];
                var pet=Roster.get(id);
                String status=switch(i){
                    case 3 -> new String[]{"剧毒","中毒","冰冻","麻痹"}[seat];
                    case 4 -> new String[]{"睡眠","灼伤","中毒","冰冻"}[seat];
                    default -> "";
                };
                var m=new State.Member(id,pet.hp(),status,pet.moves().stream().map(Roster.Move::uses).toList());
                units.add(new State.Unit(seat,"训练师"+seat,true,false,false,0,java.util.List.of(m)));
            }
            panel.update(null,new State("12345",4,State.Phase.BATTLE,1,40000,-1,0,units,java.util.List.of()));
            var image=render(panel);
            if(folder!=null)try{ImageIO.write(image,"png",new File(folder,"lineup-"+i+".png"));}
            catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
    private static void opening(int count)throws Exception{
        // 固定测试截图的演出时刻，避开真实计时引起的偶发失败。
        var timer=ArenaPanel.class.getDeclaredField("openingAt");
        timer.setAccessible(true);
        SwingUtilities.invokeAndWait(()->{
            try{
                for(int i=0;i<count;i++){
                    if(timer.getLong(panels[i])==0)throw new AssertionError("缺少开场");
                    timer.setLong(panels[i],System.nanoTime()-850_000_000L);
                    var image=render(panels[i]);
                    State s=get(i);
                    if(s.backgroundId()!=get(0).backgroundId())throw new AssertionError("各端开场背景不一致");
                    // 开场中间区域应与本局的高清战场逐像素相符。
                    var scene=Meadow.hd(s.backgroundId());
                    for(int y=10;y<30;y++)for(int x=75;x<85;x++){
                        if(image.getRGB(x*7+3,y*7+3)!=scene.field().getRGB(x*7+3,y*7+3))
                            throw new AssertionError("开场未绘制本局背景 "+s.backgroundId());
                    }
                    timer.setLong(panels[i],System.nanoTime()-2_520_000_000L);
                    var response=render(panels[i]);
                    for(var unit:s.units()){
                        boolean ally=i%2==unit.seat()%2;
                        var visible=ally?response:image;
                        int size=count==4?32:48,step=count==4?38:57;
                        int y=count==4?(ally?332:83)+unit.seat()/2*114:(ally?392:153);
                        for(int k=0;k<6;k++){
                            int x=(ally?709:40)+size/2+step*(ally?k:5-k);
                            // 16×16 图标的上盖、底部、搭扣和空位均须保持原有平面色块。
                            int top=visible.getRGB(x,y-size/4)&0xffffff;
                            int bottom=visible.getRGB(x,y+size/4)&0xffffff;
                            int button=visible.getRGB(x,y)&0xffffff;
                            boolean filled=k<unit.party().size();
                            if(filled?(top!=0xff423e||bottom!=0xcad9ea||button!=0xffffff)
                                    :(top!=0x030408||bottom!=0x030408||button!=0x030408))
                                throw new AssertionError("球位错误 "+i+" "+unit.seat()+" "+k);
                        }
                    }
                }
                timer.setLong(panels[0],System.nanoTime()-850_000_000L);
                if(count==2||get(0).self().party().size()==6)save("opening-"+count);
                timer.setLong(panels[0],System.nanoTime()-2_900_000_000L);
                save("send-out-"+count);
                for(int i=0;i<count;i++){
                    if(i==count-1){
                        timer.setLong(panels[i],System.nanoTime()-State.OPENING_MS*1_000_000L);
                        render(panels[i]);
                    }else click(i,985,631);
                    if(timer.getLong(panels[i])!=0||get(i).self().locked())throw new AssertionError("跳过开场失败");
                }
            }catch(IllegalAccessException e){throw new AssertionError(e);}
        });
        System.out.println("PASS 开场 "+count+" 人：红白球、黑球、自动进入和点击跳过");
    }
    static long time;
    static void finishPlayback(int count)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            for(int step=0;step<100;step++){
                boolean busy=false;
                time+=1_800_000_000L;
                for(int i=0;i<count;i++)if(panels[i].playback.active()){
                    render(panels[i]);busy=true;
                }
                if(!busy)return;
            }
            throw new AssertionError("旁白队列未结束");
        });
    }
    static void migratedTeams()throws IOException{
        var dir=java.nio.file.Path.of(System.getProperty("starisles.saves"));
        var file=dir.resolve("41.team"); // A
        String active="infernape:7,183,370,332";
        String old="ram:-1,-2,-3,-4;"+active+";owl:-1,-2,-3,-4;ditto:144";
        String reserve="torterra:14,89,242,202";
        var original=java.util.List.of(old,"whale:-1,-2,-3,-4",reserve);
        java.nio.file.Files.write(file,original);
        var team=new TeamStore("A");team.read();
        if(!team.encode().equals(active+";ditto:144")||!team.build(Roster.byDex(389)).encode().equals(reserve))
            throw new AssertionError("旧版存档迁移丢失队伍或仓库配招");
        team.write();
        if(!java.nio.file.Files.readAllLines(file).equals(original))
            throw new AssertionError("迁移改动了旧版文件");
        file=dir.resolve("45.v2.1-557.team");
        team=new TeamStore("E");
        java.nio.file.Files.writeString(file,"deer:-1,-2,-3,-4;otter:-1,-2,-3,-4;turtle:-1,-2,-3,-4");
        team.read();
        if(team.size()!=0)throw new AssertionError("应允许空队伍");
        var legacy=dir.resolve("42.team");
        var item="pikachu:85,98,231,86:1:0,0,0,0,0,0:236";
        java.nio.file.Files.writeString(legacy,item);
        var oldItems=new TeamStore("B");oldItems.read();oldItems.write();
        if(oldItems.build(Roster.byDex(25)).profile().item()!=236||!java.nio.file.Files.readString(legacy).equals(item))
            throw new AssertionError("旧道具存档迁移错误");
        for(var held:HeldItem.ALL){
            if(held.berry())continue;
            var store=new TeamStore("B"+held.id());
            String key=java.util.HexFormat.of().formatHex(store.name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            java.nio.file.Files.writeString(dir.resolve(key+".team"),item.substring(0,item.lastIndexOf(':')+1)+held.id());
            store.read();store.write();store.read();
            if(store.build(Roster.byDex(25)).itemId()!=(held.id()==Forms.ORB?0:held.id()))throw new AssertionError("迁移错误 "+held.id());
        }
        var prior=dir.resolve("43.platinum.team");
        String data="pikachu:85,98,231,86:1:0,0,0,0,0,0:2,255,213\nditto:144:1:4,0,0,0,0,0:0,70,135";
        java.nio.file.Files.writeString(prior,data);
        var newer=new TeamStore("C");newer.read();newer.write();newer.read();
        var p=newer.build(Roster.byDex(25)).profile();
        if(!p.equals(new Profile(2,255,236))||newer.build(Roster.byDex(132)).itemId()!=158||
                !java.nio.file.Files.readString(prior).equals(data))throw new AssertionError("v1.10 道具编号迁移错误");
        var ids=new java.util.ArrayList<Integer>();
        for(int i=126;i<=189;i++)ids.add(i);
        ids.addAll(java.util.List.of(198,211,213,222,246,249,250,252,255,259,260,261,262));
        for(int i:ids){
            var store=new TeamStore("V"+i);
            String key=java.util.HexFormat.of().formatHex(store.name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var before=dir.resolve(key+".platinum.team");
            java.nio.file.Files.writeString(before,"ditto:144:1:4,0,0,0,0,0:0,70,"+i);
            store.read();store.write();store.read();
            if(store.build(Roster.byDex(132)).itemId()!=i+23)throw new AssertionError("旧持有物 "+i);
        }
        System.out.println("PASS 旧版存档迁移、源文件保留、空队伍、白金与合众持有物、77 件旧持有物");
    }
    static void checkDetails(){
        for(int id=0;id<Roster.ALL.size();id++){
            for(var m:Roster.pool(id).values())
                if(MoveDetails.effect(m).isBlank())throw new AssertionError(m.name());
            if(!Roster.unavailable(id).isEmpty())throw new AssertionError("仍有未开放招式");
        }
        var darkrai=Roster.byDex(491);
        var darkVoid=Roster.pool(darkrai).get(464);
        var punch=Roster.pool(Roster.byDex(392)).get(7);
        var speed=Roster.pool(Roster.byDex(493)).get(245);
        if(!MoveDetails.summary(darkVoid).contains("命中率 55%")||
                !MoveDetails.effect(darkVoid).contains("睡眠")||
                !MoveDetails.summary(speed).contains("先制度 +1")||
                !MoveDetails.effect(punch).contains("10% 概率使目标灼伤")||
                !java.util.Arrays.equals(StatsView.values(Loadout.defaults(darkrai)),new int[]{145,110,110,155,110,145}))
            throw new AssertionError("招式详情或初始能力值错误");
        checkStats(25,110,75,50,70,60,110);
        checkStats(494,175,120,120,120,120,120);
        checkStats(495,120,65,75,65,75,83);
        checkStats(649,146,140,115,140,115,119);
        checkStats(292,76,110,65,50,50,60);
        checkStats(479,125,70,97,115,97,111);
        checkStats(487,225,120,140,120,140,110);
        checkStats(488,195,90,140,95,150,105);
    }
    static void checkStats(int dex,int... expected){
        var actual=StatsView.values(Loadout.defaults(Roster.byDex(dex)));
        if(!java.util.Arrays.equals(actual,expected))throw new AssertionError("50 级能力值错误 #"+dex);
    }
    static void hoverMove(int x,int y,String label){
        var p=panels[0];
        p.dispatchEvent(new MouseEvent(p,MouseEvent.MOUSE_MOVED,System.currentTimeMillis(),0,x,y,0,false));
        var img=render(p);
        int pixels=0;
        for(int i=84;i<700;i++)for(int j=580;j<606;j++)
            if((img.getRGB(i,j)&0xffffff)==CanvasPanel.CYAN)pixels++;
        if(pixels<50)throw new AssertionError("悬停未显示招式详情 "+label);
        save(label);
    }
    static void pickDex(int player,int... numbers){
        var search=panels[player].search;
        for(int number:numbers){
            search.setText(Integer.toString(number));
            click(player,110,313);
        }
        search.setText("");
    }
    static void checkWarehouseOrder(ArenaPanel panel){
        try{
            var field=ArenaPanel.class.getDeclaredField("visibleIds");
            field.setAccessible(true);
            var ids=(java.util.List<?>)field.get(panel);
            int previous=0;
            for(var id:ids){
                int dex=Roster.get((Integer)id).dex();
                if(dex<=previous)throw new AssertionError("图鉴顺序错误 "+previous+" / "+dex);
                previous=dex;
            }
            if(ids.isEmpty()||panel.search.getText().isEmpty()&&ids.size()!=Roster.DEX_COUNT)
                throw new AssertionError("仓库数量错误 "+ids.size());
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void escape(java.awt.Component component){
        var key=new java.awt.event.KeyEvent(component,java.awt.event.KeyEvent.KEY_PRESSED,0,0,
                java.awt.event.KeyEvent.VK_ESCAPE,(char)27);
        for(var listener:component.getKeyListeners()){
            listener.keyPressed(key);
            listener.keyPressed(key); // 长按不应连续退出
            listener.keyReleased(key);
        }
    }
    private static void wheel(ArenaPanel panel,double rotation){
        panel.dispatchEvent(new MouseWheelEvent(panel,MouseEvent.MOUSE_WHEEL,System.currentTimeMillis(),0,
                110,313,110,313,0,false,MouseWheelEvent.WHEEL_UNIT_SCROLL,1,(int)rotation,rotation));
    }
    private static void warehouseNavigation(){
        var p=panels[0];
        p.name.setText("仓库操作");click(0,395,653);
        try{
            var results=ArenaPanel.class.getDeclaredField("visibleIds");
            var page=ArenaPanel.class.getDeclaredField("page");
            results.setAccessible(true);page.setAccessible(true);
            var ids=(java.util.List<?>)results.get(p);
            wheel(p,-1);
            if(page.getInt(p)!=0)throw new AssertionError("首页向上越界");
            wheel(p,.5);
            if(page.getInt(p)!=0)throw new AssertionError("细滚轮过早翻页");
            wheel(p,.5);
            if(page.getInt(p)!=1)throw new AssertionError("细滚轮未累计");
            wheel(p,-1);
            p.search.setText("合众");
            for(int i=0;i<15;i++)wheel(p,1);
            if(page.getInt(p)!=12||!p.search.getText().equals("合众"))throw new AssertionError("筛选后末页越界");
            wheel(p,-1);
            if(page.getInt(p)!=11)throw new AssertionError("向上滚动未返回上一页");
            click(0,640,239);
            if(page.getInt(p)!=12)throw new AssertionError("滚轮与按钮页码不一致");
            p.search.setText("99999");wheel(p,1);wheel(p,-1);
            if(!ids.isEmpty()||page.getInt(p)!=0)throw new AssertionError("空结果翻页");
            System.out.println("PASS 仓库滚轮上下翻页、精细滚动、按钮衔接、筛选首末页和空结果");
            for(var q:java.util.Map.of("皮卡丘",25,"ＰｉＫａｃＨｕ",25,"＃０２５",25,"No. 025",25,
                    "Mr. Mime",122,"Farfetch’d",83,"Nidoran♀",29,"Nidoran♂",32,"魔尼尼",439).entrySet()){
                p.search.setText(q.getKey());
                if(!ids.equals(java.util.List.of(Roster.byDex(q.getValue()))))throw new AssertionError("搜索 "+q);
            }
            p.search.setText("皮卡丘");escape(p.search);
            if(!p.search.isVisible()||!p.search.getText().equals("皮卡丘"))throw new AssertionError("退出输入焦点");
            click(0,110,313);
            p.search.setText("a");click(0,640,239);
            if(page.getInt(p)!=1)throw new AssertionError("未翻页");
            click(0,930,294);click(0,940,74);click(0,956,207);
            if(!p.itemSearch.isVisible())throw new AssertionError("未打开道具");
            wheel(p,1);
            if(page.getInt(p)!=1)throw new AssertionError("子页滚动影响仓库");
            p.itemSearch.setText("生命宝珠");escape(p.itemSearch);escape(p);
            if(p.itemSearch.isVisible()||p.search.isVisible())throw new AssertionError("道具应返回携带设置");
            click(0,956,207);
            if(!p.itemSearch.isVisible())throw new AssertionError("携带设置丢失");
            escape(p);escape(p); // 道具 → 携带设置 → 配招
            click(0,223,72);click(0,130,585);escape(p); // 训练 → 性格 → 训练
            click(0,1010,586);
            if(!p.itemSearch.isVisible())throw new AssertionError("性格未返回训练");
            escape(p);escape(p); // 道具 → 训练 → 配招
            click(0,316,72);escape(p); // 能力值 → 配招
            if(p.search.isVisible())throw new AssertionError("跳过配招");
            escape(p);
            if(!p.search.isVisible()||!p.search.getText().equals("a")||page.getInt(p)!=1)
                throw new AssertionError("返回时未保留仓库筛选和页码");
            click(0,874,294);click(0,888,214);escape(p); // 训练 → 更换招式 → 训练
            if(p.search.isVisible())throw new AssertionError("跳过训练");
            escape(p);
            if(!p.search.isVisible())throw new AssertionError("训练未返回仓库");
            escape(p);
            if(!p.name.isVisible())throw new AssertionError("仓库未返回首页");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        System.out.println("PASS 中英文名、全角编号、英文标点、中文道具和 Esc 逐层返回，保留筛选与页码");
    }
    static void training()throws Exception{
        int id=Roster.byDex(445);
        var expected=new Training(16,java.util.List.of(6,252,0,0,0,252));
        SwingUtilities.invokeAndWait(()->{
            var p=panels[0];
            p.name.setText("训练测试");click(0,395,653);
            pickDex(0,445);
            click(0,914,631);click(0,395,653);
            click(0,875,293);
            if(p.search.isVisible())throw new AssertionError("训练页未隐藏搜索框");
            save("training-empty");
            click(0,130,585);
            p.dispatchEvent(new MouseEvent(p,MouseEvent.MOUSE_MOVED,System.currentTimeMillis(),0,854,368,0,false));
            save("natures");
            click(0,854,368); // 速度上升、特攻下降
            click(0,573,252); // 物攻拉满
            click(0,260,468);
            p.dispatchEvent(new MouseEvent(p,MouseEvent.MOUSE_DRAGGED,System.currentTimeMillis(),
                    MouseEvent.BUTTON1_DOWN_MASK,425,468,0,false));
            p.dispatchEvent(new MouseEvent(p,MouseEvent.MOUSE_RELEASED,System.currentTimeMillis(),
                    0,425,468,1,false,MouseEvent.BUTTON1));
            click(0,512,468);
            p.dispatchEvent(new MouseEvent(p,MouseEvent.MOUSE_MOVED,System.currentTimeMillis(),0,308,198,0,false));
            p.dispatchEvent(new java.awt.event.MouseWheelEvent(p,MouseEvent.MOUSE_WHEEL,
                    System.currentTimeMillis(),0,308,198,0,false,java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL,1,-1));
            save("training-508"); // 滚轮给 HP 加 4 点
            click(0,512,198);click(0,512,198); // 只剩 2 点
            click(0,512,306); // 总额耗尽
            click(0,426,198);click(0,574,198); // 只能回填 1 点
            save("training-remainder");
            click(0,100,468);
            click(0,1010,586);
            if(!p.itemSearch.isVisible()||p.search.isVisible())throw new AssertionError("道具搜索框");
            click(0,578,219);
            save("items");
            click(0,223,139); // 全部
            for(int i=0;i<(HeldItem.ALL.size()-1)/15;i++)click(0,323,575);
            save("items-last");
            click(0,929,138);save("items-unova");
            click(0,581,214);save("items-drive");
            click(0,1005,138);save("items-gems");
            click(0,320,575);save("items-gems-last");
            p.itemSearch.setText("进化辉石");save("items-eviolite");
            p.itemSearch.setText("Flying Gem");save("items-flying-gem");
            p.itemSearch.setText("不存在");save("items-empty");
            p.itemSearch.setText("＃２７５");save("items-id");
            p.itemSearch.setText("life orb");save("items-search");
            click(0,900,574);
            if(p.itemSearch.isVisible())throw new AssertionError("选择道具后搜索框未关闭");
            save("training");
            click(0,888,214); // 转到配招，再从能力值返回训练
            click(0,309,306);click(0,316,72);
            save("training-stats");
            click(0,750,129);click(0,980,652);
            if(!p.search.isVisible())throw new AssertionError("训练保存未返回仓库");
            click(0,873,294);click(0,558,137);click(0,929,581);click(0,825,650); // 取消清零和取下道具
            p.search.setText("445");click(0,110,313);
            click(0,612,596);click(0,760,124); // 仓库未入队也可以训练
            click(0,561,140);click(0,681,651);click(0,989,656); // 撤销清零
            click(0,914,631);
        });
        var saved=new TeamStore("训练测试");saved.read();
        if(saved.size()!=0||!saved.build(id).training().equals(expected)||saved.build(id).itemId()!=270)
            throw new AssertionError("满额训练或撤销、取消失败 "+saved.build(id));
        if(!java.util.Arrays.equals(StatsView.values(saved.build(id)),new int[]{184,182,115,90,105,169}))
            throw new AssertionError("努力值、性格预览数值错误");
        SwingUtilities.invokeAndWait(()->{
            var p=panels[0];
            click(0,395,653);pickDex(0,445);click(0,874,291);
            click(0,571,251);click(0,564,142); // 单项清零、全部清零
            click(0,929,580);
            click(0,976,653);click(0,910,633);
            p.name.setText("星旅人");
        });
        saved.read();
        if(saved.size()!=1||!saved.build(id).training().equals(Training.DEFAULT.withNature(16))||saved.build(id).itemId()!=0)
            throw new AssertionError("清零应保留性格");
        System.out.println("PASS 训练页：性格矩阵、拖动、单项与总上限、配招切换、取消、撤销、仓库存档");
        System.out.println("PASS 150 个携带道具图标、翻页、搜索、佩戴、取消、配招及取下");
    }
    static void unovaBattle(){
        var keys=java.util.List.of("kyurem-black","reshiram","serperior","samurott");
        for(int size:new int[]{2,4}){
            var units=new java.util.ArrayList<State.Unit>();
            for(int i=0;i<size;i++){
                var b=Loadout.defaults(Roster.byKey(keys.get(i)));
                var m=new State.Member(b,b.stat(Training.Stat.HP),"",b.moves().stream().map(Roster.Move::uses).toList());
                units.add(new State.Unit(i,"训练师"+i,true,true,false,0,java.util.List.of(m)));
            }
            for(int me=0;me<size;me++){
                var panel=panels[me];
                var s=new State("00000",size,State.Phase.BATTLE,2,-1,-1,me,units,java.util.List.of(),6);
                panel.update(null,State.decode(s.encode()));
                render(panel);save("unova-"+size+"-"+me,me);panel.leave();
            }
        }
    }
    static void ejectButton(){
        var panel=panels[0];
        var party=new java.util.ArrayList<State.Member>();
        for(int dex:new int[]{445,25,7}){
            var build=Loadout.defaults(Roster.byDex(dex)).equip(dex==445?HeldItem.EJECT_BUTTON:0);
            party.add(new State.Member(build,build.stat(Training.Stat.HP),"",build.moves().stream().map(Roster.Move::uses).toList()));
        }
        var a=new State.Unit(0,"训练师甲",true,true,false,0,party);
        var b=new State.Unit(1,"训练师乙",true,true,false,0,java.util.List.of(party.get(1)));
        panel.update(null,new State("00000",2,State.Phase.BATTLE,2,-1,-1,0,java.util.List.of(a,b),java.util.List.of(),6));
        click(0,823,155);
        save("items-eject");
        try{
            var pending=ArenaPanel.class.getDeclaredField("pivotAction");pending.setAccessible(true);
            if(!"ACT\t2\t0\t1".equals(pending.get(panel)))throw new AssertionError("逃脱按键应预选接替者");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        panel.leave();
        System.out.println("PASS 逃脱按键携带者选招后预选后备");
    }
    static void formBattle(){
        var p=panels[0];
        var units=new java.util.ArrayList<State.Unit>();
        int i=0;
        for(String key:java.util.List.of("giratina-origin","shaymin-sky","rotom-heat","arceus-fire")){
            var b=Loadout.defaults(Roster.byKey(key));
            var m=new State.Member(b,b.stat(Training.Stat.HP),"",b.moves().stream().map(Roster.Move::uses).toList());
            units.add(new State.Unit(i,"星旅人"+i,true,true,false,0,java.util.List.of(m)));
            i++;
        }
        p.update(null,new State("20557",4,State.Phase.BATTLE,2,-1,-1,0,units,java.util.List.of(),6));
        save("forms-battle");
        p.leave();
    }
    static void formWarehouse()throws Exception{
        var dir=java.nio.file.Path.of(System.getProperty("starisles.saves"));
        var previous=dir.resolve("44.v2.team");
        String v2="rotom:435,247,351,466:1:0,0,0,0,0,0:0,70,236";
        java.nio.file.Files.writeString(previous,v2);
        var store=new TeamStore("D");store.read();
        if(store.build(Roster.byDex(479)).itemId()!=236)throw new AssertionError("旧版白金编号被重复转换");
        store.write();store=new TeamStore("D");store.read();
        if(!java.nio.file.Files.readString(previous).equals(v2))throw new AssertionError("改动了原存档");
        var old=dir.resolve("46.v2.1-557.team");
        var first=Loadout.defaults(Roster.byKey("rotom-heat")).equip(234).train(Training.DEFAULT.withEv(Training.Stat.SPEED,4));
        String legacy=Loadout.encodeParty(java.util.List.of(first,Loadout.defaults(Roster.byKey("rotom-wash")),
                Loadout.defaults(Roster.byKey("castform-snowy")),Loadout.defaults(Roster.byKey("arceus-mystery")),
                Loadout.defaults(Roster.byKey("giratina-origin")).equip(Forms.ORB)));
        java.nio.file.Files.writeString(old,legacy);
        var converted=new TeamStore("F");converted.read();converted.write();converted.read();
        if(converted.size()!=4||converted.at(0)!=Roster.byDex(479)||converted.at(1)!=Roster.byDex(351)
                ||converted.at(2)!=Roster.byDex(493)||converted.at(3)!=Roster.byKey("giratina-origin")
                ||converted.current(479).itemId()!=234||converted.current(479).training().used()!=4
                ||!java.nio.file.Files.readString(old).equals(legacy))throw new AssertionError("旧形态队伍迁移");
        SwingUtilities.invokeAndWait(()->{
            var p=panels[0];
            p.name.setText("形态测试");click(0,395,653);checkWarehouseOrder(p);
            p.search.setText("#479");checkWarehouseOrder(p);
            click(0,110,313);click(0,500,599);save("forms-rotom");
            click(0,452,372);click(0,806,372);click(0,504,429);save("forms-room");
            click(0,800,372);save("forms-heat");
            click(0,955,78);checkWarehouseOrder(p);
            p.search.setText("形态");checkWarehouseOrder(p);save("forms-only");
            p.search.setText("代欧奇希斯");click(0,110,313);click(0,500,599);
            click(0,500,430);save("forms-deoxys");click(0,955,78);
            p.search.setText("代欧奇希斯攻击");checkWarehouseOrder(p);click(0,620,600);
            save("forms-stats");click(0,883,127);
            p.search.setText("阿尔宙斯");click(0,110,313);click(0,500,599);
            click(0,451,370);click(0,873,575);click(0,947,617);save("forms-arceus");
            p.search.setText("201");click(0,500,599);click(0,410,354);save("forms-unown");
            click(0,955,78);
            p.search.setText("???");click(0,110,313);
            click(0,910,636);p.name.setText("星旅人");
        });
        var team=new TeamStore("形态测试");team.read();
        if(team.size()!=3||team.at(0)!=Roster.byKey("rotom-heat")||!team.current(479).ids().contains(315)
                ||team.at(1)!=Roster.byKey("deoxys-attack")||team.at(2)!=Roster.byKey("arceus-fire")
                ||team.current(201).species()!=Roster.byKey("unown-f")||team.forms.lettersSeen()!=2)
            throw new AssertionError("形态操作或存档失败 "+team.encode());
        team.forms.investigate(Forms.Appliance.NONE,true);team.syncForm(479);
        if(!team.current(479).equals(Loadout.defaults(Roster.byDex(479))))throw new AssertionError("脱离电器未还原招式");
        System.out.println("PASS 649 个仓库位置、旧形态迁移、隐藏房间与陨石、石板配置、遗迹遭遇和读档");
    }
    static void unovaWarehouse()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            var p=panels[0];
            p.name.setText("合众训练师");click(0,395,653);
            p.search.setText("合众");checkWarehouseOrder(p);save("unova");
            for(String key:new String[]{"＃０４９４","Snivy","捷克罗姆","酋雷姆"}){
                p.search.setText(key);checkWarehouseOrder(p);click(0,110,313);
            }
            click(0,500,599);click(0,450,371);save("unova-splice");click(0,955,78);
            p.search.setText("盖诺赛克特");click(0,110,313);click(0,500,599);
            click(0,450,371);click(0,146,218);click(0,873,575);save("unova-drive");click(0,947,617);
            click(0,910,636);p.name.setText("星旅人");
        });
        var saved=new TeamStore("合众训练师");saved.read();
        if(saved.size()!=4||saved.at(0)!=Roster.byDex(494)||saved.at(1)!=Roster.byDex(495)
                ||saved.at(2)!=Roster.byKey("kyurem-black")||saved.at(3)!=Roster.byKey("genesect-douse"))
            throw new AssertionError("合众仓库合体和卡带 "+saved.encode());
        saved.splice(0);saved.learnSword();saved.write();
        saved=new TeamStore("合众训练师");saved.read();
        if(saved.at(4)!=Roster.byDex(644)||saved.current(647).species()!=Roster.byKey("keldeo-resolute"))
            throw new AssertionError("分离和觉悟形态存档");
        var sword=saved.current(647);
        saved.apply(sword.put(sword.ids().indexOf(548),14),-1);
        if(saved.current(647).species()!=Roster.byDex(647))throw new AssertionError("忘记神秘之剑");
        System.out.println("PASS 合众搜索、编队、合体及分离、卡带、神秘之剑、存档往返");
    }
    static void expandedWarehouse()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            var p=panels[0];
            p.name.setText("全国图鉴");click(0,395,653);
            if(!p.search.isVisible())throw new AssertionError("仓库搜索未显示");
            p.search.setText("491");click(0,620,600);
            if(p.search.isVisible())throw new AssertionError("搜索框遮挡能力值");
            save("stats");click(0,883,127);
            if(!p.search.isVisible()||!p.search.getText().equals("491"))throw new AssertionError("查看后未恢复筛选");
            p.search.setText("");
            render(p);
            p.dispatchEvent(new MouseEvent(p,MouseEvent.MOUSE_PRESSED,System.currentTimeMillis(),
                    0,110,313,1,false,MouseEvent.BUTTON3));
            if(p.search.isVisible())throw new AssertionError("右键未打开能力值");
            click(0,362,570);click(0,883,127);
            checkWarehouseOrder(p);
            save("national-first");
            click(0,110,313);
            p.search.setText("001");click(0,110,313);
            p.search.setText("999");click(0,110,313);
            for(String query:new String[]{"百变怪","#025","Unown","013","烈空坐"}){
                p.search.setText(query);click(0,110,313);
            }
            click(0,922,292);
            if(p.search.isVisible())throw new AssertionError("搜索框遮挡配招页");
            click(0,138,480);save("one-move");click(0,938,611);
            click(0,922,344);click(0,807,73);click(0,510,135);hoverMove(510,135,"added-moves");
            click(0,1000,74);click(0,192,130);click(0,735,134);click(0,435,375);save("held-items");
            click(0,960,74);click(0,938,611);
            p.search.setText("电");checkWarehouseOrder(p);save("search-type");
            click(0,410,238);
            for(int i=1;i<55;i++){
                click(0,640,240);
                if(i==3)save("national-dex");
            }
            save("national-last");p.search.setText("#493");click(0,110,313);
            click(0,925,543);click(0,538,74);
            hoverMove(518,397,"move-priority");
            click(0,775,610);
            click(0,910,636);
            if(p.search.isVisible()||!p.search.getText().isEmpty())throw new AssertionError("搜索条件未重置");
            p.name.setText("星旅人");
        });
        TeamStore saved=new TeamStore("全国图鉴");saved.read();
        int[] dex={132,25,201,13,384,493};
        if(saved.size()!=dex.length)throw new AssertionError("仓库加入数量错误 "+saved.encode());
        for(int i=0;i<dex.length;i++)
            if(i==1){
                var edited=saved.build(saved.at(i));
                if(edited.ids().get(0)!=104||edited.profile().item()!=157||edited.profile().friendship()!=255||
                        edited.profile().gender()!=2)throw new AssertionError("新增配招与携带设置未保存 "+edited);
            }else if(!saved.build(saved.at(i)).equals(Loadout.defaults(Roster.byDex(dex[i]))))
                throw new AssertionError("搜索或配招错误 "+saved.encode());
        System.out.println("PASS 仓库 42 页、中文/英文/编号搜索、空结果、新增招式与携带设置、单招与三招存档");
    }
    static void expandedDuel(int port)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            for(var p:panels)p.leave();
            panels[0].launchLocal("全国图鉴",port,2,null,null);
        });
        waitUntil(s->s.self().party().size()==6,1);
        SwingUtilities.invokeAndWait(()->panels[1].launchLocal("新队伍",port,2,get(0).code(),null));
        waitUntil(s->s.units().size()==2,2);
        checkPreparation(2);
        SwingUtilities.invokeAndWait(()->{
            panels[1].search.setText("493");click(1,110,313);
        });
        waitUntil(s->s.at(1).party().size()==1&&s.at(1).pet().dex()==493,2);
        SwingUtilities.invokeAndWait(()->{click(0,920,632);click(1,920,632);});
        waitUntil(s->s.phase()==State.Phase.BATTLE,2);
        SwingUtilities.invokeAndWait(()->{
            click(0,985,631);click(1,985,631);save("single-slot");
            click(0,842,508);click(0,830,173);
            click(1,851,584);click(1,235,335);
        });
        waitUntil(s->s.round()==2&&s.at(0).pet().dex()==493&&s.at(0).pp().size()==4,2);
        finishPlayback(2);
        SwingUtilities.invokeAndWait(()->{
            save("transformed");
            click(0,67,665);click(0,383,365);
            click(1,851,584);click(1,235,335);
        });
        waitUntil(s->s.round()==3&&s.at(0).pet().dex()==201&&s.at(0).pp().size()==1,2);
        finishPlayback(2);
        SwingUtilities.invokeAndWait(()->save("unown"));
        System.out.println("PASS 新精灵双端对战、空槽、复制四招、换回单招");
    }
    static void configure()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            var p=panels[0];p.name.setText("存档甲");
            click(0,395,653);
            pickDex(0,389,392,395);
            click(0,925,343);click(0,200,254);
            hoverMove(510,135,"move-effect");
            click(0,510,135);save("moves");
            click(0,305,74);save("stats-editor");click(0,880,128);
            hoverMove(153,358,"move-equipped");
            click(0,938,611);
            save("warehouse");
            click(0,910,636);
        });
        TeamStore first=new TeamStore("存档甲");first.read();
        if(first.size()!=3||first.at(2)!=Roster.byDex(392)||first.build(Roster.byDex(392)).ids().get(0)!=7)
            throw new AssertionError("队伍顺序或配招未恢复 "+first.encode());
        TeamStore other=new TeamStore("存档乙");other.read();
        if(other.size()!=0)throw new AssertionError("不同昵称串档");
        SwingUtilities.invokeAndWait(()->{
            click(0,395,653);click(0,923,393);click(0,730,615);click(0,925,636);
            panels[0].name.setText("星旅人");
        });
        System.out.println("PASS 本机仓库：配置技能、第三位排序、存档重读和昵称隔离");
    }
    static void recall(){
        var panel=panels[0];
        var pet=new State.Member(Roster.byDex(395),159,"",java.util.List.of(5,20,10,20));
        var foe=new State.Member(Roster.byDex(392),32,"",java.util.List.of(15,30,5,20));
        var faint=new State.Member(Roster.byDex(392),0,"",foe.pp());
        var next=new State.Member(Roster.byDex(389),170,"",java.util.List.of(15,10,15,10));
        var self=new State.Unit(0,"晨风",true,true,false,0,java.util.List.of(pet));
        var target=new State.Unit(1,"晚霞",true,true,false,0,java.util.List.of(foe,next));
        var after=new State.Unit(1,"晚霞",true,true,false,1,java.util.List.of(faint,next));
        panel.update(null,new State("18362",2,State.Phase.BATTLE,1,40000,-1,0,java.util.List.of(self,target),java.util.List.of()));
        var messages=java.util.List.of(
             new State.Event(0,1,0,"A1 帝王拿波 使用了水炮！",State.Kind.ACTION,Roster.byDex(395)),
             new State.Event(0,1,-32,"效果绝佳！B1 烈焰猴损失了 32 点 HP。"),
             new State.Event(1,1,0,"倒下",State.Kind.FAINT,Roster.byDex(392)),
             new State.Event(1,1,0,"补位",State.Kind.DEPLOY,Roster.byDex(389)));
        panel.update(null,new State("18362",2,State.Phase.BATTLE,2,47200,-1,0,java.util.List.of(self,after),messages));
        time+=1_799_000_000L;render(panel);
        if(panel.playback.event().kind()!=State.Kind.ACTION)throw new AssertionError("文字提前结束");
        time+=1_000_000L;render(panel);time+=500_000_000L;save("effect");
        click(0,134,530);render(panel);
        if(panel.playback.event().kind()!=State.Kind.DAMAGE)throw new AssertionError("攻击动画被跳过");
        time+=100_000_000L;render(panel);time+=510_000_000L;save("recall-glow");
        if(panel.playback.visible(1,.3).species()!=Roster.byDex(392))throw new AssertionError("补位过早");
        time+=330_000_000L;save("recall-beam");
        time+=150_000_000L;save("recall-close");
        click(0,200,560);click(0,200,560);
        time+=629_000_000L;render(panel);
        if(panel.playback.event().kind()!=State.Kind.FAINT)throw new AssertionError("倒下动画被跳过");
        time+=1_000_000L;render(panel);
        if(panel.playback.visible(1,.1).species()!=Roster.byDex(389))throw new AssertionError("未显示后备");
        time+=1_800_000_000L;render(panel);
        if(panel.playback.active())throw new AssertionError("旁白未结束");
        panel.leave();
        System.out.println("PASS 旁白：1.8 秒、快速点击、不可跳过的退场与补位");
    }
    private static void selfTarget()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            for(int i=0;i<4;i++){
                for(int j=get(i).self().party().size()-1;j>=0;j--)click(i,1030,293+j*50);
                panels[i].search.setText("212");
            }
        });
        waitUntil(s->s.units().stream().allMatch(u->u.party().isEmpty()),4);
        SwingUtilities.invokeAndWait(()->{
            for(int i=0;i<4;i++)click(i,110,313);
        });
        waitUntil(s->s.units().stream().allMatch(u->u.party().size()==1),4);
        SwingUtilities.invokeAndWait(()->{for(int i=0;i<4;i++)click(i,915,633);});
        waitUntil(s->s.phase()==State.Phase.BATTLE,4);
        opening(4);
        SwingUtilities.invokeAndWait(()->{
            for(int i=0;i<4;i++){
                click(i,930,622);
                int column=i/2;
                if(i%2==0) click(i,147+266*column,354);
                else click(i,707+266*column,371);
            }
        });
        waitUntil(s->s.round()==2,4);
        for(int i=0;i<4;i++){
            int seat=i;
            if(get(0).events().stream().noneMatch(e->e.from()==seat&&e.kind()==State.Kind.ACTION&&e.to()==seat))
                throw new AssertionError("自身招式目标不正确");
        }
        System.out.println("PASS 2v2: 四名玩家均能通过精灵或状态栏选择自己使用剑舞");
    }
    private static void allyTarget()throws Exception{
        finishPlayback(4);
        SwingUtilities.invokeAndWait(()->{
            for(int i=0;i<4;i++){
                click(i,150,610); // 子弹拳
                var mate=ArenaPanel.DoubleSlot.of(i,i^2);
                if(i%2==0)click(i,mate.x(),mate.impact());
                else click(i,mate.hudX()+125,mate.hudY()+48);
            }
        });
        waitUntil(s->s.round()==3,4);
        for(int i=0;i<4;i++){
            int seat=i;
            if(get(i).events().stream().noneMatch(e->e.kind()==State.Kind.DAMAGE&&e.from()==seat
                    &&e.to()==(seat^2)&&e.change()<0))throw new AssertionError("队友目标或伤害不正确 "+seat);
        }
        System.out.println("PASS TCP 四个视角均可点击同伴精灵或血条，子弹拳命中对应队友");
    }
    private static void surrenderVote()throws Exception{
        finishPlayback(4);
        for(boolean agree:new boolean[]{false,true}){
            SwingUtilities.invokeAndWait(()->{
                click(2,1045,30);click(2,465,455);
            });
            waitUntil(s->s.contest().surrender()==switch(s.me()){
                case 0 -> State.Surrender.REQUEST;
                case 2 -> State.Surrender.WAITING;
                default -> State.Surrender.TEAM;
            },4);
            SwingUtilities.invokeAndWait(()->{
                if(!agree){
                    save("surrender-vote");
                    save("surrender-waiting",2);
                }
                click(0,agree?635:415,412);
            });
            if(!agree)waitUntil(s->s.phase()==State.Phase.BATTLE&&s.contest().surrender()==State.Surrender.TEAM,4);
        }
        waitUntil(s->s.phase()==State.Phase.END&&s.winner()==1&&s.events().size()==1
                &&s.events().get(0).text().contains("投降"),4);
        System.out.println("PASS TCP 四端设置菜单、队友拒绝后继续、再次投票一致通过与同步判负");
    }
    private static void restore(int port)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            for(var p:panels)p.leave();
            panels[0]=new ArenaPanel(()->time);
            panels[0].setSize(1120,700);
            panels[0].launchLocal("存档甲",port,2,null,null);
        });
        waitUntil(s->s.self().party().size()==3,1);
        checkPreparation(1);
        SwingUtilities.invokeAndWait(()->{
            click(0,982,393);
            panels[1].launchLocal("存档乙",port,2,get(0).code(),null);
        });
        waitUntil(s->s.at(0).pet().dex()==392&&s.at(0).current().moves().get(0).id()==7&&s.units().size()==2,2);
        checkPreparation(2);
        SwingUtilities.invokeAndWait(()->{
            click(0,873,293);click(0,571,198); // HP 252
            click(0,134,585);click(0,370,368); // 固执
            click(0,1021,584);panels[0].itemSearch.setText("讲究围巾");click(0,900,574);
            click(0,983,650);
        });
        waitUntil(s->s.at(0).current().build().training().natureId()==11
                &&s.at(0).current().maxHp()==183&&s.at(0).hp()==183&&s.at(0).current().itemId()==287,2);
        SwingUtilities.invokeAndWait(()->pickDex(1,389));
        waitUntil(s->s.at(1).party().size()==1,2);
        SwingUtilities.invokeAndWait(()->{click(0,920,632);click(1,920,632);});
        waitUntil(s->s.phase()==State.Phase.BATTLE,2);
        opening(2);
        SwingUtilities.invokeAndWait(()->{
            click(0,841,360);click(0,830,173);
            click(1,847,584);click(1,830,173);
        });
        // 火焰拳击中要害可能直接结束对战，此时不进入第二回合。
        waitUntil(s->(s.round()==2||s.phase()==State.Phase.END&&s.at(1).current().hp()==0)
                &&s.at(0).pp().get(0)==14,2);
        if(get(0).events().stream().noneMatch(e->e.text().contains("火焰拳")))throw new AssertionError("未使用自定义配招");
        finishPlayback(2);
        if(get(0).phase()==State.Phase.BATTLE){
            if(get(0).at(0).current().usable(1)||get(1).at(0).current().usable(1))throw new AssertionError("锁招未同步");
            SwingUtilities.invokeAndWait(()->save("items-battle"));
        }
        System.out.println("PASS 读档联机：重建客户端、训练同步、双方看到火焰拳并实际结算");
    }
    private static void duel(int port)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            for(var p:panels)p.leave();
            panels[0].launchLocal("晨风",port,2,null,null);
        });
        waitUntil(s->s.size()==2,1);
        SwingUtilities.invokeAndWait(()->panels[1].launchLocal("晚霞",port,2,get(0).code(),null));
        waitUntil(s->s.units().size()==2,2);
        checkPreparation(2);
        SwingUtilities.invokeAndWait(()->{
            pickDex(0,395,487,392);
            pickDex(1,392,483);
        });
        waitUntil(s->s.at(0).party().size()==3&&s.at(1).party().size()==2,2);
        SwingUtilities.invokeAndWait(()->{click(0,920,632);click(1,920,632);});
        waitUntil(s->s.phase()==State.Phase.BATTLE,2);
        opening(2);
        SwingUtilities.invokeAndWait(()->{
            save("duel");
            if(folder!=null)try{ImageIO.write(render(panels[1]),"png",new File(folder,"duel-guest.png"));}
            catch(IOException e){throw new UncheckedIOException(e);}
            click(0,848,434);click(0,830,173);
            click(1,848,434);click(1,228,146);
        });
        waitUntil(s->s.round()==2&&s.at(0).pp().get(1)==19&&s.at(1).pp().get(1)==29,2);
        finishPlayback(2);
        SwingUtilities.invokeAndWait(()->{
            click(0,67,665);click(0,715,250);
            click(1,67,665);click(1,715,250);
        });
        waitUntil(s->s.round()==3&&s.at(0).pet().dex()==487&&s.at(1).pet().dex()==483,2);
        finishPlayback(2);
        SwingUtilities.invokeAndWait(()->save("duel-swap"));
        System.out.println("PASS 1v1: 双端近景背面、远景精灵和血条选敌");
    }
    private static void replacementDuel(int port)throws Exception{
        SwingUtilities.invokeAndWait(()->{
            for(var p:panels)p.leave();
            panels[0].launchLocal("补位甲",port,2,null,null);
        });
        waitUntil(s->s.size()==2,1);
        SwingUtilities.invokeAndWait(()->panels[1].launchLocal("补位乙",port,2,get(0).code(),null));
        waitUntil(s->s.units().size()==2,2);
        checkPreparation(2);
        SwingUtilities.invokeAndWait(()->{
            pickDex(0,292,389,395,445,448,25);
            pickDex(1,392);
        });
        waitUntil(s->s.at(0).party().size()==6&&s.at(1).party().size()==1,2);
        SwingUtilities.invokeAndWait(()->{click(0,920,632);click(1,920,632);});
        waitUntil(s->s.phase()==State.Phase.BATTLE,2);
        SwingUtilities.invokeAndWait(()->{
            click(0,985,631);click(1,985,631);
            click(0,847,584);click(0,228,335);
            click(1,847,584);click(1,830,173); // 燕返击倒脱壳忍者
        });
        waitUntil(s->s.phase()==State.Phase.REPLACE&&s.at(0).needsReplacement(),2);
        finishPlayback(2);
        SwingUtilities.invokeAndWait(()->{
            save("replacement");
            click(0,350,240); // 倒下的精灵不可选
            click(0,823,150);save("replacement-field");
            click(0,743,522);click(0,350,365); // 跳过第二只，指定第三只帝王拿波
        });
        waitUntil(s->s.phase()==State.Phase.BATTLE&&s.round()==2&&s.at(0).active()==2,2);
        for(int i=0;i<2;i++){
            var s=get(i);
            if(s.at(0).locked()||s.at(0).pet().dex()!=395||s.events().size()!=1||
                    s.events().get(0).kind()!=State.Kind.DEPLOY)throw new AssertionError("补位未同步");
        }
        finishPlayback(2);
        SwingUtilities.invokeAndWait(()->{click(0,848,434);click(0,830,173);});
        waitUntil(s->s.at(0).locked()&&s.round()==2,2);
        System.out.println("PASS 1v1 倒下后查看战场、指定第三只、双端同步、正常选招");
    }
    public static void main(String[] args) throws Exception{
        System.setProperty("starisles.saves",java.nio.file.Files.createTempDirectory("starisles-test-").toString());
        if(args.length>0){folder=new File(args[0]);folder.mkdirs();}
        checkDoubles();
        checkDetails();
        migratedTeams();
        SwingUtilities.invokeAndWait(UiTest::checkArt);
        SwingUtilities.invokeAndWait(UiTest::checkScenes);
        SwingUtilities.invokeAndWait(UiTest::previewTeams);
        try(var server=new ServerMain(InetAddress.getByName("127.0.0.1"),0)){
            Thread t=new Thread(()->{try{server.serve();}catch(IOException e){throw new UncheckedIOException(e);}});
            t.start();
            try{
                SwingUtilities.invokeAndWait(()->{
                    for(int i=0;i<4;i++){
                        var p=panels[i]=new ArenaPanel(()->time);
                        p.setSize(1120,700);
                    }
                    recall();
                    formBattle();
                    unovaBattle();
                    ejectButton();
                });
                SwingUtilities.invokeAndWait(UiTest::warehouseNavigation);
                training();
                formWarehouse();
                unovaWarehouse();
                expandedWarehouse();
                configure();
                SwingUtilities.invokeAndWait(()->{
                    save("home");click(0,553,645);save("help");click(0,490,574);
                    panels[0].port.setText(""+server.port());
                    click(0,800,564);
                });
                waitUntil(s->s.units().size()==1,1);
                for(int i=1;i<4;i++){
                    int j=i;
                    SwingUtilities.invokeAndWait(()->{
                        var p=panels[j];click(j,932,100);
                        p.port.setText(""+server.port());p.name.setText("同学"+j);
                        p.code.setText(get(0).code());click(j,800,564);
                    });
                    waitUntil(s->s.units().size()==j+1,j+1);
                }
                checkPreparation(4);
                WeatherUiTest.lobby();
                SwingUtilities.invokeAndWait(()->{
                    checkWarehouseOrder(panels[0]);
                    pickDex(0,389,392,395,487,480);
                    pickDex(1,483);pickDex(2,395);pickDex(3,484);
                    click(0,270,410); // 全国图鉴第 6 只
                    click(0,640,240);click(0,640,240);
                });
                waitUntil(s->s.at(1).pet().dex()==483&&s.at(3).pet().dex()==484&&s.at(0).party().size()==6,4);
                SwingUtilities.invokeAndWait(()->{save("last-page");click(0,978,545);});
                waitUntil(s->s.at(0).pet().dex()==6,4);
                SwingUtilities.invokeAndWait(()->{
                    click(0,1030,295);click(0,470,240);save("warehouse-2");click(0,470,240);
                });
                waitUntil(s->s.at(0).party().size()==5,4);
                SwingUtilities.invokeAndWait(()->{
                    pickDex(0,482);
                    for(int i=1;i<4;i++)click(i,960,634);
                });
                waitUntil(s->s.at(0).party().size()==6&&s.at(3).ready(),4);
                SwingUtilities.invokeAndWait(()->{save("lobby");click(0,960,634);});
                waitUntil(s->s.phase()==State.Phase.BATTLE,4);
                opening(4);
                int firstScene=get(0).backgroundId();
                SwingUtilities.invokeAndWait(()->{save("battle");
                    if(folder!=null)for(int i=1;i<4;i++)try{
                        ImageIO.write(render(panels[i]),"png",new File(folder,"battle-"+i+".png"));
                    }catch(IOException e){throw new UncheckedIOException(e);}
                    click(0,842,504);save("reserves");click(0,715,250);});
                waitUntil(s->s.at(0).locked(),4);
                SwingUtilities.invokeAndWait(()->save("waiting"));
                for(int r=1;r<=80;r++){
                    int turn=get(0).round();
                    SwingUtilities.invokeAndWait(()->{
                        for(int i=0;i<4;i++){
                            State s=get(i);if(!s.self().alive()||s.self().locked())continue;
                            if(turn==1 && i!=0)click(i,i==2?430:930,610);
                            int opp=(i+1)%2;
                            if(turn>1){
                                int attack=0;
                                while(attack<4&&s.self().pp().get(attack)==0)attack++;
                                if(attack<4&&s.self().current().moves().get(attack).ally())opp=i%2;
                            }
                            int target=s.at(opp).alive()?opp:opp+2;
                            if(turn==1 && i%2==1)target=2;
                            boolean ally=i%2==target%2;
                            boolean card=(i+turn)%2==0;
                            int x=147+266*(target/2)+(card==ally?560:0);
                            int y=card?(ally?372:136):(ally?354:172);
                            click(i,x,y);
                        }
                    });
                    waitUntil(s->s.round()>turn||s.phase()!=State.Phase.BATTLE,4);
                    for(int i=0;i<4;i++)if(get(i).backgroundId()!=firstScene)
                        throw new AssertionError("换人或回合结算改变了战场");
                    finishPlayback(4);
                    while(get(0).phase()==State.Phase.REPLACE){
                        var self=get(0).self();
                        if(!self.needsReplacement())throw new AssertionError("本局只有房主带后备");
                        SwingUtilities.invokeAndWait(()->{
                            for(int j=self.party().size()-1;j>=0;j--)if(self.party().get(j).hp()>0){
                                click(0,350+j%2*347,240+j/2*123);break;
                            }
                        });
                        waitUntil(s->s.at(0).active()!=self.active()||s.phase()==State.Phase.END,4);
                        finishPlayback(4);
                    }
                    if(turn==1){
                        waitUntil(s->s.at(0).pet().dex()==392,4);
                        SwingUtilities.invokeAndWait(()->{save("turn");click(0,996,504);save("log");click(0,810,128);});
                    }
                    if(get(0).phase()==State.Phase.END)break;
                }
                waitUntil(s->s.phase()==State.Phase.END,4);
                SwingUtilities.invokeAndWait(()->{save("end");click(0,157,633);});
                waitUntil(s->s.phase()==State.Phase.LOBBY,4);
                checkPreparation(4);
                selfTarget();
                if(get(0).backgroundId()==firstScene)throw new AssertionError("2v2 再战没有换图");
                System.out.println("PASS 2v2 四端整局同步，再战换图 "+firstScene+" -> "+get(0).backgroundId());
                allyTarget();
                surrenderVote();
                restore(server.port());
                duel(server.port());
                expandedDuel(server.port());
                replacementDuel(server.port());
                WeatherUiTest.hiddenOptions();WeatherUiTest.abilityOptions();
                WeatherUiTest.duelWeather(server.port());
                System.out.println("PASS Swing: 建房、加入、翻页、编队、首发、换人、四人出招、战斗结束、返回房间");
            }finally{SwingUtilities.invokeAndWait(()->{for(var p:panels)if(p!=null)p.leave();});}
        }
    }
}
