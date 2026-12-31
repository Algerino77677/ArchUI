package dev.hudinfo.platform;

import net.minecraft.client.gui.components.AbstractWidget;

public interface OverlayPosition {
    default int hudinfo$overlayX(){return ((AbstractWidget)this).getX();}
    default int hudinfo$overlayY(){return ((AbstractWidget)this).getY();}
}
