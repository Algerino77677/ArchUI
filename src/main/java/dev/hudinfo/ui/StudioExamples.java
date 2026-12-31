package dev.hudinfo.ui;

import dev.hudinfo.hud.HudGeometry.Bounds;
import dev.hudinfo.hud.HudLayoutPlan;
import dev.hudinfo.menu.MenuOptions;
import dev.hudinfo.studio.PanelPolicy;
import dev.hudinfo.vanilla.VanillaPart;
import java.util.*;

/** A view of mutually exclusive Demo samples. All positions stay in the source plan
 * so group movement and placement still use the original, complete composition. */
final class StudioExamples {
    private static final Set<String> SCREENS = Set.of("item_tooltip", "inventory_guard", "nearby_access",
        "recipe_integration", "external_providers", "notifications", "chat");
    private static final class Page {
        final List<Bounds> boxes = new ArrayList<>();
        final EnumSet<VanillaPart> parts = EnumSet.noneOf(VanillaPart.class);
        final Set<String> ids = new LinkedHashSet<>();
        HudLayoutPlan view;
        boolean fits(List<Bounds> group) {
            for (var box : boxes) for (var other : group)
                if (PanelPolicy.overlaps(box, other)) return false;
            return true;
        }
        void finish(HudLayoutPlan source) {
            var diagnostics = new HashMap<>(source.diagnostics());
            diagnostics.keySet().retainAll(ids);
            view = new HudLayoutPlan(source.order().stream().filter(e -> ids.contains(e.id())).toList(),
                source.positions(), source.nativeRegions(), ids, diagnostics);
        }
    }
    private final List<Page> pages = new ArrayList<>();
    private final Map<VanillaPart, Bounds> original = new EnumMap<>(VanillaPart.class);
    private HudLayoutPlan source;
    private int page;
    private String selection;
    private VanillaPart part;
    private boolean follow = true;

    int index() { return page; }
    int count() { return pages.size(); }
    void followSelection() { follow = true; }
    void turn(int delta) {
        if (pages.size() < 2) return;
        page = Math.floorMod(page + delta, pages.size());
        follow = false;
    }

    static VanillaPart owner(VanillaPart p) {
        if (p.tabChild()) return VanillaPart.PLAYER_LIST;
        return p == VanillaPart.TITLE || p == VanillaPart.SUBTITLE ? VanillaPart.TITLES : p;
    }

    private Page place(List<Bounds> boxes, int first) {
        for (int i = first; i < pages.size(); i++) {
            var candidate = pages.get(i);
            if (candidate.fits(boxes)) return candidate;
        }
        var next = new Page();
        pages.add(next);
        return next;
    }

    private void rebuild() {
        pages.clear();
        // Keep ordinary gameplay samples together first. Title lines and Tab cells
        // share a painter with their parent and must remain on the same page.
        for (int pass = 0; pass < 2; pass++) {
            for (var p : original.keySet()) {
                if (owner(p) != p || p.panel() != (pass == 1)) continue;
                var members = EnumSet.noneOf(VanillaPart.class);
                var boxes = new ArrayList<Bounds>();
                for (var child : original.keySet()) if (owner(child) == p) {
                    members.add(child);
                    boxes.add(original.get(child));
                }
                var dest = place(boxes, pass);
                dest.parts.addAll(members);
                dest.boxes.addAll(boxes);
            }
            for (var element : source.order()) {
                String id = element.id();
                if (!source.visible().contains(id) || source.bounds(id) == null) continue;
                if ((MenuOptions.isMenu(id) || SCREENS.contains(id)) != (pass == 1)) continue;
                var box = source.bounds(id);
                var dest = place(List.of(box), pass);
                dest.ids.add(id);
                dest.boxes.add(box);
            }
        }
        for (var p : pages) p.finish(source);
    }

    HudLayoutPlan project(HudLayoutPlan next, Map<VanillaPart,Bounds> nativeBounds,
                          String selected, VanillaPart picked) {
        boolean changed = next != source || !original.equals(nativeBounds);
        if (changed) {
            source = next;
            original.clear();
            original.putAll(nativeBounds);
            rebuild();
        }
        if (pages.isEmpty()) return next;
        if (changed || follow || !Objects.equals(selection, selected) || part != picked) {
            page = 0;
            selection = selected;
            part = picked;
            follow = false;
            for (int i = 0; i < pages.size(); i++) {
                var candidate = pages.get(i);
                if (selected != null && candidate.ids.contains(selected) ||
                    picked != null && candidate.parts.contains(picked)) {
                    page = i;
                    break;
                }
            }
        }
        var current = pages.get(page);
        nativeBounds.keySet().retainAll(current.parts);
        return current.view;
    }
}
