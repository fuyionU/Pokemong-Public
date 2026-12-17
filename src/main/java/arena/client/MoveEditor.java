package arena.client;

import arena.model.*;
import arena.model.Roster.*;
import java.util.List;
import static arena.client.CanvasPanel.*;

/** 先选招式槽，再选择候选招式；取消时不修改已保存的队伍。 */
final class MoveEditor {
    private static final int PAGE=12;
    private final ArenaPanel ui;
    private final TeamStore team;
    private Loadout draft;
    private TrainingView training;
    private int position,slot,page,filter,itemPage;
    private boolean profileOpen;
    private ItemPicker picker;
    private boolean formPicker;
    private final java.util.ArrayDeque<Runnable> parents=new java.util.ArrayDeque<>();
    private final Runnable cancel,save;

    MoveEditor(ArenaPanel ui,TeamStore team,int species,boolean train,Runnable cancel,Runnable save){
        this.ui=ui;this.team=team;this.cancel=cancel;this.save=save;
        draft=team.build(species);
        position=team.position(species);
        if(train)training=new TrainingView(ui,this);
    }
    private List<Integer> choices(){
        var pool=Roster.pool(draft.species());
        return pool.keySet().stream().filter(id->filter==0||filter==4&&Roster.added(id)
                ||pool.get(id).category().ordinal()+1==filter).toList();
    }
    void scroll(int delta){
        if(picker!=null){picker.scroll(delta);return;}
        if(profileOpen){itemPage=Math.max(0,Math.min((Profile.CHOICES.size()-1)/20,itemPage+Integer.signum(delta)));return;}
        if(training!=null){training.scroll(delta);return;}
        page=Math.max(0,Math.min((choices().size()-1)/PAGE,page+Integer.signum(delta)));
    }
    Loadout draft(){return draft;}
    Loadout original(){return team.build(draft.species());}
    boolean trainingOpen(){return training!=null;}
    boolean pickingItem(){return picker!=null;}
    void filterItems(String query){picker.filter(query);}
    void equip(int id){
        try{draft=Forms.equipped(draft.equip(id));}
        catch(IllegalArgumentException e){ui.note(e.getMessage());}
    }
    void showTraining(int stats){
        parents.push(()->{
            training=null;
            if(stats>=0)ui.showStats(stats);
        });
        training=new TrainingView(ui,this);
    }
    void train(Training next){draft=draft.train(next);}
    void showMoves(int index){
        var previous=training;
        parents.push(()->training=previous);
        slot=index;training=null;
    }
    void back(){
        if(picker!=null){
            if(formPicker)cancel.run();
            else closePicker();
        }else if(profileOpen)profileOpen=false;
        else if(training!=null&&training.closeNature())return;
        else if(!parents.isEmpty())parents.pop().run();
        else cancel.run();
    }
    private void commit(){
        try{team.apply(draft,position);save.run();}
        catch(IllegalArgumentException e){ui.note(e.getMessage());}
    }
    void draw(){
        if(picker!=null){ui.clearHits();picker.draw();return;}
        if(training!=null){
            training.draw(cancel,this::commit);
            return;
        }
        if(profileOpen){profile();return;}
        int species=draft.species();
        var pet=Roster.get(species);
        ui.clearHits();ui.shade(0,0,W,H,INK,220);
        ui.box(53,32,1014,632,LINE,INK);
        ui.bold("编队与配招",84,74,21,GOLD);
        ui.tab("训练",200,54,70,36,false,()->showTraining(-1));
        ui.tab("能力值",277,54,87,36,false,()->ui.showStats(species));
        ui.fit(pet.shortName(),84,122,25,142,WHITE);
        GameArt.types(ui,pet,84,157);
        ui.text(pet.types(),85,185,16,pet.element().rgb);
        ui.pet(species,306,226,128,false,false);
        ui.text(position<0?"仓库精灵": "出战顺序",85,216,18,DIM);
        if(position<0)ui.text("加入同行队伍后可调整顺序",85,254,17,DIM);
        for(int j=0;position>=0&&j<team.size();j++){
            int dest=j;
            ui.tab(j==0?"首发":""+(j+1),84+j*48,238,44,36,position==j,()->position=dest);
        }
        ui.bold("已配置招式",85,306,20,WHITE);
        ui.tab("默认招式",263,289,101,34,false,()->draft=Loadout.defaults(species).train(draft.training()).equip(draft.profile()));
        Move hovered=null;
        for(int j=0;j<4;j++){
            int index=j,y=338+j*57;
            if(j>=draft.ids().size()){
                ui.slab(84,y,280,49,PANEL);
                ui.center("—",224,y+25,16,LINE);
                continue;
            }
            Move m=draft.item().applyPlate(draft.moves().get(j),pet);
            boolean over=ui.hot(84,y,280,49,()->slot=index);
            if(over)hovered=m;
            ui.box(84,y,280,49,j==slot?GOLD:over?WHITE:LINE,j==slot?0x433953:PANEL);
            ui.bold(""+(j+1),99,y+25,20,j==slot?GOLD:DIM);
            ui.fit(m.name(),120,y+25,19,123,m.type()==null?WHITE:m.type().rgb);
            ui.art(GameArt.categoryKey(m.category()),247,y+18,32,14);
            ui.text(m.uses()<0?"不限":"PP "+m.uses(),292,y+25,16,DIM);
        }
        ui.rect(386,65,2,497,LINE);
        var list=choices();
        var labels=new String[]{"可用","物理","特殊","变化","新增"};
        for(int j=0;j<labels.length;j++){
            int cat=j;
            ui.tab(labels[j],410+89*j,57,80,35,j==filter,()->{filter=cat;page=0;});
        }
        ui.tab("携带设置·特性",869,57,169,35,false,()->{
            itemPage=Profile.CHOICES.indexOf(Profile.held(draft.profile().item()))/20;
            profileOpen=true;
        });
        ui.text("共 "+list.size()+" 招",769,545,17,CYAN);
        for(int j=0;j<PAGE&&page*PAGE+j<list.size();j++){
            int key=list.get(page*PAGE+j),x=410+j%2*316,y=110+j/2*67;
            Move m=draft.item().applyPlate(Roster.pool(species).get(key),pet);
            int assigned=draft.ids().indexOf(key);
            boolean over=ui.hot(x,y,305,59,()->{
                if(pet.dex()==479&&pet.isForm()&&draft.ids().get(slot)==pet.moves().get(0).id()&&assigned<0)
                    ui.note("请先在形态条件中脱离电器，再替换专属招式");
                else draft=draft.put(slot,key);
            });
            ui.box(x,y,305,59,assigned>=0?CYAN:over?WHITE:LINE,over?LIGHT:PANEL);
            ui.fit(m.name(),x+13,y+18,19,128,m.type()==null?WHITE:m.type().rgb);
            ui.art(GameArt.categoryKey(m.category()),x+149,y+11,32,14);
            ui.text(m.uses()<0?"不限":"PP "+m.uses(),x+195,y+18,15,DIM);
            if(assigned>=0)ui.center(""+(assigned+1),x+280,y+18,19,CYAN);
            String help=m.help();
            if(over)hovered=m;
            if(help.length()>18)help=help.substring(0,17)+"…";
            ui.fit(help,x+13,y+42,16,281,DIM);
        }
        if(list.isEmpty())ui.center("该精灵没有这一类可选招式",723,304,20,DIM);
        int pages=Math.max(1,(list.size()+PAGE-1)/PAGE);
        ui.tab("上一页",410,527,96,35,false,page==0?null:()->scroll(-1));
        ui.center((page+1)+" / "+pages,565,545,17,CYAN);
        ui.tab("下一页",626,527,96,35,false,page+1>=pages?null:()->scroll(1));
        ui.text("滚轮翻页",938,545,16,DIM);
        ui.rect(84,574,947,2,LINE);
        if(hovered!=null){
            ui.fit(MoveDetails.summary(hovered),84,594,18,617,CYAN);
            String detail=MoveDetails.effect(hovered);
            int split=Math.min(36,detail.length());
            ui.fit(detail.substring(0,split),84,619,16,617,WHITE);
            if(split<detail.length())ui.fit(detail.substring(split),84,641,16,617,WHITE);
        }else ui.text(
                draft.ids().size()==1?"该精灵只能习得这一招，次数用完后自动使用挣扎。":
                "悬停查看招式效果。先选左侧招式槽，再点右侧招式替换或交换。",84,617,17,DIM);
        ui.tab("取消",720,596,117,43,false,cancel);
        ui.button("保存配置",853,596,178,43,GOLD,this::commit);
    }
    private void friendship(int n){
        var p=draft.profile();
        draft=draft.equip(new Profile(p.gender(),Math.max(0,Math.min(255,n)),p.item(),p.alternate()));
    }
    void openFormPicker(){
        openPicker();
        formPicker=true;
    }
    void openPicker(){
        ui.itemSearch.setText("");
        picker=new ItemPicker(ui,this,this::closePicker);
        ui.syncFields();
    }
    private void closePicker(){
        picker=null;formPicker=false;
        itemPage=Profile.CHOICES.indexOf(draft.item())/20;
        ui.syncFields();
    }
    private boolean abilitySlot(int x,String label,int ability,int value,boolean allowed){
        boolean available=ability>0,selected=available&&draft.profile().alternate()==value;
        boolean over=available&&ui.hovering(x,182,141,52);
        if(available&&!selected)ui.hot(x,182,141,52,()->{
            if(!allowed)ui.note("本赛制禁用隐藏特性，请选择普通特性");
            else draft=draft.equip(draft.profile().withAlternate(value));
        });
        int accent=label.equals("隐藏")?GOLD:CYAN;
        ui.box(x,182,141,52,selected?accent:over?WHITE:LINE,selected?0x283f54:over?LIGHT:PANEL);
        ui.center(available&&!allowed?"隐藏 · 禁用":label,x+70,195,14,available?allowed?accent:PINK:DIM);
        ui.center(available?Profile.abilityName(ability):"—",x+70,218,17,available&&allowed?WHITE:DIM);
        return over;
    }
    private void profile(){
        ui.clearHits();ui.shade(0,0,W,H,INK,220);
        ui.box(53,32,1014,632,LINE,INK);
        var pet=Roster.get(draft.species());
        var p=draft.profile();
        var held=Profile.held(p.item());
        var traits=Profile.traits(pet.dex());
        ui.bold(pet.name()+"  /  道具与偏好",86,78,24,GOLD);
        ui.tab("还原默认",760,57,122,39,false,()->{draft=Forms.equipped(draft.equip(Profile.defaults(draft.species())));itemPage=0;});
        ui.tab("返回配招",898,57,133,39,false,()->profileOpen=false);
        ui.text("性别",86,136,18,WHITE);
        boolean both=traits.ratio()>0&&traits.ratio()<8;
        ui.tab(p.sex(),144,116,93,40,true,both?()->draft=draft.equip(new Profile(3-p.gender(),p.friendship(),p.item(),p.alternate())):null);
        ui.text(both?"点击切换":"固定",249,136,15,DIM);
        ui.text("亲密度",360,136,18,WHITE);
        ui.tab("−",435,116,42,40,false,()->friendship(p.friendship()-1));
        ui.center(""+p.friendship(),519,136,20,CYAN);
        ui.tab("+",560,116,42,40,false,()->friendship(p.friendship()+1));
        ui.tab("最低",612,116,70,40,false,()->friendship(0));
        ui.tab("最高",691,116,70,40,false,()->friendship(255));
        ui.text("报恩 "+Math.max(1,p.friendship()*2/5)+"   迁怒 "+Math.max(1,(255-p.friendship())*2/5),792,136,17,DIM);
        ui.rect(85,174,945,2,LINE);
        ui.bold("携带  "+held.name(),86,208,21,CYAN);
        var hidden=Profile.hiddenSlot(pet);
        int second=Profile.alternateFor(pet);
        int inspected=p.ability(pet);
        if(abilitySlot(435,"普通 1",Profile.traits(pet).ability(),0,true))inspected=Profile.traits(pet).ability();
        if(abilitySlot(584,"普通 2",second,second,true))inspected=second;
        int h=Profile.hiddenFor(pet);
        boolean allowed=ui.teamFormat().hiddenAllowed(pet);
        if(abilitySlot(733,"隐藏",h,h,allowed))inspected=h;
        ui.tab("搜索道具",894,189,133,38,false,this::openPicker);
        var preview=held;
        for(int i=0;i<20&&itemPage*20+i<Profile.CHOICES.size();i++){
            var item=Profile.CHOICES.get(itemPage*20+i);
            int x=86+i%4*240,y=246+i/4*56;
            boolean over=ui.hot(x,y,226,46,()->equip(item.id()));
            if(over)preview=item;
            ui.box(x,y,226,46,item==held?GOLD:over?WHITE:LINE,item==held?0x433953:over?LIGHT:PANEL);
            if(!item.berry()&&item.id()!=0)GameArt.item(ui,item,x+8,y+5,36);
            ui.fit(item.name(),x+(item.berry()||item.id()==0?13:52),y+23,18,126,item==held?GOLD:WHITE);
            if(item.berry())ui.fit(item.type().label+" "+item.power(),x+148,y+23,15,70,item.type().rgb);
        }
        ui.tab("上一页",86,539,100,38,false,itemPage==0?null:()->scroll(-1));
        int total=(Profile.CHOICES.size()+19)/20;
        ui.center((itemPage+1)+" / "+total,250,558,18,CYAN);
        ui.tab("下一页",314,539,100,38,false,itemPage+1>=total?null:()->scroll(1));
        boolean secret=hidden!=null&&inspected==h;
        String label=secret?(allowed?"隐藏特性":"本赛制禁用"):"普通特性";
        if(secret&&hidden.unreleased())label+=allowed?" · 原版未解锁，本赛制可用":" · 原版未解锁";
        if(secret&&hidden.maleOnly())label+=ui.teamFormat().houseRules()?" · 原版仅雄性，本赛制不限":" · 仅限雄性";
        ui.fit(label+"  /  "+Profile.abilityName(inspected),451,543,16,573,
                secret?(allowed?GOLD:PINK):CYAN);
        ui.fit(Profile.abilityHelp(inspected),451,570,16,574,WHITE);
        ui.rect(85,592,945,2,LINE);
        ui.text(preview.name()+"    "+(preview.id()==0?"不携带道具":preview.fling()==0?"不可投掷":"投掷威力 "+preview.fling()),86,623,18,WHITE);
        ui.text("返回配招后点击「保存配置」生效",692,623,17,GOLD);
    }
}
