package arena.client;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

public final class ClientMain {
    static ArenaPanel open(String title,Rectangle bounds,Runnable closed) {
        JFrame frame=new JFrame(arena.model.State.GAME_NAME+"  /  "+title);
        ArenaPanel panel=new ArenaPanel();
        if(bounds==null)panel.restorePreferences();
        frame.setContentPane(panel);
        // LocalDemo owns several simultaneous windows. Only the focused seat is audible.
        if(bounds!=null){
            panel.localFocus(false);
            frame.addWindowFocusListener(new WindowAdapter(){
                @Override public void windowGainedFocus(WindowEvent e){panel.localFocus(true);}
                @Override public void windowLostFocus(WindowEvent e){panel.localFocus(false);}
            });
        }
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter(){
            @Override public void windowClosed(WindowEvent e){
                panel.savePreferences();panel.leave();closed.run();
            }
        });
        frame.pack();
        if(bounds==null){
            Rectangle screen=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            if(frame.getWidth()>screen.width||frame.getHeight()>screen.height)
                frame.setSize(Math.min(screen.width,frame.getWidth()),Math.min(screen.height,frame.getHeight()));
            frame.setLocationRelativeTo(null);
        }else frame.setBounds(bounds);
        frame.setVisible(true);
        return panel;
    }
    public static void main(String[] args){
        SwingUtilities.invokeLater(()->{
            boolean practice=args.length>0&&args[0].equals("--practice");
            var panel=open(practice?"对战":"局域网对战",null,()->{});
            if(practice){
                if(args.length>1&&!args[1].matches("[24]"))panel.trial(arena.model.Format.parse(args[1]));
                else panel.practice(args.length>1&&args[1].equals("4")?4:2);
            }else{
                panel.chooseFormat(arena.model.Format.PLATINUM);
                if(args.length>0&&args[0].equals("--formats"))panel.showFormats();
            }
        });
    }
}
