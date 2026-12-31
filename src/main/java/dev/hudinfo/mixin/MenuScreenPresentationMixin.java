package dev.hudinfo.mixin;
import dev.hudinfo.menu.*;import net.minecraft.client.gui.screens.*;import net.minecraft.client.gui.GuiGraphicsExtractor;import net.minecraft.client.gui.Font;import net.minecraft.client.gui.components.LogoRenderer;import net.minecraft.network.chat.Component;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Exact vanilla classes only. No click/callback, networking or pause semantics interception. */
@Mixin({TitleScreen.class,PauseScreen.class,DeathScreen.class})
public abstract class MenuScreenPresentationMixin implements MenuScreenAccess {
 @Unique private final java.util.Set<net.minecraft.client.gui.components.AbstractWidget> hudinfo$nativeWidgets=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
 public java.util.Set<net.minecraft.client.gui.components.AbstractWidget> hudinfo$nativeMenuWidgets(){return hudinfo$nativeWidgets;}
 @Inject(method="init",at=@At("HEAD"))private void hudinfo$begin(CallbackInfo ci){hudinfo$nativeWidgets.clear();}
 @Unique private NativeMenus.Binding hudinfo$menu;
 public NativeMenus.Binding hudinfo$menuBinding(){return hudinfo$menu;}public void hudinfo$menuBinding(NativeMenus.Binding value){hudinfo$menu=value;}
 @Inject(method="init",at=@At("TAIL"))private void hudinfo$init(CallbackInfo ci){NativeMenus.attach((Screen)(Object)this);}
 @Inject(method="extractRenderState",at=@At("HEAD"))private void hudinfo$prepare(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){NativeMenus.before((Screen)(Object)this);}
 @Inject(method="extractBackground",at=@At("TAIL"))private void hudinfo$background(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){if(!((Object)this instanceof DeathScreen)&&hudinfo$menu!=null)hudinfo$menu.background(g);}
}
