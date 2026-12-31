package dev.hudinfo.compat;

import net.minecraft.client.GuiMessage;

public interface ChatLineOwner {
    GuiMessage hudinfo$parent();
    void hudinfo$parent(GuiMessage message);

    static GuiMessage parent(GuiMessage.Line line) {
        return ((ChatLineOwner) (Object) line).hudinfo$parent();
    }
}
