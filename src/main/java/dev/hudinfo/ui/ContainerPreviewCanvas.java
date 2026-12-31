package dev.hudinfo.ui;

import dev.hudinfo.config.ContainerPreviewOptions;
import dev.hudinfo.inventory.preview.PreviewCard;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.preview.PreviewSnapshot;
import dev.hudinfo.theme.ThemeStyle;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Read-only Studio presentation of the existing preview card, with a detached sample. */
final class ContainerPreviewCanvas {
    private final StudioScreen studio;
    private final int x, y;
    final StudioScreen.NoticeSpace notices;
    private final PreviewSnapshot sample;
    private record CardKey(PreviewSnapshot snapshot, ContainerPreviewOptions options, ThemeStyle style) {}
    private CardKey lastKey;
    private PreviewCard card;
    private dev.hudinfo.inventory.preview.KnownStorageBrowser known;private boolean knownDemo;

    ContainerPreviewCanvas(StudioScreen studio, int x, int y, int width, int height) {
        this.studio = studio;
        this.x = x;
        this.y = y;
        notices=new StudioScreen.NoticeSpace(x,y,width,height,studio.storageBrowserSelected()?1.6:188./130.);
        sample = new PreviewSnapshot(PreviewSnapshot.Kind.BUNDLE, PreviewSnapshot.Status.AVAILABLE,
            Component.translatable("hudinfo.studio.preview_sample"), -1, 64, 3, 19, .31,
            List.of(entry(0, new ItemStack(Items.APPLE, 5)), entry(1, new ItemStack(Items.OAK_PLANKS, 12)),
                entry(2, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2))), true);
    }

    private static PreviewSnapshot.Entry entry(int index, ItemStack stack) {
        return new PreviewSnapshot.Entry(index, stack, stack.getHoverName(), stack.getCount(), null);
    }

    void draw(GuiGraphicsExtractor g) {
        if(notices.update()){
            lastKey=null;
            known=null;
        }
        int width=notices.width(),height=notices.height();
        g.fill(x, y, x + width, y + height, studio.chrome().canvas);
        if(studio.storageBrowserSelected()){
            if(known==null||knownDemo!=studio.demoCanvas()){knownDemo=studio.demoCanvas();known=new dev.hudinfo.inventory.preview.KnownStorageBrowser(null,studio.draft,knownDemo);known.init(width,height);}
            known.tick();known.focus(studio.focusSelected());
            double fit=1;g.enableScissor(x,y,x+width,y+height);g.pose().pushMatrix();try{g.pose().translate((float)(x),(float)(y)).scale((float)fit);known.extractRenderState(g,-1,-1,0);}finally{g.pose().popMatrix();g.disableScissor();}return;
        }
        var module = studio.draft.modules.get("inventory_ui");
        var options = ContainerPreviewOptions.read(ContainerPreviewOptions.section(module == null ? null : module.settings));
        var view = studio.demoCanvas() ? sample : studio.app.inventoryInfo().preview().snapshot();
        if (!studio.demoCanvas() && (!options.enabled() || view == null)) {
            var reason = Component.translatable(options.enabled() ? "hudinfo.studio.preview_unavailable" : "hudinfo.studio.preview_disabled");
            g.centeredText(studio.inspectorFont(), studio.inspectorFont().plainSubstrByWidth(reason.getString(), width - 12),
                x + width / 2, y + height / 2 - 4, studio.chrome().muted);
            return;
        }
        if (!options.enabled()) {
            var note = Component.translatable("hudinfo.studio.preview_disabled");
            g.centeredText(studio.inspectorFont(), studio.inspectorFont().plainSubstrByWidth(note.getString(), width - 12),
                x + width / 2, y + 5, studio.chrome().warning);
        }
        var override = dev.hudinfo.config.ContainerBrowserOptions.object(module == null ? null : module.settings, "panelThemes");
        var theme = module == null ? new dev.hudinfo.config.HudConfig.Module() : module;
        if (override != null && override.get("preview") instanceof com.google.gson.JsonPrimitive value && value.isString()) {
            for (var id : dev.hudinfo.theme.ThemeId.values()) if (id.name().equals(value.getAsString())) {
                theme = new dev.hudinfo.config.HudConfig.Module();
                theme.themeOverride = id;
                break;
            }
        }
        var style = studio.app.themes().resolve(studio.draft, theme);
        var key = new CardKey(view, options, style);
        int cardWidth = Math.max(28, Math.min(width - 20, 188));
        int cardHeight = Math.max(24, Math.min(height - 26, 130));
        if (!key.equals(lastKey)) {
            var area = new Rect(x + (width - cardWidth) / 2, y + (height - cardHeight) / 2, cardWidth, cardHeight);
            card = PreviewCard.create(view, options, style, null, null, List.of(), width, height, false, area);
            lastKey = key;
        }
        if (card != null) {
            g.enableScissor(x, y, x + width, y + height);
            try { card.render(g, style, options, false, -1, -1); }
            finally { g.disableScissor(); }
        }
    }
}
