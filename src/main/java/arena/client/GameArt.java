package arena.client;

import arena.model.Roster;
import arena.model.Roster.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** 图标资源与游戏数据的对应关系。图片和图集切片都在 Swing 线程中复用。 */
final class GameArt {
    private GameArt() {}
    private static final Map<Integer, BufferedImage> icons = new HashMap<>();
    private static final Map<Integer, BufferedImage[]> frames = new HashMap<>();
    private static final Map<Integer,BufferedImage> thumbnails=new HashMap<>();
    private static final Map<Integer,BufferedImage[]> battleFrames=new HashMap<>();
    static boolean loaded(int species){return frames.containsKey(species)||battleFrames.containsKey(species);}
    static BufferedImage frame(int species,boolean back,boolean attacking){
        return frames.computeIfAbsent(species,GameArt::loadFrames)[(back?2:0)+(attacking?1:0)];
    }
    // 战斗专用四格图按原像素切片，仓库和旅行图鉴保留原有 80 像素图。
    static BufferedImage battleFrame(int species,boolean back,boolean attacking){
        var poses=battleFrames.computeIfAbsent(species,GameArt::loadBattleFrames);
        return poses[(back?2:0)+(attacking?1:0)];
    }
    private static BufferedImage[] loadBattleFrames(int species){
        String key="battle/"+Roster.get(species).art();
        if(GameArt.class.getResource("/art/"+key+".png")==null)
            return frames.computeIfAbsent(species,GameArt::loadFrames);
        var sheet=CanvasPanel.readImage(key);
        int side=sheet.getHeight();
        if(sheet.getWidth()!=4*side)throw new IllegalStateException("战斗四格图尺寸错误 "+key);
        var poses=new BufferedImage[4];
        for(int i=0;i<4;i++)poses[i]=sheet.getSubimage(i*side,0,side,side);
        return poses;
    }
    // 仅缓存实际使用的四帧。原 20 张图集无标题行，全图鉴上方多 33 像素。
    private static BufferedImage[] loadFrames(int species){
        var pet=Roster.get(species);
        var sheet=CanvasPanel.readImage(pet.art());
        int y=sheet.getHeight()==162?1:34;
        var result=new BufferedImage[4];
        for(int i=0;i<4;i++){
            // 未知图腾每个字母只有一对正背面，天气飘浮泡泡则按上下两行排列。
            int x=1+81*(pet.dex()==201?i/2:i);
            int top=y;
            if(pet.dex()==351&&pet.isForm()){x=1;top+=81*(i/2);}
            // 晴天樱花儿、天空谢米的最右边裁掉了空白列，补透明边到 80 像素。
            int[] pixels=new int[80*80];
            sheet.getRGB(x,top,Math.min(80,sheet.getWidth()-x),80,pixels,0,80);
            // 狩猎凤蝶的背面第二帧使用了不同的蓝色底。
            if(pet.dex()==267&&i==3)
                for(int j=0;j<pixels.length;j++)if(pixels[j]==0xff90c0f0)pixels[j]=0;
            result[i]=new BufferedImage(80,80,BufferedImage.TYPE_INT_ARGB);
            result[i].setRGB(0,0,80,80,pixels,0,80);
        }
        return result;
    }

    enum Menu {
        DEX(0), PARTY(1), TRAINER(3), LOG(4), BACK(6), RULES(7), FLAG(8);
        final int row;
        private BufferedImage icon;
        Menu(int row) { this.row = row; }
        BufferedImage icon() {
            if (icon == null) icon = tile(row);
            return icon;
        }
    }

    // 提供的菜单图集是白底。只消去与切片边缘连通的白色，保留球体和纸张内部的白色。
    private static BufferedImage tile(int row) {
        BufferedImage sheet=CanvasPanel.image("ui/menu_icons_sheet");
        int side=24, sy=103+32*row;
        BufferedImage icon=new BufferedImage(side,side,BufferedImage.TYPE_INT_ARGB);
        var g=icon.createGraphics();
        g.drawImage(sheet,0,0,side,side,248,sy,248+side,sy+side,null);
        g.dispose();
        var pending=new ArrayDeque<Point>();
        pending.add(new Point(0,0));
        while(!pending.isEmpty()){
            Point p=pending.removeFirst();
            int x=p.x,y=p.y;
            if(x<0||y<0||x>=side||y>=side||icon.getRGB(x,y)!=0xffffffff)continue;
            icon.setRGB(x,y,0);
            pending.add(new Point(x-1,y));pending.add(new Point(x+1,y));
            pending.add(new Point(x,y-1));pending.add(new Point(x,y+1));
        }
        return icon;
    }

    // 合众卡带和其他携带物按编号读取背包图标。树果使用自然之恩的属性颜色和标记。
    static void item(CanvasPanel ui,arena.model.HeldItem item,int x,int y,int size){
        if(item==arena.model.HeldItem.HONEY){
            int d=size/12;
            ui.rect(x+3*d,y+2*d,6*d,2*d,0xe49e45);
            ui.rect(x+2*d,y+4*d,8*d,6*d,0xffc94b);
            ui.rect(x+3*d,y+5*d,2*d,3*d,0xfff0ac);
            return;
        }
        if(!item.berry()){ui.art("held/"+item.id(),x,y,size,size);return;}
        int d=size/12,c=item.type().rgb;
        ui.rect(x+3*d,y+4*d,6*d,7*d,c);
        ui.rect(x+2*d,y+5*d,8*d,5*d,c);
        ui.rect(x+3*d,y+10*d,6*d,d,Meadow.mix(c,0,0.35));
        ui.rect(x+3*d,y+6*d,2*d,d,0xffffff);
        ui.rect(x+6*d,y+2*d,2*d,3*d,0x54a762);
        ui.rect(x+7*d,y+d,3*d,2*d,0x9bdd68);
    }
    static String typeKey(Element type) {
        String key=switch(type) {
            case LEAF -> "grass";
            case FIGHT -> "fighting";
            case FLY -> "flying";
            default -> type.name().toLowerCase(Locale.ROOT);
        };
        return "ui/type_"+key;
    }
    static String categoryKey(Category category) {
        return "ui/cat_"+category.name().toLowerCase(Locale.ROOT);
    }
    static String statusKey(String status) {
        return switch(status) {
            case "灼伤" -> "ui/status_brn";
            case "冰冻" -> "ui/status_frz";
            case "麻痹" -> "ui/status_par";
            case "中毒" -> "ui/status_psn";
            case "剧毒" -> "ui/status_tox";
            case "倒下" -> "ui/status_fnt";
            case "睡眠" -> "ui/status_slp";
            default -> null;
        };
    }
    // 仓库只用待机正面帧。按非透明轮廓居中，避免图集留白影响浮动时的上下间距。
    private static BufferedImage thumbnail(int species){
        var frame=frame(species,false,false);
        int w=frame.getWidth(),h=frame.getHeight();
        int left=w,top=h,right=-1,bottom=-1;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)if((frame.getRGB(x,y)>>>24)!=0){
            left=Math.min(left,x);right=Math.max(right,x);
            top=Math.min(top,y);bottom=Math.max(bottom,y);
        }
        return right<0?frame:frame.getSubimage(left,top,right-left+1,bottom-top+1);
    }
    static void warehousePet(CanvasPanel ui,int species,int x,int y,long now){
        if(!ui.hasArt(species)){
            ui.center(Roster.get(species).element().label,x+34,y+31,17,CanvasPanel.DIM);
            return;
        }
        var image=thumbnails.computeIfAbsent(species,GameArt::thumbnail);
        int w=image.getWidth(),h=image.getHeight();
        // 小图保留体型差异。大图最长边 46，浮动 ±2 后底边最多到 56，距徽章仍有 4 像素。
        double scale=Math.min(0.875,46.0/Math.max(w,h));
        int dw=(int)Math.round(w*scale),dh=(int)Math.round(h*scale);
        int bob=(int)Math.round(2*Math.sin(now/310_000_000.0+species));
        int left=x+34-dw/2,top=y+31-dh/2+bob;
        ui.g.drawImage(image,left+dw,top,left,top+dh,0,0,w,h,null);
    }
    static void warehouseTypes(CanvasPanel ui,Species pet,int x,int y){
        ui.art(typeKey(pet.element()),x+9,y+60,52,23);
        if(pet.secondary()!=null)ui.art(typeKey(pet.secondary()),x+70,y+60,52,23);
    }
    static int typeWidth(Species pet) {return pet.secondary()==null?64:132;}
    static void types(CanvasPanel ui,Species pet,int x,int cy) {
        ui.art(typeKey(pet.element()),x,cy-14,64,28);
        if(pet.secondary()!=null)ui.art(typeKey(pet.secondary()),x+68,cy-14,64,28);
    }
    static void moveType(CanvasPanel ui,Move m,int x,int cy){
        if(m.type()!=null)ui.art(typeKey(m.type()),x,cy-14,64,28);
        else {
            ui.slab(x,cy-12,64,24,CanvasPanel.LIGHT);
            ui.center("无属性",x+32,cy,15,CanvasPanel.WHITE);
        }
    }
    static void network(CanvasPanel ui,int x,int cy,boolean connecting) {
        // 帧动画只表示正在连接，不用信号格数猜测 TCP 延迟。
        var frames=CanvasPanel.image("ui/network_local_strip4");
        int y=connecting?16*(3-(int)Math.floorMod(System.nanoTime()/220_000_000,4)):0;
        ui.g.drawImage(frames,x,cy-16,x+32,cy+16,0,y,16,y+16,null);
    }
    static BufferedImage partyIcon(int species){
        return icons.computeIfAbsent(species,index->{
            var pet=Roster.get(index);
            if(pet.isForm())return CanvasPanel.image("party/forms/"+pet.art());
            int id=pet.dex();
            // 预切头像取自最右侧，部分图集那里是其他形态或空白。
            switch(id){
                case 201,224,351,386,412,413,421,422,423,459,492,493 -> {
                    var sheet=CanvasPanel.readImage(Roster.get(Roster.byDex(id)).art());
                    int x=id==201?97:id==459?583:259;
                    var icon=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
                    icon.setRGB(0,0,32,32,sheet.getRGB(x,1,32,32,null,0,32),0,32);
                    return icon;
                }
                case 479,487 -> {}
                default -> {return CanvasPanel.image("party/"+id);}
            }
            // 多形态图集右端的预切头像不对应本作形态。首组第一个 32×32 格是普通洛托姆和别种骑拉帝纳。
            var forms=CanvasPanel.image("party/"+id+"_forms");
            var icon=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
            int background=forms.getRGB(259,1);
            for(int y=0;y<32;y++)for(int x=0;x<32;x++){
                int pixel=forms.getRGB(259+x,1+y);
                if(pixel!=background)icon.setRGB(x,y,pixel);
            }
            return icon;
        });
    }
    static void party(CanvasPanel ui,int species,int cx,int cy) {
        ui.g.drawImage(partyIcon(species),cx-16,cy-17,null);
    }
}
