package dev.hudinfo.mixin;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(OverlayRecipeComponent.class)
public interface RecipeBookOverlayAccess {
    @Accessor("x") int hudinfo$overlayX();@Accessor("y") int hudinfo$overlayY();
    @Accessor("recipeButtons") List<? extends AbstractWidget> hudinfo$overlayButtons();
}
