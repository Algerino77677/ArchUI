package dev.hudinfo.mixin;
import java.util.*;import net.minecraft.client.gui.components.PlayerTabOverlay;import net.minecraft.client.multiplayer.PlayerInfo;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.network.chat.Component;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.*;
/** Exact native oracle; never owns a second player registry or visibility clock. */
@Mixin(PlayerTabOverlay.class) public interface PlayerTabAccess {
 @Invoker("getPlayerInfos") List<PlayerInfo> hudinfo$players();
 @Accessor("header") Component hudinfo$header();@Accessor("footer") Component hudinfo$footer();@Accessor("visible") boolean hudinfo$visible();
 @Accessor("healthStates") Map<UUID,?> hudinfo$healthStates();
 @Invoker("extractPingIcon") void hudinfo$ping(GuiGraphicsExtractor g,int width,int x,int y,PlayerInfo player);
 @Invoker("extractTablistHearts") void hudinfo$hearts(int y,int x0,int x1,UUID id,GuiGraphicsExtractor g,int score);
}
