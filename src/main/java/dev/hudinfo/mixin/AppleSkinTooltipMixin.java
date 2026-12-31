package dev.hudinfo.mixin;

import dev.hudinfo.food.FoodInfo;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** AppleSkin 3.0.10 appends its component after Fabric's item tooltip callback. */
@Pseudo
@Mixin(targets = "squeek.appleskin.client.TooltipOverlayHandler", remap = false)
public abstract class AppleSkinTooltipMixin {
    @Inject(method = "onItemTooltip", at = @At("TAIL"), require = 0)
    private void hudinfo$preferOriginalFoodOverlay(ItemStack stack, Player player, Item.TooltipContext context,
            TooltipFlag flags, List<Component> lines, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) FoodInfo.preferAppleSkinFoodValues(stack, lines);
    }
}
