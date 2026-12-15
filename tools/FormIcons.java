import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** 生成形态专属的队伍像素图块和展示页。在项目目录运行 java tools/FormIcons.java。 */
public final class FormIcons {
    private static final Path ART=Path.of("src/main/resources/art"), DIR=ART.resolve("party/forms");
    private static BufferedImage read(String key)throws IOException{
        return ImageIO.read(ART.resolve(key+".png").toFile());
    }
    private static BufferedImage slot(){return new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);}
    private static BufferedImage tile(BufferedImage sheet,int x){
        var icon=slot();
        for(int y=0;y<32;y++)for(int i=0;i<32;i++){
            int argb=sheet.getRGB(x+i,y+1);
            if((argb>>>24)!=0)icon.setRGB(i,y,argb);
        }
        return icon;
    }

    // 阿尔宙斯图集只有一个队伍图块。取各形态正面帧对应位置的亮色、暗色及眼睛颜色。
    private static BufferedImage arceus(BufferedImage template,BufferedImage sheet){
        var icon=slot();
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            int c=template.getRGB(x,y);
            if((c>>>24)==0)continue;
            c=switch(c&0xffffff){
                case 0xf0f028 -> sheet.getRGB(22,45);
                case 0xb8a040 -> sheet.getRGB(9,82);
                case 0x68a898 -> sheet.getRGB(16,88);
                case 0xd06040 -> sheet.getRGB(27,47);
                default -> c;
            };
            icon.setRGB(x,y,c);
        }
        return icon;
    }

    // 天气形态和晴天樱花儿没有头像格。每个字符对应一个像素，透明区不写入。
    private static BufferedImage pixel(String palette,String... rows){
        int[] colors=Arrays.stream(palette.split(" ")).mapToInt(s->Integer.parseInt(s,16)|0xff000000).toArray();
        var icon=slot();
        int width=Arrays.stream(rows).mapToInt(String::length).max().orElseThrow();
        int left=(32-width)/2, top=30-rows.length;
        for(int y=0;y<rows.length;y++)for(int x=0;x<rows[y].length();x++){
            char c=rows[y].charAt(x);
            if(c!='.')icon.setRGB(x+left,y+top,colors[Character.digit(c,16)]);
        }
        return icon;
    }
    private static BufferedImage sunny(){
        return pixel("404040 985030 f89860 e87848 f8f8f8 f8e858 d06040 b8b8c0 808070",
                "........0000.........",
                ".......042220........",
                "...000.0422230.000...",
                "..04220022223004220..",
                "..02223033333022230..",
                "..02331000000133330..",
                "...030055555500130...",
                "..0010556666655000...",
                ".042053333333355220..",
                ".022053433443335230..",
                ".023050043400335330..",
                "..0305404340433500...",
                "...0053333333350420..",
                "..04205533335502230..",
                "..0223005555003330...",
                "..033300000001330....",
                "...0004777477000.....",
                ".....0474477780......",
                "......07777880.......",
                ".......008800........",
                ".........00..........");
    }
    private static BufferedImage rain(){
        return pixel("404050 506080 88c8d8 6898b0 f8f8f8 6070b8 90b0c8 7088d0 c8e8f0 b8b8c0 808070",
                "...........00000...",
                ".........0088820...",
                ".......00882220....",
                "......08822220.....",
                ".....08222230......",
                "....082222230......",
                "...0822222230......",
                "...02211112330.....",
                "..022177771330.....",
                "..0217755771330....",
                "..0177447445130....",
                "..0174077470510....",
                "..0155445544500....",
                "...01555555510.....",
                "....015555510......",
                "...00011111000.....",
                "..0490000004990....",
                "..09994999999a0....",
                "...0a999999aa0.....",
                "....00a99aa00......",
                "......00000........");
    }
    private static BufferedImage snow(){
        return pixel("404050 406858 70a088 b8e0e0 88c8a8 604870 8870d0 f8f8f8 b0a0e0 485048",
                ".......0000000.......",
                "....0003333333000....",
                "...033444111444430...",
                "..03441112221114430..",
                "..04412224442221440..",
                "..02444111111144420..",
                "...012244444442210...",
                "....0112222222110....",
                "......055555550......",
                ".....05666666650.....",
                ".....06776677660.....",
                "....0060766076600....",
                "...034077667765430...",
                "..03440555555044420..",
                "..04440011100444410..",
                "..01420344440122210..",
                "...010344442201110...",
                "....0144444220100....",
                ".....0122222100......",
                "......0111110........",
                ".......09990.........",
                "........000..........");
    }
    private static BufferedImage sunshine(){
        return pixel("404040 902040 c83868 f8b8d8 d880a8 f880b0 e06090 f8e0f0 986810 d0b058 f8e058 189038 68a848",
                ".............000.........",
                "............07330........",
                "...........0733350.......",
                "..........07333350.......",
                ".....000..03333550.000...",
                "....0733000333555003370..",
                "....0333550666650333330..",
                "....0533361222122333350..",
                ".....05511266212233350...",
                "...000012122219912550....",
                "..07330121109aa090000....",
                ".073335019a0aaa0933350...",
                ".033335099aaaaa09333350..",
                ".0555506009909906555550..",
                "..055066500aa006650000...",
                "...001155001106610.......",
                ".....0110a9aa901100......",
                "......00aaa9aa0cc0.......",
                "......0aa9999a0b0........",
                ".......009aa9000.........",
                ".......0c000cb0..........",
                "........00..00...........");
    }
    private static void badge()throws IOException{
        var image=new BufferedImage(32,14,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=image.createGraphics();
        for(int y=0;y<14;y++){
            int inset=y==0||y==13?2:y==1||y==12?1:0;
            g.setColor(new Color(0x203c54));
            g.fillRect(inset,y,32-2*inset,1);
            if(y>0&&y<13){
                g.setColor(new Color(y<3?0x86ccc7:y>10?0x30505f:0x48777c));
                g.fillRect(inset+1,y,30-2*inset,1);
            }
        }
        g.setColor(new Color(0xa8e4d8));
        for(int y=2;y<12;y++){
            int n=Math.min(y-2,11-y);
            g.fillRect(6-n,y,2+2*n,1);
        }
        g.setColor(new Color(0x324459));
        g.fillRect(6,5,2,4);
        String[] q={"1110","1001","0001","0010","0100","0000","0100"};
        g.setColor(Color.WHITE);
        for(int i=0;i<3;i++)for(int y=0;y<q.length;y++)for(int x=0;x<4;x++)
            if(q[y].charAt(x)=='1')g.fillRect(13+i*6+x,4+y,1,1);
        g.dispose();
        ImageIO.write(image,"png",ART.resolve("ui/type_mystery.png").toFile());
    }
    private static void center(Graphics2D g,String s,int x,int y,Font font,int rgb){
        g.setFont(font);
        g.setColor(new Color(rgb));
        g.drawString(s,x-g.getFontMetrics().stringWidth(s)/2,y);
    }
    public static void main(String[] args)throws Exception{
        Files.createDirectories(DIR);
        Files.createDirectories(Path.of("docs/media"));
        Files.createDirectories(Path.of("docs/screenshots"));
        var base=tile(read("arceus"),259);
        var seen=new HashSet<Integer>();
        var hashes=new HashSet<Integer>();
        var rows=new ArrayList<String>();
        var sheet=new BufferedImage(8*32,8*32,BufferedImage.TYPE_INT_ARGB);
        var board=new BufferedImage(1328,1230,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=board.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setColor(new Color(0x13172f));g.fillRect(0,0,1328,1230);
        var font=Font.createFont(Font.TRUETYPE_FONT,Path.of("src/main/resources/fonts/fusion-pixel-12px-monospaced-zh_hans.ttf").toFile());
        center(g,"poképang    /    64 个形态的小头像",664,53,font.deriveFont(36f),0xffda71);
        center(g,"32 × 32  PNG    ·    透明背景    ·    3 倍预览",664,88,font.deriveFont(18f),0x99c9d3);
        int n=0;
        for(String line:Files.readAllLines(Path.of("src/main/resources/roster.tsv"))){
            if(line.startsWith("#"))continue;
            String[] r=line.split("\t");
            int dex=Integer.parseInt(r[0]);
            if(seen.add(dex))continue;
            String key=r[1];
            var art=read(key);
            BufferedImage icon=switch(key){
                case "castform-sunny" -> sunny();
                case "castform-rainy" -> rain();
                case "castform-snowy" -> snow();
                case "cherrim-sunny" -> sunshine();
                default -> dex==493?arceus(base,art):tile(art,dex==201?97:259);
            };
            int[] pixels=icon.getRGB(0,0,32,32,null,0,32);
            if(!hashes.add(Arrays.hashCode(pixels))||Arrays.stream(pixels).filter(c->c!=0).count()<40)
                throw new IOException("重复或空白的头像 "+key);
            int col=n%8,row=n/8;
            sheet.setRGB(col*32,row*32,32,32,pixels,0,32);
            ImageIO.write(icon,"png",DIR.resolve(key+".png").toFile());
            rows.add(String.format("%03d,%s,%s.png,%d,%d",dex,r[2],key,col*32,row*32));
            int x=24+col*160,y=110+row*138;
            g.setColor(new Color(row%2==0?0x222946:0x202640));g.fillRect(x+3,y,154,132);
            g.setColor(new Color(0x9eb6ce));g.setFont(font.deriveFont(12f));g.drawString("#"+dex,x+11,y+17);
            g.drawImage(icon,x+32,y,96,96,null);
            center(g,r[2],x+80,y+118,font.deriveFont(12f),0xfff9e8);
            n++;
        }
        if(n!=64)throw new IOException("应有 64 个头像");
        g.dispose();
        badge();
        ImageIO.write(board,"png",new File("docs/screenshots/form-icons.png"));
        ImageIO.write(sheet,"png",new File("docs/media/form-icons-8x8.png"));
        Files.writeString(Path.of("docs/media/form-icons.csv"),"\ufeff全国编号,形态,PNG文件,图集X,图集Y\n"+String.join("\n",rows)+"\n");
        System.out.println("PASS 64 个不同的 32×32 透明队伍头像，8×8 图集和索引");
    }
}
