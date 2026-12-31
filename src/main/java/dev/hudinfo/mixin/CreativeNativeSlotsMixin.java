package dev.hudinfo.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Project original Creative display slots/wrappers without changing their coordinates. */
@Mixin(AbstractContainerScreen.class)
public abstract class CreativeNativeSlotsMixin {
    @Shadow protected Slot hoveredSlot;
    @WrapMethod(method="extractSlot") private void slot(GuiGraphicsExtractor g,Slot slot,int x,int y,Operation<Void> original){var a=CreativeNativeAdapter.get(this);if(a==null||!a.moved(slot)){if(a!=null&&a.truePresentation())a.decorateSlot(g,slot,slot==hoveredSlot);original.call(g,slot,x,y);return;}g.pose().pushMatrix();try{a.slotTransform(g,slot);var screen=(net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)this;if(a.truePresentation())a.paintWell(g,slot.x-1,slot.y-1,18,18,a.plan().type()==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY&&slot.index==46);else g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,screen.getSelectedTab().getBackgroundTexture(),slot.x-1,slot.y-1,(float)(slot.x-1),(float)(slot.y-1),18,18,256,256);a.decorateSlot(g,slot,slot==hoveredSlot);original.call(g,slot,x,y);}finally{g.pose().popMatrix();}}
    @WrapMethod(method={"extractSlotHighlightBack","extractSlotHighlightFront"}) private void highlight(GuiGraphicsExtractor g,Operation<Void> original){var a=CreativeNativeAdapter.get(this);if(a==null||hoveredSlot==null||!a.moved(hoveredSlot)){original.call(g);return;}g.pose().pushMatrix();try{a.slotTransform(g,hoveredSlot);original.call(g);}finally{g.pose().popMatrix();}}
    @Inject(method="isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z",at=@At("HEAD"),cancellable=true)
    private void hover(Slot slot,double x,double y,CallbackInfoReturnable<Boolean> ci){var a=CreativeNativeAdapter.get(this);if(a!=null&&a.rendering()&&a.moved(slot))ci.setReturnValue(a.hover(slot));}
    @WrapMethod(method="isHovering(IIIIDD)Z") private boolean trash(int x,int y,int width,int height,double mouseX,double mouseY,Operation<Boolean> original){var a=CreativeNativeAdapter.get(this);if(a!=null&&a.rendering()&&a.trashMoved()&&x==173&&y==112&&width==16&&height==16)return a.trashHover();return original.call(x,y,width,height,mouseX,mouseY);}
}
