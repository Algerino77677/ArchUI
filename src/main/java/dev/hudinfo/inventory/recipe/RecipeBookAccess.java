package dev.hudinfo.inventory.recipe;
import java.util.List;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.recipebook.*;
import net.minecraft.world.inventory.RecipeBookMenu;
/** Read original geometry/state; only the original keyboard suppression flag is writable. */
public interface RecipeBookAccess {
    int hudinfo$bookX();int hudinfo$bookY();boolean hudinfo$narrow();
    RecipeBookMenu hudinfo$bookMenu();EditBox hudinfo$bookSearch();CycleButton<Boolean> hudinfo$bookFilter();
    List<RecipeBookTabButton> hudinfo$bookTabs();RecipeBookPage hudinfo$bookPage();long hudinfo$bookRevision();
    void hudinfo$bookIgnoreText(boolean value);
}
