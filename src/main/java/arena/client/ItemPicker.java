package arena.client;

import arena.model.HeldItem;
import arena.model.Forms;
import arena.model.Roster;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import static arena.client.CanvasPanel.*;

/** 只浏览携带道具，确认后写入训练草稿。 */
final class ItemPicker {
    private static final String[] TABS={"常用","全部","对战效果","培养","进化","华丽大赛","金钱","遇敌","亲密度","树果","合众","宝石"};
    private static final List<HeldItem> QUICK=List.of(234,270,275,220,297,287,268,271,214,281,273,272,253,278,277)
            .stream().map(HeldItem::get).toList();
    private static final int PAGE=15;
    private final ArenaPanel ui;
    private final MoveEditor editor;
    private final Runnable back;
    private List<HeldItem> list;
    private HeldItem selected;
    private int tab,page;
    private String query="";

    ItemPicker(ArenaPanel ui,MoveEditor editor,Runnable back){
        this.ui=ui;this.editor=editor;this.back=back;
        selected=editor.draft().item();
        tab=selected==HeldItem.NONE||QUICK.contains(selected)?0:1;
        refresh();
    }
    private static String key(String value){
        return Normalizer.normalize(value,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replace(" ","").replace("-","").replace("#","");
    }
    void filter(String value){
        query=key(value.strip());
        if(!query.isEmpty())tab=1;
        refresh();
    }
    private void refresh(){
        list=(tab==0?QUICK:HeldItem.ALL).stream().filter(item->switch(TABS[tab]){
                    case "合众" -> HeldItem.unova(item.id());
                    case "宝石" -> HeldItem.gem(item.id());
                    default -> tab<2||item.usage().equals(TABS[tab]);
                })
                .filter(item->query.isEmpty()||key(item.name()).contains(query)||key(item.english()).contains(query)
                        ||HeldItem.unova(item.id())&&("合众".equals(query)||"黑白".equals(query))
                        ||item.id()==HeldItem.EVIOLITE&&"进化辉石".contains(query)
                        ||item.id()==HeldItem.ROCKY_HELMET&&"凹凸头盔".contains(query)
                        ||item.id()==HeldItem.EJECT_BUTTON&&"脱出按钮".contains(query)
                        ||item.id()==283&&"平滑岩石".contains(query)||item.id()==307&&"精神石板".contains(query)||query.equals(""+item.id())).toList();
        if(!list.contains(selected))selected=list.isEmpty()?HeldItem.NONE:list.get(0);
        page=Math.max(0,list.indexOf(selected))/PAGE;
        ui.clearHits();ui.repaint();
    }
    private int pages(){return Math.max(1,(list.size()+PAGE-1)/PAGE);}
    void scroll(int amount){
        int next=Math.max(0,Math.min(pages()-1,page+Integer.signum(amount)));
        if(page!=next){page=next;selected=list.get(page*PAGE);}
    }
    void draw(){
        ui.menuPanel(40,30,1040,636);
        ui.bold("携带道具",73,74,30,GOLD);
        int id=editor.draft().species();
        GameArt.party(ui,id,244,73);
        ui.fit(Roster.get(id).shortName(),271,74,21,202,WHITE);
        ui.text("每只限带一件",484,74,17,DIM);
        ui.searchBox(ui.itemSearch,ArenaPanel.ITEM_SEARCH,"名称 / 英文 / 编号");
        ui.tab("×",928,53,39,42,false,()->ui.itemSearch.setText(""));
        ui.tab("返回",977,53,78,42,false,back);
        for(int i=0;i<TABS.length;i++){
            int index=i;
            ui.tab(TABS[i],67+i*82,117,79,39,i==tab,()->{tab=index;selected=HeldItem.NONE;refresh();});
        }
        ui.rect(67,174,985,2,LINE);
        for(int i=0;i<PAGE&&page*PAGE+i<list.size();i++){
            HeldItem item=list.get(page*PAGE+i);
            int x=67+i%3*222,y=193+i/3*72;
            boolean on=selected==item,held=item==editor.draft().item();
            boolean over=ui.hot(x,y,211,61,()->selected=item);
            ui.box(x,y,211,61,on?GOLD:over?WHITE:held?CYAN:LINE,on?0x493951:over?LIGHT:PANEL);
            GameArt.item(ui,item,x+7,y+6,48);
            ui.fit(item.name(),x+63,y+30,20,121,on?GOLD:WHITE);
            if(held)ui.star(x+192,y+30,6,CYAN);
        }
        if(list.isEmpty()){
            ui.center("没有符合条件的道具",394,330,24,WHITE);
            ui.center("试试其他名称或切换到「全部」",394,377,18,DIM);
        }
        ui.tab("上一页",67,558,97,37,false,page==0?null:()->scroll(-1));
        ui.center((page+1)+" / "+pages(),227,576,18,CYAN);
        ui.tab("下一页",290,558,97,37,false,page+1==pages()?null:()->scroll(1));
        ui.text("共 "+list.size()+" 件    滚轮翻页",510,576,17,DIM);
        ui.box(734,193,318,349,LINE,PANEL);
        if(selected!=HeldItem.NONE)detail();
        ui.button("确认携带",734,556,318,41,GOLD,selected==HeldItem.NONE||selected.id()==Forms.ORB&&!selected.matches(Roster.get(id).dex())?null:()->{
            editor.equip(selected.id());back.run();
        });
        HeldItem held=editor.draft().item();
        ui.text("当前携带",69,630,17,DIM);
        if(held!=HeldItem.NONE)GameArt.item(ui,held,151,612,36);
        ui.text(held.name(),194,630,18,held==HeldItem.NONE?DIM:CYAN);
        ui.text("返回后，点击「保存配置」生效",735,630,17,DIM);
    }
    private void detail(){
        ui.text("#"+selected.id(),755,220,17,DIM);
        ui.slab(930,207,104,27,0x304c68);
        ui.center(selected.usage(),982,220,16,CYAN);
        GameArt.item(ui,selected,845,215,96);
        ui.center(selected.name(),893,328,24,GOLD);
        ui.center(selected.english(),893,357,16,DIM);
        ui.rect(754,375,276,2,LINE);
        if(selected.berry()){
            ui.text("自然之恩",758,414,18,WHITE);
            ui.bold(selected.type().label+"属性    威力 "+selected.power(),758,451,21,selected.type().rgb);
            ui.text("投掷威力 "+selected.fling(),758,502,17,DIM);
            return;
        }
        String text=selected.description().replace("ＨＰ","HP");
        int line=0;
        while(!text.isEmpty()){
            int end=Math.min(15,text.length());
            if(end<text.length()&&"，。！？、,.".indexOf(text.charAt(end))>=0)end--;
            ui.text(text.substring(0,end),758,399+line*24,18,WHITE);
            text=text.substring(end);line++;
        }
        boolean applies=selected.matches(Roster.get(editor.draft().species()).dex());
        String note=!selected.implemented()?"仅可携带，无效果":!applies?selected.id()==Forms.ORB?"仅骑拉帝纳可以携带":"当前精灵不适用":
                selected.trainingWeight()?"对战中速度减半":"可在对战中生效";
        if(ui.teamFormat().bannedItem(selected.id()))ui.center("当前赛制禁用",893,514,17,PINK);
        else ui.center(note,893,514,17,selected.implemented()&&applies?CYAN:DIM);
    }
}
