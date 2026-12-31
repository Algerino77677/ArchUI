package dev.hudinfo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hudinfo.inventory.recipe.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

/** Keep actual root coordinates, including duplicate native child dispatch and keyboard priority. */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookScreenMixin implements RecipeBookScreenAccess {
    @Shadow @Final private RecipeBookComponent<?> recipeBookComponent;
    @Shadow private boolean widthTooNarrow;
    @Unique private boolean hudinfo$cancelBookRelease;
    public RecipeBookComponent<?> hudinfo$book(){return recipeBookComponent;}
    public boolean hudinfo$bookNarrow(){return widthTooNarrow;}
    public void hudinfo$bookCancelRelease(boolean value){hudinfo$cancelBookRelease=value;}
    public boolean hudinfo$bookConsumeRelease(){boolean value=hudinfo$cancelBookRelease;hudinfo$cancelBookRelease=false;return value;}
    @WrapMethod(method="mouseClicked")
    private boolean click(MouseButtonEvent e,boolean twice,Operation<Boolean> original){hudinfo$cancelBookRelease=false;var a=RecipeBookAdapter.get(this);if(a==null)return original.call(e,twice);a.newPress();a.beginDispatch();try{return original.call(e,twice);}finally{a.endDispatch();}}
    @WrapMethod(method="mouseDragged")
    private boolean drag(MouseButtonEvent e,double dx,double dy,Operation<Boolean> original){var a=RecipeBookAdapter.get(this);if(a==null)return original.call(e,dx,dy);a.beginDispatch();try{return original.call(e,dx,dy);}finally{a.endDispatch();}}
    @WrapOperation(method="keyPressed",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"))
    private boolean key(RecipeBookComponent<?> book,KeyEvent e,Operation<Boolean> original){var a=RecipeBookAdapter.get(this);if(a==null||!a.active())return original.call(book,e);var o=Minecraft.getInstance().options;if(o.keyDebugModifier.matches(e)||o.keyDebugModifier.isDown()&&o.keyDebugReloadResourcePacks.matches(e)){((RecipeBookAccess)book).hudinfo$bookIgnoreText(true);return false;}return !a.ownSearchFocused()&&original.call(book,e);}
    // The superclass dispatches again to the focused child. Debug shortcuts must
    // leave the whole screen before that second native dispatch can consume T.
    @WrapMethod(method="keyPressed")
    private boolean debug(KeyEvent e,Operation<Boolean> original){var a=RecipeBookAdapter.get(this);var o=Minecraft.getInstance().options;if(a!=null&&a.active()&&(o.keyDebugModifier.matches(e)||o.keyDebugModifier.isDown()&&o.keyDebugReloadResourcePacks.matches(e))){((RecipeBookAccess)recipeBookComponent).hudinfo$bookIgnoreText(true);return false;}return original.call(e);}
    @WrapOperation(method="charTyped",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;charTyped(Lnet/minecraft/client/input/CharacterEvent;)Z"))
    private boolean character(RecipeBookComponent<?> book,CharacterEvent e,Operation<Boolean> original){var a=RecipeBookAdapter.get(this);if(a==null||!a.active())return original.call(book,e);if(Minecraft.getInstance().options.keyDebugModifier.isDown())return true;return !a.ownSearchFocused()&&original.call(book,e);}
}
