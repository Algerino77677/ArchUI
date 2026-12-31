package dev.hudinfo.mixin;

import com.mojang.datafixers.util.Pair;
import dev.hudinfo.vanilla.StatusHudAccess;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import org.spongepowered.asm.mixin.*;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.DeltaTracker;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import org.spongepowered.asm.mixin.injection.At;

/** Read-only observation of the exact native contextual renderer and damage blink. */
@Mixin(Hud.class)
public abstract class StatusHudMixin implements StatusHudAccess {
    @Shadow private Pair<?,ContextualBar> contextualInfoBar;
    @Shadow private long healthBlinkTime;
    @Shadow private int tickCount;
    @Unique private boolean hudinfo$hideAirIcons;
    // Keep vanilla air thresholds, sound cadence and its reset even for a replacement display.
    public void hudinfo$airWithoutIcons(HudElement original, GuiGraphicsExtractor target, DeltaTracker delta) {
        boolean previous=hudinfo$hideAirIcons;
        hudinfo$hideAirIcons=true;
        try { original.extractRenderState(target,delta); }
        finally { hudinfo$hideAirIcons=previous; }
    }
    @WrapOperation(method="extractAirBubbles", at=@At(value="INVOKE",
        target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"),require=3)
    private void hudinfo$airIcon(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier icon, int x,int y,int w,int h,Operation<Void> original){
        if(!hudinfo$hideAirIcons)original.call(g,pipeline,icon,x,y,w,h);
    }
    public ContextualBar hudinfo$contextualBar(){return contextualInfoBar.getSecond();}
    public boolean hudinfo$healthBlink(){return healthBlinkTime>tickCount&&(healthBlinkTime-tickCount)/3%2==1;}
}
