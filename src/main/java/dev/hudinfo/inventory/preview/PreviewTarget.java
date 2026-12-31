package dev.hudinfo.inventory.preview;

/** Value address, ready for later pinning. It grants no permission to edit a container. */
public record PreviewTarget(Source source,int menuId,int menuSlotId,PreviewLayout.Rect anchor) {
    public enum Source { NATIVE_SLOT, INVENTORY_GRID, TOOLTIP, CREATIVE_CATALOG }
}
