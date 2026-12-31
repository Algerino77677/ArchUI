package dev.hudinfo.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Width limits measured with the current pack font; truncation preserves component styles. */
public final class HudText {
    private HudText() {}
    /** Preserve font, decoration and shaping while applying an explicit user color to every glyph. */
    public static FormattedCharSequence withColor(FormattedCharSequence text,int rgb) {
        return sink -> text.accept((index,style,codepoint) -> sink.accept(index,style.withColor(rgb),codepoint));
    }
    public static Component fit(Font font, Component text, int width) {
        if (font.width(text) <= width) return text;
        if (width < font.width("…")) return Component.empty();
        var result = Component.empty();
        font.substrByWidth(text, width - font.width("…")).visit((style, part) -> {
            result.append(Component.literal(part).withStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return result.append("…");
    }
    public static List<FormattedCharSequence> wrap(Font font, Component text, int width, int limit) {
        var split = font.splitIgnoringLanguage(text, width);
        List<FormattedCharSequence> result = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, split.size()); i++) {
            FormattedText line = split.get(i);
            if (i == limit - 1 && split.size() > limit)
                line = FormattedText.composite(font.substrByWidth(line, Math.max(0, width - font.width("…"))), Component.literal("…"));
            result.add(Language.getInstance().getVisualOrder(line));
        }
        return result;
    }
}
