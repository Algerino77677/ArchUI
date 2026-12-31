package dev.hudinfo.vanilla;

import dev.hudinfo.studio.UiComponent;
import java.util.Set;

public enum VanillaPart implements UiComponent {
    HOTBAR("hotbar"), ITEM_NAME("item_name"), HEALTH("health"), ARMOR("armor"), HUNGER("hunger"), AIR("air"), EXPERIENCE("experience"), LEVEL("level"), BOSS_BAR("boss_bar"), SCOREBOARD("scoreboard"), ACTION_BAR("action_bar"), TITLES("titles"), TITLE("title"), SUBTITLE("subtitle"), PLAYER_LIST("player_list"), TAB_HEADER("tab_header"), TAB_ROWS("tab_rows"), TAB_AVATAR("tab_avatar"), TAB_NAME("tab_name"), TAB_PING("tab_ping"), TAB_SCORE("tab_score"), TAB_FOOTER("tab_footer"), ATTACK("attack"), OFFHAND("offhand"), MOUNT_HEALTH("mount_health"), MOUNT_JUMP("mount_jump"), EFFECTS("effects");
    public boolean contextual(){return this==ATTACK||this==OFFHAND||this==MOUNT_HEALTH||this==MOUNT_JUMP;}
    public boolean tab(){return ordinal()>=PLAYER_LIST.ordinal()&&ordinal()<=TAB_FOOTER.ordinal();}
    public boolean tabChild(){return tab()&&this!=PLAYER_LIST;}
    public boolean message(){return this==ACTION_BAR||this==TITLES||this==TITLE||this==SUBTITLE;}
    public boolean panel(){return this==BOSS_BAR||this==SCOREBOARD||message()||tab()||contextual();}
    public final String id;
    private final Descriptor descriptor;
    VanillaPart(String id) {
        this.id=id;
        descriptor=new Descriptor("minecraft:"+id,Kind.VANILLA_HUD,Space.VANILLA_NATIVE,
            Set.of(Capability.POSITION,Capability.SCALE,Capability.VISIBILITY,Capability.GROUP));
    }
    public String key(){return "hudinfo.vanilla."+id;}
    @Override public Descriptor descriptor(){return descriptor;}
}
