package dev.hudinfo.notification;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.inventory.container.ContainerScreenAdapter;
import dev.hudinfo.inventory.creative.CreativeNativeAdapter;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.menu.MenuOwners;
import dev.hudinfo.mixin.InventoryScreenAccess;
import dev.hudinfo.notification.NativeNotifications.Box;
import dev.hudinfo.recipe.RecipeViewer;
import dev.hudinfo.menu.MenuOptions;
import dev.hudinfo.mixin.ToastNativeAccess;
import dev.hudinfo.theme.NativeTypography;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Only read resolved geometry. Toast placement must not change a menu, its slots or the active gesture. */
record InventoryToastSpace(List<Rect> areas) {
    static InventoryToastSpace read(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> menu)) return null;
        var adapter = ContainerScreenAdapter.get(menu);
        var inventory = HudInfoClient.instance().inventoryInfo().adapter();
        var creative = CreativeNativeAdapter.get(menu);
        var areas = new ArrayList<Rect>();
        boolean projected = false;
        if (adapter != null) {
            var surface = adapter.compositionBounds();
            if (surface != null) areas.add(surface);
            if (surface == null || adapter.nativeWidgets() != null) areas.addAll(adapter.informationObstacles());
            projected = surface != null && adapter.presentation().active();
        } else if (inventory != null && inventory.isScreen(menu)) {
            areas.addAll(inventory.reservedAreas());
            projected = inventory.presentation().active();
        } else if (creative != null && creative.active()) {
            areas.add(creative.plan().bounds());
            for (var pane : creative.plan().panes().values()) areas.add(pane.bounds());
            projected = true;
        }
        // Unsupported menus still own their native surface. Read its dimensions only,
        // without acquiring a presentation or interpreting their protocol.
        if (!projected) {
            var nativeMenu = (InventoryScreenAccess) menu;
            areas.add(new Rect(nativeMenu.hudinfo$left(),nativeMenu.hudinfo$top(),
                    nativeMenu.hudinfo$width(),nativeMenu.hudinfo$height()));
        }
        var preview = HudInfoClient.instance().inventoryInfo().preview();
if (preview.frame() != null) areas.add(preview.frame().bounds());
else if (preview.card() != null) areas.add(preview.card().bounds());
var book = dev.hudinfo.inventory.recipe.RecipeBookAdapter.get(menu);
        if (book != null) {
            if (book.active()) areas.add(book.plan().reserve());
            else {
                var original = book.originalSurface();
                if (original != null && original.bounds() != null && !areas.contains(original.bounds())) areas.add(original.bounds());
            }
        }
        var chat = dev.hudinfo.chat.ChatPresentation.reservedBounds();
        if (chat != null) {
            int x = (int)Math.floor(chat.x()), y = (int)Math.floor(chat.y());
            areas.add(new Rect(x,y,(int)Math.ceil(chat.x()+chat.width())-x,
                    (int)Math.ceil(chat.y()+chat.height())-y));
        }
        areas.addAll(RecipeViewer.reservedAreas());
        areas.addAll(MenuOwners.foreignAreas(menu));
        for (var child : menu.children()) {
            if (!(child instanceof AbstractWidget w) || !w.visible || w.getWidth()<=0 || w.getHeight()<=0) continue;
            if (w.getWidth()>=menu.width && w.getHeight()>=menu.height) continue;
            areas.add(new Rect(w.getX(),w.getY(),w.getWidth(),w.getHeight()));
        }
        return new InventoryToastSpace(List.copyOf(areas));
    }

    /** Use the completed play HUD as read-only obstacles; never feed toast positions back. */
    static InventoryToastSpace gameplay(dev.hudinfo.hud.HudLayoutPlan plan) {
        var areas = new ArrayList<Rect>();
        for (var b : plan.nativeRegions()) reserve(areas, b);
        for (var id : plan.visible()) reserve(areas, plan.bounds(id));
        return new InventoryToastSpace(areas);
    }

    private static void reserve(List<Rect> areas, dev.hudinfo.hud.HudGeometry.Bounds b) {
        if (b == null || b.width() <= 0 || b.height() <= 0) return;
        int x = (int)Math.floor(b.x()), y = (int)Math.floor(b.y());
        areas.add(new Rect(x, y, (int)Math.ceil(b.x() + b.width()) - x,
            (int)Math.ceil(b.y() + b.height()) - y));
    }

    // Only for a supported, otherwise occluded stack. Reflow text at a whole
    // number of physical pixels per font pixel; keep native timing and icons.
    private record Heading(int slot, Component title, Component detail, int icons) {}
    private record Notice(int slot, int y, int height, List<FormattedCharSequence> lines) {}
    record Column(Box bounds, float scale, int width, int pad, int line, List<Notice> notices) {
        void draw(ToastNativeAccess.Instance instance, Toast toast, GuiGraphicsExtractor g,
                  Font font, int guiWidth, MenuOptions options) {
            for (var item : notices) {
                if (item.slot() != instance.hudinfo$slot()) continue;
                g.pose().pushMatrix();
                try {
                    g.pose().translate((float)(bounds.x() - toast.xPos(guiWidth, instance.hudinfo$portion())),
                        (float)(bounds.y() - toast.yPos(item.slot()))).scale(scale);
                    g.pose().translate(0, item.y());
                    NativeNotifications.panel(g, options, width, item.height());
                    if (toast instanceof RecipeToast) {
                        var recipes = (ToastNativeAccess.Recipe) toast;
                        var entries = recipes.hudinfo$entries();
                        if (!entries.isEmpty()) {
                            var entry = (ToastNativeAccess.Entry) entries.get(Math.floorMod(recipes.hudinfo$index(), entries.size()));
                            g.fakeItem(entry.hudinfo$category(), pad, pad);
                            g.fakeItem(entry.hudinfo$item(), pad, pad + 18);
                        }
                    } else {
                        g.fakeItem(((ToastNativeAccess.Advancement)toast).hudinfo$item(), pad, pad);
                    }
                    int y = pad;
                    for (var text : item.lines()) {
                        g.text(font, text, pad+20, y, dev.hudinfo.theme.ThemeStyle.argb(options.text("text"),options.opacity), options.flag("textShadow"));
                        y += line;
                    }
                } finally {
                    g.pose().popMatrix();
                }
                return;
            }
        }
    }

    Column wrap(List<?> toasts, int width, int height, int top, int guiScale, Font font, MenuOptions options) {
        if (guiScale < 2 || toasts.isEmpty()) return null;
        var titles = new ArrayList<Heading>();
        for (var raw : toasts) {
            var instance = (ToastNativeAccess.Instance)raw;
            var toast = instance.hudinfo$toast();
            if (toast.getClass() == RecipeToast.class) {
                titles.add(new Heading(instance.hudinfo$slot(), Component.translatable("recipe.toast.title"),
                    Component.translatable("recipe.toast.description"), 34));
            } else if (toast.getClass() == AdvancementToast.class) {
                var display = ((ToastNativeAccess.Advancement)toast).hudinfo$advancement().value().display();
                if (display.isEmpty()) return null;
                titles.add(new Heading(instance.hudinfo$slot(), display.get().type().getDisplayName(),
                    display.get().title(), 16));
            } else return null;
        }
        titles.sort(java.util.Comparator.comparingInt(Heading::slot));
        int pad = Math.clamp((int)options.number("padding"), 4, 6);
        int line = NativeTypography.lineHeight(font)+1;
        int gap = Math.clamp((int)options.number("gap"), 2, 5);
        int maxPixels = Math.clamp((int)Math.floor(guiScale * options.placement.scale * options.number("textScale")), 1, 3);
        for (int pixels=maxPixels; pixels>=1; pixels--) {
            float scale = (float)pixels/guiScale;
            for (int w=144; w>=92; w-=4) {
                // Discard impossible columns before doing any text measurement.
                if (place(new Box(width-w*scale-4,top,w*scale,26*scale*titles.size()), width,height,top,1)==null) continue;
                int y = 0;
                var boxes = new ArrayList<Notice>();
                int room = w - pad*2 - 20;
                boolean valid = true;
                for (var heading : titles) {
                    var text = new ArrayList<FormattedCharSequence>();
                    text.addAll(font.split(heading.title(),room));
                    text.addAll(font.split(heading.detail(),room));
                    if (text.isEmpty() || text.stream().anyMatch(s->font.width(s)>room)) { valid=false; break; }
                    for (int i=0; i<text.size(); i++) text.set(i,NativeNotifications.previewLine(options,text.get(i)));
                    int h = 2*pad + Math.max(heading.icons(), text.size()*line);
                    boxes.add(new Notice(heading.slot(), y, h, text));
                    y += h + gap;
                }
                if (!valid) continue;
                var placed = place(new Box(width-w*scale-4,top,w*scale,(y-gap)*scale),width,height,top,1);
                if (placed!=null) return new Column(placed,scale,w,pad,line,boxes);
            }
        }
        return null;
    }

    private static boolean overlaps(Box b, Rect r) {
        return b.x()<r.x()+r.width()+3 && b.x()+b.width()>r.x()-3
            && b.y()<r.y()+r.height()+3 && b.y()+b.height()>r.y()-3;
    }

    private boolean fits(Box b, int width, int height) {
        if (!b.inside(width,height)) return false;
        for (var r : areas) if (overlaps(b,r)) return false;
        return true;
    }

    /** Check the requested anchor first, then search vertical gaps adjacent to actual panel edges. */
    Box place(Box requested,int width,int height,int top,double minFactor) {
        if (requested.y()>=top && fits(requested,width,height)) return requested;
        for (int percent=100; percent>=Math.ceil(minFactor*100); percent-=5) {
            double w=requested.width()*percent/100, h=requested.height()*percent/100;
            var result=column(width-w-4,w,h,width,height,top);
            if (result!=null) return result;
            result=column(4,w,h,width,height,top);
            if (result!=null) return result;
            for (var r : areas) {
                result=column(r.x()+r.width()+3,w,h,width,height,top);
                if (result!=null) return result;
                result=column(r.x()-w-3,w,h,width,height,top);
                if (result!=null) return result;
            }
        }
        return null;
    }

    private Box column(double x,double w,double h,int width,int height,int top) {
        if (x<4 || x+w>width-4) return null;
        double y=top;
        while (y+h<=height-28) {
            var candidate=new Box(x,y,w,h);
            double next=y;
            for (var r : areas) {
                if (overlaps(candidate,r)) next=Math.max(next,r.y()+r.height()+3);
            }
            if (next==y) return candidate;
            y=next;
        }
        return null;
    }
}
