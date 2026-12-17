package arena.client;

import arena.model.Roster;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;

/** 固定逻辑分辨率。绘制、鼠标和原生输入框使用同一组缩放参数。 */
abstract class CanvasPanel extends JPanel {
    static final int W=1120, H=700;
    static final int WHITE=0xfff9e8, GOLD=0xffda71, CYAN=0x78e9ec, PINK=0xff94af,
            INK=0x151530, PANEL=0x202144, LIGHT=0x343760, DIM=0xb8bfde, LINE=0x515780;
    private static final Map<String,BufferedImage> art=new HashMap<>();
    private static final Font PIXEL=loadPixelFont();
    private static Font loadPixelFont(){
        try(var in=CanvasPanel.class.getResourceAsStream("/fonts/fusion-pixel-12px-monospaced-zh_hans.ttf")){
            if(in==null)throw new IllegalStateException("缺少像素字体");
            return Font.createFont(Font.TRUETYPE_FONT,in);
        }catch(IOException|FontFormatException e){throw new IllegalStateException("像素字体加载失败",e);}
    }
    private record Hit(Rectangle rect, Runnable action, Runnable alternate) {}
    private final ArrayList<Hit> hits = new ArrayList<>();
    private final Map<JTextField, Rectangle> inputs = new HashMap<>();
    private int mx=-1,my=-1;
    private IntConsumer drag;
    Graphics2D g;
    private double scale(){return Math.min(getWidth()/(double)W,getHeight()/(double)H);}
    private int ox(){return (int)((getWidth()-W*scale())/2);}
    private int oy(){return (int)((getHeight()-H*scale())/2);}

    CanvasPanel(){
        setLayout(null); setBackground(new Color(0x0f1025)); setPreferredSize(new Dimension(W,H));
        MouseAdapter mouse=new MouseAdapter(){
            public void mouseMoved(MouseEvent e){
                mx=(int)((e.getX()-ox())/scale()); my=(int)((e.getY()-oy())/scale());
                setCursor(Cursor.getPredefinedCursor(hit(mx,my)!=null?Cursor.HAND_CURSOR:Cursor.DEFAULT_CURSOR));
                repaint();
            }
            public void mouseExited(MouseEvent e){ mx=my=-1;repaint(); }
            public void mouseDragged(MouseEvent e){
                if(drag==null)return;
                mouseMoved(e);
                drag.accept(mx);
            }
            public void mouseReleased(MouseEvent e){drag=null;}
            public void mousePressed(MouseEvent e){
                drag=null;
                if(!SwingUtilities.isLeftMouseButton(e)&&!SwingUtilities.isRightMouseButton(e))return;
                mouseMoved(e);
                Hit target=hit(mx,my);
                if(target==null)return;
                Runnable run=SwingUtilities.isRightMouseButton(e)?target.alternate():target.action();
                if(run!=null){hits.clear();activate(run);repaint();}
            }
        };
        addMouseListener(mouse); addMouseMotionListener(mouse);
    }
    void activate(Runnable action){action.run();}
    private Hit hit(int x,int y){
        for(int i=hits.size()-1;i>=0;i--)if(hits.get(i).rect.contains(x,y))return hits.get(i);
        return null;
    }
    void clearHits(){hits.clear();}
    int pointerX(){return mx;}
    int pointerY(){return my;}
    boolean slider(int x,int y,int w,int h,IntConsumer change){
        return hot(x,y,w,h,()->{
            drag=cursor->change.accept(Math.max(0,Math.min(w-1,cursor-x)));
            drag.accept(mx);
        });
    }
    boolean hovering(int x,int y,int w,int h){return mx>=x&&my>=y&&mx<x+w&&my<y+h;}
    boolean hot(int x,int y,int w,int h,Runnable run){
        return hot(x,y,w,h,run,null);
    }
    boolean hot(int x,int y,int w,int h,Runnable run,Runnable alternate){
        if(run==null)return false;
        var bounds=new Rectangle(x,y,w,h);
        hits.add(new Hit(bounds,run,alternate)); return bounds.contains(mx,my);
    }
    JTextField field(String value,int x,int y,int width){
        var f=new JTextField(value);
        f.setForeground(new Color(WHITE)); f.setCaretColor(new Color(GOLD));
        f.setOpaque(false); f.setBackground(new Color(INK)); f.setBorder(BorderFactory.createEmptyBorder());
        f.setSelectionColor(new Color(0x5653aa));f.setSelectedTextColor(Color.WHITE);
        add(f); inputs.put(f,new Rectangle(x+12,y+3,width-24,36));
        f.addFocusListener(new FocusAdapter(){
            public void focusGained(FocusEvent e){f.selectAll();repaint();}
        });
        return f;
    }
    @Override public void doLayout(){
        double s=scale();
        inputs.forEach((f,r)->{
            f.setFont(font(Math.max(9,(int)(18*s)),false));
            f.setBounds(ox()+(int)(r.x*s),oy()+(int)(r.y*s),(int)(r.width*s),(int)(r.height*s));
        });
    }
    @Override protected void paintComponent(Graphics graphics){
        super.paintComponent(graphics);
        var target=(Graphics2D)graphics.create();
        paintBackdrop(target);
        target.translate(ox(),oy());target.scale(scale(),scale());target.clipRect(0,0,W,H);
        try{render(target);}finally{target.dispose();}
    }
    // 背景铺满窗口，交互层仍按固定画布定位。
    void paintBackdrop(Graphics2D target){}
    void render(Graphics2D target){
        g=target;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        hits.clear();
        try{draw();}finally{g=null;}
    }
    abstract void draw();
    static Font font(int size,boolean bold){return PIXEL.deriveFont((float)size);}
    void rect(int x,int y,int w,int h,int rgb){g.setColor(new Color(rgb));g.fillRect(x,y,w,h);}
    void shade(int x,int y,int w,int h,int rgb,int alpha){
        g.setColor(new Color((alpha<<24)|rgb,true));g.fillRect(x,y,w,h);
    }
    void slab(int x,int y,int w,int h,int rgb){
        rect(x+5,y,w-10,h,rgb); rect(x+2,y+2,w-4,h-4,rgb); rect(x,y+5,w,h-10,rgb);
    }
    void box(int x,int y,int w,int h,int border,int fill){
        slab(x,y+4,w,h,INK);slab(x,y,w,h,border);slab(x+2,y+2,w-4,h-4,fill);
    }
    void text(String str,int x,int cy,int size,int rgb){print(str,x,cy,size,rgb,false,false);}
    void bold(String str,int x,int cy,int size,int rgb){print(str,x,cy,size,rgb,true,false);}
    void center(String str,int x,int cy,int size,int rgb){print(str,x,cy,size,rgb,true,true);}
    void print(String str,int x,int cy,int size,int rgb,boolean bold,boolean centered){
        str=str.replace('−','-');
        Font face=font(size,bold);
        g.setFont(face);g.setColor(new Color(rgb));
        FontMetrics fm=g.getFontMetrics();
        g.drawString(str,centered?x-fm.stringWidth(str)/2:x,cy+(fm.getAscent()-fm.getDescent())/2);
    }
    void fit(String str,int x,int y,int size,int w,int rgb){
        while(size>10 && g.getFontMetrics(font(size,true)).stringWidth(str)>w)size--;
        bold(str,x,y,size,rgb);
    }
    void button(String title,int x,int y,int w,int h,int accent,Runnable onClick){
        boolean over=hot(x,y,w,h,onClick);
        int color=onClick==null?LIGHT:over?WHITE:accent;
        box(x,y,w,h,onClick==null?LINE:color,color);
        center(title,x+w/2,y+h/2,18,onClick==null?DIM:INK);
    }
    void tab(String title,int x,int y,int w,int h,boolean selected,Runnable action){
        tab(null,title,x,y,w,h,selected,action);
    }
    void tab(GameArt.Menu icon,String title,int x,int y,int w,int h,boolean selected,Runnable action){
        boolean over=hot(x,y,w,h,action);
        box(x,y,w,h,selected?CYAN:over?WHITE:LINE,selected?0x214563:over?LIGHT:PANEL);
        if(icon!=null)menu(icon,x+(w-g.getFontMetrics(font(17,true)).stringWidth(title)-30)/2,y+h/2);
        center(title,x+w/2+(icon==null?0:15),y+h/2,17,selected?CYAN:WHITE);
    }
    void menu(GameArt.Menu icon,int x,int cy){
        g.drawImage(icon.icon(),x,cy-12,null);
    }
    void art(String id,int x,int y,int w,int h){
        g.drawImage(image(id),x,y,w,h,null);
    }
    static BufferedImage image(String id){
        return art.computeIfAbsent(id,CanvasPanel::readImage);
    }
    static BufferedImage readImage(String key){
        try (var in=CanvasPanel.class.getResourceAsStream("/art/"+key+".png")){
            if(in==null)throw new IllegalStateException("资源缺失 "+key+".png");
            return ImageIO.read(in);
        } catch(IOException e){throw new IllegalStateException("无法读取 "+key,e);}
    }
    private static final java.util.Set<String> missing = new java.util.HashSet<>();
    boolean hasArt(int index) {
        String key = Roster.get(index).art();
        if (art.containsKey(key)||GameArt.loaded(index)) return true;
        if (missing.contains(key)) return false;
        if (CanvasPanel.class.getResource("/art/"+key+".png") != null) return true;
        missing.add(key);
        return false;
    }
    void pet(int index,int x,int foot,int size,boolean flip,boolean dim){
        pet(index,x,foot,size,flip,dim,false);
    }
    void pet(int index,int x,int foot,int size,boolean flip,boolean dim,boolean attacking){
        drawPet(index,x,foot,size,flip,dim,attacking,false,false);
    }
    void duelPet(int index,int x,int foot,int size,boolean mine,boolean dim,boolean attacking){
        drawPet(index,x,foot,size,true,dim,attacking,mine,true);
    }
    private void drawPet(int index,int x,int foot,int size,boolean flip,boolean dim,boolean attacking,boolean back,boolean battle){
        if (!hasArt(index)) {
            var sp = Roster.get(index);
            if (size >= 100) {
                box(x-73,foot-107,146,54,dim?LINE:sp.element().rgb,INK);
                center(sp.name(),x,foot-80,21,dim?DIM:WHITE);
            } else {
                center(sp.element().label,x,foot-size/2,17,sp.element().rgb);
            }
            return;
        }
        int bob=(int)(3*Math.sin(System.nanoTime()/310_000_000.0+index));
        if(dim)g.setComposite(AlphaComposite.SrcOver.derive(.42f));
        BufferedImage frame=battle?GameArt.battleFrame(index,back,attacking):GameArt.frame(index,back,attacking);
        int left=x-size/2, right=left+size;
        g.drawImage(frame,flip?left:right,foot-size+bob,flip?right:left,foot+bob,0,0,frame.getWidth(),frame.getHeight(),null);
        if(dim)g.setComposite(AlphaComposite.SrcOver);
    }
    void star(int x,int y,int r,int c){
        rect(x-1,y-r,3,2*r+1,c);rect(x-r,y-1,2*r+1,3,c);
        rect(x-r/3,y-r/3,r*2/3+1,r*2/3+1,c);
    }
}
