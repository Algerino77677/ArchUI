package dev.hudinfo.menu;
import java.util.Set;import net.minecraft.client.gui.components.AbstractWidget;
public interface ListScreenAccess {Set<AbstractWidget> hudinfo$listOrigins();ListScreens.State hudinfo$listScreen();void hudinfo$listScreen(ListScreens.State value);}
