package dev.hudinfo.recipe;
import java.lang.ref.WeakReference;import java.util.List;import mezz.jei.api.*;import mezz.jei.api.runtime.*;import mezz.jei.api.recipe.RecipeIngredientRole;import mezz.jei.api.constants.VanillaTypes;import net.minecraft.resources.Identifier;import net.minecraft.world.item.ItemStack;
/** Loaded only by JEI's documented jei_mod_plugin Fabric entrypoint. API classes are compile-only. */
@JeiPlugin
public final class JeiRecipePlugin implements IModPlugin{
 private java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> previousAreas=java.util.List.of();
 private java.util.List<net.minecraft.client.renderer.Rect2i> extraAreas=java.util.List.of();
 /** Optional JEI API only: report actual owned GUI geometry, never replace JEI input or recipes. */
 @SuppressWarnings({"rawtypes","unchecked"})
 public void registerGuiHandlers(mezz.jei.api.registration.IGuiHandlerRegistration registration){
  registration.addGenericGuiContainerHandler((Class)net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class,
   new mezz.jei.api.gui.handlers.IGuiContainerHandler<net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>>(){
    public java.util.List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen){
     var app=dev.hudinfo.HudInfoClient.instance();if(app==null)return java.util.List.of();
     java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> areas=java.util.List.of();
     var container=dev.hudinfo.inventory.container.ContainerScreenAdapter.get(screen);
     if(container!=null)areas=container.informationObstacles();
     else {var inventory=app.inventoryInfo().adapter();if(inventory!=null&&inventory.isScreen(screen))areas=inventory.reservedAreas();}
     if(!areas.equals(previousAreas)){previousAreas=java.util.List.copyOf(areas);extraAreas=areas.stream().filter(r->r.width()>0&&r.height()>0).map(r->new net.minecraft.client.renderer.Rect2i(r.x(),r.y(),r.width(),r.height())).toList();}
     return extraAreas;
    }
   });
 }
 private WeakReference<IJeiRuntime> runtime=new WeakReference<>(null);
 public Identifier getPluginUid(){return Identifier.fromNamespaceAndPath("hudinfo","recipes");}
 public void onRuntimeAvailable(IJeiRuntime r){runtime=new WeakReference<>(r);publish();}public void onRuntimeRefreshed(){publish();}public void onRuntimeUnavailable(){runtime.clear();previousAreas=java.util.List.of();extraAreas=java.util.List.of();RecipeViewer.unavailable();}
 private java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> overlayAreas=java.util.List.of();

 /** JEI overlays can hide their grid while detached utility buttons still own input. */
 private java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> overlayAreas(){
  var r=runtime.get();if(r==null)return java.util.List.of();var gui=r.getGuiRuntime();
  var a=gui.getIngredientListOverlay();var b=gui.getBookmarkOverlay();
  var areas=new java.util.ArrayList<dev.hudinfo.inventory.preview.PreviewLayout.Rect>();
  if(a.isListDisplayed())addArea(areas,a.getBounds());
  if(b.isListDisplayed())addArea(areas,b.getBounds());
  gui.getConfigButton().filter(mezz.jei.api.gui.buttons.ButtonSnapshot::visible).ifPresent(v->addArea(areas,v.bounds()));
  var bookmark=gui.getBookmarkToggleButton();bookmark.filter(mezz.jei.api.gui.buttons.ButtonSnapshot::visible).ifPresent(v->addArea(areas,v.bounds()));
  detachedHistory(areas,b,bookmark);
  if(!areas.equals(overlayAreas))overlayAreas=java.util.List.copyOf(areas);
  return overlayAreas;
 }
 private static void addArea(java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> areas,net.minecraft.client.gui.navigation.ScreenRectangle r){
  if(r.width()>0&&r.height()>0)areas.add(new dev.hudinfo.inventory.preview.PreviewLayout.Rect(r.left(),r.top(),r.width(),r.height()));
 }
 /** JEI 31 exposes no history snapshot API. Read only its concrete geometry; never invoke input or change state.
  * An incompatible implementation reserves the measured utility row rather than guessing a button position. */
 private static java.lang.reflect.Field historyButton,historyOverlay;
 private static Class<?> historyOwner;
 private static boolean historyReadable;
 private static void detachedHistory(java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> areas,IBookmarkOverlay overlay,java.util.Optional<mezz.jei.api.gui.buttons.ButtonSnapshot> bookmark){
  if(bookmark.isEmpty()||!bookmark.get().visible())return;
  try{
   var type=overlay.getClass();
   if(type!=historyOwner){historyOwner=type;historyReadable=false;
    if(!type.getName().equals("mezz.jei.gui.overlay.bookmarks.BookmarkOverlay"))throw new ReflectiveOperationException("Unknown JEI bookmark implementation");
    historyButton=type.getDeclaredField("historyButton");historyOverlay=type.getDeclaredField("lookupHistoryOverlay");
    historyReadable=historyButton.trySetAccessible()&&historyOverlay.trySetAccessible();
   }
   if(!historyReadable)throw new ReflectiveOperationException("JEI history geometry unavailable");
   Object button=historyButton.get(overlay);
   var snapshot=(mezz.jei.api.gui.buttons.ButtonSnapshot)button.getClass().getMethod("getSnapshot",boolean.class).invoke(button,true);
   if(snapshot.visible())addArea(areas,snapshot.bounds());
   Object history=historyOverlay.get(overlay);
   if(Boolean.TRUE.equals(history.getClass().getMethod("isListDisplayed").invoke(history))){
    Object rect=history.getClass().getMethod("getArea").invoke(history);
    addArea(areas,(net.minecraft.client.gui.navigation.ScreenRectangle)rect.getClass().getMethod("toScreenRectangle").invoke(rect));
   }
  }catch(ReflectiveOperationException|RuntimeException ex){
   var bounds=bookmark.get().bounds();var screen=net.minecraft.client.Minecraft.getInstance().gui.screen();
   if(screen!=null&&bounds.height()>0)areas.add(new dev.hudinfo.inventory.preview.PreviewLayout.Rect(0,bounds.top(),screen.width,bounds.height()));
  }
 }
 private void publish(){RecipeViewer.offer(new RecipeViewer.Adapter(){public boolean ready(){var r=runtime.get();return r!=null&&r.getGuiRuntime()!=null;}public java.util.List<dev.hudinfo.inventory.preview.PreviewLayout.Rect> reservedAreas(){return overlayAreas();}public boolean reserved(int x,int y){for(var a:overlayAreas())if(x>=a.x()&&x<a.x()+a.width()&&y>=a.y()&&y<a.y()+a.height())return true;return false;}public boolean isOpen(){var r=runtime.get();return r!=null&&r.getGuiRuntime().getRecipesGui().isOpen();}public boolean open(ItemStack stack,RecipeViewer.Action action){var r=runtime.get();if(r==null)return false;var ingredient=r.getIngredientManager().createTypedIngredient(VanillaTypes.ITEM_STACK,stack,false);if(ingredient.isEmpty())return false;var focus=r.getJeiHelpers().getFocusFactory().createFocus(action==RecipeViewer.Action.RECIPES?RecipeIngredientRole.OUTPUT:RecipeIngredientRole.INPUT,ingredient.get());r.getGuiRuntime().getRecipesGui().show(List.of(focus));return r.getGuiRuntime().getRecipesGui().isOpen();}});}
}
