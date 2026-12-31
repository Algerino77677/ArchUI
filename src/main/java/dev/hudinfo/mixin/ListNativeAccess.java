package dev.hudinfo.mixin;
import net.minecraft.client.gui.components.*;import net.minecraft.client.gui.screens.multiplayer.*;import net.minecraft.client.gui.components.tabs.MenuTabBar;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.Accessor;
public final class ListNativeAccess {
 @Mixin(JoinMultiplayerScreen.class)public interface Join {@Accessor("serverSelectionList")ServerSelectionList hudinfo$list();@Accessor("joinButton")Button hudinfo$join();@Accessor("editButton")Button hudinfo$edit();@Accessor("deleteButton")Button hudinfo$delete();}
 @Mixin(net.minecraft.client.gui.screens.achievement.StatsScreen.class)public interface Stats {@Accessor("tabNavigationBar")MenuTabBar hudinfo$tabs();@Accessor("isLoading")boolean hudinfo$loading();}
 @Mixin(ServerSelectionList.class)public interface Servers {@Accessor("onlineServers")java.util.List<ServerSelectionList.OnlineServerEntry> hudinfo$online();}
 @Mixin(EditBox.class)public interface Edit {@Accessor("textColor")int hudinfo$textColor();@Accessor("textColorUneditable")int hudinfo$disabledColor();}
 @Mixin(targets="net.minecraft.client.gui.screens.achievement.StatsScreen$MobsStatisticsList$MobRow")
 public interface MobRow {
     @Accessor("mobName") net.minecraft.network.chat.Component hudinfo$mobName();
 }
 private ListNativeAccess(){}
}
