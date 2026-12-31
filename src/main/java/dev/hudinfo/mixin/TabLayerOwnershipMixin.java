package dev.hudinfo.mixin;
import dev.hudinfo.HudInfoClient;import net.minecraft.resources.Identifier;import java.util.function.Function;import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Fail closed for a later unknown Tab replacer; ordinary callbacks/input are never cancelled. */
@Mixin(targets="net.fabricmc.fabric.impl.client.rendering.hud.HudElementRegistryImpl",remap=false)
abstract class TabLayerOwnershipMixin {
 @Inject(method="replaceElement",at=@At("HEAD"),remap=false) private static void hudinfo$ownership(Identifier id,Function<?,?> replacer,CallbackInfo ci){var app=HudInfoClient.instance();if(app!=null){app.vanillaHud().panels().context().layerReplaced(id);}if(app!=null&&id.equals(VanillaHudElements.PLAYER_LIST))app.vanillaHud().panels().tabs().layerReplaced();}
}
