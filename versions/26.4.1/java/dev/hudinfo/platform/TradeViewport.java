package dev.hudinfo.platform;

public interface TradeViewport {
    net.minecraft.client.gui.components.ScrollableLayout hudinfo$trades();
    default java.util.List<net.minecraft.client.gui.components.AbstractWidget> hudinfo$rows() {
        var pane = hudinfo$trades();
        var result = new java.util.ArrayList<net.minecraft.client.gui.components.AbstractWidget>();
        if (pane != null) pane.visitWidgets(widget -> {
            if (widget instanceof net.minecraft.client.gui.components.events.ContainerEventHandler parent)
                for (var child : parent.children())
                    if (child instanceof net.minecraft.client.gui.components.AbstractWidget row
                        && child.getClass().getName().equals("net.minecraft.client.gui.screens.inventory.MerchantScreen$TradeOfferButton"))
                        result.add(row);
        });
        result.sort(java.util.Comparator.comparingInt(net.minecraft.client.gui.components.AbstractWidget::getY));
        return result;
    }
    default void hudinfo$merchantScroll(int index) {
        var pane = hudinfo$trades();
        var rows = hudinfo$rows();
        if (pane != null && index >= 0 && index < rows.size())
            pane.setScrollAmount(pane.getScrollAmount() + rows.get(index).getY() - pane.getY());
    }
}
