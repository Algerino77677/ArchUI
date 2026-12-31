package dev.hudinfo.vanilla;

import java.util.List;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

/** Narrow bridge for completed, frame-local primitive/text strata. No retained graphics context. */
public interface StatusRenderTransaction {
    List<?> hudinfo$strata();
    void hudinfo$append(GuiRenderState prepared);
    /** Also transfers the native frame-local item-model identity set; pictures still use native fallback. */
    void hudinfo$appendItems(GuiRenderState prepared);
}
