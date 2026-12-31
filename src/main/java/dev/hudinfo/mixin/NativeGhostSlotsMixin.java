package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hudinfo.inventory.studio.NativeSlotAdapter;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.GhostSlots;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ghosts outlive book closure. Transform the original consumer without altering recipe data. */
@Mixin(GhostSlots.class)
public abstract class NativeGhostSlotsMixin {
    @WrapOperation(method="extractRenderState",at=@At(value="INVOKE",target="Lit/unimi/dsi/fastutil/objects/Reference2ObjectMap;forEach(Ljava/util/function/BiConsumer;)V"))
    private void slots(Reference2ObjectMap<Slot,Object> slots,BiConsumer<Slot,Object> consumer,Operation<Void> original,GuiGraphicsExtractor g,Minecraft mc,boolean bigger){
        var container=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(mc.gui.screen());if(container!=null&&container.custom()&&!slots.isEmpty()){original.call(slots,(BiConsumer<Slot,Object>)(slot,value)->{if(!container.moved(slot)){consumer.accept(slot,value);return;}g.pose().pushMatrix();try{container.transform(g,slot);consumer.accept(slot,value);}finally{g.pose().popMatrix();}});return;}var a=NativeSlotAdapter.get(mc.gui.screen());if(a==null||!a.active()||slots.isEmpty()){original.call(slots,consumer);return;}
        original.call(slots,(BiConsumer<Slot,Object>)(slot,value)->{if(a.box(slot)==null){consumer.accept(slot,value);return;}g.pose().pushMatrix();try{a.transform(g,slot);consumer.accept(slot,value);}finally{g.pose().popMatrix();}});
    }
}
