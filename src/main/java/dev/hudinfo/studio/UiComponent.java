package dev.hudinfo.studio;

import java.util.Set;

/** Metadata contract, deliberately not a universal renderer, coordinate transform or slot controller. */
public interface UiComponent {
    Descriptor descriptor();
    enum Kind { HUD, CONTEXT_PANEL, SCREEN_WIDGET, VANILLA_HUD, SERVER_SLOT_VIEW }
    enum Space { GAME_GUI, SCREEN_LOCAL, VANILLA_NATIVE }
    enum Capability { THEME, POSITION, SCALE, OPACITY, VISIBILITY, ORDER, GROUP }
    record Descriptor(String id,Kind kind,Space space,Set<Capability> capabilities) {
        public Descriptor {
            if(id==null || !id.matches("[a-z0-9_.:-]{1,96}") || kind==null || space==null)throw new IllegalArgumentException("Invalid UI component");
            capabilities=Set.copyOf(capabilities);
            if(kind==Kind.SERVER_SLOT_VIEW && space!=Space.SCREEN_LOCAL)throw new IllegalArgumentException("Slot views use screen coordinates");
        }
    }
    /** The visual view refers to an existing menu slot id; it never changes inventory contents or slot identity. */
    record SlotView(int menuSlotId,int x,int y) { public SlotView {if(menuSlotId<0)throw new IllegalArgumentException("Invalid slot id");} }
}
