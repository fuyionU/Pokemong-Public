package arena.client;

import javax.swing.SwingUtilities;
import arena.model.Roster;
import arena.model.State;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import static java.awt.event.KeyEvent.*;
import static arena.client.UiTest.*;

/** Exercise actual Room results and the transparent paint path, without a display. */
public class StarbrookTest {
    private static void tap(ArenaPanel panel,int key){
        for(var listener:panel.getKeyListeners()){
            listener.keyPressed(new KeyEvent(panel,KEY_PRESSED,0,0,key,CHAR_UNDEFINED));
            listener.keyReleased(new KeyEvent(panel,KEY_RELEASED,0,0,key,CHAR_UNDEFINED));
        }
    }
    private static BufferedImage frame(ArenaPanel panel){
        var img=new BufferedImage(1280,720,BufferedImage.TYPE_INT_ARGB);
        var g=img.createGraphics();
        g.translate(BattleCanvas.MARGIN_X,BattleCanvas.MARGIN_Y);
        try{panel.render(g);}finally{g.dispose();}
        return img;
    }
    private static void checkCourt(BufferedImage img){
        // 屏幕坐标包含 Godot 外边距。两张卡在选择、回放、补位时保持同一位置。
        if(img.getRGB(19,82)!=0xffffffff||img.getRGB(20,515)!=0xffffffff||img.getRGB(395,545)!=0xffffffff)
            throw new AssertionError("左侧固定状态栏");
        for(int y=482;y<504;y++)for(int x=210;x<475;x++)
            if((img.getRGB(x,y)>>>24)!=255)throw new AssertionError("己方状态栏未遮住背面下沿");
    }
    private static void checkSprites(){
        var panel=new ArenaPanel();
        panel.stadium=true;
        var sizes=java.util.Map.of("reshiram",112,"zekrom",112,"kyurem",104,"kyurem-black",112,"kyurem-white",120);
        var speciesIds=new java.util.ArrayList<Integer>();
        for(int dex:new int[]{448,131,196,212,6,405,59,359,350})speciesIds.add(Roster.byDex(dex));
        for(String key:sizes.keySet())speciesIds.add(Roster.byKey(key));
        for(int species:speciesIds){
            String key=Roster.get(species).art();
            int side=sizes.getOrDefault(key,80);
            for(boolean attack:new boolean[]{false,true})for(boolean ally:new boolean[]{true,false}){
                var sprite=GameArt.battleFrame(species,ally,attack);
                var menu=GameArt.frame(species,ally,attack);
                if(sprite.getWidth()!=side||sprite.getHeight()!=side||menu.getWidth()!=80||menu.getHeight()!=80
                        ||side==80&&sprite!=menu||opaque(sprite)<60)
                    throw new AssertionError("战斗帧或原图集错误 "+key);
                for(int size:new int[]{ally?266:203,ally?222:180}){
                    var layer=new BufferedImage(size,size+8,BufferedImage.TYPE_INT_ARGB);
                    panel.g=layer.createGraphics();
                    panel.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                    panel.duelPet(species,size/2,size+4,size,ally,false,attack);
                    panel.g.dispose();
                    var expected=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
                    var g=expected.createGraphics();
                    g.drawImage(sprite,0,0,size,size,null);
                    g.dispose();
                    // Only the normal idle bob may differ from the source.
                    int[] row=expected.getRGB(0,0,size,size,null,0,size);
                    boolean matched=false;
                    for(int y=1;y<=7;y++)
                        if(java.util.Arrays.equals(row,layer.getRGB(0,y,size,size,null,0,size))){matched=true;break;}
                    if(!matched)throw new AssertionError("战斗帧错误 "+key+" "+size);
                }
            }
        }
    }

    public static void main(String[] args)throws Exception{
        SwingUtilities.invokeAndWait(StarbrookTest::checkSprites);
        SwingUtilities.invokeAndWait(BattleIntroTest::run);
        for(String name:new String[]{"斗也","斗子","黑连","白露"}){
            SwingUtilities.invokeAndWait(()->{
                panels[0]=new ArenaPanel();
                // 透明度的逐像素断言需要无天气开场。自动构筑的其他队伍可能自带沙暴或日照。
                panels[0].practiceTeams.setSeed(2);
                panels[0].arrive(name);
            });
            try{
                int[] pp=new int[1];
                waitUntil(s->s.round()==1&&s.self().name().equals(name),1);
                SwingUtilities.invokeAndWait(()->{
                    var panel=panels[0];
                    frame(panel);
                    if(!get(0).self().trainer().label.equals(name)||!arena.model.Trainer.RIVALS.contains(get(0).at(1).trainer()))
                        throw new AssertionError("玩家选角或对手身份错误");
                    tap(panel,VK_ENTER);
                    var img=frame(panel);
                    checkCourt(img);
                    if((img.getRGB(640,240)>>>24)!=0 || img.getRGB(887,340)!=0xff090d0b || img.getRGB(888,416)!=0xffffffff)
                        throw new AssertionError("透明场地与指令底板");
                    int contact=0;
                    for(int x=210;x<500;x++)if((img.getRGB(x,481)>>>24)==255)contact++;
                    if((img.getRGB(54,426)>>>24)!=0||contact==0)
                        throw new AssertionError("选招栏应露出背部并接住精灵下沿");
                    // 单打只有远端角色带场地投影。
                    var shadow=new BufferedImage(300,60,BufferedImage.TYPE_INT_ARGB);
                    panel.g=shadow.createGraphics();
                    try{panel.shadow(get(0).self(),null,0,150,10,242,35);}
                    finally{panel.g.dispose();panel.g=null;}
                    if((shadow.getRGB(150,27)>>>24)!=0||(img.getRGB(976,285)>>>24)==0)
                        throw new AssertionError("竞技场应只保留远侧精灵的投影");
                    pp[0]=get(0).self().current().pp().get(1);
                    tap(panel,VK_DOWN);
                    if(frame(panel).getRGB(884,415)!=0xff090d0b)throw new AssertionError("下移到第二招");
                    for(int i:new int[]{3,0,2,1}){
                        var slot=BattleHud.courtSlot(i,80,false);
                        click(0,slot.x+155,slot.y+30);
                        var pick=frame(panel);
                        if(pick.getRGB(884,slot.y+16)!=0xff090d0b)throw new AssertionError("点选右侧招式 "+i);
                        var m=get(0).self().current().moves().get(i);
                        BattleHudTest.badge(pick,GameArt.typeKey(m.type()),975,slot.y+28);
                        BattleHudTest.badge(pick,GameArt.categoryKey(m.category()),1043,slot.y+28);
                    }
                    if(name.equals("斗也")){
                        click(0,839,186);
                    }else if(name.equals("斗子")){
                        click(0,210,112);
                    }else if(name.equals("黑连")){
                        click(0,210,666);click(0,210,666);
                    }else{
                        tap(panel,VK_ENTER);
                        tap(panel,VK_ENTER);
                    }
                });
                // 过热等克制招式可能直接击倒首发。补位完成前仍停在原回合。
                waitUntil(s->(s.round()>1||s.phase()==State.Phase.REPLACE&&s.self().needsReplacement())
                        &&s.events().stream().anyMatch(e->e.kind()==State.Kind.ACTION&&e.from()==0&&e.moveId()==245),1);
                SwingUtilities.invokeAndWait(()->{
                    var panel=panels[0];
                    var layer=frame(panel);
                    checkCourt(layer);
                    if(!panel.playback.active()||get(0).self().current().pp().get(1)>=pp[0])
                        throw new AssertionError("出招或回放失败");
                });
            }finally{
                SwingUtilities.invokeAndWait(()->panels[0].leave());
            }
        }
        System.out.println("PASS 星涧驿九只精灵正背面及招式帧、四名训练家、透明画布、鼠标和键盘出招、电脑回合与回放");
    }
}
