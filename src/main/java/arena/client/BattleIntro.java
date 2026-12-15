package arena.client;

import arena.model.State;
import arena.model.State.Unit;
import arena.model.Trainer;
import java.awt.Color;

import static arena.client.CanvasPanel.*;
import static arena.client.BattleCanvas.*;

/** One 4.5 s timeline for both viewports. Seats are relative to the viewer. */
final class BattleIntro {
    static final int FOE_THROW=1500, FLIGHT=440, FOE_OUT=FOE_THROW+FLIGHT,
            ENTER=FOE_OUT, LIFT=2770, RELEASE=3300, PLAYER_OUT=RELEASE+FLIGHT, EXIT=3890;
    private BattleIntro(){}

    private static double progress(int ms,int start,int finish){
        return Math.max(0,Math.min(1,(ms-start)/(double)(finish-start)));
    }
    private static double ease(int ms,int start,int finish){
        double t=progress(ms,start,finish);
        return t*t*(3-2*t);
    }
    static int pose(int ms){
        if(ms<ENTER||ms>=EXIT)return -1;
        if(ms<LIFT)return 0;
        if(ms<2940)return 1;
        if(ms<3130)return 2;
        if(ms<RELEASE)return 3;
        return 4;
    }
    static void face(CanvasPanel ui,Trainer trainer,int x,int foot,int size,int ms){
        var im=image("trainers/"+trainer.key);
        int count=im.getWidth()/80;
        int frame=Math.min(count-1,ms<470?0:ms<685?1:2);
        ui.g.drawImage(im,x-size/2,foot-size,x+size/2,foot,frame*80,0,(frame+1)*80,80,null);
    }
    private static int anchor(boolean pair,boolean dual,int col){
        return dual?202:pair?133+265*col:174;
    }
    private static void back(ArenaPanel ui,Trainer id,int x,boolean pair,int ms){
        int frame=pose(ms);
        if(frame<0)return;
        int scale=pair?2:3;
        int base=pair?530:566;
        int shift=(int)Math.round((ease(ms,ENTER,ENTER+385)-1)*700
                -24*ease(ms,LIFT,3020)+68*ease(ms,3120,3380)-810*ease(ms,3440,EXIT));
        int left=x+shift-64*scale;
        var im=image("trainers/"+id.key+"_back");
        ui.g.drawImage(im,left,base-128*scale,left+128*scale,base,128*frame,0,128*(frame+1),128,null);
    }
    private static void opponent(ArenaPanel ui,Trainer id,int x,boolean pair,int ms){
        if(ms>=FOE_OUT)return;
        int size=pair?200:240;
        int foot=pair?259:286;
        int dx=(int)Math.round(710*(1-ease(ms,0,390)+ease(ms,FOE_THROW,FOE_OUT)));
        int wide=pair?128:156;
        ui.g.setColor(new Color(0x64132630,true));
        ui.g.fillOval(x+dx-wide/2,foot-11,wide,21);
        face(ui,id,x+dx,foot,size,ms);
    }
    private static void deploy(ArenaPanel ui,Unit u,boolean ally,boolean pair,int x,int foot,int size,
                               int fromX,int fromY,int ms){
        if(ms<0)return;
        int center=foot-size/2;
        if(ms<FLIGHT){
            double t=ms/(double)FLIGHT;
            int bx=(int)Math.round(fromX+(x-fromX)*t);
            int by=(int)Math.round(fromY+(center-fromY)*t-4*(ally?(fromY>270?80:64):96)*t*(1-t));
            int diameter=(int)Math.round(ally?(pair?40:48)-6*t:(pair?30:32)+4*t);
            CaptureBall.throwing(ui.g,bx,by,diameter,ally,t);
            return;
        }
        int age=ms-FLIGHT;
        double grow=1-Math.pow(1-progress(age,0,205),3);
        int w=Math.max(1,(int)Math.round(size*grow));
        ui.shadow(u,null,0,x,pair?(ally?421:248):(ally?431:264),
                (int)((pair?(ally?188:138):(ally?242:154))*grow),pair?(ally?29:20):(ally?35:22));
        ui.duelPet(u.appearance(),x,center+w/2,w,ally,false,false);
        if(age>=320)return;
        double t=age/320.;
        int r=(int)(size*.46*(1-grow));
        if(r>0){
            ui.g.setColor(new Color(0xfffff1cf,true));
            ui.g.fillOval(x-r,center-r,r*2,r*2);
        }
        for(int i=0;i<10;i++){
            double a=i*Math.PI/5+.18*t;
            double radius=size*(.1+.51*Math.sqrt(t));
            ui.star(x+(int)(Math.cos(a)*radius),center+(int)(Math.sin(a)*radius*.82),
                    (int)(12*(1-t))+1,i%2==0?GOLD:WHITE);
        }
    }

    static void draw(ArenaPanel ui,State state,int ms){
        boolean pair=state.size()==4,dual=state.format().vgc();
        int near=state.me()%2,far=1-near;
        for(int col=0;col<state.size()/2;col++){
            Unit enemy=state.at(far+2*col),player=state.at(near+2*col);
            int x=pair?ArenaPanel.DoubleSlot.of(state.me(),enemy.seat()).x():839;
            int playerX=pair?ArenaPanel.DoubleSlot.of(state.me(),player.seat()).x():270;
            boolean trainer=!dual||col==0;
            int fx=dual?840:x,px=anchor(pair,dual,col);
            if(trainer){
                opponent(ui,enemy.trainer(),fx,pair,ms);
                back(ui,player.trainer(),px,pair&&!dual,ms);
            }
            deploy(ui,enemy,false,pair,x,pair?260:288,pair?180:203,fx-58,pair?159:166,ms-FOE_THROW);
            deploy(ui,player,true,pair,playerX,pair?472:484,pair?222:266,px+54,pair&&!dual?305:248,ms-RELEASE);
        }
        for(int col=0;col<state.size()/2;col++){
            boolean trainer=!dual||col==0;
            if(trainer&&ms<FOE_OUT){
                int slide=(int)(590*(1-ease(ms,0,390)+ease(ms,FOE_THROW,FOE_OUT)));
                ui.openingRow(state.at(far+2*col),false,pair,pair?83+col*114:153,slide);
            }
            if(trainer&&ms>=ENTER&&ms<PLAYER_OUT){
                int slide=(int)(590*(1-ease(ms,ENTER,ENTER+385)+ease(ms,RELEASE,PLAYER_OUT)));
                ui.openingRow(state.at(near+2*col),true,pair,pair?332+col*114:392,slide);
            }
            for(int side=0;side<2;side++){
                boolean ally=side==1;
                int enter=ally?PLAYER_OUT:FOE_OUT;
                if(ms<enter)continue;
                var u=state.at((ally?near:far)+2*col);
                int dx=(int)((pair&&ally?620:-620)*(1-ease(ms,enter,enter+270)));
                if(pair){
                    var slot=ArenaPanel.DoubleSlot.of(state.me(),u.seat());
                    BattlePlate.pair(ui,u,ally,slot.hudX()+dx,slot.hudY(),false,0);
                }else if(!ally||ms>=EXIT){
                    // 等投球手完全退场再显示左下状态，不遮住背面动画。
                    BattlePlate.single(ui,u,ally,ally?0:dx,false,0);
                }
            }
        }
    }
}
