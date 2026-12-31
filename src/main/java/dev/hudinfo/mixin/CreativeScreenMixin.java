package dev.hudinfo.mixin;

import dev.hudinfo.inventory.creative.CreativeBridge;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Protected Creative action access, catalog invalidation and native debug shortcut passthrough. */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeScreenMixin implements CreativeBridge {
    @Shadow private float scrollOffs;
    @Shadow private EditBox searchBox;
    @Shadow private boolean ignoreTextInput;
    @Shadow private boolean scrolling;
    @Shadow private int getTabX(net.minecraft.world.item.CreativeModeTab tab){throw new AssertionError();}
    @Shadow private int getTabY(net.minecraft.world.item.CreativeModeTab tab){throw new AssertionError();}
    public dev.hudinfo.inventory.preview.PreviewLayout.Rect hudinfo$tabBounds(net.minecraft.world.item.CreativeModeTab tab){return new dev.hudinfo.inventory.preview.PreviewLayout.Rect(getTabX(tab),getTabY(tab),26,32);}
    @Shadow protected abstract boolean checkTabClicked(net.minecraft.world.item.CreativeModeTab tab,double x,double y);
    @Unique private boolean hudinfo$cancelRelease;
    @Shadow protected abstract void slotClicked(Slot slot,int id,int button,ContainerInput action);
    @Unique private long hudinfo$generation;
    @Unique private boolean hudinfo$passDebug;
    @Inject(method={"selectTab","refreshSearchResults","refreshCurrentTabContents"},at=@At("RETURN"))
    private void hudinfo$changed(CallbackInfo ci){hudinfo$generation++;}
    public long hudinfo$catalogRevision(){return hudinfo$generation;}
    public float hudinfo$scroll(){return scrollOffs;}
    public EditBox hudinfo$search(){return searchBox;}
    public void hudinfo$debugPassthrough(boolean enabled){hudinfo$passDebug=enabled;}
    // Creative normally consumes T as "open Search" before KeyboardHandler can
    // handle F3+T. Leave the configured reload shortcut to that original handler.
    @Inject(method={"keyPressed","keyReleased"},at=@At("HEAD"),cancellable=true)
    private void hudinfo$debug(net.minecraft.client.input.KeyEvent event,CallbackInfoReturnable<Boolean> ci){
        if(!hudinfo$passDebug)return;var o=net.minecraft.client.Minecraft.getInstance().options;
        if(o.keyDebugModifier.matches(event)||o.keyDebugModifier.isDown()&&o.keyDebugReloadResourcePacks.matches(event)){ignoreTextInput=true;ci.setReturnValue(false);}
    }
    public void hudinfo$creativeClick(Slot slot,int button,ContainerInput action){slotClicked(slot,slot.index,button,action);}
    public void hudinfo$cancelWidgets(){scrolling=false;}
    public void hudinfo$cancelledRelease(boolean value){hudinfo$cancelRelease=value;}
    public boolean hudinfo$tabAt(double x,double y){for(var tab:((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)this).getTabsOnPage(((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)this).getCurrentPage()))if(checkTabClicked(tab,x,y))return true;return false;}
    @Inject(method="mouseReleased",at=@At("HEAD"),cancellable=true)
    private void hudinfo$cancelRelease(net.minecraft.client.input.MouseButtonEvent e,CallbackInfoReturnable<Boolean> ci){if(hudinfo$cancelRelease){hudinfo$cancelRelease=false;ci.setReturnValue(true);}}
}
