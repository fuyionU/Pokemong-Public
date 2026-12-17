package arena.server;

import arena.model.*;
import arena.model.State.Event;
import arena.model.State.Kind;
import arena.model.Weather.Sky;
import java.util.*;
import static arena.model.Roster.Element.*;
import static arena.model.Weather.*;

/** 每场战斗只有一份天气。更换天气会覆盖原有来源，屏蔽仅改变能否生效。 */
final class BattleWeather {
    private final Battlefield field;
    private Sky sky=Sky.CLEAR_SKY;
    BattleWeather(Battlefield field){this.field=field;}
    BattleWeather(Battlefield field,Sky initial){this.field=field;sky=initial;}
    Sky snapshot(){return sky;}
    Weather effective(){return sky.effective();}

    void start(Climate.Setup setup){
        for(Player p:field.seats)p.format=field.format;
        field.active().forEach(Player::disguise);
        if(setup.map()==Climate.DISTORTION_WORLD)for(Player player:field.seats)
            for(var m:player.party)if(m.species==Roster.byDex(487))m.battleForm=Roster.byKey("giratina-origin");
        if(setup.initial()!=CLEAR)set(setup.initial(),0,setup.map().label+"的天气带入了战斗");
        entrants(field.active().toList());
    }
    void entrants(List<Player> players){
        if(players.isEmpty())return;
        sync();
        // 所有入场者的速度基于发动前的同一时刻。慢者最后覆盖，平速沿用座位顺序。
        var order=players.stream().filter(Player::alive)
                .sorted(Comparator.comparingInt(field::speed).reversed()).toList();
        for(var p:order){
            field.abilities.enter(p);
            if(p.item()==HeldItem.AIR_BALLOON)field.note(p,"借助气球浮在空中！",arena.model.State.Feedback.ITEM);
        }
        field.abilities.retryTrace();
    }
    void ability(Player p){
        var next=Weather.byAbility(p.ability());
        if(next!=CLEAR&&(sky.weather()!=next||sky.turns()!=0))
            set(next,0,p.tag()+" 的"+Profile.abilityName(p.ability())+"发动了");
    }
    void move(Player p,int id){
        var next=Weather.byMove(id);
        int turns=sky.duration(next,p.item());
        if(turns==0){field.note(p,"天气没有改变，招式失败了。");return;}
        set(next,turns,turns==8?Profile.held(p.item()).name()+"延长了天气":"天气改变了");
    }
    void defog(){
        if(sky.weather()==FOG)set(CLEAR,0,"场上的浓雾散去了！");
    }
    private boolean blocked(){
        for(Player p:field.seats)if(p.alive()&&(p.ability()==13||p.ability()==76))return true;
        return false;
    }
    private void set(Weather next,int turns,String reason){
        sky=new Sky(next,turns,next!=CLEAR&&blocked());
        String text=reason;
        if(next!=CLEAR)text+="，"+next.label+(turns==0?"将持续到被替换":"持续 "+turns+" 回合")
                +(sky.suppressed()?"，效果暂被屏蔽":"")+"。";
        field.events.add(new Event(-1,-1,0,text,Kind.WEATHER,-1,0,sky));
        forms();
    }
    // 进退场、失去战斗能力、变身、交换或压制特性时立即重新计算。
    void sync(){
        if(sky.weather()!=CLEAR&&blocked()!=sky.suppressed()){
            sky=new Sky(sky.weather(),sky.turns(),!sky.suppressed());
            String text=sky.weather().label+(sky.suppressed()?"的效果被屏蔽了。":"的效果恢复了！");
            field.events.add(new Event(-1,-1,0,text,Kind.WEATHER,-1,0,sky));
        }
        forms();
    }
    private void forms(){
        for(Player p:field.seats)if(p.alive()){
            // 第四世代预报失效时维持现状，退场仍清除临时形态。
            if(p.originalPet().dex()==351&&p.ability()!=59)continue;
            int form=effective().form(p.originalPet().dex(),p.ability());
            if(p.ability()==121&&p.originalPet().dex()==493&&p.current().copied==null){
                int held=Forms.heldSpecies(493,p.current().item);
                if(Roster.get(held)!=p.originalPet())form=held;
            }
            if(form==p.v.weatherForm)continue;
            var before=p.pet();
            p.v.weatherForm=form;
            if(before!=p.pet()){
                p.v.changedType=null;
                String name=p.pet().isForm()?p.pet().shortName():p.pet().name()+(p.pet().dex()==421?"·阴天":"·普通");
                field.events.add(new Event(p.slot,p.slot,0,Roster.seat(p.slot)+" 变成了"+name+"！",Kind.FORM,form));
            }
        }
    }
    void residual(Player p){
        int a=p.ability(),hp=p.maxHp();
        switch(effective()){
            case SUN -> {
                if(a==87||a==94)field.loss(p,hp/8,Profile.abilityName(a));
            }
            case RAIN -> {
                if(a==44||a==87)field.passiveHeal(p,hp/(a==44?16:8),Profile.abilityName(a));
                if(a==93&&!p.current().status.isEmpty()){
                    field.cure(p);field.note(p,"的湿润之躯治愈了异常状态！");
                }
            }
            case SAND -> {
                if(!p.has(ROCK)&&!p.has(GROUND)&&!p.has(STEEL)&&a!=8&&a!=98&&a!=142&&a!=146&&a!=159)
                    field.loss(p,hp/16,"沙暴");
            }
            case HAIL -> {
                if(a==115)field.passiveHeal(p,hp/16,"冰冻之躯");
                else if(!p.has(ICE)&&a!=81&&a!=98&&a!=142)field.loss(p,hp/16,"冰雹");
            }
            default -> {}
        }
    }
    void tick(){
        if(sky.turns()==1)set(CLEAR,0,sky.weather().label+"结束了。");
        else if(sky.turns()>1)sky=new Sky(sky.weather(),sky.turns()-1,sky.suppressed());
    }
}
