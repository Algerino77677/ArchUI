package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hudinfo.inventory.recipe.*;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.recipebook.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the original book extraction/input domain. Ghost extraction deliberately stays outside. */
@Mixin(RecipeBookComponent.class)
public abstract class RecipeBookComponentMixin implements RecipeBookAccess {
    @Shadow private int getXOrigin(){throw new AssertionError();}
    @Shadow private int getYOrigin(){throw new AssertionError();}
    @Shadow private boolean widthTooNarrow;
    @Shadow @Final protected RecipeBookMenu menu;
    @Shadow private EditBox searchBox;
    @Shadow protected CycleButton<Boolean> filterButton;
    @Shadow @Final private List<RecipeBookTabButton> tabButtons;
    @Shadow @Final private RecipeBookPage recipeBookPage;
    @Shadow private boolean ignoreTextInput;
    @Unique private long hudinfo$revision;
    public int hudinfo$bookX(){return getXOrigin();}public int hudinfo$bookY(){return getYOrigin();}
    public boolean hudinfo$narrow(){return widthTooNarrow;}public RecipeBookMenu hudinfo$bookMenu(){return menu;}
    public EditBox hudinfo$bookSearch(){return searchBox;}public CycleButton<Boolean> hudinfo$bookFilter(){return filterButton;}
    public List<RecipeBookTabButton> hudinfo$bookTabs(){return tabButtons;}public RecipeBookPage hudinfo$bookPage(){return recipeBookPage;}
    public long hudinfo$bookRevision(){return hudinfo$revision;}public void hudinfo$bookIgnoreText(boolean value){ignoreTextInput=value;}
    @Inject(method={"initVisuals","updateCollections","replaceSelected","recipesUpdated","fillGhostRecipe(Lnet/minecraft/world/item/crafting/display/RecipeDisplay;)V"},at=@At("RETURN"))
    private void changed(CallbackInfo ci){hudinfo$revision++;}
    @WrapMethod(method="extractRenderState")
    private void render(GuiGraphicsExtractor g,int x,int y,float delta,Operation<Void> original){var a=RecipeBookAdapter.component(this);if(a==null||!a.active()){original.call(g,x,y,delta);return;}a.beginRender(x,y,false);g.pose().pushMatrix();try{a.transform(g);original.call(g,a.nativeX(a.mouseX()),a.nativeY(a.mouseY()),delta);}finally{g.pose().popMatrix();a.endRender();}}
    @WrapMethod(method="extractTooltip")
    private void tooltip(GuiGraphicsExtractor g,int x,int y,Slot slot,Operation<Void> original){var a=RecipeBookAdapter.component(this);if(a==null||!a.active()){original.call(g,x,y,slot);return;}a.beginRender(x,y,true);try{original.call(g,a.mouseX(),a.mouseY(),slot);}finally{a.endRender();}}
    @WrapOperation(method="extractTooltip",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/recipebook/RecipeBookPage;extractTooltip(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    // Page hover is already resolved by native extraction. Its tooltip method
    // only anchors that hovered recipe; these coordinates remain root-space.
    private void pageTooltip(RecipeBookPage page,GuiGraphicsExtractor g,int x,int y,Operation<Void> original){var a=RecipeBookAdapter.component(this);if(a!=null&&a.tooltip())original.call(page,g,a.mouseX(),a.mouseY());else original.call(page,g,x,y);}
    @WrapOperation(method="extractRenderState",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
    private void bookMaterial(GuiGraphicsExtractor g,com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline,net.minecraft.resources.Identifier texture,int x,int y,float u,float v,int w,int h,int tw,int th,Operation<Void> original){var adapter=RecipeBookAdapter.component(this);var survival=dev.hudinfo.inventory.studio.SurvivalPresentation.get(net.minecraft.client.Minecraft.getInstance().gui.screen());if(texture.toString().equals("minecraft:textures/gui/recipe_book.png")&&((adapter!=null&&adapter.active())||(survival!=null&&survival.active()))){var app=dev.hudinfo.HudInfoClient.instance();var st=survival!=null&&survival.active()?app.inventoryInfo().style(dev.hudinfo.inventory.studio.InventoryPart.GRID):app.inventoryInfo().container().presentationStyle();dev.hudinfo.theme.NativeSurface.panel(g,x,y,w,h,dev.hudinfo.theme.ThemeStyle.argb(st.background,st.backgroundOpacity),dev.hudinfo.theme.ThemeStyle.argb(st.border,.8),dev.hudinfo.theme.ThemeStyle.argb(st.accent,1),true);return;}original.call(g,pipeline,texture,x,y,u,v,w,h,tw,th);}
    @WrapMethod(method="mouseClicked")
    private boolean click(MouseButtonEvent e,boolean twice,Operation<Boolean> original){var a=RecipeBookAdapter.component(this);return a==null?original.call(e,twice):a.click(e,twice,(p,d)->original.call(p,d));}
    @WrapMethod(method="mouseDragged")
    private boolean drag(MouseButtonEvent e,double dx,double dy,Operation<Boolean> original){var a=RecipeBookAdapter.component(this);return a==null?original.call(e,dx,dy):a.drag(e,dx,dy,(p,x,y)->original.call(p,x,y));}
    @WrapMethod(method="hasClickedOutside")
    private boolean outside(double x,double y,int left,int top,int w,int h,Operation<Boolean> original){var a=RecipeBookAdapter.component(this);return a!=null&&a.active()?!a.contains(x,y):original.call(x,y,left,top,w,h);}
}

