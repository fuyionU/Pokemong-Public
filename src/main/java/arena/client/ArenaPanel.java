package arena.client;

import arena.model.Profile;
import arena.model.Roster;
import arena.model.Format;
import arena.model.ExampleTeams;
import arena.model.Forms;
import java.time.LocalDateTime;
import arena.model.Roster.*;
import arena.model.State;
import arena.model.Trainer;
import arena.server.PracticeMatch;
import static arena.client.BattleHud.*;
import static java.awt.event.KeyEvent.*;
import java.awt.event.*;
import arena.model.Climate;
import arena.model.Weather;
import arena.model.State.*;
import arena.model.Training.Stat;
import static arena.client.GameArt.Menu.*;
import javax.swing.*;
import java.awt.Color;
import java.text.Normalizer;
import java.util.Locale;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.function.LongSupplier;
import java.util.List;
import java.util.function.Consumer;

/** Swing 画面和本地交互状态。血量、技能次数和胜负始终取自服务器快照。 */
final class ArenaPanel extends BattleCanvas implements Connection.View {
    final JTextField name=field("星旅人",711,183,328);
    final JTextField host=field("127.0.0.1",711,268,217);
    final JTextField port=field("24680",940,268,99);
    final JTextField code=field("",711,463,328);
    static final java.awt.Rectangle BOX_SEARCH=new java.awt.Rectangle(211,220,176,38);
    static final java.awt.Rectangle ITEM_SEARCH=new java.awt.Rectangle(692,53,230,42);
    final JTextField search=field("",BOX_SEARCH.x,BOX_SEARCH.y-2,BOX_SEARCH.width);
    final JTextField itemSearch=field("",ITEM_SEARCH.x,ITEM_SEARCH.y,ITEM_SEARCH.width);
    private static final int MENU_FRAME_MS=40;
    private final Timer timer=new Timer(MENU_FRAME_MS,e->{checkNight();repaint();});
    private DesktopSound desktop;
    private Consumer<BattleAudio.Sound> sink;
    final BattleAudio audio=new BattleAudio(s->{if(sink!=null)sink.accept(s);});
    void soundTo(Consumer<BattleAudio.Sound> receiver){sink=receiver;}
    private boolean muted,background;
    private DesktopPreferences preferences;
    void restorePreferences(){
        try{
            preferences=DesktopPreferences.load();
            name.setText(preferences.nickname());
            selectedTrainer=preferences.trainer();
            muted=preferences.muted();
        }catch(java.io.IOException e){note("独立对战设置读取失败，已保留原文件");}
    }
    void savePreferences(){
        if(preferences==null)return;
        String nick=name.getText().strip();
        var next=new DesktopPreferences(DesktopPreferences.validName(nick)?nick:preferences.nickname(),selectedTrainer,muted);
        if(next.equals(preferences))return;
        try{
            if(!preferences.equals(DesktopPreferences.load())){
                note("设置已被其他窗口更新，请重新启动");return;
            }
            next.save();preferences=next;
        }catch(java.io.IOException e){note("独立对战设置未保存，请检查存档目录");}
    }
    void localFocus(boolean active){
        background=!active;
        if(desktop!=null)desktop.mute(muted||background);
    }
    private int uiSerial;
    private void cue(String key){uiSerial++;audio.ui(key);}
    private void input(Runnable action,boolean back){
        boolean quiet=playback.active()||openingAt!=0;
        boolean sheet=settingsIndex>=0||help||logOpen||swapping||confirm||climateOpen;
        int before=uiSerial;
        action.run();
        if(quiet||uiSerial!=before)return;
        boolean after=settingsIndex>=0||help||logOpen||swapping||confirm||climateOpen;
        cue(sheet!=after?(after?"DP_OPEN2":"DP_CLOSE2"):back?"DP_BUTTON3":"DP_SELECT");
    }
    @Override void activate(Runnable action){input(action,false);}
    private void toggleSound(){
        muted=!muted;
        savePreferences();
        if(desktop!=null)desktop.mute(muted||background);
        note(muted?"游戏声音已关闭  ·  F8 恢复":"游戏声音已开启");
    }
    private Connection link;
    private long session;
    private PracticeMatch match;
    // 单独的构筑种子可重现对手阵容，不控制实战或行动随机数。
    final java.util.Random practiceTeams=new java.util.Random();
    private String traveller;
    Trainer selectedTrainer=Trainer.HILBERT;
    void arrive(String trainer){
        traveller=trainer;
        selectedTrainer=Trainer.fromNameplate(trainer);
        stadium=true;
        setOpaque(false);
        setSize(W,H);
        practice(2);
    }
    private boolean stationMode,preparing,stationConnected;
    private String mapFrame="",feedback="";
    private JTextField typing;

    private void loadTraveller(){
        openTeam(selectedTrainer.label);
        if(team.size()==0)for(int dex:new int[]{448,131,196,212,6,405})team.toggle(Roster.byDex(dex));
    }
    void station(String key,String host,int port,String code){
        selectedTrainer=Trainer.playable(key);
        stationMode=stadium=true;
        setOpaque(false);
        setSize(W,H);
        doLayout();
        loadTraveller();
        link=new Connection(this);
        link.connect(host,port,"STATION\t"+key+"\t"+code);
        syncFields();
    }
    @Override public void station(Connection source,String frame){
        if(link!=source||!stationMode)return;
        if(frame.equals("RETURNED")){
            // Keep the same map connection, including all other travellers.
            clearSession(true);
            preparing=false;typing=null;
            loadTraveller();
        }else if(frame.startsWith("PAIRED\t")){
            feedback=frame.substring(7)+"分队完成，请查看双方名单。";
        }else {mapFrame=frame;stationConnected=true;}
    }
    String stationStatus(){
        boolean lobby=state!=null&&state.phase()==Phase.LOBBY;
        String screen=link==null?"CLOSED":inBattle()?"PLAY":preparing&&lobby?"PREP":"MAP";
        String status=String.join("\t",screen,lobby?state.format().title:"",lobby&&state.self().ready()?"1":"0",
                lobby?""+state.units().stream().filter(Unit::ready).count():"0",
                lobby&&state.me()==state.setup().host()?"1":"0",feedback,
                state==null?"":state.phase().name(),state==null?"0":""+state.round());
        if(lobby&&state.size()==4&&state.units().size()==4){
            status+="\t"+state.me();
            for(int i=0;i<4;i++)status+="\t"+state.at(i).name();
        }
        feedback="";
        if(!mapFrame.isEmpty()){status+="\n"+mapFrame;mapFrame="";}
        return status;
    }
    void stationInput(String command){
        if(link==null)return;
        if(command.startsWith("POS ")||command.equals("BOARD")||command.equals("UNBOARD")
                ||command.equals("DEPART")||command.equals("ARRIVE")||command.equals("RETURN")){
            send(command.replace(' ','\t'));return;
        }
        if(state==null||inBattle())return;
        if(command.startsWith("PAIR ")){
            send("PAIR\t"+command.substring(5));
            return;
        }
        if(command.equals("START")||command.startsWith("START ")){
            boolean ready=state.self().ready();
            if(!ready){
                if(team.size()==0){feedback="请先在精灵仓库选一只精灵";return;}
                if(!team.encode().equals(arena.model.Loadout.encodeParty(state.self().party().stream().map(Member::build).toList()))){
                    send(team.command());feedback="队伍同步中，请确认后再开始";return;
                }
            }
            String mate=command.startsWith("START ")?"\t"+command.substring(6):"";
            send(ready?"READY\t0":"READY\t1"+mate);
            return;
        }
        if(!command.startsWith("OPEN ")||state.self().ready())return;
        preparing=true;typing=null;noticeEnd=0;
        switch(command.substring(5)){
            case "RULES" -> showFormats();
            case "PARTY","TRAIN" -> {
                if(team.size()>0)edit(team.at(0),command.endsWith("TRAIN"));
                else note("请从仓库选择队员，再点右侧配置或训练");
            }
            case "BOX" -> search.setText("");
        }
        syncFields();clearHits();
    }
    boolean showStationFrame(){return inBattle()||preparing&&state!=null;}
    private void closeDesk(){
        preparing=false;typing=null;clearHits();
    }
    private void backDesk(){
        if(slots!=null)slots.back();
        else if(typing!=null)typing=null;
        else if(confirm)confirm=false;
        else if(formats.visible())formats.close();
        else if(help||climateOpen)help=climateOpen=false;
        else if(statsId>=0)statsId=-1;
        else if(formView!=null)formView=null;
        else if(editor!=null)editor.back();
        else if(preparing)closeDesk();
        else if(localWarehouse)leave();
        clearHits();syncFields();repaint();
    }
    void exitCourt(){
        if(stationMode)send("RETURN");
        else leave();
    }
    void typeAt(int x,int y){
        typing=null;
        for(var f:List.of(search,itemSearch))if(f.isVisible()&&f.getBounds().contains(x,y))typing=f;
    }
    void typeCode(int c){
        if(typing==null||!typing.isVisible())return;
        String value=typing.getText();
        if(c==8){if(!value.isEmpty())typing.setText(value.substring(0,value.offsetByCodePoints(value.length(),-1)));}
        else if(c==10)typing=null;
        else if(Character.isValidCodePoint(c)&&c>=32&&value.length()<24)typing.setText(value+Character.toString(c));
    }
    void renderFields(java.awt.Graphics2D target){
        for(var f:List.of(search,itemSearch))if(f.isVisible()){
            var r=f.getBounds();
            var copy=target.create(r.x,r.y,r.width,r.height);
            try{f.paint(copy);}finally{copy.dispose();}
            if(f==typing){target.setColor(new Color(CYAN));target.drawLine(r.x,r.y+r.height-2,r.x+r.width,r.y+r.height-2);}
        }
    }
    boolean waitingForMatch(){return match!=null&&state==null;}
    boolean departed(){return stationMode?link==null:match==null;}

    private int aim=-1, reserve=-1;
    private boolean holdingOK,holdingDetails,quitSelected,agreeSelected;
    private final BattleDialogs dialogs=new BattleDialogs(this);
    private int settingsIndex=-1;
    private Contest voteInfo=Contest.FREE;
    private long voteEnds;
    private State state;
    private TeamStore team,personal;
    private TeamSlots slots;
    private PracticeMatch.Lineup chosen;
    void cueSave(){cue("DP_SAVE");}
    private void openSlots(TeamStore source,boolean collecting){
        typing=null;noticeEnd=0;
        TeamStore active=collecting?null:personal!=null?personal:source;
        slots=new TeamSlots(this,source,active,collecting,loaded->{
            slots=null;
            if(loaded!=null){
                team=loaded;personal=null;saveFailed=false;
                refreshWarehouse();
                if(!localWarehouse)send(team.command());
                note(loaded.slot==0?"已载入主队":"已载入队位 "+loaded.slot+"，修改将自动保存");
            }
            clearHits();syncFields();repaint();
        });
        syncFields();requestFocusInWindow();
    }
    private void offerRival(int x,int y){
        if(match==null||state.contest().continuing())return;
        var rival=match.finishedRival();
        String owner=traveller==null?name.getText().strip():selectedTrainer.label;
        if(rival!=null)hud.button("收藏电脑队伍",x,y,214,48,false,()->{
            if(!DesktopPreferences.validName(owner)){note("请在首页设置有效昵称后再练习");return;}
            openSlots(TeamStore.collected(owner,rival.party(),rival.journal()),true);
        });
    }
    private void useTeam(){
        if(team.size()==0){note("请先选择队员");return;}
        writeTeam();
        if(saveFailed){note("请先确认本机队伍已保存");return;}
        chosen=new PracticeMatch.Lineup(team.encode(),team.forms.encode());
        localWarehouse=false;
        try{
            startPractice(size,selectedFormat);
            noticeEnd=0;team=null;
        }catch(IllegalArgumentException e){
            localWarehouse=true;chosen=null;bridge=false;note(e.getMessage());syncFields();
        }
    }
    private final FormatView formats=new FormatView(this);
    private Format selectedFormat=Format.FREE;
    private long gameEnds;
    Format teamFormat(){return state==null?Format.FREE:state.format();}
    void chooseFormat(Format f){
        if(state!=null){
            if(state.me()==state.setup().host())send("FORMAT\t"+f.name());
            return;
        }
        selectedFormat=f;
        if(f!=Format.FREE)size=f.multi()?4:2;
    }
    void showFormats(){
        formats.open(state==null?selectedFormat:state.format());
        syncFields();requestFocusInWindow();
    }
    private void sample(){
        if(personal!=null){
            team=personal;personal=null;
        }else{
            personal=team;team=new TeamStore(personal.name);
            for(var b:ExampleTeams.forSeat(state.format(),state.me())){
                team.apply(b,-1);team.toggle(b.species());
            }
        }
        refreshWarehouse();send(team.command());
    }
    private MoveEditor editor;
    private FormView formView;
    private PracticeMatch.FieldTraining fieldTraining;
    private int statsId=-1;
    private boolean localWarehouse,saveFailed;
    private boolean join,help,confirm,logOpen,climateOpen;
    private long openingAt;
    private int size=4, move=0, scroll;
    private long deadline, noticeEnd;
    private String notice="";
    private final List<String> history=new ArrayList<>();
    final Playback playback=new Playback();
    private final LongSupplier clock;
    private record Incoming(State snapshot,long deadline){}
    private final ArrayDeque<Incoming> pending=new ArrayDeque<>();
    private Consumer<String> joined;

    ArenaPanel(){this(System::nanoTime);}
    ArenaPanel(LongSupplier clock){
        this.clock=clock;
        setFocusable(true);
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(VK_F8,0),"mute");
        getActionMap().put("mute",new AbstractAction(){
            @Override public void actionPerformed(java.awt.event.ActionEvent e){toggleSound();}
        });
        var keys=new KeyAdapter(){
            private boolean holdingBack;
            @Override public void keyPressed(KeyEvent e){
                if(!inBattle()&&e.getKeyCode()==VK_ESCAPE){
                    e.consume();
                    if(holdingBack)return;
                    holdingBack=true;
                    if(e.getSource() instanceof JTextField)requestFocusInWindow();
                    else backDesk();
                }else if(inBattle()){
                    int code=e.getKeyCode();
                    if(code==VK_ENTER||code==VK_SPACE||code==VK_ESCAPE||code==VK_LEFT||code==VK_RIGHT||
                       code==VK_UP||code==VK_DOWN||code>=VK_1&&code<=VK_6||"WASDQLHV".indexOf(code)>=0){
                        if((code==VK_ENTER||code==VK_SPACE)&&holdingOK)return;
                        if(code==VK_V){
                            if(holdingDetails)return;
                            holdingDetails=true;
                        }
                        input(()->battleKey(code),code==VK_ESCAPE);
                    }
                }
            }
            @Override public void keyReleased(KeyEvent e){
                if(e.getKeyCode()==VK_ENTER||e.getKeyCode()==VK_SPACE)holdingOK=false;
                if(e.getKeyCode()==VK_ESCAPE)holdingBack=false;
                if(e.getKeyCode()==VK_V)holdingDetails=false;
            }
        };
        addKeyListener(keys);
        for(var f:List.of(search,itemSearch)){
            f.enableInputMethods(true);
            f.addKeyListener(keys);
            f.addActionListener(e->requestFocusInWindow());
        }
        addFocusListener(new FocusAdapter(){
            @Override public void focusLost(FocusEvent e){holdingOK=holdingDetails=false;}
        });
        for(JTextField f:List.of(name,host,port,code)) f.addActionListener(e->connect());
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void insertUpdate(javax.swing.event.DocumentEvent e){filterWarehouse();}
            public void removeUpdate(javax.swing.event.DocumentEvent e){filterWarehouse();}
            public void changedUpdate(javax.swing.event.DocumentEvent e){filterWarehouse();}
        });
        filterWarehouse();
        itemSearch.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            private void update(){
                if(editor!=null&&editor.pickingItem())editor.filterItems(itemSearch.getText());
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e){update();}
            public void removeUpdate(javax.swing.event.DocumentEvent e){update();}
            public void changedUpdate(javax.swing.event.DocumentEvent e){update();}
        });
        addMouseWheelListener(e->{
            if(statsId>=0){stepStats(Integer.signum(e.getWheelRotation()));return;}
            if(editor!=null){editor.scroll(e.getWheelRotation());clearHits();repaint();return;}
            if(search.isVisible()){
                scrollWarehouse(e);
                return;
            }
            if(!logOpen)return;
            scroll=Math.max(0,Math.min(Math.max(0,history.size()-10),scroll+e.getWheelRotation()));
            repaint();
        });
        syncFields();
    }
    @Override public void addNotify(){
        super.addNotify();timer.start();
        if(sink==null&&!java.awt.GraphicsEnvironment.isHeadless()&&!Boolean.getBoolean("starisles.silent")){
            desktop=new DesktopSound();desktop.mute(muted||background);soundTo(desktop::accept);
            audio.music("lobby");
        }
    }
    @Override public void removeNotify(){timer.stop();if(desktop!=null){desktop.close();desktop=null;sink=null;}super.removeNotify();}
    private boolean inBattle(){return state!=null&&state.phase()!=Phase.LOBBY;}
    void practice(int players){
        leave();
        startPractice(players);
    }
    void trial(Format f){
        leave();
        chooseFormat(f);
        startPractice(size,f);
    }
    void trainBurmy(Forms.Terrain where){
        if(!localWarehouse||!team.inParty(412)){note("请在首页仓库让结草儿入队后练习");return;}
        fieldTraining=new PracticeMatch.FieldTraining(team.current(412),team.forms.encode(),where);
        localWarehouse=false;formView=null;
        startPractice(2);
    }
    private void startPractice(int players){startPractice(players,Format.FREE);}
    private void startPractice(int players,Format f){
        bridge=true;
        hd=true;
        // 旧会话可能仍有事件排在 Swing 队列里，按本局标识过滤。
        long id=session;
        match=new PracticeMatch(players,
                s->SwingUtilities.invokeLater(()->{if(id==session)update(null,s);}),
                message->SwingUtilities.invokeLater(()->{if(id==session)note(message);}),fieldTraining,traveller==null?selectedTrainer.label:traveller,f,selectedTrainer,practiceTeams.nextLong(),chosen);
        syncFields();
        requestFocusInWindow();
    }
    void syncFields(){
        itemSearch.setVisible(editor!=null&&editor.pickingItem());
        boolean show=state==null && match==null && link==null && !help && !localWarehouse&&!formats.visible();
        name.setVisible(show);host.setVisible(show);port.setVisible(show);code.setVisible(show && join);
        search.setVisible(slots==null&&(localWarehouse||state!=null&&state.phase()==Phase.LOBBY)&&statsId<0&&editor==null&&formView==null&&!help&&!confirm&&!climateOpen&&!formats.visible());
    }
    void launchLocal(String nick,int serverPort,int players,String room,Consumer<String> after){
        name.setText(nick);port.setText(""+serverPort);size=players;
        join=room!=null;code.setText(room);joined=after;connect();
    }
    private void connect(){
        if(link!=null||match!=null||localWarehouse)return;
        String n=name.getText().strip(), ip=host.getText().strip(), r=code.getText().strip();
        int p;
        try {p=Integer.parseInt(port.getText().strip());if(p<1||p>65535)throw new NumberFormatException();}
        catch(NumberFormatException e){note("端口范围为 1–65535");return;}
        if(!n.matches("[\\p{L}\\p{N}_-]{1,8}")){note("昵称限 1–8 个汉字、字母、数字、下划线或短横线");return;}
        if(ip.isBlank()){note("请输入服务器地址");return;}
        if(join&&!r.matches("[0-9]{5}")){note("请输入五位数字房号");return;}
        noticeEnd=0;
        openTeam(n);
        audio.music("link");link=new Connection(this);
        link.connect(ip,p,(join?"JOIN":"CREATE")+"\t"+n+"\t"+(join?r:size+"\t"+selectedFormat.name()));
        syncFields();repaint();
    }
    void leave(){clearSession(false);}
    private void clearSession(boolean keepLink){
        audio.clear();
        if(desktop!=null)audio.music("lobby");
        if(!keepLink&&link!=null)cue("DP_PC_LOGOFF");
        session++;formats.close();formats.reset();personal=null;slots=null;chosen=null;
        if(match!=null){match.close();match=null;}
        bridge=false;holdingOK=holdingDetails=false;aim=reserve=-1;hud.reset();
        timer.setDelay(MENU_FRAME_MS);clearHits();
        if(!keepLink&&link!=null){link.close();link=null;}
        localWarehouse=false;statsId=-1;editor=null;formView=null;fieldTraining=null;team=null;focus=0;
        settingsIndex=-1;
        voteInfo=Contest.FREE;
        state=null; joined=null; page=0; openingAt=0; logOpen=swapping=confirm=help=climateOpen=false; history.clear();playback.clear();pending.clear();
        search.setText("");noticeEnd=0;syncFields();repaint();
    }
    void note(String s){notice=s;noticeEnd=System.nanoTime()+3_500_000_000L;repaint();}
    @Override public void error(Connection source,String message,boolean fatal){
        if(link!=source)return;
        if(stationMode)feedback=message;
        if(fatal||state==null&&(!stationMode||!stationConnected))leave();
        note(message);
    }
    @Override public void update(Connection source,State s){
        if(link!=source)return;
        long now=System.nanoTime();
        // 投票按收包时间同步，不能等到本机回合动画播完才提示。
        updateSurrender(s,now);
        var frame=new Incoming(s,now+s.remainingMs()*1_000_000);
        // 其他玩家可能更早读完文字甚至返回房间，不截断本机的回收动作。
        if(playback.active()){pending.addLast(frame);return;}
        apply(frame);
    }
    private void apply(Incoming incoming){
        State previous=state,s=incoming.snapshot();
        pairedCourt=s.size()==4;
        if(stationMode){
            if(s.phase()!=Phase.LOBBY){preparing=false;typing=null;}
        }
        if(slots!=null&&(s.phase()!=Phase.LOBBY||s.self().ready()||previous!=null&&s.format()!=previous.format()))slots=null;
        state=s;deadline=incoming.deadline();
        gameEnds=deadline+(s.contest().gameMs()-s.remainingMs())*1_000_000L;
        if(formats.visible()&&(s.phase()!=Phase.LOBBY||previous==null||previous.format()!=s.format()))formats.close();
        if(s.format()!=Format.FREE)climateOpen=false;
        if(personal!=null&&s.phase()==Phase.LOBBY&&previous!=null&&(previous.format()!=s.format()||previous.me()!=s.me()&&previous.phase()==Phase.LOBBY)){
            // 同一赛制换席时，原样的示例队随新座位调整，手动改过的阵容跟随玩家。
            boolean reseated=stationMode&&previous.format()==s.format()&&s.size()==4;
            if(!reseated||team.encode().equals(arena.model.Loadout.encodeParty(ExampleTeams.forSeat(previous.format(),previous.me())))){
                editor=null;statsId=-1;formView=null;
                team=personal;personal=null;
                if(reseated)sample();
                else {refreshWarehouse();send(team.command());}
            }
        }
        if(!stationMode&&previous==null&&s.phase()==Phase.LOBBY&&link!=null&&s.self().trainer()!=selectedTrainer)
            send("TRAINER\t"+selectedTrainer.key);
        if(previous==null&&s.phase()==Phase.LOBBY&&team!=null&&team.size()>0)
            send(team.command());
        if(team!=null&&team.forms.sky()&&s.self().party().stream().anyMatch(m->
                Roster.get(m.species()).dex()==492&&m.copied()==null&&m.appearance()==Roster.byDex(492))){
            team.forms.land();team.syncForm(492);refreshWarehouse();writeTeam();
        }
        if(s.phase()==Phase.SELECT){
            if(previous==null||previous.phase()!=Phase.SELECT||previous.contest().serial()!=s.contest().serial()){
                formats.reset();swapping=help=confirm=climateOpen=logOpen=false;
                editor=null;statsId=-1;formView=null;openingAt=0;move=scroll=0;history.clear();
                requestFocusInWindow();
            }
        }else if(s.phase()==Phase.LOBBY){
            if(previous==null||previous.phase()!=Phase.LOBBY){
                editor=null;statsId=-1;confirm=help=climateOpen=false;
            }
            timer.setDelay(MENU_FRAME_MS);
            openingAt=0;logOpen=swapping=false;history.clear();scroll=0;move=0;
            if(s.self().ready()&&editor!=null){editor=null;statsId=-1;}
        }else{
            boolean entering=previous==null||previous.phase()==Phase.LOBBY||previous.phase()==Phase.SELECT||
                    previous.contest().serial()!=s.contest().serial();
            if(entering){
                help=confirm=false;
                timer.setDelay(16);
                SwingUtilities.invokeLater(()->{if(inBattle())requestFocusInWindow();});
            }
            statsId=-1;editor=null;formView=null;climateOpen=false;
            if(fieldTraining!=null&&s.phase()==Phase.END&&previous!=null&&previous.phase()!=Phase.END){
                if(s.self().appearance()!=Roster.byKey("burmy"+fieldTraining.terrain().cloak().suffix))
                    throw new IllegalStateException("练习结果与地形不符");
                team.forms.afterBattle(fieldTraining.terrain(),true,true);
                team.syncForm(412);writeTeam();
            }
            saveSketch(s);
            if(s.phase()!=Phase.BATTLE||s.round()!=1)openingAt=0;
            else if(entering&&(previous!=null||match!=null||s.format()!=Format.FREE))openingAt=System.nanoTime();
            boolean newRound=entering||previous.round()!=s.round()||s.phase()!=previous.phase()||s.me()!=previous.me();
            if(newRound||s.self().locked()){
                swapping=false;aim=reserve=-1;pivotAction=null;
            }
            if(newRound){
                hud.reset();
                move=0;
                for(int i=0;i<s.self().pp().size();i++)if(s.self().current().usable(i)){move=i;break;}
            }
            if(entering){
                history.clear();
                for(Event e:s.events())history.add(0,s.narrate(e));
            }else if(!s.events().isEmpty()&&previous!=null){
                openingAt=0;
                logOpen=swapping=help=false;
                if(!stationMode)confirm=false;
                scroll=0;
                if(previous.phase()!=Phase.REPLACE)history.add(0,"第 "+previous.round()+" 回合");
                for(Event e:s.events())history.add(0,s.narrate(e));
                playback.begin(previous,s.events(),clock.getAsLong());
            }
            if(canReplace()&&(newRound||previous.self().active()!=s.self().active()))openReserves(null);
        }
        syncFields();clearHits();repaint();
        audio.snapshot(previous,s,openingAt!=0);
        if(joined!=null){var callback=joined;joined=null;callback.accept(s.code());}
    }
    private void send(String frame){
        if(frame.startsWith("READY\t"))cue(frame.startsWith("READY\t1")?"PL_STAMP":"DP_BUTTON3");
        if(frame.startsWith("SELECT\t"))cue("DP_DECIDE");
        if(match!=null)match.send(frame);
        else if(link!=null)link.send(frame);
    }
    private void play(String frame){
        boolean staged=state.format().vgc()&&!state.contest().undo()&&state.at(state.me()^2).alive();
        cue(frame.startsWith("UNDO")?"DP_BUTTON3":staged?"DP_SELECT":"DP_DECIDE");
        send(state.format()==Format.FREE?frame:"PLAY\t"+state.contest().serial()+"\t"+state.me()+"\t"+frame);
    }
    private void toggleHelp(){help=!help;syncFields();}
    private boolean onMenu(){
        return !inBattle()||state.phase()==Phase.SELECT;
    }
    @Override void paintBackdrop(java.awt.Graphics2D target){
        if(onMenu())drawMenuArt(target,0,0,getWidth(),getHeight());
    }
    private static void drawMenuArt(java.awt.Graphics2D target,int x,int y,int width,int height){
        var art=image("ui/lobby-echo");
        double scale=Math.max(width/(double)art.getWidth(),height/(double)art.getHeight());
        int w=(int)Math.ceil(art.getWidth()*scale),h=(int)Math.ceil(art.getHeight()*scale);
        target.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        target.drawImage(art,x+width-w,y+(height-h)/2,w,h,null);
    }
    // 只填充一次切角区域，避免多层半透明矩形在角上叠色。
    void menuPanel(int x,int y,int w,int h){
        int r=x+w-1,b=y+h-1;
        var shape=new java.awt.Polygon(new int[]{x+5,r-5,r,r,r-5,x+5,x,x},
                new int[]{y,y,y+5,b-5,b,b,b-5,y+5},8);
        g.setColor(new Color(0xd1151530,true));
        g.fillPolygon(shape);
        g.setColor(new Color(LINE));
        g.drawPolygon(shape);
    }
    @Override void draw(){
        long now=clock.getAsLong();
        // Flush end markers before tick can retire a fast-forwarded action.
        if(playback.active())audio.advance(state,playback,now,-1,-1,-1);
        playback.tick(now);
        while(!playback.active()&&!pending.isEmpty())apply(pending.removeFirst());
        long wall=System.nanoTime();
        long elapsed=openingAt==0?-1:(wall-openingAt)/1_000_000L;
        if(elapsed>=State.OPENING_MS){openingAt=0;elapsed=-1;}
        audio.advance(state,playback,clock.getAsLong(),elapsed,
                state==null||state.remainingMs()<=0?-1:(deadline-wall)/1_000_000L,
                state==null||state.contest().gameMs()<0?-1:(gameEnds-wall)/1_000_000L);
        // 新版地图在整个窗口底层绘制静态背景。兼容仍请求完整 1280 × 720 图层的旧客户端。
        if(stadium&&onMenu()&&!Boolean.getBoolean("starisles.menuUnderlay")){
            var layer=(java.awt.Graphics2D)g.create();
            try{drawMenuArt(layer,-inset(),-topInset(),W+2*inset(),H+2*topInset());}
            finally{layer.dispose();}
        }
        if(editor==null||!editor.trainingOpen()){
            if(localWarehouse)offline();else if(match!=null&&state==null){
                rect(0,0,W,H,PAPER);center("准备练习赛…",W/2,H/2,20,TEXT);
            }else if(state==null)home();else if(state.phase()==Phase.LOBBY)lobby();
            else if(state.phase()==Phase.SELECT)formats.selection(state,deadline,this::send,this::askQuit);
            else battle((int)elapsed);
        }
        if(slots!=null){
            slots.draw();
            if(System.nanoTime()<noticeEnd){
                box(190,10,740,42,CYAN,INK);center(notice,560,31,17,CYAN);
            }
            return;
        }
        if(formView!=null)formView.draw();
        if(editor!=null)editor.draw();
        if(statsId>=0)drawStats();
        if(swapping&&!playback.active())reserves();
        if(climateOpen)climatePicker();
        if(formats.visible()){
            formats.picker(state,state==null?size:state.size(),this::chooseFormat,this::trial);
            return;
        }
        if(inBattle()){
            if(voting())voteDialog();
            else if(confirm)quitDialog();
            else if(help)battleHelp();
            else if(settingsIndex>=0)battleSettings();
            if(System.nanoTime()<noticeEnd)hud.toast(notice);
            return;
        }
        if(help)rules();
        if(confirm){
            clearHits();shade(0,0,W,H,INK,195);box(320,242,480,216,LINE,PANEL);
            center("要离开房间吗？",560,292,25,WHITE);
            center("当前座位将被释放。",560,338,17,DIM);
            tab("取消",352,380,196,47,false,()->{confirm=false;syncFields();});
            button("离开房间",572,380,196,47,PINK,this::leave);
        }
        if(System.nanoTime()<noticeEnd){
            int top=localWarehouse?83:12;
            box(233,top,654,45,PINK,INK);center(notice,560,top+22,17,PINK);
        }
    }
    private void fieldBox(JTextField f,int x,int y,int w){
        box(x,y,w,42,f.hasFocus()?CYAN:LINE,INK);
    }
    private static final int INFERNAPE=Roster.byDex(392), EMPOLEON=Roster.byDex(395);
    private void home(){
        star(100,102,12,0xffb646);star(564,155,8,0x9273df);star(534,83,5,0x67bfcf);
        center("对 战 系 统",334,86,25,0x6942b4);
        center(State.GAME_NAME,336,165,75,0xd6c8ff);center(State.GAME_NAME,334,158,75,INK);
        box(200,226,268,38,LINE,INK);center("精灵竞技场     /     LAN",334,245,17,CYAN);
        art("island",-28,468,372,132);art("island",340,416,302,108);
        g.setColor(new Color(0x57162442,true));
        g.fillOval(54,488,213,28);g.fillOval(418,432,138,18);
        pet(INFERNAPE,155,536,258,false,false);
        pet(EMPOLEON,486,456,202,true,false);
        star(61,334,6,0x9273df);star(290,413,7,GOLD);star(582,295,9,0x9273df);
        if(link==null)for(int i=0;i<Trainer.PLAYERS.size();i++){
            var t=Trainer.PLAYERS.get(i);
            int x=51+i*144;
            boolean on=selectedTrainer==t,over=hot(x,542,135,76,()->{selectedTrainer=t;savePreferences();});
            box(x,542,135,76,on?GOLD:over?WHITE:LINE,on?0x473852:PANEL);
            BattleIntro.face(this,t,x+36,614,68,900);
            center(t.label,x+96,580,20,on?GOLD:WHITE);
        }
        if(link==null)tab(PARTY,selectedFormat==Format.FREE?"练习赛  "+(size==2?"1v1":"2v2"):"赛制练习",146,634,154,42,false,()->trial(selectedFormat));
        tab(RULES,"对战规则",486,634,130,42,false,this::toggleHelp);
        if(link==null)tab(DEX,"精灵仓库",326,634,136,42,false,()->{
            String nick=name.getText().strip();
            if(!nick.matches("[\\p{L}\\p{N}_-]{1,8}")){note("请先输入有效的训练师昵称");return;}
            openTeam(nick); localWarehouse=true;page=0;syncFields();
        });
        menuPanel(670,49,410,602);
        if(link!=null){
            GameArt.network(this,859,243,true);
            center("正在连接服务器…",875,301,23,WHITE);
            tab("取消连接",775,370,200,48,false,this::leave);return;
        }
        tab(FLAG,"创建房间",711,84,159,49,!join,()->{join=false;syncFields();});
        tab(TRAINER,"加入房间",880,84,159,49,join,()->{join=true;syncFields();});
        bold("训练师昵称",711,163,16,WHITE);text("最多 8 字",966,163,15,DIM);fieldBox(name,711,183,328);
        bold("服务器地址",711,248,16,WHITE);bold("端口",940,248,16,WHITE);
        fieldBox(host,711,268,217);fieldBox(port,940,268,99);
        rect(711,339,328,2,LINE);
        if(join){
            bold("输入房主分享的五位房号",711,383,19,WHITE);
            text("两端需连接同一台服务器",711,424,16,DIM);fieldBox(code,711,463,328);
        }else{
            tab("选择赛制    "+selectedFormat.title+"  >",711,351,328,42,true,this::showFormats);
            for(int i=0;i<2;i++){
                int count=i==0?2:4,x=711+i*169;
                boolean on=size==count, over=hot(x,405,159,100,()->{
                    size=count;
                    if(!selectedFormat.fits(count))chooseFormat(count==2?Format.PLATINUM:Format.PARTNERS);
                });
                box(x,405,159,100,on?GOLD:over?WHITE:LINE,on?0x48394e:INK);
                center(i==0?"1v1":"2v2",x+80,436,29,on?GOLD:WHITE);
                center(i==0?(selectedFormat.vgc()?"双人双打":"双人单打"):"四人组队",x+80,477,16,on?GOLD:DIM);
            }
        }
        button(join?"加入房间":"创建房间",711,540,328,55,GOLD,this::connect);
        center("先启动独立服务器，再连接",875,620,14,DIM);
    }
    private void battleHeader(){
        if(state.size()==2){
            hud.duelHeader(state,playback,deadline,match==null?"房间 "+state.code():null);
            return;
        }
        rect(-inset(),-topInset(),W+2*inset(),60+topInset(),DEEP);
        rect(-inset(),57,W+2*inset(),3,ACCENT);
        GameArt.network(this,15,30,false);
        bold(stadium?"星弧竞技场":state.mode(),57,31,22,PAPER);
        if(voteStatus()==Surrender.WAITING&&voteInfo.voteMs()>=0){
            dialogs.waiting(voteSeconds());
        }else if(match==null)bold("房间 "+state.code(),205,31,19,ACCENT);
        else if(fieldTraining!=null)bold("场地练习",205,31,19,ACCENT);
        else bold("练习赛",205,31,19,ACCENT);
        if(state.format().vgc()&&state.phase()!=Phase.END){
            long t=Math.min(900,Math.max(0,(gameEnds-System.nanoTime()+999999999L)/1000000000L));
            center(String.format("%d:%02d",t/60,t%60),400,31,17,t<60?0xff8a78:ACCENT);
        }else BattleGlyph.chevron(this,413,31,1,ACCENT);
        hud.clock(state,playback,deadline);
        var sky=playback.active()?playback.sky:state.sky();
        if(sky.weather()!=Weather.CLEAR){
            WeatherArt.badge(this,sky);
            center(Roster.seat(state.me()),861,31,18,ACCENT);
        }else bold("你是 "+Roster.seat(state.me()),792,31,17,ACCENT);
    }
    private void header(){
        if(state.phase()!=Phase.LOBBY){battleHeader();return;}
        menuPanel(6,2,W-12,62);
        GameArt.network(this,15,30,false);bold(State.GAME_NAME,57,31,22,WHITE);
        bold(state.mode(),177,31,20,CYAN);
        if(match==null){
            text("房间",249,31,18,DIM);bold(state.code(),294,31,21,GOLD);
        }else if(fieldTraining!=null){
            String terrain=switch(fieldTraining.terrain()){
                case GRASS -> "草丛";
                case CAVE -> "洞窟";
                case BRIDGE -> "桥上";
                default -> "场地";
            };
            bold(terrain+"练习",262,31,20,GOLD);
        }else bold(stadium?"星弧竞技场":"练习赛",262,31,20,GOLD);
        tab(state.format()==Format.FREE?"选择赛制":state.format().title,374,12,180,38,state.format()!=Format.FREE,this::showFormats);
        if(state.format()!=Format.FREE){
            fit(state.contest().game()>1?state.contest().score():state.format().roster()+"   "+state.format().series(),573,31,17,206,GOLD);
        }else{
        tab(state.setup().map()==Climate.DISTORTION_WORLD?"毁坏的世界":"地图天气 "+state.setup().initial().label,608,12,164,38,state.setup().map()!=Climate.STANDARD,
                ()->{climateOpen=true;syncFields();});
        }
        int color=state.me()%2==0?CYAN:PINK;
        var sky=playback.active()?playback.sky:state.sky();
        if(sky.weather()!=Weather.CLEAR){
            WeatherArt.badge(this,sky);
            center(Roster.seat(state.me()),861,31,18,color);
        }else bold("你是 "+Roster.seat(state.me()),792,31,17,color);
        tab(RULES,"规则",891,12,88,38,false,this::toggleHelp);
        tab(BACK,stationMode?"返回":"离开",996,12,99,38,false,stationMode?this::closeDesk:this::askQuit);
    }
    private static final int PAGE_SIZE=12;
    private int page;
    private int focus;
    private boolean swapping;
    private String pivotAction;
    private boolean canReserve(int i){
        var u=state.self();
        var member=u.party().get(i);
        return i!=u.active()&&member.hp()>0&&(!state.format().vgc()||
                i!=state.at(state.me()^2).active()&&member.species()!=state.contest().reserved());
    }
    private void submit(int turn,int skill,int seat){
        String command="ACT\t"+turn+"\t"+skill+"\t"+seat;
        int id=skillAt(skill).id();
        boolean pivot=id==226||id==521||id==369||id==361||id==461;
        var current=state.self().current();
        boolean eject=current.itemId()==arena.model.HeldItem.EJECT_BUTTON&&!current.suppressed();
        if(pivot||eject){
            int[] bench=java.util.stream.IntStream.range(0,state.self().party().size()).filter(this::canReserve).toArray();
            if(bench.length>1||pivot&&bench.length>0){openReserves(command);return;}
        }
        play(command);
    }
    private void saveSketch(State s){
        if(team==null||saveFailed||personal!=null||s.format()!=Format.FREE)return;
        for(Member m:s.self().party()){
            int pos=team.position(m.species());
            if(pos<0)continue;
            var before=team.build(m.species());
            int slot=before.ids().indexOf(166);
            if(slot<0||before.equals(m.build()))continue;
            int id=m.build().ids().get(slot);
            if(before.ids().contains(id)||!before.put(slot,id).equals(m.build()))continue;
            team.apply(m.build(),pos);
            try{team.write();}
            catch(java.io.IOException ex){saveFailed=true;note("写生配招保存失败，请检查存档目录权限");}
        }
    }

    private void lobby(){
        header();
        Unit self=state.self();
        for(int i=0;i<state.size();i++){
            int seat=i, x=i%2==0?24:600, y=state.size()==2?108:78+58*(i/2), c=i%2==0?CYAN:PINK;
            Unit u=state.at(i);
            boolean hover=hot(x,y,496,52,u==null&&!stationMode&&!self.ready()?()->send("SEAT\t"+seat):null);
            box(x,y,496,52,i==state.me()?c:LINE,hover?LIGHT:INK);
            bold(Roster.seat(i),x+16,y+26,17,c);
            if(u==null){text(stationMode?"正在分配座位":"等待加入   /   点击换到此处",x+62,y+26,16,DIM);continue;}
            fit(u.name()+(i==state.me()?" (你)":""),x+59,y+26,16,139,WHITE);
            boolean change=!stationMode&&i==state.me()&&!self.ready()&&state.contest().game()==1;
            if(change){
                tab(u.trainer().label+" >",x+199,y+9,62,34,true,()->{
                    int next=(Trainer.PLAYERS.indexOf(selectedTrainer)+1)%Trainer.PLAYERS.size();
                    selectedTrainer=Trainer.PLAYERS.get(next);
                    savePreferences();
                    send("TRAINER\t"+selectedTrainer.key);
                });
            }else center(u.trainer().label,x+229,y+26,15,DIM);
            if(state.format()!=Format.FREE&&i!=state.me()){
                text("名单保密",x+264,y+26,15,DIM);
            }else{
                if(!u.party().isEmpty())GameArt.party(this,u.species(),x+274,y+26);
                fit(u.party().isEmpty()?"未选首发":u.pet().shortName(),x+293,y+26,15,64,DIM);
                bold(u.party().size()+"/"+(state.format()==Format.FREE?6:state.format().register),x+362,y+26,15,WHITE);
            }
            center(u.ready()?"已准备":"编队中",x+447,y+26,16,u.ready()?CYAN:DIM);
        }
        slab(536,114,48,40,INK);
        center("VS",560,133,24,GOLD);
        warehouse(self.ready());
        lineup(self.ready());
    }

    private void climatePicker(){
        clearHits();shade(0,0,W,H,INK,212);
        var setup=state.setup();
        boolean host=state.me()==setup.host(),locked=state.units().stream().anyMatch(Unit::ready);
        box(96,45,928,605,LINE,INK);
        bold("地图天气",134,93,29,GOLD);
        String hint=!host?"由房主 "+Roster.seat(setup.host())+" 设置":locked?"全员取消准备后可调整":"点击地点设置开场天气";
        text(hint,315,94,18,DIM);
        tab(BACK,"返回",869,72,113,41,false,()->{climateOpen=false;syncFields();});
        var date=setup.date();
        text("固定天气",136,150,20,CYAN);
        text("按日期变化",580,150,20,CYAN);
        text("服务器日期  "+date.getMonthValue()+" 月 "+date.getDayOfMonth()+" 日",767,151,16,DIM);
        for(Climate map:Climate.values()){
            if(map==Climate.DISTORTION_WORLD)continue;
            int i=map.ordinal(), x=134+(i/5)*444, y=174+(i%5)*76;
            boolean selected=map==setup.map();
            Weather w=map.battle(date);
            boolean over=hot(x,y,406,65,host&&!locked?()->{
                send("CLIMATE\t"+i);climateOpen=false;syncFields();
            }:null);
            box(x,y,406,65,selected?GOLD:over?WHITE:LINE,selected?0x423654:over?LIGHT:PANEL);
            if(w==Weather.CLEAR){
                slab(x+12,y+10,72,45,INK);
                center("—",x+48,y+32,22,DIM);
            }else art("weather/"+w.art,x+12,y+10,72,45);
            String detail=map.description(date);
            fit(map.label,x+101,y+(detail.isEmpty()?32:22),20,175,selected?GOLD:WHITE);
            if(!detail.isEmpty())text(detail,x+101,y+47,15,DIM);
            center(w.label,x+320,y+32,18,WeatherArt.accent(w));
            if(selected)center("◆",x+382,y+32,16,GOLD);
        }
        rect(135,564,845,2,LINE);
        tab("毁坏的世界",135,578,170,43,setup.map()==Climate.DISTORTION_WORLD,host&&!locked?()->{
            send("CLIMATE\t"+Climate.DISTORTION_WORLD.ordinal());climateOpen=false;syncFields();
        }:null);
        text("此处骑拉帝纳自动变为起源形态，无需宝珠。",330,598,17,WHITE);
        text("地图天气可被覆盖，所有地点沿用随机战斗背景。",330,622,16,DIM);
    }
    private final List<Integer> visibleIds=new ArrayList<>();
    private int pageCount(){return Math.max(1,(visibleIds.size()+PAGE_SIZE-1)/PAGE_SIZE);}
    private double wheelRemainder;
    private long wheelTime;
    private void scrollWarehouse(MouseWheelEvent event){
        // A precision wheel can send several fractions of a notch with zero integer rotation.
        double delta=event.getPreciseWheelRotation();
        if(event.getWhen()-wheelTime>250 || delta*wheelRemainder<0)wheelRemainder=0;
        wheelTime=event.getWhen();
        wheelRemainder+=delta;
        if(Math.abs(wheelRemainder)>=1)turnPage(wheelRemainder>0?1:-1);
    }
    private void turnPage(int direction){
        wheelRemainder=0;
        int next=page+direction;
        if(next<0||next>=pageCount())return;
        page=next;
        focus=page*PAGE_SIZE;
        clearHits();
        cue("DP_MEKURU3");
        repaint();
    }
    private static String normalize(String value){
        return Normalizer.normalize(value.strip(),Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }
    private static String nameKey(String s){
        return normalize(s).replace("(","").replace(")","").replace("·","").replace(" ","")
                .replace("-","").replace("_","").replace(".","").replace("'","").replace("’","")
                .replace("♀","f").replace("♂","m");
    }
    private static boolean abilityMatches(int id,String query){
        return id!=0&&(Profile.abilityName(id).equals(query)||id==106&&query.equals("引爆"));
    }
    private void filterWarehouse(){
        String query=normalize(search.getText());
        String key=nameKey(query);
        String number=query.replace(" ","").replaceFirst("^(?:#|no[.]?)?0*(?=[0-9])","");
        boolean numeric=number.matches("[0-9]+");
        Element type=null;
        for(var element:Element.values())
            if(query.equals(element.label)||query.equals(element.label+"系")||
                    element==Element.PSYCHIC&&query.equals("超能力"))type=element;
        visibleIds.clear();
        for(int dex=1;dex<=Roster.DEX_COUNT;dex++){
            int id=team==null?Roster.byDex(dex):team.visible(dex);
            Species sp=Roster.get(id);
            boolean match;
            if(numeric)match=number.equals(""+sp.dex());
            else if(type!=null)match=sp.has(type);
            else if(query.equals("合众")||query.equals("黑白"))match=dex>Roster.PLATINUM_DEX;
            else if(query.equals("隐藏特性")||query.equals("梦特"))match=Profile.hiddenFor(sp)!=0;
            else if(query.equals("第二特性")||query.equals("普通特性2"))match=Profile.alternateFor(sp)!=0;
            else if(abilityMatches(Profile.traits(sp).ability(),query)||abilityMatches(Profile.alternateFor(sp),query)
                    ||abilityMatches(Profile.hiddenFor(sp),query))match=true;
            else if(query.equals("形态"))match=Forms.VARIABLE.contains(dex);
            else if(query.equals("基础"))match=!sp.isForm();
            else match=query.isEmpty()||dex==413&&key.equals("虫甲圣女")||
                    sp.isForm()&&(nameKey(Roster.get(Roster.byDex(dex)).name()).contains(key)
                    ||nameKey(Roster.get(Roster.byDex(dex)).art()).contains(key))||nameKey(sp.name()).contains(key)||nameKey(sp.shortName()).contains(key)
                    ||nameKey(sp.art()).contains(key)||sp.art().equals("unown")&&key.equals("unowna");
            if(match)visibleIds.add(id);
        }
        wheelRemainder=0;
        page=focus=0;clearHits();repaint();
    }
    private void refreshWarehouse(){
        int lastPage=page,lastFocus=focus;
        filterWarehouse();
        page=Math.min(lastPage,pageCount()-1);
        focus=Math.max(0,Math.min(lastFocus,visibleIds.size()-1));
    }
    private void openTeam(String nick){
        savePreferences();
        team=new TeamStore(nick);saveFailed=false;
        try{team.read();}
        catch(java.io.IOException ex){saveFailed=true;note("存档读取失败，暂用空队伍");}
        filterWarehouse();
    }
    private void checkNight(){
        if(team!=null&&team.forms.sky()&&!inBattle()&&team.forms.landIfExpired(LocalDateTime.now())){
            team.syncForm(492);
            if(editor!=null&&Roster.get(editor.draft().species()).dex()==492)editor=null;
            if(statsId>=0&&Roster.get(statsId).dex()==492)statsId=Roster.byDex(492);
            refreshWarehouse();syncFields();writeTeam();
            note("入夜了，谢米已变回陆上形态");
        }
    }
    private void saveTeam(){
        editor=null;syncFields();refreshWarehouse();
        if(!localWarehouse)send(team.command());
        writeTeam();
    }
    private void writeTeam(){
        if(personal!=null)return;
        try{team.write();saveFailed=false;}
        catch(java.io.IOException e){saveFailed=true;note("本机存档写入失败，请检查存档目录权限");}
    }
    private void offline(){
        menuPanel(6,2,W-12,62);
        bold("精灵仓库",29,30,24,GOLD);
        text("训练师   "+team.name,185,30,19,WHITE);
        tab(BACK,"返回首页",952,10,140,39,false,this::leave);
        fit(selectedFormat.title+"  ·  "+(selectedFormat==Format.FREE?(size==2?"1v1":"2v2"):selectedFormat.roster()),428,30,17,295,DIM);
        button("用此队练习",741,10,172,39,GOLD,team.size()==0?null:this::useTeam);
        bold("组建同行队伍",46,112,28,INK);
        shade(39,139,769,34,0xffffff,190);
        text("左键编队，右键查看能力值，滚轮翻页。可搜「合众」「梦特」或特性名。",47,156,18,INK);
        warehouse(false);lineup(false);
    }
    void searchBox(JTextField field,java.awt.Rectangle bounds,String hint){
        box(bounds.x,bounds.y,bounds.width,bounds.height,field.hasFocus()?CYAN:LINE,PANEL);
        if(field.getText().isEmpty()&&!field.hasFocus())
            text(hint,bounds.x+12,bounds.y+bounds.height/2,16,DIM);
    }
    private void warehouse(boolean ready){
        menuPanel(24,207,674,471);
        bold("精灵仓库",45,239,22,WHITE);
        text(visibleIds.size()+" 只",146,240,16,DIM);
        searchBox(search,BOX_SEARCH,"中文 / 英文 / 编号");
        tab("×",394,221,34,36,false,search.getText().isEmpty()?null:()->search.setText(""));
        int pages=pageCount();
        tab("上一页",438,221,80,36,false,page==0?null:()->turnPage(-1));
        center((page+1)+" / "+pages,558,239,16,CYAN);
        tab("下一页",598,221,80,36,false,page+1==pages?null:()->turnPage(1));
        if(visibleIds.isEmpty()){
            center("没有匹配的精灵",361,424,24,WHITE);
            center("试试「皮卡丘」「Pikachu」「025」或属性「电」",361,472,17,DIM);
            return;
        }
        if(focus/PAGE_SIZE!=page)focus=page*PAGE_SIZE;
        for(int i=0;i<PAGE_SIZE;i++){
            int position=page*PAGE_SIZE+i;
            if(position>=visibleIds.size())break;
            int id=visibleIds.get(position);
            int x=44+161*(i%4),y=273+99*(i/4);
            Species sp=Roster.get(id);
            boolean selected=team.position(id)>=0;
            boolean over=hot(x,y,151,89,()->{
                if(ready)note("取消准备后可编辑队伍");
                else if(team.forms.fused()==sp.dex())note("请先让酋雷姆分离");
                else if(!selected&&team.size()>=((state==null||state.format()==Format.FREE)?Roster.LIMIT:state.format().register))
                    note("队伍已满，请先移出一只精灵");
                else {team.toggle(id);saveTeam();cue("DP_POKELIST_001");}
            },()->showStats(id));
            if(over&&statsId<0&&editor==null&&!confirm&&!help)focus=position;
            box(x,y,151,89,selected?GOLD:over?WHITE:LINE,selected?0x423652:over?LIGHT:PANEL);
            GameArt.warehousePet(this,id,x,y,clock.getAsLong());
            fit(sp.shortName(),x+62,y+20,17,85,WHITE);
            text("HP "+team.build(id).stat(Stat.HP),x+63,y+42,14,DIM);
            if(selected){
                slab(x+121,y+32,22,20,GOLD);
                center(""+(team.position(id)+1),x+132,y+42,15,INK);
            }
            GameArt.warehouseTypes(this,sp,x,y);
            if(sp.secondary()==null)text("速度 "+team.build(id).stat(Stat.SPEED),x+70,y+71,14,DIM);
        }
        int preview=visibleIds.get(focus);
        Species sp=Roster.get(preview);
        var set=team.build(preview).moves();
        Move special=team.build(preview).item().applyPlate(set.get(0),sp);
        rect(44,575,634,2,LINE);
        text("#"+sp.dex(),45,601,16,DIM);
        fit(sp.shortName(),92,601,19,96,sp.element().rgb);
        text(sp.types(),195,601,16,WHITE);
        text("速度 "+team.build(preview).stat(Stat.SPEED),272,601,16,DIM);
        if(Forms.VARIABLE.contains(sp.dex()))tab("形态条件",440,583,119,36,false,ready?null:()->openForms(sp.dex()));
        else fit(special.name()+"  ·  "+special.help(),356,601,16,207,GOLD);
        tab("能力值",574,583,104,36,false,()->showStats(preview));
        for(int i=0;i<4;i++){
            int x=44+161*i;
            slab(x,626,151,34,PANEL);
            if(i>=set.size()){center("—",x+75,643,16,LINE);continue;}
            Move m=team.build(preview).item().applyPlate(set.get(i),sp);
            center(m.name(),x+75,643,16,m.type()==null?DIM:m.type().rgb);
        }
    }

    private void openForms(int dex){
        formView=new FormView(this,team,dex,localWarehouse,this::saveTeam);
        syncFields();
    }
    void closeForms(){formView=null;syncFields();}
    void formMoves(int dex){
        edit(team.current(dex).species(),false);
    }
    void formItems(int dex,String query){
        formMoves(dex);
        if(editor==null)return;
        editor.openFormPicker();
        itemSearch.setText(query);
    }
    void showStats(int id){
        statsId=id;
        if(id>=0){cue("DP_ZUKAN01");audio.detail(id);}
        syncFields();
    }
    private void stepStats(int delta){
        if(editor!=null||visibleIds.isEmpty())return;
        int index=Math.floorMod(visibleIds.indexOf(statsId)+delta,visibleIds.size());
        statsId=visibleIds.get(index);audio.detail(statsId);
        focus=index;page=index/PAGE_SIZE;
        clearHits();repaint();
    }
    private void drawStats(){
        boolean browse=editor==null&&visibleIds.size()>1;
        boolean locked=state!=null&&state.self().ready();
        var build=editor==null?team.build(statsId):editor.draft();
        StatsView.draw(this,build,browse?()->stepStats(-1):null,browse?()->stepStats(1):null,
                ()->showStats(-1),locked?null:()->edit(build.species(),true));
    }
    private void edit(int id,boolean train){
        if(state!=null&&state.self().ready()){note("取消准备后可编辑队伍");return;}
        int previousStats=statsId;
        FormView previousForm=formView;
        statsId=-1;formView=null;
        if(editor==null){
            editor=new MoveEditor(this,team,id,train,()->{
                editor=null;statsId=previousStats;formView=previousForm;syncFields();
            },()->{saveTeam();if(!saveFailed)cue("DP_SAVE");});
        }else if(train)editor.showTraining(previousStats);
        syncFields();
    }

    private void lineup(boolean ready){
        int count=team.size();
        Format f=state==null?Format.FREE:state.format();
        menuPanel(715,207,381,471);
        bold(personal!=null?"示例":team.slot==0?"主队":"队 "+team.slot,735,239,21,WHITE);
        if(!ready)tab("配队存档",795,219,96,37,false,()->openSlots(team,false));
        if(f==Format.FREE)text(saveFailed?"未保存":"本机已保存",905,239,15,saveFailed?PINK:CYAN);
        else tab(personal==null?"示例队":"恢复自选",899,219,106,37,personal!=null,ready?null:this::sample);
        bold(count+" / "+(f==Format.FREE?Roster.LIMIT:f.register),1016,239,19,GOLD);
        for(int i=0;i<Roster.LIMIT;i++){
            int y=271+i*50;
            shade(725,y,361,44,i==0&&count>0?0x75416d:INK,i==0&&count>0?114:56);
            center(""+(i+1),738,y+22,16,i==0?GOLD:DIM);
            if(i>=count){
                text(i==0?"从左侧仓库选择成员":f!=Format.FREE&&i>=f.register?"本赛制不使用":"空位",787,y+22,15,DIM);
                continue;
            }
            int id=team.at(i);
            GameArt.party(this,id,757,y+22);
            fit(Roster.get(id).shortName(),774,y+22,16,73,f.problem(team.build(id)).isEmpty()?WHITE:PINK);
            if(!ready){
                tab("训练",849,y+5,52,33,false,()->edit(id,true));
                tab("配置",907,y+5,52,33,false,()->edit(id,false));
                if(i!=0)tab(f.select()?"置顶":"首发",965,y+5,52,33,false,()->{team.apply(team.build(id),0);saveTeam();});
                tab("移出",1023,y+5,52,33,false,()->{team.toggle(id);saveTeam();});
            }
            if(i==0)center(f.select()?"候选":"首发",991,y+22,16,GOLD);
        }
        if(ready)center("已锁定阵容，等待全员准备",905,589,16,DIM);
        else{
            if(f==Format.FREE)text("点「配置」可选特性和道具",741,589,16,DIM);
            else{
                String issue=f.check(java.util.stream.IntStream.range(0,count).mapToObj(j->team.build(team.at(j))).toList());
                fit(!issue.isEmpty()?issue:personal!=null?"示例队 · 改动不存档":f.select()?"准备后再选出首发":"按队首出场",736,589,16,205,issue.isEmpty()?DIM:PINK);
            }
            tab("形态一览",945,571,132,35,false,()->openForms(visibleIds.isEmpty()?479:Roster.get(visibleIds.get(focus)).dex()));
        }
        if(stationMode)button("返回接待处    Esc",734,613,343,46,GOLD,this::closeDesk);
        else if(localWarehouse)button("保存并返回",734,613,343,46,GOLD,()->{saveTeam();if(!saveFailed){leave();cue("DP_SAVE");}});
        else button(ready?"取消准备":f.select()?"准备选出  ·  "+f.roster():"准备对战",734,613,343,46,ready?CYAN:GOLD,
                count==0?null:()->{
                    if(!ready&&f!=Format.FREE){
                        String issue=f.check(java.util.stream.IntStream.range(0,count).mapToObj(j->team.build(team.at(j))).toList());
                        if(!issue.isEmpty()){note(issue);return;}
                        if(count!=f.register){note("请报名 "+f.register+" 只精灵");return;}
                        if(!team.encode().equals(arena.model.Loadout.encodeParty(state.self().party().stream().map(Member::build).toList()))){
                            send(team.command());note("正在同步队伍，请稍后再准备");return;
                        }
                    }
                    send("READY\t"+(ready?0:1));
                });
    }

    private boolean available(int slot){
        var self=state.self();
        return slot>=0&&slot<self.party().size()&&canReserve(slot)
                &&(canReplace()||canAct()&&(pivotAction!=null||!self.current().trapped()));
    }
    private static int cycle(int index,int direction,int count,java.util.function.IntPredicate eligible){
        for(int i=0;i<count;i++){
            index=Math.floorMod(index+direction,count);
            if(eligible.test(index))return index;
        }
        return -1;
    }
    private void openReserves(String command){
        cue("DP_OPEN2");aim=-1;swapping=true;pivotAction=command;
        reserve=cycle(-1,1,state.self().party().size(),this::available);
    }
    private void chooseReserve(int slot){
        if(!available(slot))return;
        var self=state.self();
        String command=canReplace()?"REPLACE\t"+state.round()+"\t"+self.active():
                pivotAction==null?"SWAP\t"+state.round():pivotAction;
        swapping=false;
        play(command+"\t"+self.party().get(slot).species());
    }
    private void reserves(){
        boolean replacing=canReplace();
        String caption=replacing?"选择出战精灵":pivotAction==null?"同行队伍":"选择接替精灵";
        String hint=replacing?"补位不消耗下一回合行动":pivotAction!=null?
                (state.self().current().itemId()==arena.model.HeldItem.EJECT_BUTTON?"预选逃脱按键或招式的接替者":"招式生效后上场"):
                !canAct()?"本回合仅可查看":state.self().current().trapped()?"当前无法普通换人":"主动换人会消耗本回合行动";
        hud.overlay(PARTY,187,100+hud.slide(),746,500,caption,hint,replacing?"查看战场":"返回",()->swapping=false);
        var self=state.self();
        for(int i=0;i<6;i++){
            int x=215+i%2*350,y=193+hud.slide()+i/2*122,slot=i;
            if(i>=self.party().size()){
                slab(x,y,338,110,HOVER);
                center("—",x+169,y+55,20,RULE);continue;
            }
            var m=self.party().get(i);
            boolean active=i==self.active()&&self.alive()||state.format().vgc()&&i==state.at(state.me()^2).active()&&m.hp()>0,ok=available(i);
            boolean over=hot(x,y,338,110,ok?()->chooseReserve(slot):null);
            boolean selected=ok&&reserve==i;
            int fg=selected?PAPER:m.hp()==0?MUTED:TEXT,sub=selected?PAPER:MUTED;
            slab(x,y,338,110,selected?TEXT:active||over?PINE:RULE);
            slab(x+1,y+1,336,108,selected?TEXT:over?HOVER:PAPER);
            pet(m.appearance(),x+46,y+96,84,false,m.hp()==0);
            fit(m.pet().shortName(),x+92,y+28,21,m.itemId()==0?141:108,fg);
            if(m.itemId()!=0)GameArt.item(this,m.item(),x+199,y+10,36);
            if(m.hp()>0)bold(active?"在场":m.species()==state.contest().reserved()?"已选":replacing?"出战":ok?"换上场":"后备",x+254,y+28,18,
                    selected?PAPER:active?PINE:ok?TEXT:MUTED);
            text("HP  "+m.hp()+" / "+m.maxHp(),x+92,y+56,18,sub);
            text("速度 "+m.activeBuild().training().value(m.pet(),Stat.SPEED),x+242,y+56,18,sub);
            if(m.traits().type()==null)GameArt.types(this,m.pet(),x+92,y+84);
            else art(GameArt.typeKey(m.traits().type()),x+92,y+70,64,28);
            String status=m.hp()==0?"倒下":m.status();
            String badge=GameArt.statusKey(status);
            if(badge!=null)art(badge,x+254,y+70,64,28);
            else if(!status.isEmpty())fit(status,x+254,y+84,16,64,fg);
            if(selected)BattleGlyph.arrow(this,x+236,y+28,PAPER);
        }
    }

    private boolean usable(int slot){
        var m=state.self().current();
        return slot>=0&&slot<m.pp().size()&&(m.usable(slot)||slot==0&&m.struggle());
    }
    private void select(int slot){
        if(canAct()&&usable(slot)){
            if(move!=slot)hud.ribbon.reset();
            move=slot;aim=-1;
        }
    }
    private void openSettings(){settingsIndex=0;}
    private Surrender voteStatus(){
        return state.contest().serial()==voteInfo.serial()?voteInfo.surrender():Surrender.NONE;
    }
    private boolean voting(){return voteStatus()==Surrender.REQUEST;}
    private long voteSeconds(){
        if(voteInfo.voteMs()<0)return State.NO_TIMER;
        return Math.max(0,(voteEnds-System.nanoTime()+999_999_999L)/1_000_000_000L);
    }
    private void updateSurrender(State current,long now){
        var old=voteInfo.surrender();
        voteInfo=current.contest();
        var vote=voteInfo.surrender();
        voteEnds=now+voteInfo.voteMs()*1_000_000L;
        if(current.phase()==Phase.LOBBY||current.phase()==Phase.SELECT)settingsIndex=-1;
        if(old==vote)return;
        // 队友离线时投票会变成直接投降，关闭原菜单以免误触。
        clearHits();
        settingsIndex=-1;
        agreeSelected=false;
        if(old==Surrender.WAITING||old==Surrender.REQUEST)noticeEnd=0;
        if(vote==Surrender.REQUEST)confirm=help=false;
        else if(vote==Surrender.WAITING&&voteInfo.voteMs()<0)note("已发起投降投票，等待队友同意");
        else if(vote==Surrender.TEAM&&(old==Surrender.WAITING||old==Surrender.REQUEST))
            note("投降未通过，继续对战");
    }
    private void surrender(String action){
        if(voteSeconds()==0)return;
        send("SURRENDER\t"+voteInfo.serial()+"\t"+voteInfo.voteId()+"\t"+action);
    }
    private void chooseSetting(int index){
        settingsIndex=-1;
        switch(index){
            case 0 -> toggleHelp();
            case 1 -> askQuit();
            case 2 -> surrender(switch(voteStatus()){
                case SOLO -> "SOLO";
                case TEAM -> "START";
                case WAITING -> "CANCEL";
                default -> throw new IllegalStateException("当前没有投降选项");
            });
        }
    }
    private void battleSettings(){
        String destination=stationMode||stadium?"返回星涧驿":match!=null?"结束练习赛":"退出房间";
        dialogs.settings(settingsIndex,voteStatus(),voteSeconds(),destination,this::chooseSetting,()->settingsIndex=-1);
    }
    private void voteDialog(){
        dialogs.vote(state.at(state.me()^2),voteSeconds(),agreeSelected,()->surrender("NO"),()->surrender("YES"));
    }
    private void askQuit(){confirm=true;quitSelected=false;syncFields();}
    private void finishMatch(){
        if(fieldTraining!=null){
            TeamStore saved=team;boolean failed=saveFailed;
            leave();team=saved;saveFailed=failed;localWarehouse=true;
            search.setText("412");openForms(412);
        }else if(state.contest().continuing()){
            if(!state.contest().confirmed())send("NEXT\t"+state.contest().serial());
        }else if(match==null)send("BACK");
        else if(chosen!=null){
            var again=chosen;
            leave();chosen=again;
            try{startPractice(size,selectedFormat);}
            catch(IllegalArgumentException e){leave();note(e.getMessage());}
        }
        else if(state.format()!=Format.FREE)trial(state.format());
        else practice(state.size());
    }
    private void battleKey(int code){
        if(slots!=null){if(code==VK_ESCAPE)slots.back();return;}
        boolean ok=code==VK_ENTER||code==VK_SPACE;
        boolean back=code==VK_ESCAPE;
        if(ok){
            if(holdingOK)return;
            holdingOK=true;
        }
        int direction=switch(code){
            case VK_UP,VK_LEFT,VK_W,VK_A->-1;
            case VK_DOWN,VK_RIGHT,VK_S,VK_D->1;
            default->0;
        };
        if(state.phase()==Phase.SELECT&&!confirm){
            if(code>=VK_1&&code<=VK_6)formats.toggle(state,code-VK_1);
            if(ok)formats.confirm(state,this::send);
            if(back)askQuit();
            clearHits();repaint();return;
        }
        if(openingAt!=0&&!voting()){if(ok||back)skipOpening();return;}
        if(voting()){
            if(direction!=0)agreeSelected=!agreeSelected;
            if(back||ok)surrender(ok&&agreeSelected?"YES":"NO");
        }else if(settingsIndex>=0){
            if(back)settingsIndex=-1;
            else if(ok)chooseSetting(settingsIndex);
            else if(direction!=0)settingsIndex=Math.floorMod(settingsIndex+direction,
                    voteStatus()==Surrender.NONE?2:3);
        }else if(confirm){
            if(direction!=0)quitSelected=!quitSelected;
            if(ok&&quitSelected)exitCourt();
            if(ok||back)confirm=false;
        }else if(help){
            if(code==VK_H||back||ok)help=false;
            else if(code==VK_V)nextField();
        }else if(playback.active()){
            if(back)openSettings();
            else if(ok)playback.skipText();
        }else if(logOpen){
            if(back||code==VK_L||ok)logOpen=false;
            else scroll=Math.max(0,Math.min(Math.max(0,history.size()-10),scroll+direction));
        }else if(swapping){
            if(back||code==VK_Q)swapping=false;
            else if(ok)chooseReserve(reserve);
            else if(direction!=0){
                int vertical=code==VK_UP||code==VK_W||code==VK_DOWN||code==VK_S?direction*2:0;
                int alt=Math.floorMod(reserve+vertical,6);
                reserve=vertical!=0&&available(alt)?alt:cycle(reserve,direction,state.self().party().size(),this::available);
            }
        }else if(back){
            if(aim>=0)aim=-1;else if(state.contest().undo())play("UNDO\t"+state.round());else openSettings();
        }else if(code==VK_L)logOpen=true;
        else if(code==VK_H)help=true;
        else if(state.phase()==Phase.END){
            if(ok)finishMatch();
        }else if((code==VK_Q&&(state.phase()==Phase.BATTLE||canReplace()))||(ok&&canReplace()))openReserves(null);
        else if(canAct()){
            if(code>=VK_1&&code<=VK_4)select(code-VK_1);
            else if(code==VK_V)hud.ribbon.next();
            else if(ok)confirmTarget();
            else if(direction!=0){
                if(aim>=0)aim=cycleTarget(direction);
                else select(cycle(move,direction,4,this::usable));
            }
        }
        clearHits();repaint();
    }
    private void confirmTarget(){
        if(!canAct())return;
        if(aim>=0&&target(state.at(aim)))submit(state.round(),move,aim);
        else aim=cycleTarget(1);
    }
    private int cycleTarget(int direction){
        // 两个对手从左到右排在前面，避免第二席直接连按确认时误伤队友。
        int me=state.me(),foe=1-me%2;
        var order=state.size()==4?List.of(foe,foe+2,me,me^2):List.of(foe,me);
        int next=cycle(order.indexOf(aim),direction,order.size(),i->target(state.at(order.get(i))));
        return next<0?-1:order.get(next);
    }
    private void quitDialog(){
        String detail=fieldTraining!=null?"提前离开不会更换蓑衣。":stationMode?"本局将退场，返回星涧驿站台。":
                stadium?"返回星涧驿站台，本次练习不会写入存档。":match!=null?"返回主界面，本次练习不会写入存档。":"离开后将退场，无法重连本局。";
        dialogs.leave(match!=null?"结束练习赛？":"要离开房间吗？",detail,quitSelected,()->confirm=false,this::exitCourt);
    }
    private void nextField(){
        if(stadium)return;
        if(bridge){bridge=false;hd=false;}
        else if(hd)bridge=true;
        else hd=true;
    }
    private void battleHelp(){
        int dy=hud.slide();
        hud.overlay(RULES,180,78+dy,760,544,"对战手册","操作与规则","返回",this::toggleHelp);
        String[][] items={
            state.size()==2?new String[]{"↑ ↓ / 1–4","上下选择招式，也可以点选招式和亮起的目标。"}:
                    new String[]{"← → / 1–4","选择招式，点亮目标后点击角色或血条出招。"},
            {"Enter","进入选目标状态，方向键切换，再按一次确认。"},
            {"Q","打开队伍，换人优先于招式，倒下后的补位免费。"},
            {"L","查看战斗记录，方向键或滚轮翻阅。计时继续。"},
            stadium?new String[]{"V","选招时翻阅技能详情。离场后自动乘车回到星涧驿。"}:
                    new String[]{"V","选招时翻阅技能详情，在手册中切换战场。"},
            {"Esc","返回上一层。战场上按 Esc 可打开对战设置。"}
        };
        for(int i=0;i<items.length;i++){
            bold(items[i][0],220,190+dy+40*i,18,PINE);
            text(items[i][1],354,190+dy+40*i,17,TEXT);
        }
        hud.line(215,420+dy,690);
        text(state.format().vgc()?"依次选择两席的行动。第二席确认前可撤回，合计 60 秒。":"首个行动锁定后开始 40 秒倒计时，超时自动选招。",218,451+dy,17,MUTED);
        text(state.format().vgc()?"后备共用。15 分钟到依次比较存活数、HP 比例和总量。":"全队倒下即败。回合达到上限时，比较双方全队剩余 HP。",218,486+dy,17,MUTED);
        if(!stadium)hud.button("战场 · "+(bridge?"夜桥":hd?"高清":"复古"),218,534+dy,200,49,false,this::nextField);
        hud.button("回到战场",695,534+dy,205,49,true,this::toggleHelp);
    }

    private boolean canReplace(){
        return state.phase()==Phase.REPLACE && state.self().needsReplacement() && !state.self().locked();
    }
    private boolean canAct(){
        return !playback.active() && state.phase()==Phase.BATTLE && state.self().alive() && !state.self().locked();
    }
    private Move skillAt(int id){
        if(id==0&&state.self().current().struggle())return Roster.STRUGGLE;
        return state.self().current().moves().get(id);
    }
    private Move current(){return skillAt(move);}
    private boolean target(Unit u){
        if(!canAct()||!u.alive())return false;
        boolean own=u.seat()==state.me(),same=u.seat()%2==state.me()%2;
        if(current().id()==270&&noPartner())return own;
        if(current().id()==174)return state.self().pet().has(Element.GHOST)?!same:own;
        return current().canTarget(own,same);
    }
    private boolean noPartner(){
        return state.units().stream().noneMatch(q->q.alive()&&q.seat()!=state.me()&&q.seat()%2==state.me()%2);
    }
    private int pos(int seat){
        if(state.size()==2)return seat==state.me()?270:839;
        return DoubleSlot.of(state.me(),seat).x();
    }
    private int impactY(int seat){
        return state.size()==2?(seat==state.me()?354:176):DoubleSlot.of(state.me(),seat).impact();
    }
    private void skipOpening(){
        openingAt=0;
        clearHits();
        repaint();
    }
    private void entrance(int elapsed){
        boolean multi=state.size()==4;
        field(state.backgroundId(),multi);
        boolean court=!multi&&elapsed>=BattleIntro.PLAYER_OUT;
        WeatherArt.draw(this,state.sky().effective(),clock.getAsLong(),0,court?H+topInset():520);
        BattleIntro.draw(this,state,elapsed);
        int self=state.me()%2,foe=1-self;
        String rivals=state.at(foe).name()+(multi&&!state.format().vgc()?"和"+state.at(foe+2).name():"");
        String other=state.at(foe).pet().name()+(multi?"和"+state.at(foe+2).pet().name():"");
        String own=state.at(self).pet().name()+(multi?"、"+state.at(self+2).pet().name():"");
        String line=elapsed<BattleIntro.FOE_THROW?rivals+"向你发起了挑战！":elapsed<BattleIntro.LIFT?"对方派出了"+other+"！":"上吧，"+own+"！";
        if(court){
            hud.narration("训练对战",line,null,null,null,false);
            hot(0,0,W,H,this::skipOpening);
            return;
        }
        hud.base(520);
        bold("训练师对战    "+state.mode(),42,566,24,PINE);
        if(state.sky().weather()!=Weather.CLEAR){
            var w=state.sky().weather();
            art("weather/"+w.art,346,545,64,40);
            text(w.label+(state.sky().suppressed()?" · 已屏蔽":" · 永久"),427,566,21,PINE);
        }
        fit(line,40,626,36,877,TEXT);
        BattleGlyph.advance(this,1051,634);
        rect(0,694,elapsed*W/State.OPENING_MS,4,PINE);
        hot(0,0,W,H,this::skipOpening);
    }
    private void actor(Unit u,int x,int y,int size,boolean ally,boolean attacking,Event event,double f){
        if(event!=null&&event.to()==u.seat()){
            if(event.kind()==Kind.FAINT){recall(u,x,y,size,ally,state.size()==4,f);return;}
            if(event.kind()==Kind.DEPLOY){
                var old=g.getComposite();
                g.setComposite(java.awt.AlphaComposite.SrcOver.derive((float)f));
                duelPet(u.appearance(),x,y,size,ally,false,false);
                g.setComposite(old);return;
            }
            if(event.kind()==Kind.DAMAGE){
                duelPet(u.appearance(),x,y,size,ally,false,false);return;
            }
        }
        if(u.alive())duelPet(u.appearance(),x,y,size,ally,false,attacking);
    }
    private boolean showPetShadow(Unit u){
        return !stadium||u.seat()%2!=state.me()%2;
    }
    void shadow(Unit u,Event event,double f,int x,int y,int width,int height){
        if(!showPetShadow(u))return;
        boolean targeted=event!=null&&event.to()==u.seat();
        double fade=u.alive()||targeted&&event.kind()==Kind.DAMAGE?1:0;
        if(targeted&&event.kind()==Kind.FAINT)fade=Math.max(0,1-f/.62);
        if(targeted&&event.kind()==Kind.DEPLOY)fade=f;
        if(fade<=0)return;
        int w=(int)(width*fade);
        Diorama.shine(g,x,y+height/2,w*3/4,height,0x080618,.87*fade);
        g.setColor(new Color(9,10,26,(int)(94*fade)));
        g.fillOval(x-w/2,y,w,height);
    }
    private MoveFx.Actor fxActor(int seat,double f){
        boolean ally=seat%2==state.me()%2;
        var slot=DoubleSlot.of(state.me(),seat);
        int foot=state.size()==2?(ally?484:288):slot.foot();
        int size=state.size()==2?(ally?266:203):slot.size();
        return new MoveFx.Actor(pos(seat),foot,size,ally,playback.visible(seat,f).appearance());
    }
    // 特效绘制在精灵上方，血条和控制面板下方。双打同样按实际的施术者和目标定位。
    private boolean effectScene(Event event,double f){
        var clip=playback.clip();
        if(clip==null||event==null||event.kind()!=Kind.ACTION)return false;
        var frame=clip.at(f);
        if(frame==null)return false;
        var caster=fxActor(event.from(),f);
        var target=event.to()==event.from()?caster:fxActor(event.to(),f);
        var scene=new MoveFx.Scene(frame,caster,target,event,clip.anchor());
        boolean pair=state.size()==4;
        int shake=stadium?0:scene.shake();
        g.translate(0,shake);
        if(shake!=0)field(state.backgroundId(),pair);
        scene.background(this);
        for(int seat=0;seat<state.size();seat++){
            var u=playback.visible(seat,f);
            if(!u.alive())continue;
            var a=fxActor(seat,f);
            boolean ally=a.ally(),attacking=seat==event.from()&&f<.65;
            shadow(u,event,f,a.x(),pair?(ally?421:248):(ally?431:264),
                    pair?(ally?188:138):(ally?242:154),pair?(ally?29:20):(ally?35:22));
            if(!scene.actor(g,seat,attacking))duelPet(a.species(),a.x(),a.foot(),a.size(),ally,false,attacking);
        }
        var overlay=(java.awt.Graphics2D)g.create();
        overlay.clipRect(-inset(),60-shake,W+2*inset(),(stadium?H+topInset():456)-60);
        scene.overlay(overlay,inset());
        overlay.dispose();
        g.translate(0,-shake);
        return true;
    }
    private void duel(Event event,double f,boolean rendered){
        // 远处对手先画。状态栏留到两只角色之后再绘制，避免被回收动作遮住。
        boolean[] selected=new boolean[2];
        for(int seat:new int[]{1-state.me(),state.me()}){
            boolean mine=seat==state.me();
            Unit u=playback.active()?playback.visible(seat,f):state.at(seat);
            int x=pos(seat),y=mine?484:288;
            boolean ok=target(u);
            int turn=state.round(),action=move;
            Runnable submit=ok?()->submit(turn,action,seat):null;
            var r=BattlePlate.bounds(this,mine);
            boolean over=hot(mine?54:636,mine?214:66,mine?436:405,mine?BattlePlate.ALLY-214:235,submit);
            over|=hot(r.x,r.y+BattlePlate.BAND,r.width-40,r.height-BattlePlate.BAND,submit);
            boolean attacking=event!=null&&event.from()==seat&&event.kind()==Kind.ACTION;
            int dx=attacking?(int)(Math.sin(f*Math.PI)*32)*(mine?1:-1):0;
            if(event!=null&&event.to()==seat&&event.change()<0&&f>.45&&f<1)
                dx=(int)(Math.cos(f*55)*7);
            if(!rendered){
                shadow(u,event,f,x,mine?431:264,mine?242:154,mine?35:22);
                actor(u,x+dx,y-dx/3,mine?266:203,mine,attacking&&f<.65,event,f);
            }
            selected[seat]=ok&&(aim>=0?aim==seat:over);
            if(ok){
                int d=(mine?171:121)+(int)(Math.sin(clock.getAsLong()/170_000_000.)*3);
                for(int dir:new int[]{-1,1}){
                    int mark=x-dir*d,cy=mine?350:200;
                    BattleGlyph.chevron(this,mark+2,cy+3,dir,DEEP);
                    BattleGlyph.chevron(this,mark,cy,dir,selected[seat]?PAPER:ACCENT);
                }
            }
        }
        for(int seat=0;seat<2;seat++){
            Unit u=playback.active()?playback.visible(seat,f):state.at(seat);
            BattlePlate.single(this,u,seat==state.me(),0,selected[seat],playback.trail(seat,clock.getAsLong()));
        }
    }
    private void battle(int openingMs){
        hud.begin(clock.getAsLong());
        hud.sheetMotion(settingsIndex>=0||voting()||help||confirm||!playback.active()&&(swapping||logOpen));
        if(openingMs>=0){entrance(openingMs);return;}
        field(state.backgroundId(),state.size()==4);
        if(hd&&!stadium){
            if(bridge)NightBridge.light(g,clock.getAsLong()/1e9);
            else Diorama.fieldLight(g,state.backgroundId(),clock.getAsLong()/1e9);
        }
        WeatherArt.draw(this,(playback.active()?playback.sky:state.sky()).effective(),clock.getAsLong(),0,stadium||state.size()==2?H+topInset():488);
        Event event=playback.event();
        double f=playback.progress(clock.getAsLong());
        boolean rendered=effectScene(event,f);
        header();
        if(state.size()==2&&event==null)hud.shadeKeys();
        int highlighted=-1;
        if(state.size()==2)duel(event,f,rendered);
        else highlighted=doubles(event,f,rendered);
        if(event!=null && event.to()>=0 && f<1 && (event.kind()==Kind.DAMAGE||event.kind()==Kind.HEAL)){
            int tx=pos(event.to()),sx=event.from()<0?tx:pos(event.from()),cc=event.change()<0?GOLD:CYAN;
            int ty=impactY(event.to()),sy=impactY(event.from());
            if(f<.53 && tx!=sx){
                double progress=f/.53;
                int ex=(int)(sx+(tx-sx)*progress),ey=(int)(sy+(ty-sy)*progress-Math.sin(progress*Math.PI)*50);
                star(ex,ey,17,cc);star(ex,ey,8,WHITE);
            }else{
                for(int k=0;k<8;k++){
                    double theta=k*Math.PI/4;
                    star(tx+(int)(Math.cos(theta)*f*95),ty+(int)(Math.sin(theta)*f*80),7,cc);
                }
                String value=event.change()==0?"":(event.change()>0?"+":"")+event.change();
                center(value,tx,ty-19-(int)(f*67),34,INK);center(value,tx,ty-22-(int)(f*67),34,WHITE);
            }
        }
        controls(event,highlighted,f);
        if(!logOpen)hud.settingsButton(state.size()==2,this::openSettings);
        if(event==null&&!logOpen&&!swapping&&!confirm&&!help&&settingsIndex<0&&!voting()&&state.sky().weather()!=Weather.CLEAR&&hovering(state.size()==2?WEATHER_X:687,8,151,43)){
            int dy=state.size()==2?BattlePlate.TOP+BattlePlate.HEIGHT+7:0;
            g.translate(0,dy);
            WeatherArt.details(this,state.sky());
            g.translate(0,-dy);
        }
    }
    // 同阵营的两个座位按编号从左到右排列。每列宽 266，包含出招位移和受击抖动。
    record DoubleSlot(boolean ally,int x) {
        static DoubleSlot of(int viewer,int seat){
            boolean ally=viewer%2==seat%2;
            return new DoubleSlot(ally,(ally?147:707)+266*(seat/2));
        }
        int foot(){return ally?472:260;}
        int size(){return ally?222:180;}
        int impact(){return ally?354:172;}
        int hudX(){return x+(ally?560:-560)-125;}
        int hudY(){return ally?316:80;}
        int badgeY(){return ally?218:287;}
        int offset(double f,boolean attack,boolean hit){
            if(hit&&f>.45)return (int)(Math.cos(f*55)*6);
            return attack?(int)(Math.sin(f*Math.PI)*20)*(ally?1:-1):0;
        }
    }
    private int doubles(Event event,double f,boolean rendered){
        int highlighted=-1;
        for(Unit u:state.units()){
            int seat=u.seat();
            if(playback.active())u=playback.visible(seat,f);
            DoubleSlot slot=DoubleSlot.of(state.me(),seat);
            boolean ally=slot.ally(), mine=seat==state.me(), ok=target(u);
            int x=slot.x(),left=slot.hudX(),top=slot.hudY();
            int turn=state.round(),skill=move;
            Runnable submit=ok?()->submit(turn,skill,seat):null;
            boolean over=hot(x-130,ally?204:67,260,ally?252:237,submit);
            over|=hot(left,top,250,96,submit);

            boolean damage=event!=null&&event.change()<0&&f<1;
            boolean attack=event!=null&&event.kind()==Kind.ACTION&&event.from()==seat;
            int dx=slot.offset(f,attack,damage&&event.to()==seat);
            if(!rendered){
                shadow(u,event,f,x,ally?421:248,ally?188:138,ally?29:20);
                actor(u,x+dx,slot.foot()-dx/3,slot.size(),ally,attack&&f<.65,event,f);
            }

            boolean selected=ok&&(aim>=0?aim==seat:over);
            if(selected)highlighted=seat;
            if(ok)hud.target(x,ally?349:170,ally?232:205,ally?191:172,selected);
            int y=slot.badgeY();
            slab(x-39,y-15,78,30,selected?GOLD:TEXT);
            slab(x-37,y-13,74,26,selected?TEXT:PAPER);
            center(Roster.seat(seat)+(mine?"  你":""),x,y,18,selected?PAPER:TEXT);
            BattlePlate.pair(this,u,ally,left,top,selected,playback.trail(seat,clock.getAsLong()));
        }
        return highlighted;
    }
    private String prompt(Move m){
        if(aim>=0){
            if(m.randomOpponent())return "确认随机攻击一名对手";
            if(m.retaliates())return "确认使用，自动判定反击目标";
            if(m.id()==507&&aim==(state.me()^2))return "对队友使用会失败";
            return (aim==(state.me()^2)?"确认队友  ":"确认目标  ")+Roster.seat(aim)+" "+state.at(aim).pet().shortName();
        }
        if(m.randomOpponent())return "点击任一对手，随机攻击一名对手";
        if(m.retaliates())return "点击任一对手，自动判定反击目标";
        if(MoveDetails.partnerInRange(state,m))return "点击对手，范围也覆盖己方另一席";
        return switch(m.id()){
            case 100->"训练师对战中必定失败";
            case 270->noPartner()?"没有队友，使用会失败":"点击己方队友";
            case 367->"点击自己或队友";
            case 174->"点击亮起的目标";
            case 144->"点击要复制的对手";
            case 507->"点击对手，对队友使用会失败";
            default->m.canTarget(false,true)&&m.canTarget(false,false)&&!noPartner()?"点击对手或队友":
                    m.ally()?"点击自己使用":m.area()?"点击任一对手攻击全体":"点击对手发动攻击";
        };
    }
    private void duelControls(){
        if(state.phase()==Phase.BATTLE){
            boolean ready=canAct();
            String hint=ready?(aim>=0?prompt(current()):state.self().pet().shortName()+"要怎么做？"):
                    state.self().alive()?"行动已锁定，等待对手…":"已退场，正在观战";
            hud.court(state,move,ready,hint,this::select,()->openReserves(null),()->logOpen=true,
                    this::confirmTarget,aim>=0);
        }else if(state.phase()==Phase.END){
            var score=state.contest();
            String title=state.winner()==2?"平局":state.winner()==state.me()%2?"我方获胜！":"我方落败";
            String text=state.format()!=Format.FREE?state.format().title+"    "+score.score():
                    fieldTraining!=null?"场地练习结束，结草儿换上了"+team.forms.cloak().label+"蓑衣。":"下一场将恢复双方的体力和招式次数。";
            String primary=score.continuing()?(score.confirmed()?"等待对方":"确认下一局"):
                    fieldTraining!=null?"返回精灵仓库":match==null?"返回备战":"再来一局";
            hud.courtResult(title,text,primary,stadium?"返回星涧驿":"返回主界面",this::finishMatch,
                    match!=null||stationMode?this::exitCourt:null,()->logOpen=true);
            offerRival(W+inset()-478,592);
        }else{
            hud.courtResult(canReplace()?"选择下一位伙伴":"等待补位",
                    canReplace()?"补位不消耗下一回合的行动。":"正在等待其他训练师选择出战精灵…",
                    "选择出战精灵","",canReplace()?()->openReserves(null):null,null,()->logOpen=true);
        }
        if(logOpen)logPanel();
    }
    private void controls(Event event,int highlighted,double progress){
        if(event!=null){
            clearHits();
            hot(-inset(),-topInset(),W+2*inset(),H+2*topInset(),playback::skipText);
            String label=switch(event.kind()){
                case FAINT->"精灵退场"; case WEATHER->"天气变化"; case FORM->"形态变化";
                case HEAL->"回复体力"; case DAMAGE->"受到伤害"; case DEPLOY->"登场";
                default->"战斗旁白";
            };
            Unit target=event.to()>=0?playback.visible(event.to(),progress):null;
            Move used=null;
            if(event.kind()==Kind.ACTION&&event.moveId()>0&&event.from()>=0){
                var actor=playback.visible(event.from(),progress).current();
                Move base=event.moveId()==Roster.STRUGGLE.id()?Roster.STRUGGLE:Roster.moveFor(actor.pet().dex(),event.moveId());
                if(!actor.suppressed())base=actor.item().applyPlate(base,actor.pet());
                used=MoveDetails.battleMove(base,playback.sky.effective(),actor);
            }
            if(state.size()==4)hud.replaySlots(playback.visible(state.me(),progress).current(),playback.sky.effective());
            hud.narration(label,state.narrate(event),event,target,used,playback.skipped());
            return;
        }
        if(state.size()==2){duelControls();return;}
        hud.base(456);
        if(state.phase()==Phase.END){
            boolean win=state.winner()==state.me()%2;
            bold(state.winner()==2?"平局":win?"我方获胜！":"我方落败",38,515,36,win?PINE:TEXT);
            if(state.format()!=Format.FREE){
                var score=state.contest();
                fit(state.format().title+"    "+score.score()+(score.continuing()?"    "+state.format().series():"    本场结束"),38,566,20,870,TEXT);
            }else text(fieldTraining!=null?"场地练习结束，结草儿换上了"+team.forms.cloak().label+"蓑衣。":match==null?"返回房间后保留阵容，恢复全队生命和招式次数。":"再来一局将恢复全队生命和招式次数。",38,566,20,TEXT);
            hud.button(state.contest().continuing()?(state.contest().confirmed()?"等待其他训练师":"确认下一局"):fieldTraining!=null?"返回精灵仓库":match==null?"全员返回房间":"再来一局",38,605,242,58,true,this::finishMatch);
            offerRival(532,609);
            if(match!=null||stationMode)hud.button(stadium?"返回星涧驿":"返回主界面",300,605,210,58,false,this::exitCourt);
        }else if(state.phase()==Phase.REPLACE){
            if(canReplace()){
                bold((state.format().vgc()?Roster.seat(state.me())+"  ":"")+"请选择下一只出战精灵",38,515,32,TEXT);
                text("补位不消耗下一回合的行动。",38,565,20,PINE);
                hud.button("选择出战精灵",38,605,242,58,true,()->openReserves(null));
            }else{
                String waiting=state.units().stream().filter(u->u.needsReplacement()&&!u.locked())
                        .map(Unit::name).collect(java.util.stream.Collectors.joining("、"));
                bold(state.self().needsReplacement()?"已选好出战精灵":"等待补位",38,515,26,PINE);
                fit("正在等待"+waiting+"选择出战精灵…",38,578,30,W-80,TEXT);
            }
        }else{
            boolean ready=canAct();
            BattleGlyph.cut(this,-inset(),460,770+inset(),ready?57:80,0,31,DEEP);
            String hint=!state.self().alive()?"已退场，正在观战":state.self().locked()?"行动已锁定，等待其他训练师…":
                    state.self().pet().name()+"该怎么办？";
            if(state.format().vgc()&&canAct())hint=Roster.seat(state.me())+"  "+state.self().pet().shortName()+"  ·  "+(state.contest().undo()?"第二个行动":"选择行动");
            var member=state.self().current();
            fit(hint,32,ready?477:493,ready?25:36,member.itemId()==0?715:512,PAPER);
            if(member.itemId()!=0){
                GameArt.item(this,member.item(),562,ready?461:469,ready?32:48);
                fit(member.item().name(),ready?601:616,ready?477:491,20,114,member.suppressed()?RULE:ACCENT);
            }
            if(ready){
                Move action=current();
                fit(action.name()+"    /    "+prompt(action),32,503,18,386,ACCENT);
                hud.pairedFooter(state,MoveDetails.battleMove(action,state.sky().effective(),member),
                        ()->openReserves(null),()->logOpen=true,this::confirmTarget,aim>=0);
            }
            hud.tab(PARTY,"换人  "+state.self().remaining()+"/"+state.self().party().size(),779,ready?466:480,150,46,false,()->openReserves(null));
            if(ready)for(int i=0;i<4;i++){
                int slot=i;
                if(usable(i))hot(left(i),TOP,SLOT,SLOT_H,()->select(slot));
            }
            hud.moves(state,move,ready,highlighted);
        }
        int buttonY=canAct()?466:480;
        if(state.contest().undo())hud.tab(null,"撤回首个",947,buttonY,144,46,true,()->play("UNDO\t"+state.round()));
        else hud.tab(LOG,"战斗记录",947,buttonY,144,46,false,()->logOpen=true);
        if(logOpen)logPanel();
    }
    private void logPanel(){
        int dy=hud.slide();
        hud.overlay(LOG,200,82+dy,720,536,"战斗记录","最新在上   ·   滚轮或方向键翻阅","返回",()->logOpen=false);
        if(history.isEmpty())center("对战刚开始，等待首回合行动。",560,351+dy,19,MUTED);
        for(int i=0;i<10&&i+scroll<history.size();i++){
            String msg=history.get(i+scroll);
            boolean turn=msg.startsWith("第 ");
            int y=193+dy+i*42;
            if(turn){hud.line(372,y,485);BattleGlyph.arrow(this,230,y,PINE);}
            fit(msg,260,y,20,595,turn?PINE:i==0?TEXT:MUTED);
        }
        if(history.size()>10){
            int height=4050/history.size();
            rect(886,184+dy,3,405,RULE);
            rect(886,184+dy+(405-height)*scroll/(history.size()-10),3,height,PINE);
        }
    }

    private void rules(){
        clearHits();shade(0,0,W,H,INK,207);box(169,69,782,563,LINE,PANEL);
        bold("对战规则",212,119,30,GOLD);
        tab("赛制与禁表",718,96,178,44,false,()->{help=false;showFormats();});
        String[] lines={
            "以下为自由对战。66、63、64 及四人赛制请点右上方「赛制与禁表」。",
            "选技能后点亮起的目标。点「换人」可查看后备并换上一只。",
            "主动换人消耗一回合，先于招式。招式按先制度和速度决定出手顺序。",
            "首个行动锁定后倒计时 40 秒。全员锁定立即结算，超时自动选招。",
            "红白球代表可出战的精灵，黑球代表空位或已倒下，金线标记当前精灵。",
            "招式次数耗尽后使用挣扎。精灵倒下后自选后备，不消耗下回合行动。",
            "一方全部倒下即败，离线整队退场。队友可继续对战。",
            "按最长队伍计算回合上限。单只 30 回合，每多一只加 10 回合。",
            "到上限时比较全队剩余生命，含后备。相同则平局。",
            "房主可在准备前设置地图天气。招式天气持续 5 回合，匹配岩石延至 8 回合。"
        };
        for(int i=0;i<lines.length;i++)text(lines[i],212,173+38*i,18,i==4?GOLD:WHITE);
        button("知道了",402,551,316,50,CYAN,this::toggleHelp);
        tab(hd?"战场 · 高清":"战场 · 复古",747,551,159,50,hd,()->hd=!hd);
    }
}
