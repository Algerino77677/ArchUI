package dev.hudinfo.mixin;
import java.util.List;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.recipebook.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(RecipeBookPage.class)
public interface RecipeBookPageAccess {
    @Accessor("buttons") List<RecipeButton> hudinfo$recipes();
    @Accessor("overlay") OverlayRecipeComponent hudinfo$overlay();
    @Accessor("currentPage") int hudinfo$pageIndex();
    @Accessor("totalPages") int hudinfo$pageCount();
    @Accessor("forwardButton") ImageButton hudinfo$forward();
    @Accessor("backButton") ImageButton hudinfo$back();
}
