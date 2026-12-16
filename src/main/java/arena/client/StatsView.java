package arena.client;

import arena.model.*;
import arena.model.Training.Stat;
import static arena.client.CanvasPanel.*;

/** 展示含训练的初始对战数值，不包含战斗中的临时能力等级和状态修正。 */
final class StatsView {
    private StatsView() {}
    private static final int[] COLORS={0x96e699,0xff937a,0xffca72,0x88b9ff,0xc5a0ff,CYAN};
    private static final int[] MAXIMA=new int[Stat.values().length];
    static {
        for(Stat stat:Stat.values()){
            var best=Training.DEFAULT.withEv(stat,Training.LIMIT);
            if(stat!=Stat.HP)best=best.withNature(Training.NATURES.stream()
                    .filter(n->n.up()==stat).findFirst().orElseThrow().id());
            for(var pet:Roster.ALL)MAXIMA[stat.ordinal()]=Math.max(MAXIMA[stat.ordinal()],best.value(pet,stat));
        }
    }
    static int[] values(Loadout build){
        return java.util.Arrays.stream(Stat.values()).mapToInt(build::stat).toArray();
    }
    static void draw(CanvasPanel ui,Loadout build,Runnable previous,Runnable next,Runnable back,Runnable train){
        int id=build.species();
        var pet=Roster.get(id);
        var training=build.training();
        ui.clearHits();
        ui.shade(0,0,W,H,INK,215);
        ui.box(143,81,834,538,LINE,INK);
        ui.bold("能力值",179,128,28,GOLD);
        ui.text("Lv.50    "+training.nature().name()+"    努力值 "+training.used()+" / "+Training.TOTAL,293,129,18,DIM);
        if(train!=null)ui.button("训练",703,108,107,40,CYAN,train);
        ui.tab("返回",832,108,107,40,false,back);
        ui.rect(179,165,760,2,LINE);
        ui.box(180,192,245,314,LINE,PANEL);
        ui.center(String.format("#%03d",pet.dex()),302,225,18,DIM);
        ui.pet(id,302,406,165,false,false);
        String name=pet.name();
        int bracket=name.indexOf('（');
        if(bracket<0)ui.center(pet.shortName(),302,431,24,WHITE);
        else {
            ui.center(name.substring(0,bracket),302,421,21,WHITE);
            ui.center(name.substring(bracket+1,name.length()-1),302,446,17,GOLD);
        }
        GameArt.types(ui,pet,302-GameArt.typeWidth(pet)/2,473);
        int[] stats=values(build);
        for(Stat stat:Stat.values()){
            int i=stat.ordinal(),y=219+52*i;
            ui.bold(stat.label,458,y,20,COLORS[i]);
            int factor=training.nature().percent(stat);
            if(factor!=100)TrainingView.chevrons(ui,514,y,factor>100);
            ui.center(""+stats[i],554,y,21,WHITE);
            ui.slab(594,y-8,258,16,LIGHT);
            ui.slab(594,y-8,Math.max(10,258*stats[i]/MAXIMA[i]),16,COLORS[i]);
            ui.text("EV "+training.ev(stat),870,y,17,training.ev(stat)>0?GOLD:DIM);
        }
        var profile=build.profile();
        int ability=profile.ability(pet);
        ui.fit((profile.hidden(pet)?"隐藏特性  ":"普通特性  ")+Profile.abilityName(ability),180,516,15,245,profile.hidden(pet)?GOLD:CYAN);
        ui.fit(Profile.abilityHelp(ability),455,516,15,482,WHITE);
        ui.rect(179,531,760,2,LINE);
        if(previous!=null){
            ui.tab("上一只",180,553,110,40,false,previous);
            ui.tab("下一只",314,553,110,40,false,next);
        }
        if(build.itemId()!=0){
            GameArt.item(ui,build.item(),455,549,48);
            ui.text(build.item().name(),510,573,18,GOLD);
            ui.text("能力值不含道具修正",705,573,17,DIM);
        }else ui.text("条形上限为全图鉴该项训练后的最高值",458,573,17,DIM);
    }
}
