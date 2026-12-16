package arena.client;

import arena.model.*;
import arena.model.Training.Nature;
import arena.model.Training.Stat;
import static arena.client.CanvasPanel.*;
import static arena.model.Training.*;

/** 与配招页共用同一份草稿，直到玩家确认保存。 */
final class TrainingView {
    private static final int BLUE=0x344787, RIM=0x798bce, UP=0xff8e98, DOWN=0x71d8ff;
    private static final int LEFT=32, RIGHT=650, LW=600, RW=438;
    private static final int BAR_X=232, BAR_W=162;
    private final ArenaPanel ui;
    private final MoveEditor editor;
    private Stat selected=Stat.HP;
    private boolean choosing;

    TrainingView(ArenaPanel ui,MoveEditor editor){
        this.ui=ui;
        this.editor=editor;
    }

    boolean closeNature(){
        if(!choosing)return false;
        choosing=false;
        return true;
    }
    private Training current(){return editor.draft().training();}
    private void set(Stat stat,int points){
        selected=stat;
        var training=current();
        int value=Math.max(0,Math.min(training.available(stat),points));
        if(value!=training.ev(stat))editor.train(training.withEv(stat,value));
    }
    private static int row(Stat stat){return 198+54*stat.ordinal();}
    void scroll(int delta){
        if(choosing)return;
        for(Stat stat:Stat.values())if(ui.hovering(49,row(stat)-26,568,53)){
            set(stat,current().ev(stat)-4*Integer.signum(delta));
            return;
        }
    }
    void draw(Runnable cancel,Runnable save){
        ui.clearHits();
        ui.menuPanel(LEFT,8,1056,100);
        ui.menuPanel(LEFT,623,580,68);
        header();
        frame(LEFT,116,LW,390,48,"努力值分配");
        ui.text("已用  "+current().used()+" / "+TOTAL,201,140,18,WHITE);
        ui.text("单项上限 "+LIMIT,361,140,16,0xd0d9ff);
        ui.tab("全部清零",508,123,107,34,false,()->editor.train(DEFAULT.withNature(current().natureId())));
        for(Stat stat:Stat.values())drawStat(stat);
        moves();
        nature();
        itemSlot();
        var pet=Roster.get(editor.draft().species());
        ui.text(selected.label+"  "+DEFAULT.value(pet,selected)+" → "+current().value(pet,selected),40,644,18,GOLD);
        ui.rect(197,637,2,15,LINE);
        ui.fit(hint(),214,644,17,395,CYAN);
        ui.text("拖动进度条分配，滚轮每次 4 点，按 - / + 微调 1 点",40,673,16,DIM);
        ui.tab("撤销训练",626,633,132,46,false,()->editor.train(editor.original().training()));
        ui.tab("取消",774,633,106,46,false,cancel);
        ui.button("保存配置",896,633,192,46,GOLD,save);
        if(choosing)picker();
    }
    private void header(){
        // 金色奖章与双缎带。
        for(int j=0;j<5;j++){
            ui.rect(47+j*2,32+j*3,10,4,UP);
            ui.rect(73-j*2,32+j*3,10,4,DOWN);
        }
        ui.slab(50,46,30,30,0xbb713a);
        ui.slab(50,44,30,30,GOLD);
        ui.slab(54,48,22,22,0xf39d43);
        ui.star(65,59,8,WHITE);
        ui.bold("精灵训练",98,58,34,INK);
        ui.bold("精灵训练",98,55,34,GOLD);
        ui.star(300,34,5,0xb9c8ff);
        ui.star(744,67,5,GOLD);
        ui.star(785,36,3,WHITE);
        var build=editor.draft();
        var pet=Roster.get(build.species());
        ui.slab(322,95,102,10,0x483978);
        ui.pet(build.species(),373,108,98,false,false);
        ui.fit(pet.shortName(),452,44,29,166,WHITE);
        ui.text(String.format("#%03d",pet.dex()),629,44,18,DIM);
        GameArt.types(ui,pet,452,81);
        ui.text("Lv.50",629,81,18,GOLD);
        int free=TOTAL-current().used();
        ui.text("剩余努力值",854,44,21,WHITE);
        ui.center(""+free,1035,42,36,free==0?GOLD:CYAN);
        ui.slab(850,69,230,18,INK);
        int width=free==0?0:Math.max(2,222*free/TOTAL);
        ui.rect(854,73,222,10,LIGHT);
        ui.rect(854,73,width,10,CYAN);
        for(int i=1;i<12;i++)ui.rect(854+i*222/12,73,2,10,INK);
    }
    private void frame(int x,int y,int w,int h,int head,String title){
        ui.menuPanel(x,y,w,h);
        ui.slab(x+2,y+2,w-4,head-2,BLUE);
        ui.rect(x+2,y+10,w-4,head-10,BLUE);
        ui.rect(x+3,y+head,w-6,2,0x6478bb);
        ui.rect(x+17,y+head/2-9,4,18,CYAN);
        ui.bold(title,x+32,y+head/2,head>38?22:18,WHITE);
    }
    private void drawStat(Stat stat){
        int y=row(stat),ev=current().ev(stat),max=current().available(stat);
        boolean over=ui.hot(49,y-23,566,46,()->selected=stat);
        boolean active=stat==selected;
        if(active){
            ui.slab(49,y-23,566,46,GOLD);
            ui.slab(51,y-21,562,42,0x48374d);
            for(int i=0;i<4;i++)ui.rect(37+i*3,y-9+i*3,3,21-i*6,GOLD);
        }else ui.slab(49,y-23,566,46,over?LIGHT:PANEL);
        icon(stat,76,y);
        int percent=current().nature().percent(stat);
        int color=percent>100?UP:percent<100?DOWN:WHITE;
        ui.bold(stat.label,100,y,20,color);
        if(percent!=100)chevrons(ui,156,y,percent>100);
        ui.center(""+editor.draft().stat(stat),196,y,23,color);
        // 进度条始终按 252 缩放。其余项目耗尽预算时也能看出该项的实际比例。
        boolean drag=ui.slider(BAR_X,y-19,BAR_W,38,
                dx->set(stat,Math.round(dx*LIMIT/(float)(BAR_W-1))));
        ui.rect(BAR_X-2,y-10,BAR_W+4,20,drag?WHITE:0x58628b);
        ui.rect(BAR_X,y-8,BAR_W,16,0x11152e);
        int fill=ev==0?0:Math.max(2,BAR_W*ev/LIMIT);
        ui.rect(BAR_X,y-8,fill,16,0xf59b40);
        ui.rect(BAR_X,y-8,fill,5,GOLD);
        for(int i=1;i<9;i++)ui.shade(BAR_X+i*BAR_W/9,y-8,2,16,INK,120);
        if(drag||active){
            int knob=BAR_X+Math.min(BAR_W-3,fill);
            ui.rect(knob-1,y-12,5,24,INK);
            ui.rect(knob,y-11,3,22,WHITE);
        }
        adjust(408,y,false,ev>0,()->set(stat,ev-1),()->set(stat,0));
        ui.center(""+ev,468,y,21,ev==0?DIM:GOLD);
        adjust(495,y,true,ev<max,()->set(stat,ev+1),()->set(stat,LIMIT));
        boolean clear=ev>0&&ev==max;
        boolean enabled=clear||ev<max;
        boolean hover=ui.hot(541,y-16,61,32,enabled?()->set(stat,clear?0:LIMIT):null);
        ui.slab(541,y-16,61,32,hover?WHITE:clear?0x655066:enabled?0x2f5272:LIGHT);
        ui.center(clear?"清零":"加满",571,y,16,hover?INK:clear?GOLD:enabled?CYAN:0x7981a7);
    }
    private void adjust(int x,int y,boolean plus,boolean enabled,Runnable step,Runnable jump){
        boolean hot=ui.hot(x-2,y-19,38,38,enabled?step:null,jump);
        ui.slab(x,y-16,34,32,hot?WHITE:enabled?0x475681:0x303453);
        int color=hot?INK:enabled?WHITE:LINE;
        ui.rect(x+10,y-1,14,3,color);
        if(plus)ui.rect(x+16,y-7,3,15,color);
    }
    static void chevrons(CanvasPanel ui,int x,int y,boolean up){
        for(int n=0;n<2;n++)for(int i=-3;i<=3;i++)
            ui.rect(x+i*2-1,y+(up?1:-1)*(Math.abs(i)*2-7+n*7)-1,3,4,up?UP:DOWN);
    }
    private void moves(){
        frame(RIGHT,116,RW,390,48,"已配招式");
        ui.tab("更换招式",966,123,105,34,false,()->editor.showMoves(0));
        var moves=editor.draft().moves();
        for(int i=0;i<4;i++){
            int index=i,y=175+81*i;
            if(i>=moves.size()){
                ui.slab(667,y,404,73,PANEL);
                ui.center("空招式槽",869,y+36,18,LINE);
                continue;
            }
            var m=editor.draft().item().applyPlate(moves.get(i),Roster.get(editor.draft().species()));
            int accent=m.type()==null?DIM:m.type().rgb;
            boolean over=ui.hot(667,y,404,73,()->editor.showMoves(index));
            ui.slab(667,y,404,73,over?LIGHT:PANEL);
            ui.rect(668,y+9,4,55,accent);
            GameArt.moveType(ui,m,687,y+36);
            ui.fit(m.name(),768,y+23,22,190,WHITE);
            ui.text("PP "+m.uses(),974,y+23,18,accent);
            ui.art(GameArt.categoryKey(m.category()),768,y+45,32,14);
            String power=m.power()==0?"—":Integer.toString(m.power());
            String hit=m.accuracy()==0?"必中":"命中 "+m.accuracy()+"%";
            ui.text("威力 "+power,817,y+52,16,DIM);
            ui.text(hit,930,y+52,16,DIM);
            if(over)for(int n=0;n<4;n++)ui.rect(1046+n*3,y+27+n*3,3,21-n*6,GOLD);
        }
    }
    private void nature(){
        frame(LEFT,518,LW,97,34,"性格调整");
        Nature nature=current().nature();
        boolean hot=ui.hot(50,562,181,43,()->choosing=true);
        ui.box(50,562,181,43,hot?WHITE:CYAN,hot?LIGHT:0x214563);
        ui.center(nature.name(),127,583,22,WHITE);
        for(int j=0;j<4;j++)ui.rect(193+j*3,579+j*3,21-6*j,3,CYAN);
        if(nature.up()==null)ui.center("全部能力 ×1.0",421,583,19,DIM);
        else{
            chevrons(ui,267,583,true);
            ui.bold(nature.up().label+" ×1.1",289,583,21,UP);
            chevrons(ui,451,583,false);
            ui.bold(nature.down().label+" ×0.9",473,583,21,DOWN);
        }
    }
    private void itemSlot(){
        frame(RIGHT,518,RW,97,34,"携带道具");
        HeldItem item=editor.draft().item();
        boolean empty=item==HeldItem.NONE;
        Runnable choose=editor::openPicker;
        boolean over=ui.hot(663,556,410,54,choose);
        ui.slab(668,560,46,46,over?LIGHT:PANEL);
        if(empty)ui.center("+",691,583,27,CYAN);
        else GameArt.item(ui,item,667,559,48);
        ui.fit(item.name(),727,583,21,178,empty?DIM:GOLD);
        if(!empty)ui.tab("取下",896,564,69,37,false,()->editor.equip(0));
        ui.button(empty?"选择道具":"更换",976,564,95,37,CYAN,choose);
    }

    // 用实际能力值找下个有效的投入点，覆盖性格取整后连续两档相同的情况。
    private String hint(){
        var pet=Roster.get(editor.draft().species());
        var t=current();
        int ev=t.ev(selected),value=t.value(pet,selected);
        int minimum=ev;
        while(minimum>0&&t.withEv(selected,minimum-1).value(pet,selected)==value)minimum--;
        if(minimum<ev)return selected.label+" 可收回 "+(ev-minimum)+" 点努力值，能力值仍为 "+value;
        if(ev==LIMIT)return selected.label+" 努力值已达单项上限 "+LIMIT;
        int max=t.available(selected);
        for(int i=ev+1;i<=max;i++){
            int next=t.withEv(selected,i).value(pet,selected);
            if(next>value)return selected.label+" 再投入 "+(i-ev)+" 点努力值可提升至 "+next;
        }
        return max<LIMIT?"剩余努力值不足以继续提升"+selected.label:selected.label+" 已达到当前性格的最高值";
    }

    // 列表示提升，行表示降低。按 CSV 的修正项摆放，编号不一定按行连续。
    private static final Nature[][] GRID=new Nature[5][5];
    static {
        int neutral=0;
        for(Nature n:NATURES){
            if(n.up()==null){
                GRID[neutral][neutral]=n;
                neutral++;
            }else GRID[n.down().ordinal()-1][n.up().ordinal()-1]=n;
        }
    }
    private void picker(){
        ui.clearHits();
        ui.shade(0,0,W,H,INK,194);
        ui.box(171,57,778,584,RIM,INK);
        ui.bold("选择性格",206,104,30,GOLD);
        ui.text("上方提升 ×1.1    左侧降低 ×0.9",363,105,17,DIM);
        ui.tab("返回",815,83,100,41,false,()->choosing=false);
        ui.rect(206,144,709,2,LINE);
        ui.center("能力修正",257,183,18,DIM);
        Stat[] stats=Stat.values();
        for(int i=0;i<5;i++){
            int x=370+i*121,y=242+i*63;
            chevrons(ui,x-29,183,true);
            ui.center(stats[i+1].label,x+9,183,20,UP);
            chevrons(ui,228,y,false);
            ui.center(stats[i+1].label,267,y,20,DOWN);
        }
        Nature detail=current().nature();
        for(int r=0;r<5;r++)for(int c=0;c<5;c++){
            Nature n=GRID[r][c];
            int x=315+c*121,y=215+r*63;
            boolean active=n.id()==current().natureId();
            boolean over=ui.hot(x,y,111,53,()->{
                editor.train(current().withNature(n.id()));
                if(n.up()!=null)selected=n.up();
                choosing=false;
            });
            if(over)detail=n;
            ui.box(x,y,111,53,active?GOLD:over?WHITE:LINE,active?0x503d51:over?LIGHT:r==c?0x243e57:PANEL);
            ui.center(n.name(),x+55,y+26,20,active?GOLD:r==c?CYAN:WHITE);
            if(active)ui.star(x+12,y+11,5,GOLD);
        }
        ui.rect(206,547,709,2,LINE);
        ui.bold(detail.name(),211,588,23,GOLD);
        if(detail.up()==null){
            ui.text("无修正，全部能力 ×1.0",330,588,19,CYAN);
        }else{
            ui.text(detail.up().label+" ×1.1",328,588,20,UP);
            ui.text(detail.down().label+" ×0.9",472,588,20,DOWN);
            ui.text("喜欢"+detail.likes()+"味    讨厌"+detail.dislikes()+"味",663,588,18,DIM);
        }
    }

    // 11 × 11 点阵标记：爱心、爆发、盾、旋涡、结晶、疾风。
    private static final int[][] ICONS={
        {0x000,0x18c,0x3de,0x7ff,0x7ff,0x7ff,0x3fe,0x1fc,0x0f8,0x070,0x020},
        {0x020,0x222,0x136,0x1fc,0x0f8,0x7ff,0x0f8,0x1fc,0x1b2,0x221,0x020},
        {0x020,0x0f8,0x3fe,0x23e,0x23e,0x23e,0x23e,0x13c,0x0b8,0x070,0x020},
        {0x07c,0x1ff,0x386,0x338,0x677,0x6c7,0x773,0x303,0x187,0x0fe,0x07c},
        {0x020,0x070,0x0d8,0x18c,0x336,0x673,0x336,0x18c,0x0d8,0x070,0x020},
        {0x000,0x066,0x033,0x7b3,0x019,0x3d9,0x033,0x1b3,0x066,0x0cc,0x000}
    };
    private static final int[] TINTS={0xff7892,0xffa56d,0xffdb7e,0x88baff,0xd6a0ff,CYAN};
    private void icon(Stat stat,int x,int y){
        int[] rows=ICONS[stat.ordinal()];
        for(int r=0;r<11;r++)for(int c=0;c<11;c++)if((rows[r]&(1<<(10-c)))!=0)
            ui.rect(x-11+2*c,y-11+2*r,2,2,TINTS[stat.ordinal()]);
    }
}
