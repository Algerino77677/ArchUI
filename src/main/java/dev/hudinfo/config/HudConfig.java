package dev.hudinfo.config;

import com.google.gson.JsonObject;
import dev.hudinfo.hud.Anchor;
import dev.hudinfo.theme.ThemeId;
import dev.hudinfo.theme.ThemeStyle;
import java.util.LinkedHashMap;
import java.util.Map;

/** Persisted values only. Runtime failures and editor drafts never mutate this snapshot. */
public final class HudConfig {
    public static final int VERSION = 2;
    public int schemaVersion = VERSION;
    public boolean enabled = true;
    public boolean showDemoHud = false;
    public ThemeId theme = ThemeId.VANILLA;
    public ThemeStyle customStyle = ThemeStyle.modern();
    public Map<String, Module> modules = new LinkedHashMap<>();
    /** Optional additive v2 extension. No catalog is created until an explicit profile operation. */
    public com.google.gson.JsonElement uiStudio;
    public com.google.gson.JsonElement vanillaHud;
    public JsonObject indicatorTheme;
    public JsonObject indicatorLayout;
    transient JsonObject sourceDocument;

    public HudConfig() {
        modules.put("demo_status", new Module());
        Module target = new Module();
        target.layout.anchor = Anchor.TOP_RIGHT;
        target.layout.x = -0.025;
        modules.put("demo_target", target);
        equipmentDefaults();
        entityDefaults();
        effectDefaults();
        foodDefaults();
        cropDefaults();
        blockDefaults();
        environmentDefaults();
        interactionDefaults();
        inventoryDefaults();
        menuDefaults();
    }

    private void menuDefaults() {
        for (String id : dev.hudinfo.menu.MenuOptions.IDS)
            if (!id.equals("nearby_access")) modules.computeIfAbsent(id,HudConfig::defaultMenu);
    }
    static Module defaultMenu(String k) {
        var menu = new Module();
        var layout = menu.layout;
        layout.anchor = Anchor.LEFT;
        layout.x = .025;
        layout.fitSmallScreens = false;
        if (k.equals("recipe_integration")) {
            layout.anchor = Anchor.BOTTOM; layout.x = 0; layout.y = 0;
        } else if (k.equals("pinned_advancement")) {
            layout.anchor = Anchor.TOP_LEFT; layout.x = .015; layout.y = .25;
        } else if (k.equals("notifications")) {
            layout.anchor = Anchor.TOP_RIGHT; layout.x = -.01; layout.y = .02;
        } else if (k.equals("chat")) {
            layout.anchor = Anchor.BOTTOM_LEFT; layout.x = .015; layout.y = -.18;
        } else if (k.equals("advancements_screen") || k.equals("death_screen")
                || k.equals("loading_screen") || dev.hudinfo.menu.MenuOptions.lists(k)) {
            layout.anchor = Anchor.CENTER;
            layout.x = 0;
            layout.y = k.equals("death_screen") ? .15 : 0;
        }
        return menu;
    }
    private void interactionDefaults() {
        modules.computeIfAbsent("interaction_info", id -> {
            var module = equipmentLayout(Anchor.TOP_RIGHT, -.025, .30);
            module.enabled = false;
            return module;
        });
    }

    private void inventoryDefaults() {
        modules.computeIfAbsent("inventory_ui", id -> {var m=new Module();m.enabled=false;return m;});
    }

    private void environmentDefaults() {
        modules.computeIfAbsent("environment_info", id -> {
            var module = equipmentLayout(Anchor.TOP_LEFT, .025, .08);
            module.enabled = false;
            return module;
        });
    }

    private void blockDefaults() {
        modules.computeIfAbsent("block_info", id -> {
            var module = equipmentLayout(Anchor.TOP_RIGHT, -.025, .30);
            module.enabled = false;
            return module;
        });
    }
    private void cropDefaults() {
        modules.computeIfAbsent("crop_info", id -> equipmentLayout(Anchor.TOP_RIGHT, -.025, .30));
    }
    private void entityDefaults() {
        modules.computeIfAbsent("entity_info", id -> equipmentLayout(Anchor.TOP_RIGHT, -.025, .34));
    }
    private void effectDefaults() {
        modules.computeIfAbsent("effect_info", id -> equipmentLayout(Anchor.TOP_LEFT, .025, .30));
    }
    private void foodDefaults() {
        modules.computeIfAbsent("food_info", id -> new Module());
        modules.computeIfAbsent("food_main_hand", id -> equipmentLayout(Anchor.BOTTOM_LEFT, .025, -.38));
        modules.computeIfAbsent("food_off_hand", id -> equipmentLayout(Anchor.BOTTOM_RIGHT, -.025, -.38));
        modules.computeIfAbsent("food_hunger_preview", id -> equipmentLayout(Anchor.BOTTOM, .13, -.17));
    }

    private void equipmentDefaults() {
        modules.computeIfAbsent("equipment_info", id -> new Module());
        modules.computeIfAbsent("item_tooltip", id -> new Module());
        modules.computeIfAbsent("equipment_main_hand", id -> equipmentLayout(Anchor.BOTTOM_LEFT, .025, -.25));
        modules.computeIfAbsent("equipment_off_hand", id -> equipmentLayout(Anchor.BOTTOM_RIGHT, -.025, -.25));
        modules.computeIfAbsent("equipment_armor", id -> equipmentLayout(Anchor.TOP, 0, .02));
    }
    private static Module equipmentLayout(Anchor anchor, double x, double y) {
        Module module = new Module();
        module.layout.anchor = anchor;
        module.layout.x = x;
        module.layout.y = y;
        return module;
    }

    public Module module(String id) { return modules.computeIfAbsent(id, key -> new Module()); }

    public void validate() {
        schemaVersion = VERSION;
        if (theme == null) theme = ThemeId.VANILLA;
        if (customStyle == null) customStyle = ThemeStyle.modern();
        customStyle.validate();
        indicatorTheme = dev.hudinfo.studio.IndicatorStyle.normalize(indicatorTheme,true);
        indicatorLayout = dev.hudinfo.studio.IndicatorStyle.normalize(indicatorLayout,false);
        if (modules == null) modules = new LinkedHashMap<>();
        modules.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null);
        module("demo_status");
        if (!modules.containsKey("demo_target")) modules.put("demo_target", new HudConfig().module("demo_target"));
        modules.values().forEach(Module::validate);
        modules.forEach((id,m)->m.context=dev.hudinfo.studio.ContextRule.normalize(m.context,id));
        equipmentDefaults();
        entityDefaults();
        effectDefaults();
        foodDefaults();
        cropDefaults();
        blockDefaults();
        environmentDefaults();
        interactionDefaults();
        inventoryDefaults();
        menuDefaults();
        module("inventory_ui").settings = InventoryOptions.read(module("inventory_ui").settings).write(module("inventory_ui").settings);
        var preview=ContainerPreviewOptions.section(module("inventory_ui").settings);
        module("inventory_ui").settings.add("containerPreview",ContainerPreviewOptions.read(preview).write(preview));
        var interaction=ContainerInteractionOptions.section(module("inventory_ui").settings);
        module("inventory_ui").settings.add("containerInteraction",ContainerInteractionOptions.read(interaction).write(interaction));
        module("crop_info").settings = CropOptions.read(module("crop_info").settings).write(module("crop_info").settings);
        module("food_info").settings = FoodOptions.read(module("food_info").settings).write(module("food_info").settings);
        module("effect_info").settings = EffectOptions.read(module("effect_info").settings).write(module("effect_info").settings);
        module("entity_info").settings = EntityOptions.read(module("entity_info").settings).write(module("entity_info").settings);
        for (String id : new String[]{"equipment_info", "equipment_main_hand", "equipment_off_hand", "equipment_armor"})
            module(id).settings = EquipmentOptions.read(module(id).settings).write(module(id).settings);
    }

    public static double clamp(double value, double min, double max, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    public static final class Module {
        public boolean enabled = true;
        public Layout layout = new Layout();
        public ThemeId themeOverride;
        public ThemeStyle styleOverride;
        public JsonObject settings = new JsonObject();
        public JsonObject indicatorTheme;
        public JsonObject indicatorLayout;
        public JsonObject context;

        void validate() {
            if (layout == null) layout = new Layout();
            layout.validate();
            if (settings == null) settings = new JsonObject();
            if (styleOverride != null) styleOverride.validate();
            indicatorTheme=dev.hudinfo.studio.IndicatorStyle.normalize(indicatorTheme,true);
            indicatorLayout=dev.hudinfo.studio.IndicatorStyle.normalize(indicatorLayout,false);
        }
    }

    public static final class Layout {
        public Anchor anchor = Anchor.TOP_LEFT;
        // Normalized offsets from an anchor, expressed in scaled GUI coordinates.
        public double x = 0.025;
        public double y = 0.05;
        public double scale = 1;
        public boolean fitSmallScreens;
        public double opacity = 1;
        public int zIndex = 0;
        public Integer group;

        public void validate() {
            if (anchor == null) anchor = Anchor.TOP_LEFT;
            x = clamp(x, -1, 1, 0.025);
            y = clamp(y, -1, 1, 0.05);
            scale = clamp(scale, 0.5, 3, 1);
            opacity = clamp(opacity, 0, 1, 1);
            zIndex = Math.clamp(zIndex, -100, 100);
            if(group!=null)group=Math.clamp(group,0,3);
        }
    }
}
