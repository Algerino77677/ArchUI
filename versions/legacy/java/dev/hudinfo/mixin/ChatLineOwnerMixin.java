package dev.hudinfo.mixin;

import dev.hudinfo.compat.ChatLineOwner;
import net.minecraft.client.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiMessage.Line.class)
abstract class ChatLineOwnerMixin implements ChatLineOwner {
    @Unique private GuiMessage hudinfo$message;

    public GuiMessage hudinfo$parent() { return hudinfo$message; }
    public void hudinfo$parent(GuiMessage message) { hudinfo$message = message; }
}
