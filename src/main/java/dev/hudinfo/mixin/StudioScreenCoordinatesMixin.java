package dev.hudinfo.mixin;
import dev.hudinfo.ui.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(Screen.class)
public abstract class StudioScreenCoordinatesMixin {
 @ModifyVariable(method={"init(II)V","resize(II)V"},at=@At("HEAD"),argsOnly=true,ordinal=0)
 private int width(int value){return (Object)this instanceof StudioScaleOwner?StudioCoordinates.metrics().width():value;}
 @ModifyVariable(method={"init(II)V","resize(II)V"},at=@At("HEAD"),argsOnly=true,ordinal=1)
 private int height(int value){return (Object)this instanceof StudioScaleOwner?StudioCoordinates.metrics().height():value;}
 @WrapMethod(method="extractRenderStateWithTooltipAndSubtitles")
 private void render(GuiGraphicsExtractor g,int mx,int my,float dt,Operation<Void> original){
  if(!((Object)this instanceof StudioScaleOwner)){original.call(g,mx,my,dt);return;}
  g.pose().pushMatrix();StudioCoordinates.begin();
  try{g.pose().scale((float)StudioCoordinates.ratio());original.call(g,(int)Math.floor(StudioCoordinates.logical(mx)),(int)Math.floor(StudioCoordinates.logical(my)),dt);}
  finally{StudioCoordinates.end();g.pose().popMatrix();}
 }
}
