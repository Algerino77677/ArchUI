package dev.hudinfo.module;

import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.HitResult;

/** Architecture samples only: no equipment/entity statistics or world scanning. */
public final class DemoHudElement implements HudElement {
    private static final Identifier HEART = Identifier.withDefaultNamespace("hud/heart/full");
    private final String id;
    private final boolean contextual;
    private final Component title;
    private final Component preview;
    private Component line;
    private int ticks;
    private Size cachedSize;
    private ThemeStyle measuredStyle;
    private double measuredTextScale;
    private int measuredPadding;
    private Component measuredLine;

    public DemoHudElement(String id, boolean contextual) {
        this.id = id;
        this.contextual = contextual;
        title = Component.translatable(nameKey());
        preview = Component.translatable(contextual ? "hudinfo.demo.target_preview" : "hudinfo.demo.status_preview");
        line = preview;
    }
    @Override public String id() { return id; }
    @Override public boolean enabled(HudConfig config) { return config.showDemoHud && HudElement.super.enabled(config); }
    @Override public boolean showInEditor(HudConfig config) { return config.showDemoHud; }
    @Override public boolean visible(Minecraft client) {
        return HudElement.super.visible(client) && (!contextual || client.hitResult != null && client.hitResult.getType() != HitResult.Type.MISS);
    }
    @Override public void tick(Minecraft client, HudConfig.Module settings) {
        if (client == null || client.level == null || ++ticks % 10 != 0) return;
        line = contextual ? Component.translatable("hudinfo.demo.target_present")
            : Component.translatable("hudinfo.demo.fps", client.getFps());
    }
    @Override public void onWorldLeave() { line = preview; cachedSize = null; }
    @Override public void onResourcesReloaded() { cachedSize = null; }
    @Override public Size measure(Minecraft client, ThemeStyle style, boolean editing) {
        Component data = editing ? preview : line;
        if (cachedSize == null || measuredStyle != style || measuredLine != data || measuredTextScale != style.textScale || measuredPadding != style.padding) {
            cachedSize = new Size(Math.ceil(style.padding * 2 + 15 + Math.max(client.font.width(title), client.font.width(data)) * style.textScale),
                Math.ceil(style.padding * 2 + 23 * style.textScale + 5));
            measuredStyle = style;
            measuredLine = data;
            measuredPadding = style.padding;
            measuredTextScale = style.textScale;
        }
        return cachedSize;
    }
    @Override public void render(HudPainter painter, boolean editing) {
        ThemeStyle style = painter.style();
        Size size = measure(Minecraft.getInstance(), style, editing);
        painter.panel((int) Math.ceil(size.width()), (int) Math.ceil(size.height()));
        int pad = style.padding;
        painter.sprite(HEART, pad, pad, 9, 9);
        painter.text(title, pad + 15, pad, true);
        painter.text(editing ? preview : line, pad + 15, pad + (int) (12 * style.textScale), false);
        painter.progress(pad, (int) size.height() - pad - 3, (int) size.width() - 2 * pad, 0.7);
    }
}
