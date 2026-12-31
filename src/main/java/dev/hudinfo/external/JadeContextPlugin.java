package dev.hudinfo.external;
import snownee.jade.api.*;import snownee.jade.api.config.IWailaConfig;
@WailaPlugin public final class JadeContextPlugin implements IWailaPlugin{
 public void registerClient(IWailaClientRegistration r){ContextProviders.register(0,()->IWailaConfig.get().general().shouldDisplayTooltip());
 // Actual 26.3.5 renderer returns early on true; verified against source and runtime (Javadoc has inverted wording).
 r.addBeforeRenderCallback(Integer.MAX_VALUE,(root,animation,g,a)->valid(a)&&ContextProviders.cancel(0,g,a.getLevel(),a.getHitResult()));
 r.addAfterRenderCallback(Integer.MAX_VALUE,(root,animation,g,a)->{var b=animation.rect;if(valid(a)&&animation.alpha>0)ContextProviders.shown(0,g,a.getLevel(),a.getHitResult(),b.getX(),b.getY(),b.getWidth(),b.getHeight());});}
 private static boolean valid(Accessor<?> a){return !(a instanceof BlockAccessor b)||b.getBlockState()==a.getLevel().getBlockState(b.getPosition());}
}
