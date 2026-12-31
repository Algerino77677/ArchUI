package dev.hudinfo.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/** Owns the existing editor transaction and a separately published in-memory HUD preview. */
public final class PreviewSession {
    private static final AtomicLong TOKENS = new AtomicLong();
    private static final java.util.Set<String> PREVIEWABLE = java.util.Set.of(
        "recipe_integration","external_providers", "advancements_screen", "pinned_advancement", "environment_info", "block_info", "entity_info", "crop_info", "interaction_info",
        "notifications", "chat", "main_menu", "pause_menu", "death_screen", "loading_screen", "multiplayer_screen", "statistics_screen", "item_tooltip", "food_info", "effect_info", "equipment_info", "equipment_armor", "equipment_main_hand", "equipment_off_hand");
    private final ConfigStore store;
    private final long token = TOKENS.incrementAndGet();
    private HudConfig draft;
    private long openedRevision;
    private Runtime runtime;

    public PreviewSession(ConfigStore store, HudConfig initial) {
        this(store, initial, null);
    }

    public PreviewSession(ConfigStore store, HudConfig initial, PreviewSession parent) {
        this.store = store;
        var opened = store.openEditor();
        openedRevision = parent == null ? opened.revision() : parent.openedRevision;
        draft = initial == null ? opened.config() : ConfigStore.copy(initial);
    }

    public HudConfig draft() { return draft; }
    public boolean isCurrent() { return store.revision() == openedRevision; }
    public void requireCurrent() throws IOException { store.requireRevision(openedRevision); }

    public enum Intent {
        EDIT, INHERIT, RESET, APPLY, PROFILE
    }

    public enum Domain { STYLE, GEOMETRY, ORDER, ELIGIBILITY, PROVIDER, INVENTORY, PROFILE, DRAFT }
    public enum Scope { GLOBAL, GROUP, LOCAL }
    public record Change(String path, String owner, Scope scope, JsonElement before, JsonElement after, Domain domain) {}
    public record Mutation(Intent intent, long committedRevision, long previewRevision, List<Change> changes, List<Change> dirty) {}

    /** Compare leaf values once per UI tick. Storage presence is preserved for inheritance and opaque values. */
    public Mutation reconcile(JsonElement previous, JsonElement next, JsonElement baseline, Intent intent) {
        return new Mutation(intent, store.revision(), runtime == null ? 0 : runtime.effective(store).previewRevision(),
            diff(previous, next), diff(baseline, next));
    }

    /** Pure document comparison for review dialogs. No session or preview token is opened. */
    public static List<Change> diff(JsonElement before, JsonElement after) {
        var changes = new ArrayList<Change>();
        collect("", before, after, changes);
        return List.copyOf(changes);
    }

    private static void collect(String path, JsonElement before, JsonElement after, List<Change> changes) {
        if (Objects.equals(before, after)) return;
        var left = before instanceof JsonObject object ? object : null;
        var right = after instanceof JsonObject object ? object : null;
        if ((left != null || right != null) && (left != null || before == null) && (right != null || after == null)) {
            var keys = new LinkedHashSet<String>();
            if (left != null) keys.addAll(left.keySet());
            if (right != null) keys.addAll(right.keySet());
            for (String key : keys) collect(path.isEmpty() ? key : path + "." + key,
                left == null ? null : left.get(key), right == null ? null : right.get(key), changes);
            if (!keys.isEmpty()) return;
        }
        String[] parts = path.split("\\.", 4);
        boolean owned = parts.length > 1 && (parts[0].equals("modules") || parts[0].equals("vanillaHud"));
        String owner = owned ? parts[1] : parts[0];
        Scope scope = path.contains(".containers.groups.") ? Scope.GROUP
            : path.startsWith("modules.inventory_ui.settings.") && !path.contains(".containers.") && !path.contains(".creative.")
                ? Scope.GLOBAL : owned ? Scope.LOCAL : Scope.GLOBAL;
        changes.add(new Change(path, owner, scope, before, after, domain(path)));
    }

    private static Domain domain(String path) {
        if (path.startsWith("uiStudio")) return Domain.PROFILE;
        if (path.startsWith("modules.inventory_ui.")) return Domain.INVENTORY;
        if (path.endsWith(".zIndex")) return Domain.ORDER;
        if (path.equals("enabled") || path.endsWith(".enabled") || path.endsWith(".visible") || path.contains(".context.")) return Domain.ELIGIBILITY;
        if (path.endsWith(".opacity") || path.contains("indicatorTheme") || path.contains(".status.theme.")
                || path.startsWith("customStyle") || path.equals("theme") || path.endsWith("Override")) return Domain.STYLE;
        if (path.contains(".layout.") || path.contains("indicatorLayout") || path.startsWith("vanillaHud.")) return Domain.GEOMETRY;
        if (path.contains(".settings.")) return Domain.PROVIDER;
        return Domain.DRAFT;
    }

    public HudConfig openCurrent() {
        cancel();
        var opened = store.openEditor();
        openedRevision = opened.revision();
        return draft = opened.config();
    }

    public boolean publishHud(Runtime owner, HudConfig edited) {
        if (store.revision() != openedRevision || !store.current().enabled) {
            cancel();
            return false;
        }
        if (runtime != null && runtime != owner) cancel();
        var committed = visualDraft(edited);
        owner.publish(token, openedRevision, committed, store.current());
        runtime = owner;
        return true;
    }

    /** A live trial must own its overlay. A no-op must not adopt another editor's token. */
    public boolean publishTrial(Runtime owner, HudConfig edited) {
        return publishHud(owner, edited) && owner.token == token && owner.active(store);
    }

    /** Side-effect-free visual eligibility; uses exactly the projection published by Try. */
    public boolean hasVisualChanges(HudConfig edited){
        return !ConfigDocument.write(visualDraft(edited)).equals(ConfigDocument.write(store.current()));
    }
    private HudConfig visualDraft(HudConfig edited){
        // Item interactions and profile authority stay committed.
        var base = ConfigStore.copy(store.current());
        var committed = ConfigStore.copy(base);
        var preview = ConfigStore.copy(edited);
        committed.theme = preview.theme;
        committed.customStyle = preview.customStyle;
        // Publish only the active visual palette. Named libraries, editor view and profile authority stay committed.
        JsonElement palette=preview.uiStudio instanceof JsonObject library?library.get("menuAppearance"):null;
        JsonElement previous=base.uiStudio instanceof JsonObject library?library.get("menuAppearance"):null;
        if(!Objects.equals(palette,previous)){
            var library=base.uiStudio instanceof JsonObject existing?existing.deepCopy():new JsonObject();
            if(palette instanceof JsonObject){
                var tokens=dev.hudinfo.theme.InterfacePalette.read(preview);var colors=new JsonObject();
                colors.addProperty("background",tokens.background());colors.addProperty("surface",tokens.surface());colors.addProperty("accent",tokens.accent());colors.addProperty("text",tokens.text());colors.addProperty("muted",tokens.muted());colors.addProperty("line",tokens.line());library.add("menuAppearance",colors);
            }else library.remove("menuAppearance");
            committed.uiStudio=library;
        }
        committed.indicatorTheme = preview.indicatorTheme;
        committed.indicatorLayout = preview.indicatorLayout;
        committed.vanillaHud = preview.vanillaHud;
        for (String id : PREVIEWABLE) committed.modules.put(id, preview.module(id));
        committed.validate();
        // Preserve the committed provider identities outside the HUD preview allowlist.
        base.modules.forEach((id, module) -> {
            if (!PREVIEWABLE.contains(id)&&!dev.hudinfo.widget.WidgetOptions.valid(id,module)) committed.modules.put(id, module);
        });
        dev.hudinfo.widget.WidgetOptions.publishVisual(committed,preview);
        // inventory_ui below is already detached from both the editor and the store.
        // Merge just the allowed visual fields on that private module. Each stage
        // reads its own section before replacing it, leaving the other sections intact.
        publishContainerPresentation(committed,preview,base);
        publishCreativePresentation(committed,preview,base);
        publishSurvivalPresentation(committed,preview);
        return committed;
    }

    private static final List<String> CONTAINER_VIEW = List.of(
            "inventoryMode", "themeOverride", "inventoryStudio", "panelThemes", "opacity", "grid",
            "interactiveSlots", "enableSearch", "showCategories", "enableSorting", "sortingMode", "showProgress");
    private static final List<String> CONTAINER_STYLE = List.of(
            "enabled", "switchVisible", "switchX", "switchY", "switchScale", "inventoryStudio", "grid",
            "backgroundType", "background", "border", "borderWidth", "backgroundOpacity", "slotColor",
            "inputColor", "resultColor", "progressStyle", "titleAlign");
    private static final List<String> CATALOG_VIEW = List.of(
            "enableSearch", "showCategories", "enableSorting", "sortingMode", "showItemCount",
            "disabledCategories", "direction", "iconScale", "grid");

    /** Project just the known keys, preserving the committed extensions on the destination. */
    private static boolean projectFields(JsonObject to, JsonObject before, JsonObject after, List<String> keys) {
        boolean changed = false;
        for (String key : keys) {
            var prior = before == null ? null : before.get(key);
            var next = after == null ? null : after.get(key);
            if (!Objects.equals(prior, next)) changed = true;
            if (next != null) to.add(key, next.deepCopy());
            else to.remove(key);
        }
        return changed;
    }

    /** Group visuals are flattened only for audited contexts. Item/provider policy stays committed. */
    private static void publishContainerPresentation(HudConfig target, HudConfig draft, HudConfig base) {
        var settings = base.module("inventory_ui").settings;
        var edited = draft.module("inventory_ui").settings;
        var old = ContainerScreenOptions.section(settings);
        if (Objects.equals(old, ContainerScreenOptions.section(edited))) return;
        var root = old == null ? new JsonObject() : old.deepCopy();
        if (root.get("groups") instanceof JsonObject groups) {
            for (var entry : groups.entrySet()) if (entry.getValue() instanceof JsonObject group) {
                CONTAINER_VIEW.forEach(group::remove);
                if (group.get("presentation") instanceof JsonObject capsule) CONTAINER_STYLE.forEach(capsule::remove);
            }
        }
        for (var adapter : dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.all()) {
            if (dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(adapter.id()).isEmpty())
                root.add(adapter.id(), ContainerScreenOptions.effective(settings, adapter.id()));
        }
        boolean changed = false;
        for (var descriptor : dev.hudinfo.inventory.container.ContainerPresentationDescriptor.all()) {
            String id = descriptor.id();
            var before = ContainerScreenOptions.effective(settings, id);
            var after = ContainerScreenOptions.effective(edited, id);
            var destination = root.get(id) instanceof JsonObject local ? local : new JsonObject();
            changed |= projectFields(destination, before, after, CONTAINER_VIEW);
            var capsule = destination.get("presentation") instanceof JsonObject visual ? visual : new JsonObject();
            changed |= projectFields(capsule,
                    before.get("presentation") instanceof JsonObject previous ? previous : null,
                    after.get("presentation") instanceof JsonObject incoming ? incoming : null, CONTAINER_STYLE);
            if (!capsule.isEmpty()) destination.add("presentation", capsule);
            else destination.remove("presentation");
            if (!destination.isEmpty()) root.add(id, destination);
        }
        // Empty containers or unknown-only edits must not create a false Try admission.
        if (changed) target.module("inventory_ui").settings.add("containers", root);
    }

    /** Root Survival visual leaves share the same token and lifecycle as the other native contexts. */
    private static void publishSurvivalPresentation(HudConfig target,HudConfig draft){
        var incoming=draft.module("inventory_ui");var copy=target.module("inventory_ui");
        for(String key:List.of("inventoryMode","themeOverride","opacity","inventoryStudio","nativeWidgets","panelThemes")){
            if(incoming.settings.has(key))copy.settings.add(key,incoming.settings.get(key).deepCopy());else copy.settings.remove(key);
        }
        // The inventory master switch, interactive slots, providers and item actions stay committed.
        if (copy.enabled && InventoryOptions.read(incoming.settings).mode() != InventoryOptions.Mode.VANILLA)
            projectFields(copy.settings, copy.settings, incoming.settings, CATALOG_VIEW);
        copy.themeOverride=incoming.themeOverride;
        copy.styleOverride=incoming.styleOverride;
        copy.layout.opacity=incoming.layout.opacity;
        copy.layout.scale=incoming.layout.scale;
        var source=incoming.settings.get("presentation") instanceof JsonObject j?j:null;
        var capsule=copy.settings.get("presentation") instanceof JsonObject j?j.deepCopy():new JsonObject();
        for(String key:List.of("enabled","switchVisible","switchX","switchY","switchScale","backgroundType","background","border","borderWidth","backgroundOpacity","slotColor","inputColor","resultColor")){
            if(source!=null&&source.has(key))capsule.add(key,source.get(key).deepCopy());else capsule.remove(key);
        }
        if(capsule.isEmpty())copy.settings.remove("presentation");else copy.settings.add("presentation",capsule);
        // F4.3 adds read-only Browser leaves to this existing visual trial, never item-action policy.
        var previewIncoming=ContainerPreviewOptions.section(incoming.settings);
        var previewCopy=ContainerPreviewOptions.section(copy.settings);previewCopy=previewCopy==null?new JsonObject():previewCopy.deepCopy();
        for(String section:List.of("storageTheme","storageLayout","browser")){
            var from=ContainerBrowserOptions.object(previewIncoming,section);var to=ContainerBrowserOptions.object(previewCopy,section);to=to==null?new JsonObject():to.deepCopy();
            var keys=section.equals("storageTheme")?List.of("knownEntryStyle","liveColor","historyColor","unavailableColor"):section.equals("storageLayout")?List.of("knownRows","knownLayout"):List.of("knownEnabled","knownDetailed","knownIcons","knownAge","knownOrder","knownSearchStyle");
            for(String key:keys){if(from!=null&&from.has(key))to.add(key,from.get(key).deepCopy());else to.remove(key);}if(to.isEmpty())previewCopy.remove(section);else previewCopy.add(section,to);
        }
        if(previewCopy.isEmpty())copy.settings.remove("containerPreview");else copy.settings.add("containerPreview",previewCopy);
    }

    /** Visual Creative leaves use the same trial runtime; native actions/providers remain committed. */
    private static void publishCreativePresentation(HudConfig target,HudConfig draft,HudConfig base){
        var original=CreativeOptions.section(base.module("inventory_ui").settings);var incoming=CreativeOptions.section(draft.module("inventory_ui").settings);
        if(Objects.equals(original,incoming)&&!CreativeOptions.presentation(original)&&!CreativeOptions.presentation(incoming))return;
        var copy=target.module("inventory_ui");var creative=original==null?new JsonObject():original.deepCopy();
        for(String key:List.of("inventoryMode","themeOverride","opacity","inventoryStudio","nativeWidgets","panelThemes")){
            if(incoming!=null&&incoming.has(key))creative.add(key,incoming.get(key).deepCopy());else creative.remove(key);
        }
        if (CreativeOptions.active(draft.module("inventory_ui").settings) && !CreativeOptions.presentation(incoming))
            projectFields(creative, original, incoming, CATALOG_VIEW);
        var visual=incoming!=null&&incoming.get("presentation") instanceof JsonObject j?j:null;
        var capsule=creative.get("presentation") instanceof JsonObject j?j.deepCopy():new JsonObject();
        for(String key:List.of("enabled","switchVisible","switchX","switchY","switchScale","backgroundType","background","border","borderWidth","backgroundOpacity","slotColor","inputColor","resultColor","tabPadding")){
            if(visual!=null&&visual.has(key))capsule.add(key,visual.get(key).deepCopy());else capsule.remove(key);
        }
        if(capsule.size()>0)creative.add("presentation",capsule);else creative.remove("presentation");
        if (original != null || !creative.isEmpty()) copy.settings.add("creative",creative);
    }

    public void save(HudConfig edited, ConfigStore.PresentationDraft presentation) throws IOException {
        try {
            store.saveEditor(edited, openedRevision, presentation);
        } finally {
            cancel();
        }
    }

    public void cancel() {
        if (runtime != null) runtime.cancel(token);
        runtime = null;
    }

    public record Effective(HudConfig config, long committedRevision, long previewRevision) {}

    /** Client-thread owner. A superseded token cannot discard a newer preview. */
    public static final class Runtime {
        private long token;
        private Effective overlay;
        private Effective committed;
        private JsonObject publishedValues;

        private void publish(long owner, long revision, HudConfig config, HudConfig base) {
            var values = ConfigDocument.write(config);
            if (values.equals(ConfigDocument.write(base))) {
                cancel(owner);
                return;
            }
            if (overlay == null || overlay.committedRevision() != revision || !values.equals(publishedValues)) {
                for (String id : PREVIEWABLE) {
                    var previous = (overlay != null && overlay.committedRevision() == revision ? overlay.config() : base).modules.get(id);
                    var next = config.module(id);
                    if (previous != null && Objects.equals(previous.settings, next.settings)) next.settings = previous.settings;
                }
                overlay = new Effective(config, revision, TOKENS.incrementAndGet());
                publishedValues = values;
            }
            token = owner;
        }

        public boolean active(ConfigStore store) { return effective(store).previewRevision() != 0; }

        public Effective effective(ConfigStore store) {
            if (overlay != null) {
                if (overlay.committedRevision() == store.revision() && store.current().enabled) return overlay;
                clear();
            }
            if (committed == null || committed.committedRevision() != store.revision()
                    || committed.config() != store.current()) committed = new Effective(store.current(), store.revision(), 0);
            return committed;
        }

        private void cancel(long owner) {
            if (token == owner) clear();
        }

        public void clear() {
            token = 0;
            overlay = null;
            publishedValues = null;
        }
    }
}
