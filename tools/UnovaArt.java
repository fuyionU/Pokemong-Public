import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.w3c.dom.Node;

/** Pack the supplied static sprites and an actual GIF pose into the engine's four 80 px cells. */
class UnovaArt {
    static BufferedImage canvas(int w,int h){return new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);}
    static BufferedImage crop(BufferedImage source){
        int w=source.getWidth(),h=source.getHeight(),l=w,r=-1,t=h,b=-1;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)if((source.getRGB(x,y)>>>24)>100){
            l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y);
        }
        if(r<l)return null;
        return source.getSubimage(l,t,r-l+1,b-t+1);
    }
    static String attr(Node n,String k){return n.getAttributes().getNamedItem(k).getNodeValue();}
    static int number(Node n,String k){return Integer.parseInt(attr(n,k));}
    static BufferedImage pose(Path path)throws IOException{
        var gif=ImageIO.getImageReadersByFormatName("gif").next();
        try(var in=ImageIO.createImageInputStream(path.toFile())){
            gif.setInput(in);
            var screen=gif.getStreamMetadata().getAsTree("javax_imageio_gif_stream_1.0").getFirstChild();
            while(!screen.getNodeName().equals("LogicalScreenDescriptor"))screen=screen.getNextSibling();
            int w=number(screen,"logicalScreenWidth"),h=number(screen,"logicalScreenHeight");
            var image=canvas(w,h);
            int[] start=null;
            BufferedImage best=null;
            int max=-1;
            for(int i=0;i<gif.getNumImages(true);i++){
                int x=0,y=0;
                String disposal="";
                var meta=gif.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
                for(Node n=meta.getFirstChild();n!=null;n=n.getNextSibling()){
                    if(n.getNodeName().equals("ImageDescriptor")){x=number(n,"imageLeftPosition");y=number(n,"imageTopPosition");}
                    if(n.getNodeName().equals("GraphicControlExtension"))disposal=attr(n,"disposalMethod");
                }
                var frame=gif.read(i);
                int[] before=disposal.equals("restoreToPrevious")?image.getRGB(0,0,w,h,null,0,w):null;
                var g=image.createGraphics();
                g.drawImage(frame,x,y,null);
                int[] pixels=image.getRGB(0,0,w,h,null,0,w);
                if(start==null)start=pixels;
                int diff=0;
                for(int j=0;j<pixels.length;j++)if(pixels[j]!=start[j])diff++;
                if(diff>max&&crop(image)!=null){
                    max=diff;best=canvas(w,h);best.setRGB(0,0,w,h,pixels,0,w);
                }
                if(before!=null)image.setRGB(0,0,w,h,before,0,w);
                if(disposal.equals("restoreToBackgroundColor")){
                    g.setComposite(AlphaComposite.Clear);g.fillRect(x,y,frame.getWidth(),frame.getHeight());
                }
                g.dispose();
            }
            return crop(Objects.requireNonNull(best,path.toString()));
        }finally{gif.dispose();}
    }
    static void put(BufferedImage out,BufferedImage img,int cx,int cy,double scale,boolean centered){
        int w=(int)Math.round(scale*img.getWidth()),h=(int)Math.round(scale*img.getHeight());
        var g=out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(img,cx-w/2,cy-(centered?h/2:h),w,h,null);
        g.dispose();
    }
    static int span(BufferedImage img){return Math.max(img.getWidth(),img.getHeight());}
    static void write(BufferedImage img,Path dest)throws IOException{
        Files.createDirectories(dest.getParent());
        ImageIO.write(img,"png",dest.toFile());
    }
    public static void main(String[] args)throws IOException{
        Path src=Path.of(args[0]),out=Path.of(args[1]);
        var input=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
        for(String line;(line=input.readLine())!=null;){
            String[] row=line.split("\t");
            var sheet=canvas(325,162);
            var icon=canvas(32,32);
            for(int i=0;i<2;i++){
                var idle=crop(ImageIO.read(src.resolve(row[2+i*2]).toFile()));
                var attack=pose(src.resolve(row[3+i*2]));
                double scale=Math.min(1,78.0/Math.max(span(idle),span(attack)));
                int foot=80-(int)Math.max(0,(78-Math.max(idle.getHeight(),attack.getHeight())*scale)*.15);
                put(sheet,idle,41+162*i,foot,scale,false);
                put(sheet,attack,122+162*i,foot,scale,false);
                if(i==0)put(icon,idle,16,16,28.0/span(idle),true);
            }
            write(sheet,out.resolve(row[0]+".png"));
            write(icon,out.resolve("party/"+row[1]+".png"));
        }
    }
}
