package dev.hudinfo.compat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;

/** Per-init callbacks for screens on Fabric versions before afterForeground and allowCharType. */
public interface ScreenHooks {
    interface Paint {
        void draw(Screen screen, GuiGraphicsExtractor graphics, int x, int y, float delta);
    }

    interface Typing {
        boolean allow(Screen screen, CharacterEvent event);
    }

    final class Callbacks<T> {
        private final List<T> handlers = new ArrayList<>();

        public void register(T handler) { handlers.add(handler); }
        public void clear() { handlers.clear(); }
    }

    Callbacks<Paint> hudinfo$foreground();
    Callbacks<Typing> hudinfo$typing();

    static Callbacks<Paint> afterForeground(Screen screen) {
        return ((ScreenHooks) screen).hudinfo$foreground();
    }

    static Callbacks<Typing> allowCharType(Screen screen) {
        return ((ScreenHooks) screen).hudinfo$typing();
    }

    static void draw(Screen screen, GuiGraphicsExtractor graphics, int x, int y, float delta) {
        var list = afterForeground(screen).handlers;
        for (int i = 0; i < list.size(); i++) list.get(i).draw(screen, graphics, x, y, delta);
    }

    static boolean allow(Screen screen, CharacterEvent event) {
        var list = allowCharType(screen).handlers;
        for (int i = 0; i < list.size(); i++) if (!list.get(i).allow(screen, event)) return false;
        return true;
    }
}
