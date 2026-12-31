package dev.hudinfo.inventory.recipe;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
public interface RecipeBookScreenAccess {
    RecipeBookComponent<?> hudinfo$book();boolean hudinfo$bookNarrow();
    void hudinfo$bookCancelRelease(boolean value);boolean hudinfo$bookConsumeRelease();
}
