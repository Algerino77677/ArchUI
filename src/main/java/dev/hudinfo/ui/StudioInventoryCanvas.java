package dev.hudinfo.ui;

import dev.hudinfo.config.HudConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** A projected view of the current inventory geometry editor inside Studio. */
final class StudioInventoryCanvas {
    private final StudioScreen studio;
    private final InventoryLayoutEditor editor;
    private final int left, top;
    private int width, height;
    final StudioScreen.NoticeSpace notices;
    private HudConfig gestureBase;
    private net.minecraft.client.input.MouseButtonInfo press;
    private boolean interruptedDrag;
    private boolean validOnPress;
    private String rejectedDrop;
    private Component dropNotice;
    private long noticeUntil;

    String rejectedDrop() { return rejectedDrop; }
    void explainDrop(String cause) {
        dropNotice = Component.translatable("hudinfo.studio.drop_cancelled", Component.translatable(cause));
        noticeUntil = System.nanoTime() + 4_500_000_000L;
    }
    private boolean panning;
    private double panX,panY,panCenterX,panCenterY;
    private final dev.hudinfo.inventory.preview.PreviewLayout.Rect fitBounds;

    StudioInventoryCanvas(StudioScreen studio, InventoryLayoutEditor editor, int left, int top,
                          int width, int height) {
        this.studio = studio;
        this.editor = editor;
        this.left = left;
        this.top = top;
        this.fitBounds = studio.inventoryFitBounds(editor);
        notices=new StudioScreen.NoticeSpace(left,top,width,height,
            (double)fitBounds.width()/Math.max(1,fitBounds.height()));
        this.width=notices.width();
        this.height=notices.height();
    }

    private int viewHeight() { return Math.max(1, height - 13); }
    private double fit() {
        int margin = viewHeight() < 100 ? 8 : 24;
        return Math.min(Math.max(1., width - margin) / fitBounds.width(),
            Math.max(1., viewHeight() - margin) / fitBounds.height());
    }
    private double scale() { return fit() * studio.inventoryMagnification(); }
    private double x() { return left + width * .5 - studio.inventoryCenterX(fitBounds) * scale(); }
    private double y() { return top + viewHeight() * .5 - studio.inventoryCenterY(fitBounds) * scale(); }

    void adjustZoom(double factor) {
        if (!dragging()) studio.setInventoryView(studio.inventoryMagnification() * factor, studio.inventoryCenterX(fitBounds), studio.inventoryCenterY(fitBounds));
    }

    void focusSelection() {
        if (dragging()) return;
        var bounds = editor.embeddedSelectionBounds();
        int margin = viewHeight() < 100 ? 4 : 10;
        double magnification = Math.max(1.01, Math.min(Math.max(1., width - margin) / bounds.width(),
            Math.max(1., viewHeight() - margin) / bounds.height()) / fit());
        studio.setInventoryView(magnification, bounds.x() + bounds.width() * .5, bounds.y() + bounds.height() * .5);
    }

    void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Freeze the view for the entire drag so the same screen point stays under the cursor.
        if(!dragging() && notices.update()){
            width=notices.width();
            height=notices.height();
        }
        graphics.fill(left, top, left + width, top + height, studio.chrome().canvas);
        graphics.enableScissor(left, top, left + width, top + viewHeight());
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate((float)x(), (float)y()).scale((float)scale());
            editor.extractRenderState(graphics, (int)localX(mouseX), (int)localY(mouseY), 0);
        } finally {
            graphics.pose().popMatrix();
            graphics.disableScissor();
        }
        var label = editor.embeddedSelection().copy()
            .append(" · ").append(Component.translatable("hudinfo.studio.inventory_layout_guide"));
        if (editor.linkedSelection()) label.append(" · ").append(Component.translatable("hudinfo.studio.linked_group"));
        boolean fallback = editor.embeddedNativeFallback();
        Component line = label;
        boolean warning = false;
        if (fallback && gestureBase != null && validOnPress) {
            line = Component.translatable(editor.blockedDropReason());
            warning = true;
        } else if (dropNotice != null && System.nanoTime() - noticeUntil < 0) {
            line = dropNotice;
            warning = true;
        } else if (fallback) {
            line = Component.translatable("hudinfo.inventory.safe_fallback").append(" · ").append(label);
            warning = true;
        }
        var font = studio.inspectorFont();
        graphics.text(font, font.plainSubstrByWidth(line.getString(), width), left, top + height - 10,
            warning ? studio.chrome().warning : 0xFFD3DBE8, false);
    }

    double inventoryFitHeight() { return fitBounds.height() * fit(); }

    double[] survivalSurfacePoint() {
        var rect = editor.survivalPreviewLayout().groups().get(SurvivalEditorPreview.Group.SURFACE);
        return new double[]{x() + (rect.x() + 2) * scale(), y() + (rect.y() + 2) * scale()};
    }

    boolean click(MouseButtonEvent event, boolean doubleClick) {
        if(event.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE&&contains(event.x(),event.y())){
            panning=true;panX=event.x();panY=event.y();panCenterX=studio.inventoryCenterX(fitBounds);panCenterY=studio.inventoryCenterY(fitBounds);return true;
        }
        if (!contains(event.x(), event.y()) || !editor.mouseClicked(local(event), doubleClick)) return false;
        if (editor.embeddedDragging()) {
            press = event.buttonInfo();
            interruptedDrag = false;
            dropNotice = null;
            rejectedDrop = null;
            validOnPress = !editor.embeddedNativeFallback();
            gestureBase = editor.embeddedDraft();
            studio.beginCanvasGesture();
        }
        return true;
    }

    boolean dragging() { return panning || gestureBase != null; }

    boolean drag(MouseButtonEvent event, double dx, double dy) {
        if(panning&&event.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE){
            studio.setInventoryView(studio.inventoryMagnification(),panCenterX-(event.x()-panX)/scale(),panCenterY-(event.y()-panY)/scale());return true;
        }
        return dragging() && editor.mouseDragged(local(event), dx / scale(), dy / scale());
    }

    // MouseHandler stops reporting drags on any button-up. Keep tracking the
    // original grab from this screen's move events until its own release.
    void moved(double px, double py) {
        if (interruptedDrag && press != null && gestureBase != null) {
            editor.mouseDragged(new MouseButtonEvent(localX(px), localY(py), press), 0, 0);
        }
    }

    boolean release(MouseButtonEvent event) {
        if(panning&&event.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE){panning=false;return true;}
        if (gestureBase == null) return false;
        if (event.button() != press.button()) {
            interruptedDrag = true;
            return false;
        }
        if (!editor.mouseReleased(local(event))) return false;
        press = null;
        interruptedDrag = false;
        // The embedded editor owns a copy. Keep the last valid Studio draft when
        // the new position is unsafe. Existing invalid layouts remain editable.
        if (validOnPress && editor.embeddedNativeFallback()) rejectedDrop = editor.blockedDropReason();
        else studio.applyInventoryCanvas(editor, gestureBase);
        gestureBase = null;
        studio.finishCanvasGesture();
        return true;
    }

    boolean scroll(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!contains(mouseX, mouseY)) return false;
        if(dragging())return false;
        adjustZoom(Math.pow(1.12,vertical));
        return true;
    }

    private boolean contains(double px, double py) {
        return px >= left && py >= top && px < left + width && py < top + viewHeight();
    }
    private double localX(double px) { return (px - x()) / scale(); }
    private double localY(double py) { return (py - y()) / scale(); }
    private MouseButtonEvent local(MouseButtonEvent event) {
        return new MouseButtonEvent(localX(event.x()), localY(event.y()), event.buttonInfo());
    }
}
