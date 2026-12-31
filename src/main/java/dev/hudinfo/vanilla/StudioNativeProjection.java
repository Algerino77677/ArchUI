package dev.hudinfo.vanilla;

import dev.hudinfo.ui.StudioScreen;
import dev.hudinfo.ui.StudioViewport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import java.util.*;

/** Transfers native extraction results within ONE frame. Never stores native callbacks/entities/worlds. */
public final class StudioNativeProjection {
 private static GuiRenderState frameState,effectState;
 private static StudioScreen effectOwner;private static StudioViewport effectView;
 private static StudioScreen owner;
 private static StudioViewport view;
 private static final Set<String> limitations=new HashSet<>();
 private static final Set<String> observed=new HashSet<>();
 private StudioNativeProjection(){}
 public static void beginFrame(){effectState=null;effectOwner=null;effectView=null;frameState=null;owner=null;view=null;limitations.clear();}
 public static void clear(){beginFrame();observed.clear();}
 public static boolean capture(VanillaHud hud,VanillaPart part,HudElement original,GuiGraphicsExtractor target,DeltaTracker delta){
  var mc=Minecraft.getInstance();
  if(!(mc.gui.screen() instanceof StudioScreen screen)||screen.actualViewport()==null)return false;
  if(!original.getClass().getName().startsWith("net.minecraft.")){limitations.add(part.id);return false;}
  // Existing panel/status adapters are drawn by the editor with its draft, not by the gameplay owner.
  if(part.panel()||StatusOptions.supported(part)&&StatusOptions.read(screen.projectionConfig(),part).custom())return true;
  if(!screen.projectsNative(part)||screen.projectsNative(VanillaPart.HEALTH)&&VanillaPreview.replacedByComposition(screen.projectionConfig(),part))return true;
  var config=screen.projectionConfig();var options=VanillaOptions.read(config,part);
  if(config.enabled&&options.enabled()&&!options.visible())return true;
  var camera=screen.actualViewport();if(frameState==null)frameState=new GuiRenderState();var g=new GuiGraphicsExtractor(mc,frameState,0,0);
  g.pose().scale((float)dev.hudinfo.ui.StudioCoordinates.ratio());
  g.enableScissor(camera.left(),camera.top(),camera.left()+camera.width(),camera.top()+camera.height());
  g.pose().translate((float)camera.x(),(float)camera.y()).scale((float)camera.zoom());
  // Native level follows the contextual group unless independently configured, exactly as gameplay does.
  var placement=part==VanillaPart.LEVEL&&(!options.enabled()||!hud.independentLevel())?VanillaPart.EXPERIENCE:part;
  options=VanillaOptions.read(config,placement);
  if(config.enabled&&options.enabled()){
   var source=hud.nativeBox(placement,g.guiWidth(),g.guiHeight());var bounds=VanillaGeometry.resolve(options,source,g.guiWidth(),g.guiHeight());
   g.pose().translate((float)bounds.x(),(float)bounds.y()).scale((float)bounds.scale()).translate((float)-source.x(),(float)-source.y());
  }
  original.extractRenderState(g,delta);g.disableScissor();
  owner=screen;view=camera;

  if(observed.add(part.id))dev.hudinfo.HudInfoClient.LOG.info("Studio same-frame native projection: {}",part);
  return true;
 }
 public static void append(StudioScreen screen,GuiGraphicsExtractor target){
  if(owner!=screen||!Objects.equals(view,screen.actualViewport())){frameState=null;return;}
  try{if(frameState!=null)((StatusRenderTransaction)target.guiRenderState).hudinfo$appendItems(frameState);}
  catch(IllegalArgumentException ex){limitations.add("picture-in-picture");}
  finally{frameState=null;owner=null;view=null;}
 }
 /** Preserve native effects unless the existing exact-extractor replacement receipt proves complete. */
 public static boolean captureEffects(HudElement original,GuiGraphicsExtractor target,DeltaTracker delta){
  var mc=Minecraft.getInstance();if(!(mc.gui.screen() instanceof StudioScreen screen)||screen.actualViewport()==null)return false;
  if(!screen.projectsEffects())return true;
  if(!original.getClass().getName().startsWith("net.minecraft.")){limitations.add("effects-owner");return false;}
  var camera=screen.actualViewport();effectState=new GuiRenderState();var g=new GuiGraphicsExtractor(mc,effectState,0,0);
  g.pose().scale((float)dev.hudinfo.ui.StudioCoordinates.ratio());
  g.enableScissor(camera.left(),camera.top(),camera.left()+camera.width(),camera.top()+camera.height());
  g.pose().translate((float)camera.x(),(float)camera.y()).scale((float)camera.zoom());
  original.extractRenderState(g,delta);g.disableScissor();effectOwner=screen;effectView=camera;return true;
 }
 public static void appendEffects(StudioScreen screen,GuiGraphicsExtractor target){
  try{if(effectOwner==screen&&Objects.equals(effectView,screen.actualViewport())&&effectState!=null&&!screen.effectReplacement(target))
    ((StatusRenderTransaction)target.guiRenderState).hudinfo$appendItems(effectState);
  }catch(IllegalArgumentException ex){limitations.add("effects-picture");}
  finally{effectState=null;effectOwner=null;effectView=null;}
 }
 public static boolean limited(){return !limitations.isEmpty();}
}
