package dev.hudinfo.inventory.creative;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.inventory.*;

/** Only the audited Creative screen implements this bridge. */
public interface CreativeBridge {
    long hudinfo$catalogRevision();
    float hudinfo$scroll();
    EditBox hudinfo$search();
    void hudinfo$debugPassthrough(boolean enabled);
    void hudinfo$creativeClick(Slot slot,int button,ContainerInput action);
    void hudinfo$cancelWidgets();
    void hudinfo$cancelledRelease(boolean value);
    dev.hudinfo.inventory.preview.PreviewLayout.Rect hudinfo$tabBounds(net.minecraft.world.item.CreativeModeTab tab);
    boolean hudinfo$tabAt(double x,double y);
}
