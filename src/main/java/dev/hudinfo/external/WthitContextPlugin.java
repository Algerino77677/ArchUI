package dev.hudinfo.external;
import mcp.mobius.waila.api.*;import net.minecraft.world.phys.*;
public final class WthitContextPlugin implements IWailaClientPlugin,IEventListener{
 public void register(IClientRegistrar r){ContextProviders.register(1,()->IWailaConfig.get().getGeneral().isDisplayTooltip());r.eventListener(this,Integer.MAX_VALUE);}
 private HitResult hit(ICommonAccessor a){var e=a.getEntity();if(e!=null)return new EntityHitResult(e);var p=a.getPosition();return p==null?null:new BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(p),a.getSide(),p,false);}
 public void onBeforeTooltipRender(net.minecraft.client.gui.GuiGraphicsExtractor g,java.awt.Rectangle b,ICommonAccessor a,IPluginConfig cfg,Canceller c){if(valid(a)&&ContextProviders.cancel(1,g,a.getLevel(),hit(a)))c.cancel();}
 public void onAfterTooltipRender(net.minecraft.client.gui.GuiGraphicsExtractor g,java.awt.Rectangle b,ICommonAccessor a,IPluginConfig cfg){if(valid(a))ContextProviders.shown(1,g,a.getLevel(),hit(a),b.x,b.y,b.width,b.height);}
 private boolean valid(ICommonAccessor a){return a.getEntity()!=null||a.getPosition()!=null&&a.getBlock()==a.getLevel().getBlockState(a.getPosition()).getBlock();}
}
