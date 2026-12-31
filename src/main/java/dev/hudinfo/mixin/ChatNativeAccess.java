package dev.hudinfo.mixin;
import net.minecraft.client.gui.components.ChatComponent;import net.minecraft.client.multiplayer.chat.GuiMessage;import java.util.*;import java.util.function.Predicate;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.gen.*;
@Mixin(ChatComponent.class)public interface ChatNativeAccess {
 @Accessor("allMessages")List<GuiMessage> hudinfo$messages();@Accessor("trimmedMessages")List<GuiMessage.Line> hudinfo$lines();@Accessor("chatScrollbarPos")int hudinfo$scroll();@Accessor("visibleMessageFilter")Predicate<GuiMessage> hudinfo$filter();
 @Invoker("getScale")double hudinfo$scale();@Invoker("getWidth")int hudinfo$width();@Invoker("refreshTrimmedMessages")void hudinfo$refresh();
}
