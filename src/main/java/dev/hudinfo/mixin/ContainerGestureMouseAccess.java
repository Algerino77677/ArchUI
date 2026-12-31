package dev.hudinfo.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public interface ContainerGestureMouseAccess {
    @Accessor("activeButton")
    MouseButtonInfo hudinfo$activeButton();
}

/** Observe only. Do not cancel, change gameplay state or emulate events. */
@Mixin(MouseHandler.class)
abstract class ContainerGestureEdges {
    @Inject(method="onButton",at=@At("HEAD"))
    private void hudinfo$observe(long window, MouseButtonInfo info, int action, CallbackInfo ci){
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(window!=0 && mc!=null && mc.getWindow()!=null && window==mc.getWindow().handle())
            dev.hudinfo.inventory.container.PresentationLease.edge(info.button(),action);
    }
}
