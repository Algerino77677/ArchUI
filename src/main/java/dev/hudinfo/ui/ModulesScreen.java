package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.HudConfig;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ModulesScreen extends ConfigScreen {
    private int page;
    private String requestedModule;
    private Button requestedControl;
    public ModulesScreen(HudInfoClient app, Screen parent, HudConfig initial, Consumer<HudConfig> onSave) {
        super("hudinfo.modules", app, parent, initial, onSave);
    }
    ModulesScreen openModule(String id) { requestedModule = id; return this; }

    @Override protected void init() {
        var catalog = app.registry().catalog().stream().filter(d -> d.available()).toList();
        requestedControl = null;
        int count = Math.max(1, (height - 105) / 24);
        int pages = Math.max(1, (catalog.size() + count - 1) / count);
        page = Math.min(page, pages - 1);
        if (requestedModule != null) {
            for (int index = 0; index < catalog.size(); index++) {
                if (catalog.get(index).id().equals(requestedModule)) {
                    page = index / count;
                    break;
                }
            }
        }
        for (int i = page * count; i < Math.min(catalog.size(), (page + 1) * count); i++) {
            var descriptor = catalog.get(i);
            String status = descriptor.available() ? (draft.module(descriptor.id()).enabled ? "options.on" : "options.off") : "hudinfo.planned";
            Button b = button(width / 2 - 145, 35 + (i % count) * 24, 290,
                Component.translatable("hudinfo.module_state", Component.translatable(descriptor.nameKey()), Component.translatable(status)), () -> {
                    draft.module(descriptor.id()).enabled = !draft.module(descriptor.id()).enabled;
                    rebuildWidgets();
                });
            b.active = descriptor.available() && !app.registry().failed(descriptor.id());
            if (descriptor.id().equals(requestedModule)) requestedControl = b;
            tooltip(b, descriptor.descriptionKey());
        }
        button(width / 2 - 145, height - 65, 290, Component.translatable("hudinfo.page", page + 1, pages), () -> { page = (page + 1) % pages; rebuildWidgets(); });
        footer();
    }
    @Override protected void setInitialFocus() {
        if (requestedControl != null && requestedControl.isActive()) setInitialFocus(requestedControl);
        else super.setInitialFocus();
        requestedModule = null;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xF0101723);
        super.extractRenderState(g, mx, my, delta);
        heading(g);
    }
}
