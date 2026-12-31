package dev.hudinfo.mixin;
import dev.hudinfo.tooltip.*;import java.util.*;import net.minecraft.client.gui.*;import net.minecraft.client.gui.screens.inventory.tooltip.*;import net.minecraft.network.chat.Component;import net.minecraft.resources.Identifier;import net.minecraft.world.inventory.tooltip.TooltipComponent;import net.minecraft.world.item.component.BundleContents;import org.spongepowered.asm.mixin.*;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
/** Exact native list association; opaque owners keep both original rich text and native images. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class ItemTooltipPresentationMixin {
 @Unique private TooltipPresentation.Request hudinfo$pending;
 @Unique private final Map<List<ClientTooltipComponent>,TooltipPresentation.Request> hudinfo$requests=new IdentityHashMap<>();
 @WrapMethod(method="setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;IILnet/minecraft/resources/Identifier;Z)V")
 private void hudinfo$bind(Font font,List<Component> lines,Optional<TooltipComponent> image,int x,int y,Identifier style,boolean flag,Operation<Void> original){var request=TooltipPresentation.claim(lines);hudinfo$pending=request;try{boolean known=request!=null&&!request.foreignText()&&style==null&&image.map(v->v.getClass()==BundleContents.class).orElse(true);original.call(font,known?TooltipPresentation.structured(lines,TooltipPresentation.options(),request.stack()):lines,image,x,y,style,flag);}finally{hudinfo$pending=null;}}
 @Inject(method="setTooltipForNextFrameInternal(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Lnet/minecraft/resources/Identifier;ZZ)V",at=@At("HEAD"))
 private void hudinfo$list(Font f,List<ClientTooltipComponent> lines,int x,int y,ClientTooltipPositioner p,Identifier style,boolean a,boolean b,CallbackInfo ci){hudinfo$requests.clear();if(hudinfo$pending!=null)hudinfo$requests.put(lines,hudinfo$pending);}
 @Inject(method="tooltip",at=@At("HEAD"),cancellable=true)
 private void hudinfo$present(Font f,List<ClientTooltipComponent> lines,int x,int y,ClientTooltipPositioner p,Identifier style,boolean flag,CallbackInfo ci){var r=hudinfo$requests.remove(lines);if(TooltipPresentation.render((GuiGraphicsExtractor)(Object)this,f,lines,x,y,p,style,r))ci.cancel();}
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="tooltip",
        at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;positionTooltip(IIIIII)Lorg/joml/Vector2ic;"),require=0)
    private org.joml.Vector2ic hudinfo$clearToast(ClientTooltipPositioner provider,int width,int height,
            int mx,int my,int w,int h,Operation<org.joml.Vector2ic> original,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly=true) List<ClientTooltipComponent> lines,
            @com.llamalad7.mixinextras.sugar.Local(argsOnly=true) Identifier style){
        var point=original.call(provider,width,height,mx,my,w,h);
        if(TooltipPresentation.foreignScroll()||!TooltipPresentation.supported(lines,provider,style))return point;
        var free=dev.hudinfo.notification.NativeNotifications.clearTooltip(
                (GuiGraphicsExtractor)(Object)this,point.x(),point.y(),w,h,mx,my,5);
        return free==null?point:free;
    }
}
