package dev.hudinfo.platform;

import net.minecraft.client.gui.screens.recipebook.*;

public interface RecipeOverlay {
    RecipeBookComponent<?> hudinfo$parent();
    default OverlayRecipeComponent hudinfo$overlay() {
        return ((dev.hudinfo.inventory.recipe.RecipeBookAccess)hudinfo$parent()).hudinfo$currentOverlay();
    }
}
