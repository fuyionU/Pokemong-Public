package arena.model;

import java.util.List;
import java.util.Locale;

/** The network carries a stable identity, independent of nickname, seat and party. */
public enum Trainer {
    HILBERT("斗也"), HILDA("斗子"), CHEREN("黑连"), BIANCA("白露"),
    N("N"), SKYLA("风露"), CLAY("菊老大"), ALDER("阿戴克"), IRIS("艾莉丝"), GRIMSLEY("越橘"),
    PROFESSOR_JUNIPER("红豆杉博士");

    public static final List<Trainer> PLAYERS=List.of(HILBERT,HILDA,CHEREN,BIANCA);
    public static final List<Trainer> RIVALS=List.of(N,SKYLA,CLAY,ALDER,IRIS,GRIMSLEY);
    public final String label;
    public final String key;
    Trainer(String label){
        this.label=label;
        key=name().toLowerCase(Locale.ROOT);
    }
    /** Starbrook passes the fixed nameplate of the selected character. */
    public static Trainer fromNameplate(String name){
        for(var t:PLAYERS)if(t.label.equals(name)||t.key.equals(name))return t;
        return HILBERT;
    }
    public static Trainer playable(String key){
        for(var t:PLAYERS)if(t.key.equals(key))return t;
        throw new IllegalArgumentException("请选择可用的训练师角色");
    }
}
