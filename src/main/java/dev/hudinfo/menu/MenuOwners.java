package dev.hudinfo.menu;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
/** Read-only optional public contracts. Never rewrites another mod's settings. */
public final class MenuOwners {
 private static Method essential,fancy,overlayVisible,overlayBar,barExpanded,barScale,barOver;private static boolean resolved;
 private static java.lang.ref.WeakReference<Object> lastBar=new java.lang.ref.WeakReference<>(null);private static java.lang.ref.WeakReference<Screen> lastScreen=new java.lang.ref.WeakReference<>(null);private static boolean overlayResolved;private static int lastWidth,lastHeight;private static float lastScale;private static java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> lastAreas=java.util.List.of();private static boolean geometryUnknown;private static long boundsMeasurements;
 public static long boundsMeasurements(){return boundsMeasurements;}
 private static synchronized void resolve(){if(resolved)return;resolved=true;
  try{if(FabricLoader.getInstance().isModLoaded("essential"))essential=Class.forName("gg.essential.handlers.PauseMenuDisplay").getMethod("isEnabled");}catch(ReflectiveOperationException|LinkageError ignored){}
  try{if(FabricLoader.getInstance().isModLoaded("fancymenu"))fancy=Class.forName("de.keksuccino.fancymenu.customization.ScreenCustomization").getMethod("isCustomizationEnabledForScreen",Screen.class);}catch(ReflectiveOperationException|LinkageError ignored){}
 }
 public static boolean essential(){resolve();try{return essential!=null&&Boolean.TRUE.equals(essential.invoke(null));}catch(ReflectiveOperationException|LinkageError ignored){return false;}}
 public static boolean fancy(Screen screen){resolve();try{return fancy!=null&&Boolean.TRUE.equals(fancy.invoke(null,screen));}catch(ReflectiveOperationException|LinkageError ignored){return false;}}
 /** Read-only FancyMenu 3.11.0 public owner hit-test contract. No guessed toolbar dimensions or foreign mutation. */
 public static java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> foreignAreas(Screen screen){
  resolve();geometryUnknown=false;
  if(!overlayResolved&&FabricLoader.getInstance().isModLoaded("fancymenu"))try{overlayResolved=true;
   if(!FabricLoader.getInstance().getModContainer("fancymenu").orElseThrow().getMetadata().getVersion().getFriendlyString().equals("3.11.0"))return java.util.List.of();
   var type=Class.forName("de.keksuccino.fancymenu.customization.overlay.CustomizationOverlay");overlayVisible=type.getMethod("isOverlayVisible",Screen.class);overlayBar=type.getMethod("getCurrentMenuBarInstance");var bar=Class.forName("de.keksuccino.fancymenu.util.rendering.ui.menubar.v2.MenuBar");barExpanded=bar.getMethod("isExpanded");barScale=bar.getMethod("getRenderScale");barOver=bar.getMethod("isMouseOver",double.class,double.class);
  }catch(ReflectiveOperationException|LinkageError ignored){return java.util.List.of();}
  try{
   if(overlayVisible==null||screen==null||!Boolean.TRUE.equals(overlayVisible.invoke(null,screen)))return java.util.List.of();
   Object bar=overlayBar.invoke(null);if(bar==null)return java.util.List.of();
   // Collapsed MenuBar.isMouseOver returns cached hover rather than coordinate geometry. Do not infer bounds from it.
   if(!Boolean.TRUE.equals(barExpanded.invoke(bar))){geometryUnknown=true;return java.util.List.of();}
   float scale=((Number)barScale.invoke(null)).floatValue();
   if(bar==lastBar.get()&&screen==lastScreen.get()&&screen.width==lastWidth&&screen.height==lastHeight&&scale==lastScale)return lastAreas;
   boundsMeasurements++;lastBar=new java.lang.ref.WeakReference<>(bar);lastScreen=new java.lang.ref.WeakReference<>(screen);lastWidth=screen.width;lastHeight=screen.height;lastScale=scale;
   double x=screen.width*.5;
   if(!Boolean.TRUE.equals(barOver.invoke(bar,x,.5))||Boolean.TRUE.equals(barOver.invoke(bar,x,screen.height-.5))){geometryUnknown=true;lastBar=new java.lang.ref.WeakReference<>(null);return java.util.List.of();}
   int low=0,high=screen.height;while(low+1<high){int mid=(low+high)/2;if(Boolean.TRUE.equals(barOver.invoke(bar,x,mid+.5)))low=mid;else high=mid;}
   int height=low+1;
   if(!Boolean.TRUE.equals(barOver.invoke(bar,.5,height-.5))||!Boolean.TRUE.equals(barOver.invoke(bar,screen.width-.5,height-.5))){geometryUnknown=true;lastBar=new java.lang.ref.WeakReference<>(null);return java.util.List.of();}
   lastAreas=java.util.List.of(new dev.hudinfo.inventory.preview.PreviewLayout.Rect(0,0,screen.width,height));return lastAreas;
  }catch(ReflectiveOperationException|LinkageError ignored){geometryUnknown=true;return java.util.List.of();}
 }
 public static boolean foreignUnknown(Screen screen){foreignAreas(screen);return geometryUnknown;}
 private MenuOwners(){}
}
