package dev.hudinfo.mixin;
import dev.hudinfo.HudInfoClient;import dev.hudinfo.vanilla.VanillaPart;import com.llamalad7.mixinextras.injector.wrapoperation.*;import com.mojang.renderpearl.api.pipeline.RenderPipeline;import net.minecraft.client.*;import net.minecraft.client.gui.*;import net.minecraft.resources.Identifier;import net.minecraft.world.entity.player.Player;import net.minecraft.world.item.ItemStack;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Replace only native-owned attack sprites and the offhand draw already chosen by Hud. */
@Mixin(Hud.class) abstract class ContextHudMixin {
 @Unique private boolean hudinfo$attackReplaced,hudinfo$offhandReplaced;
 @Inject(method={"extractCrosshair","extractItemHotbar"},at=@At("HEAD")) private void hudinfo$begin(GuiGraphicsExtractor g,DeltaTracker delta,CallbackInfo ci){hudinfo$attackReplaced=false;hudinfo$offhandReplaced=false;}
 @Unique private static boolean hudinfo$attack(Identifier id){return id.getNamespace().equals("minecraft")&&id.getPath().contains("attack_indicator");}
 @WrapOperation(method={"extractCrosshair","extractItemHotbar"},at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
 private void hudinfo$sprite(GuiGraphicsExtractor g,RenderPipeline pipe,Identifier id,int x,int y,int w,int h,Operation<Void> original){var app=HudInfoClient.instance();if(app!=null){var context=app.vanillaHud().panels().context();if(hudinfo$attack(id)){if(!hudinfo$attackReplaced)hudinfo$attackReplaced=context.render(g,VanillaPart.ATTACK);if(hudinfo$attackReplaced)return;
            if(id.getPath().startsWith("hud/crosshair_attack_indicator_"))y=context.nativeAttackTop(g.guiHeight(),y);
        }else if(id.getNamespace().equals("minecraft")&&(id.getPath().equals("hud/hotbar_offhand_left")||id.getPath().equals("hud/hotbar_offhand_right"))){hudinfo$offhandReplaced=context.render(g,VanillaPart.OFFHAND);if(hudinfo$offhandReplaced)return;}}original.call(g,pipe,id,x,y,w,h);}
 @WrapOperation(method={"extractCrosshair","extractItemHotbar"},at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"))
 private void hudinfo$progress(GuiGraphicsExtractor g,RenderPipeline pipe,Identifier id,int tw,int th,int u,int v,int x,int y,int w,int h,Operation<Void> original){if(hudinfo$attack(id)){
            if(hudinfo$attackReplaced)return;
            var app=HudInfoClient.instance();
            if(app!=null&&id.getPath().startsWith("hud/crosshair_attack_indicator_"))
                y=app.vanillaHud().panels().context().nativeAttackTop(g.guiHeight(),y);
        }
        original.call(g,pipe,id,tw,th,u,v,x,y,w,h);
    }
 @WrapOperation(method="extractItemHotbar",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/Hud;extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/client/DeltaTracker;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V"))
 private void hudinfo$offhand(Hud hud,GuiGraphicsExtractor g,int x,int y,DeltaTracker delta,Player player,ItemStack stack,int seed,Operation<Void> original){if(hudinfo$offhandReplaced&&seed==10&&stack==player.getOffhandItem())return;original.call(hud,g,x,y,delta,player,stack,seed);}
 @Inject(method="extractVehicleHealth",at=@At("HEAD"),cancellable=true) private void hudinfo$mount(GuiGraphicsExtractor g,CallbackInfo ci){var app=HudInfoClient.instance();if(app!=null&&app.vanillaHud().panels().context().render(g,VanillaPart.MOUNT_HEALTH))ci.cancel();}
}
