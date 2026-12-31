package dev.hudinfo.ui;

import dev.hudinfo.config.NativeSlotOptions.Part;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.SurvivalPresentationLayout;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Projection used only by the editor. Source rectangles and slot IDs are the runtime plan. */
public record SurvivalEditorPreview(Rect viewport, Rect canvas, double scale,
        Map<Integer, Rect> slots, Map<Group, Rect> groups) {
    public enum Group { ARMOR, OFFHAND, CRAFTING, RESULT, MODEL, RECIPE_BUTTON, STORAGE, HOTBAR, SURFACE }

    public static SurvivalEditorPreview fit(SurvivalPresentationLayout layout, int width, int height, Rect viewport) {
        Rect bounds = layout.bounds();
        int left = Math.min(0, bounds.x() - 4);
        int top = Math.min(0, bounds.y() - 4);
        int right = Math.max(width, bounds.x() + bounds.width() + 4);
        int bottom = Math.max(height, bounds.y() + bounds.height() + 4);
        double scale = Math.min(1, Math.min((double) viewport.width() / (right - left),
            (double) viewport.height() / (bottom - top)));
        double x = viewport.x() + (viewport.width() - (right - left) * scale) / 2 - left * scale;
        double y = viewport.y() + (viewport.height() - (bottom - top) * scale) / 2 - top * scale;
        Map<Integer, Rect> slots = new LinkedHashMap<>();
        layout.nativeLayout().slots().forEach((id, box) -> slots.put(id, project(box.rect(), scale, x, y)));
        var groups = new EnumMap<Group, Rect>(Group.class);
        for (Part part : Part.values()) {
            groups.put(Group.valueOf(part.name()), project(layout.nativeLayout().groups().get(part), scale, x, y));
        }
        groups.put(Group.STORAGE, encompass(slots.get(9), slots.get(35)));
        groups.put(Group.HOTBAR, encompass(slots.get(36), slots.get(44)));
        var canvas = project(bounds, scale, x, y);
        groups.put(Group.SURFACE, canvas);
        return new SurvivalEditorPreview(viewport, canvas, scale, Map.copyOf(slots), Map.copyOf(groups));
    }

    public Group hit(double x, double y) {
        if (!viewport.contains(x, y) || !canvas.contains(x, y)) return null;
        for (Group group : Group.values()) {
            if (groups.get(group).contains(x, y)) return group;
        }
        return null;
    }

    private static Rect project(Rect r, double scale, double x, double y) {
        int left = (int) Math.round(x + r.x() * scale);
        int top = (int) Math.round(y + r.y() * scale);
        int right = (int) Math.round(x + (r.x() + r.width()) * scale);
        int bottom = (int) Math.round(y + (r.y() + r.height()) * scale);
        return new Rect(left, top, right - left, bottom - top);
    }

    private static Rect encompass(Rect first, Rect last) {
        return new Rect(first.x(), first.y(), last.x() + last.width() - first.x(),
            last.y() + last.height() - first.y());
    }
}

