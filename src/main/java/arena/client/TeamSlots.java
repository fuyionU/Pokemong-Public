package arena.client;

import arena.model.Roster;
import java.io.IOException;
import java.util.function.Consumer;
import static arena.client.CanvasPanel.*;

/** 队位列表只在打开或写入后读盘。结算时只能另存，不切换自己的出战队。 */
final class TeamSlots {
    private final ArenaPanel ui;
    private final TeamStore current;
    private final Consumer<TeamStore> done;
    private final TeamStore[] teams=new TeamStore[TeamStore.SLOTS+1];
    private final boolean[] broken=new boolean[teams.length];
    private final int active;
    private final boolean collecting;

    private int pending;
    private boolean deleting;

    TeamSlots(ArenaPanel ui,TeamStore current,TeamStore selected,boolean collecting,Consumer<TeamStore> done){
        this.ui=ui;
        this.current=current;
        this.active=selected==null?-1:selected.slot;
        this.collecting=collecting;
        this.done=done;
        for(int i=0;i<teams.length;i++){
            if(i==active)teams[i]=selected;
            else try{teams[i]=current.open(i);}
            catch(IOException e){broken[i]=true;}
        }
    }
    void back(){
        if(pending!=0)pending=0;
        else done.accept(null);
        ui.clearHits();
    }
    private void save(int index){
        try{
            current.saveAs(index,pending==index);
            ui.cueSave();
            done.accept(null);
            ui.note("已保存至「"+current.name+"」的队位 "+index);
        }catch(IOException e){ui.note("队位写入失败，请检查权限或重新打开列表");}
    }
    private void commit(){
        if(!deleting){save(pending);return;}
        try{
            current.removeSlot(pending);
            teams[pending]=null;
            pending=0;
        }catch(IOException e){ui.note("删除失败，请重新打开列表");}
    }
    private String members(TeamStore team){
        if(team==null||team.size()==0)return "空队伍";
        var names=new java.util.StringJoiner("  ·  ");
        for(int j=0;j<team.size();j++)names.add(Roster.get(team.at(j)).shortName());
        return names.toString();
    }
    void draw(){
        ui.clearHits();
        ui.shade(0,0,W,H,INK,205);
        ui.box(78,61,964,578,LINE,PANEL);
        ui.bold(collecting?"收藏电脑队伍":"配队存档",106,101,25,GOLD);
        ui.fit(current.name+"   /   "+members(current),314,101,17,576,WHITE);
        ui.tab("关闭",912,80,100,40,false,this::back);
        ui.text(collecting?"保存本系列赛的电脑报名队伍，之后可在同昵称的仓库载入。":
                "每个队位独立保存。载入后，修改会自动写回所选队位。",106,146,17,DIM);
        for(int i=0;i<teams.length;i++){
            int index=i,y=176+i*63;
            var team=teams[i];
            boolean occupied=team!=null;
            ui.shade(102,y,916,56,i==active?0x205563:INK,200);
            ui.bold(i==0?"主队":"队位 "+i,119,y+28,18,i==active?CYAN:GOLD);
            ui.fit(broken[i]?"存档无法读取，已保留原文件":occupied?members(team):"空位",
                    207,y+28,16,496,broken[i]?PINK:occupied?WHITE:DIM);
            if(i==active){ui.center("使用中",855,y+28,17,CYAN);continue;}
            if(broken[i])continue;
            if(!collecting&&occupied)ui.tab("载入",716,y+8,86,40,false,()->done.accept(team));
            if(i==0)continue;
            if(current.size()>0)ui.button(occupied?"覆盖":"保存",813,y+8,92,40,occupied?CYAN:GOLD,()->{
                if(occupied){pending=index;deleting=false;}
                else save(index);
            });
            if(!collecting&&occupied)ui.tab("删除",916,y+8,86,40,false,()->{pending=index;deleting=true;});
        }
        if(pending!=0){
            ui.clearHits();
            ui.shade(0,0,W,H,INK,197);
            ui.box(246,238,628,224,LINE,PANEL);
            ui.center("确认"+(deleting?"删除":"覆盖")+"队位 "+pending+"？",560,288,24,WHITE);
            ui.fit(members(teams[pending]),288,335,17,544,DIM);
            ui.tab("取消",290,380,248,48,false,this::back);
            ui.button(deleting?"确认删除":"确认覆盖",582,380,248,48,PINK,this::commit);
        }
    }
}
