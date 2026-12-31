package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.ContainerScreenOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.studio.IndicatorStyle;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Describes entry points. Settings and validation remain with their existing editors. */
final class StudioSettings {
    enum Section {
        HUD, INVENTORY, CONTAINERS, INFORMATION, THEMES, PROFILES, SETTINGS;
        Component label() { return Component.translatable("hudinfo.studio.section." + name().toLowerCase(Locale.ROOT)); }
    }

    enum Route {
        HUD, NATIVE_HUD, COMPONENT, NATIVE_COMPONENT, INVENTORY_COMPONENT, CONTAINER_COMPONENT, BROWSER_COMPONENT, INDICATOR, MODULES, INVENTORY, INVENTORY_LAYOUT, CONTAINER, PREVIEW,
        INTERACTION, THEME, PROFILES, CONTROLS, ENABLE, EQUIPMENT, ENTITY, EFFECT, FOOD, CROP
    }

    record Target(String id, Section section, String title, Route route, String context, int page, String focus,
            String aliases) {
        Component label() {
            if(dev.hudinfo.widget.WidgetOptions.custom(context))return Component.literal(title);
            if (route == Route.EQUIPMENT && focus != null || id.equals("indicator.global.reverse"))
                return Component.translatable(title).append(" · ").append(Component.translatable(focus, ""));
            if(route==Route.INVENTORY_LAYOUT && focus!=null && context!=null && context.contains("|"))
                return Component.translatable(title).append(" · ").append(focusedLabel());
            if(focus!=null&&focus.startsWith("@category:"))return Component.translatable(title).append(" · ").append(Component.translatable("hudinfo.inventory.category."+focus.substring(10)));
            if (id.contains(".field.")) {
                var label=Component.translatable(title);
                if(id.contains(".field.button.")){String suffix=id.substring(id.indexOf(".field.button.")+14);String role=suffix.substring(0,suffix.lastIndexOf('.'));label.append(" › ").append(Component.translatable(role));}
                if(context!=null&&context.startsWith("group:"))label.append(" · ").append(Component.translatable("hudinfo.unified.edit_group",Component.translatable("hudinfo.studio.container_group."+StudioContainerBindings.group(context.substring(6)))));
                return label.append(" · ").append(controlLabel(focus));
            }
            if ((route == Route.COMPONENT || route == Route.NATIVE_COMPONENT) && focus != null) {
                String key = "hudinfo.studio.field." + id.substring(id.lastIndexOf('.') + 1);
                Component field = net.minecraft.locale.Language.getInstance().has(key) ? caption(key) : controlLabel(focus);
                return Component.translatable(title).append(" · ").append(field);
            }
            return id.startsWith("indicator.") || id.startsWith("hud.opacity.") || id.startsWith("module.enabled.")
                ? Component.translatable(title, Component.translatable("hudinfo.module." + context))
                : Component.translatable(title);
        }

        net.minecraft.network.chat.MutableComponent breadcrumb() {
            var owner = dev.hudinfo.widget.WidgetOptions.custom(context)?Component.literal(title):Component.translatable(title);
            var path = section.label().copy().append(" › ").append(owner);
            if (context != null && context.startsWith("group:"))
                path.append(" › ").append(Component.translatable("hudinfo.studio.scope.group"));
            return path;
        }

        Component propertyLabel() {
            return focus == null ? label() : focusedLabel();
        }

        private Component focusedLabel() {
            var result = Component.empty();
            if (context != null && context.startsWith("group:"))
                result.append(Component.translatable("hudinfo.studio.scope.group")).append(" · ");
            if (route == Route.INVENTORY_LAYOUT && context != null && context.contains("|"))
                result.append(StudioCanvasRoutes.selectionLabel(context)).append(" · ");
            if (id.contains(".field.button.")) {
                String suffix = id.substring(id.indexOf(".field.button.") + 14);
                result.append(Component.translatable(suffix.substring(0, suffix.lastIndexOf('.')))).append(" · ");
            }
            return result.append(controlLabel(focus));
        }

        // Focus identifiers are also used for navigation. Only their localized captions reach the UI.
        private static Component controlLabel(String key) {
            if (key.startsWith("@category:")) return caption("hudinfo.inventory.category." + key.substring(10));
            return switch (key) {
                case "@anchor" -> caption("hudinfo.studio.field.anchor");
                case "@native_orientation" -> caption("hudinfo.native_slots.horizontal");
                case "@inventory_mode" -> caption("hudinfo.inventory.inventoryMode");
                case "hudinfo.widget.group_direction" -> caption("hudinfo.widget.direction");
                case "hudinfo.food.barForecast.inherit", "hudinfo.food.barForecast.reset" ->
                    Component.translatable("hudinfo.pointer." + key.substring(key.lastIndexOf('.')+1), caption("hudinfo.food.barForecast"));
                default -> caption(key);
            };
        }

        private static Component caption(String key) {
            String label = Component.translatable(key, "").getString().strip();
            if (label.endsWith(":")) label = label.substring(0, label.length() - 1).stripTrailing();
            return Component.literal(label);
        }

        boolean searchable() { return id.equals("inventory.layout") || route == Route.COMPONENT || route == Route.NATIVE_COMPONENT || route == Route.INVENTORY_COMPONENT || route == Route.CONTAINER_COMPONENT || route == Route.BROWSER_COMPONENT || focus != null || route == Route.ENABLE || route == Route.MODULES && context != null; }

        boolean opensHudCanvas() { return route == Route.HUD || route == Route.NATIVE_HUD; }

        Component scope(HudConfig draft) { return StudioSources.scope(this,draft); }

        boolean matches(String query) {
            return StudioSettings.matches(searchText(), searchTerms(query));
        }

        private boolean includeControl() {
            return focus != null && (dev.hudinfo.widget.WidgetOptions.custom(context)
                || route == Route.COMPONENT || route == Route.NATIVE_COMPONENT);
        }

        String searchText() {
            return searchText(label().getString(), section.label().getString(),
                includeControl() ? controlLabel(focus).getString() : null);
        }

        private String searchText(String label, String heading, String control) {
            String haystack = normalize(label + " " + heading + " " + section.name() + " " + aliases
                + " " + (context == null ? "" : context));
            return control == null ? haystack : haystack + " " + normalize(control);
        }
    }

    // Kept only while building one language/resource/draft index. No live widgets,
    // components, config, game or item references cross a refresh.
    static final class SearchLabels {
        private record Selection(boolean group, String selection, String key) {}
        private final java.util.Map<String, String> captions = new java.util.HashMap<>();
        private final java.util.Map<Selection, String> selections = new java.util.HashMap<>();
        private final java.util.Map<String, String> titles = new java.util.HashMap<>();
        private final java.util.Map<Section, String> headings = new java.util.EnumMap<>(Section.class);

        private String control(String key) {
            return captions.computeIfAbsent(key, k -> Target.controlLabel(k).getString());
        }

        String property(Target t) {
            if (t.focus == null) return "";
            boolean group = t.context != null && t.context.startsWith("group:");
            if (t.route == Route.INVENTORY_LAYOUT && t.context != null && t.context.contains("|")) {
                String id = t.context.substring(t.context.indexOf('|') + 1);
                return selections.computeIfAbsent(new Selection(group, id, t.focus),
                    k -> t.propertyLabel().getString());
            }
            return group || t.id.contains(".field.button.") ? t.propertyLabel().getString() : control(t.focus);
        }

        String label(Target t, String property) {
            if (t.route == Route.INVENTORY_LAYOUT && t.focus != null && t.context != null && t.context.contains("|"))
                return titles.computeIfAbsent(t.title, key -> Component.translatable(key).getString()) + " · " + property;
            return t.label().getString();
        }

        String text(Target t, String label) {
            return t.searchText(label, headings.computeIfAbsent(t.section, s -> s.label().getString()),
                t.includeControl() ? control(t.focus) : null);
        }
    }

    static String[] searchTerms(String query) {
        return normalize(query).split("\\s+");
    }

    static boolean matches(String text, String[] terms) {
        for (String term : terms) {
            if (!text.contains(term)) return false;
        }
        return true;
    }

    static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).strip()
            .replace('’', (char)39).replace('ʼ', (char)39);
    }

    private static Target item(String id, Section section, String title, Route route, String context, int page,
            String focus, String aliases) {
        return new Target(id, section, "hudinfo." + title, route, context, page, focus, aliases);
    }

    private static final List<Target> TARGETS = List.of(
        item("hud.canvas", Section.HUD, "editor", Route.HUD, null, 0, null, "position scale layout положення"),
        item("hud.native", Section.HUD, "vanilla.group_native", Route.NATIVE_HUD, null, 0, null, "hotbar health hunger vanilla"),
        item("widgets.manage", Section.HUD, "widget.manage", Route.MODULES, "custom_widgets", 0, null, "custom widget builder власні віджети конструктор"),
        item("hud.modules", Section.HUD, "modules", Route.MODULES, null, 0, null, "visibility enabled модулі"),
        item("inventory.mode", Section.INVENTORY, "creative.survival", Route.INVENTORY_COMPONENT, "survival", 0,
            "@inventory_mode", "inventory mode vanilla true custom extended survival режим виживання"),
        item("inventory.creative", Section.INVENTORY, "creative.context", Route.INVENTORY_COMPONENT, "creative", 0,
            "@inventory_mode", "creative mode творчий режим"),
        item("inventory.layout", Section.INVENTORY, "survival.layout", Route.INVENTORY_LAYOUT, null, 0, null, "survival layout canvas slots виживання полотно позиція"),
        item("container.storage_27.inherit", Section.CONTAINERS, "studio.target.chest_inherit", Route.CONTAINER_COMPONENT, "storage_27", 2,
            "hudinfo.unified.inherit", "inherit inherited reset override local chest chest27 успадкувати скинути скриня"),
        item("preview.enabled", Section.CONTAINERS, "preview.settings", Route.PREVIEW, null, 0, "hudinfo.enabled",
            "preview shulker bundle tooltip перегляд"),
        item("preview", Section.CONTAINERS, "preview.settings", Route.PREVIEW, null, 0, null,
            "preview shulker bundle tooltip перегляд"),
        item("interaction", Section.INFORMATION, "container.settings", Route.INTERACTION, null, 0, null,
            "pin interactions закріплення взаємодія"),
        item("pin.binding", Section.INFORMATION, "studio.target.pin_key", Route.INTERACTION, null, 0, "hudinfo.container.option.pinKey",
            "pin key binding shortcut клавіша закріплення"),
        item("browser", Section.CONTAINERS, "utility.component.container_browser", Route.BROWSER_COMPONENT, null, 0, null, "browser preview container shulker bundle storage items браузер перегляд контейнер предмети сховище"),
        item("browser.navigation", Section.CONTAINERS, "studio.target.browser_navigation", Route.BROWSER_COMPONENT, null, 3,
            "hudinfo.browser.navigation", "browser navigation nested навігація вкладені"),
        item("browser.pinned", Section.CONTAINERS, "utility.component.pinned_browser", Route.BROWSER_COMPONENT,
            null, 4, "hudinfo.browser.visibility.pinned", "pin pinned browser card закріплення картка"),
        item("browser.hover", Section.CONTAINERS, "utility.component.container_browser", Route.BROWSER_COMPONENT,
            null, 4, "hudinfo.browser.visibility.hover", "browser hover card наведення"),
        item("component.equipment_info", Section.INFORMATION, "equipment.settings", Route.COMPONENT, "equipment_info", 0, null,
            "equipment armor durability спорядження броня"),
        item("entity", Section.INFORMATION, "entity.settings", Route.ENTITY, null, 0, null, "entity mob істота"),
        item("effect", Section.INFORMATION, "effect.settings", Route.EFFECT, null, 0, null, "effect potion ефект"),
        item("crop", Section.INFORMATION, "crop.settings", Route.CROP, null, 0, null, "crop growth рослини"),
        item("library.theme",Section.THEMES,"content.themes",Route.THEME,null,0,"hudinfo.content.title","external library theme JSON import refresh restore бібліотека тема імпорт відновлення"),
        item("library.style",Section.THEMES,"content.styles",Route.THEME,null,0,"hudinfo.content.styles","external library widget style JSON стиль віджет бібліотека"),
        item("library.profile",Section.PROFILES,"content.profiles",Route.PROFILES,null,0,"hudinfo.content.profiles","external library profile JSON профіль бібліотека"),
        item("theme.preset", Section.THEMES, "studio.target.global_theme", Route.THEME, null, 0, "hudinfo.theme.select",
            "theme preset global глобальна тема"),
        item("theme.background", Section.THEMES, "color.background", Route.THEME, null, 0, "hudinfo.color.background",
            "theme color background колір фон"),
        item("theme.text", Section.THEMES, "color.text", Route.THEME, null, 0, "hudinfo.color.text", "theme color text колір текст"),
        item("theme.accent", Section.THEMES, "color.accent", Route.THEME, null, 0, "hudinfo.color.accent", "theme color accent колір акцент"),
        item("theme.border", Section.THEMES, "color.border", Route.THEME, null, 0, "hudinfo.color.border", "theme color border колір рамка"),
        item("theme.padding", Section.THEMES, "studio.target.padding", Route.THEME, null, 1, "hudinfo.padding", "theme padding відступ"),
        item("profiles.apply", Section.PROFILES, "profiles", Route.PROFILES, null, 0, "hudinfo.profile.apply", "profile apply full scope профіль застосувати повний сфера"),
        item("settings.enabled", Section.SETTINGS, "studio.target.enabled", Route.ENABLE, null, 0, null, "global enable увімкнути"),
        item("studio.appearance", Section.THEMES, "studio.appearance", Route.THEME, "studio", 0, null, "menu appearance light dark theme тема меню вигляд світла темна"),
        item("settings.controls", Section.SETTINGS, "controls", Route.CONTROLS, null, 0, null, "minecraft keyboard controls клавіатура")
    );

    static List<Target> available(HudInfoClient app, HudConfig draft) {
        return available(app, draft, true);
    }

    /** The ordinary tree never lists individual property hits. Enumerate those only for search and deep links. */
    static List<Target> navigation(HudInfoClient app, HudConfig draft) {
        return available(app, draft, false);
    }

    private static List<Target> available(HudInfoClient app, HudConfig draft, boolean includeFields) {
        var targets = new ArrayList<>(TARGETS);
        targets.add(new Target("indicator.global",Section.HUD,"hudinfo.indicator.global",Route.COMPONENT,"global",0,null,"global indicator style глобальні індикатори стиль"));
        for (var key : List.of("background_opacity","text_opacity","text_scale","border_width","indicator_opacity","shadow","reset_style")) {
            targets.add(item("theme." + key, Section.THEMES, "studio.theme." + key, Route.THEME, null, 0,
                "hudinfo." + key, "theme " + key.replace('_',' ') + " тема"));
        }
        String[][] profiles = {
            {"name","profile.name","0","name назва"},
            {"theme","preset.theme","1","scope theme сфера тема"},
            {"layout","preset.layout","2","scope layout сфера компонування"},
            {"behavior","preset.behavior","2","scope behavior сфера поведінка"},
            {"preview_hud","preset.hud_preview","3","preview hud перегляд"},
            {"preview_inventory","preset.inventory_preview","3","preview inventory перегляд інвентар"},
            {"restore","profile.restore","4","restore previous відновити попередній"},
            {"create","profile.create","5","create створити"},
            {"duplicate","profile.duplicate","5","duplicate дублювати"},
            {"rename","profile.rename","6","rename перейменувати"},
            {"delete","profile.delete","6","delete видалити"},
            {"capture","profile.capture","7","capture зберегти поточний"},
            {"filename","profile.filename","8","filename назва файла"},
            {"import","profile.import","9","import імпорт"},
            {"export","profile.export","9","export експорт"},
            {"metadata","unified.package","0","metadata style package метадані пакунок стилю"}
        };
        for (var profile : profiles) {
            targets.add(item("profiles." + profile[0], Section.PROFILES, profile[1], Route.PROFILES, null,
                Integer.parseInt(profile[2]), "hudinfo." + profile[1], "profile профіль " + profile[3]));
        }
        targets.add(item("studio.reset_positions",Section.HUD,"studio.reset_positions",Route.COMPONENT,"position_reset",0,null,"reset all widget positions anchors скинути всі позиції"));
        targets.add(item("component.crosshair", Section.HUD, "module.crosshair", Route.COMPONENT, "crosshair", 0, null, "crosshair aim приціл"));
        targets.add(item("component.gui_cursor", Section.HUD, "module.gui_cursor", Route.COMPONENT, "gui_cursor", 0, null, "cursor pointer курсор"));
        for (var pointer : StudioProperties.POINTERS) targets.add(pointer.target());
        for(var property:AdaptiveProperties.properties())if(property.available().test(draft))targets.add(property.target());
        targets.add(new Target("hud.character",Section.HUD,"hudinfo.vital.composed",Route.NATIVE_COMPONENT,"HEALTH",0,"hudinfo.vital.portraitPanel","composite portrait group персонаж складена група"));
        targets.add(new Target("hud.absorption",Section.HUD,"hudinfo.vital.absorption_title",Route.NATIVE_COMPONENT,"HEALTH",0,"hudinfo.vital.absorptionColor","absorption поглинання"));
        targets.add(item("component.food_info", Section.INFORMATION, "module.food_info", Route.COMPONENT,
            "food_info", 0, null, "food їжа харчування"));
        targets.add(new Target("component.food_info.field.food.barForecast", Section.INFORMATION, "hudinfo.module.food_info",
            Route.COMPONENT, "food_info", 0, "hudinfo.food.barForecast", "food hunger forecast appleskin їжа голод прогноз"));
        pageFields(targets, "entity", Route.ENTITY, "entity.settings", "entity target істота ціль",
            List.of("entity.maximum_distance entity.option.showPlayers entity.option.showHostile entity.option.showPassive entity.option.showWhileTargeting entity.hide_delay",
                "entity.mode entity.option.showName entity.option.showEntityHead entity.option.showHealthBar entity.option.showNumericHp entity.option.showArmor",
                "entity.option.showToughness entity.option.showDistance entity.option.showAbsorption entity.option.showEntityType equipment.reset_options",
                "entity.option.extendedAttributes entity.option.showTargetEffects"));
        pageFields(targets, "effect", Route.EFFECT, "effect.settings", "effect potion ефект",
            List.of("effect.displayMode effect.option.showHud effect.option.hideVanillaIcons",
                "effect.option.showNames effect.option.showLevels effect.option.showTimers effect.option.showIcons effect.option.showDurationBars effect.option.groupByCategory",
                "effect.direction effect.sorting effect.columns effect.spacing effect.maximum",
                "effect.option.expirationWarning effect.threshold equipment.reset_options"));
        var crop = dev.hudinfo.config.CropOptions.TOGGLES;
        pageFields(targets, "crop", Route.CROP, "crop.settings", "crop growth рослина ріст",
            List.of("crop.mode crop.maximum_distance crop.hide_delay",
                Arrays.stream(crop, 0, 6).map(key -> "crop.option." + key).collect(java.util.stream.Collectors.joining(" ")),
                "crop.option." + crop[6] + " crop.option." + crop[7] + " equipment.reset_options",
                "crop.estimate_mode crop.assumed_speed crop.assumptions_option"));
        pageFields(targets, "interaction", Route.INTERACTION, "container.settings", "pin interaction закріплення взаємодія",
            List.of("container.option.pinned container.option.actions container.option.preferVanilla container.option.closeOnChange",
                "container.option.showActions container.option.scale container.option.x container.option.y"));
        pageFields(targets, "preview", Route.PREVIEW, "preview.settings", "preview tooltip перегляд підказка",
            List.of("preview.option.shulker preview.option.bundle preview.option.other preview.option.mode preview.option.tooltip",
                "preview.option.counts preview.option.capacity preview.option.emptySlots preview.option.totalCount",
                "preview.option.maximumItems preview.option.nestedDepth preview.option.scale preview.option.opacity preview.option.trigger",
                "", "browser.default_order"));
        for(String key:List.of("open","demo","canvas_all","canvas_focus","knownEnabled","knownDetailed","knownIcons","knownRows","knownIconSize","knownLayout","knownOrder","knownSearchStyle","knownEntryStyle","liveColor","historyColor","unavailableColor","inherit"))targets.add(new Target("browser.field.known."+key,Section.CONTAINERS,"hudinfo.utility.component.container_browser",Route.BROWSER_COMPONENT,null,0,"hudinfo.storage."+key,"known storages storage contents snapshots search browser відомі сховища пошук "+key));
        var inventory = draft.modules.get("inventory_ui");
        if (inventory != null && dev.hudinfo.config.ContainerPresentationOptions.read(inventory.settings).enabled()
                && dev.hudinfo.config.InventoryOptions.read(inventory.settings).mode() == dev.hudinfo.config.InventoryOptions.Mode.CUSTOM_GRID) {
            targets.add(item("inventory.layout.field.composition_scale", Section.INVENTORY, "survival.layout",
                Route.INVENTORY_LAYOUT, "survival", 0, "hudinfo.studio.composition_scale",
                "inventory scale survival composition масштаб інвентар виживання композиція"));
        }
        if (includeFields) for(boolean creative:new boolean[]{false,true}) {
            String context=creative?"creative":"survival";
            for(var field:StudioInventoryBindings.FIELDS) {
                if(field.key().equals("inventoryMode")||!StudioInventoryBindings.available(draft,creative,field))continue;
                targets.add(new Target("inventory."+context+".field."+field.key(),Section.INVENTORY,creative?"hudinfo.creative.context":"hudinfo.creative.survival",
                    Route.INVENTORY,context,field.page(),field.control(),"inventory "+context+" "+field.key()+" інвентар"));
            }
            var categories=app.inventoryInfo().categories().all().stream().filter(c->!c.id().equals("all")).toList();
            for(int i=0;i<categories.size();i++){var category=categories.get(i);targets.add(new Target("inventory."+context+".field.category."+category.id(),Section.INVENTORY,creative?"hudinfo.creative.context":"hudinfo.creative.survival",Route.INVENTORY,context,2+i/5,"@category:"+category.id(),"inventory category "+context+" "+category.name().getString()));}
        }
        var indexedGroups=new java.util.HashSet<String>();
        for (var descriptor : dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.all()) {
            String id = descriptor.id();
            String aliases = id.equals("storage_27") ? "chest chest27 barrel trapped сундук скриня бочка"
                : id.equals("storage_54") ? "double chest large chest подвійна скриня" : id;
            targets.add(item("container." + id, Section.CONTAINERS, "containers.type." + id,
                Route.CONTAINER_COMPONENT, id, 0, null, aliases));
            if (includeFields) for(boolean group:new boolean[]{false,true}) {
                if(group&&!indexedGroups.add(descriptor.group()))continue;
                for(var field:StudioContainerBindings.availableFields(draft,id,group)) {
                    if(!group&&(field.key().equals("inventoryMode")||field.key().equals("opacity")))continue;
                    String owner=StudioContainerBindings.owner(id,group);
                    targets.add(new Target(owner+".field."+field.key(),Section.CONTAINERS,"hudinfo.containers.type."+id,
                        Route.CONTAINER_COMPONENT,(group?"group:":"")+id,field.page(),field.control(),aliases+" "+(group?"group група ":"")+field.key()));
                }
            }
        }
        for (var part : dev.hudinfo.vanilla.VanillaPart.values()) {
            String aliases = part.id + switch(part){
                case BOSS_BAR -> " boss bar шкала боса";
                case SCOREBOARD -> " scoreboard sidebar рахунок таблиця";
                case ARMOR -> " armor armour броня броні";
                default -> "";
            };
            targets.add(new Target("native." + part.id, Section.HUD, part.key(), Route.NATIVE_COMPONENT, part.name(), 0, null, aliases));
            properties(targets, "native." + part.id, Section.HUD, part.key(), Route.NATIVE_COMPONENT, part.name(), aliases, dev.hudinfo.vanilla.StatusOptions.supported(part));
            for(String key:List.of("rule","threshold"))targets.add(new Target("native."+part.id+".field.visibility."+key,Section.HUD,part.key(),Route.NATIVE_COMPONENT,part.name(),0,"hudinfo.visibility."+key,aliases+" visibility condition context show hide видимість умова показати приховати"));
            if(part.panel())for(var b:StudioPanelBindings.fields(part))targets.add(new Target(b.id(),Section.HUD,part.key(),Route.NATIVE_COMPONENT,part.name(),0,b.control(),aliases+" "+b.path().substring(b.path().lastIndexOf('.')+1)));
        }
        for (var element : app.hud().editorElements(draft)) {
            String id = element.id();
            var section = id.equals("recipe_integration")?Section.INFORMATION:id.equals("pinned_advancement")?Section.HUD:(id.equals("inventory_guard")||id.equals("nearby_access"))?Section.INVENTORY:dev.hudinfo.menu.MenuOptions.isMenu(id)?Section.SETTINGS:id.equals("item_tooltip") || id.endsWith("_info") || id.startsWith("equipment_") || id.startsWith("food_")
                ? Section.INFORMATION : Section.HUD;
            String title = dev.hudinfo.widget.WidgetOptions.custom(id)?app.customWidgets().name(draft,id):"hudinfo.module." + id;
            targets.add(new Target("component." + id, section, title, Route.COMPONENT, id, 0, null, id.equals("block_info") ? "block info блок інформація бджоли мед"
                : id.equals("interaction_info") ? "interaction break mining furnace smoker brewing villager merchant trading взаємодія руйнування піч зілля селянин торгівля"
                : id.equals("environment_info") ? "environment biome dimension weather moon light довкілля біом вимір погода місяць освітлення" : id));
            if(!id.equals("item_tooltip"))properties(targets, "component." + id, section, title, Route.COMPONENT, id, id, IndicatorStyle.supported(id));
        }
        if (includeFields) for(var property:MenuBindings.properties())if(property.available().test(draft))targets.add(property.target());
        for(String owner:dev.hudinfo.config.SharedTargetPlacement.IDS.stream().sorted().toList())targets.add(new Target("component."+owner+".field.target.shared",Section.INFORMATION,"hudinfo.module."+owner,Route.COMPONENT,owner,0,"hudinfo.target.shared","shared target card panel anchor спільна панель цілі якір"));
        if (includeFields) for(var field:StudioCanvasRoutes.fields(draft))targets.add(field.target());
        boolean browser = dev.hudinfo.config.ContainerBrowserOptions.read(inventory == null ? null : inventory.settings).enabled();
        targets.removeIf(t->!available(draft,t,browser));
        return List.copyOf(targets);
    }

    private static boolean available(HudConfig draft, Target target, boolean browser) {
        if(target.id().equals("container.storage_27.inherit")){var m=draft.modules.get("inventory_ui");var local=dev.hudinfo.vanilla.StatusOptions.child(ContainerScreenOptions.section(m==null?null:m.settings),"storage_27");return local!=null&&!local.isEmpty();}
        if(target.route()==Route.EFFECT&&target.focus()!=null){var m=draft.modules.get("effect_info");var mode=dev.hudinfo.config.EffectOptions.read(m==null?null:m.settings).mode();
            if(java.util.Set.of("hudinfo.effect.option.showNames","hudinfo.effect.option.showDurationBars").contains(target.focus()))return mode==dev.hudinfo.config.EffectOptions.Mode.DETAILED;
            if("hudinfo.effect.option.showLevels".equals(target.focus()))return mode!=dev.hudinfo.config.EffectOptions.Mode.MINIMAL;}
        if("hudinfo.crop.assumed_speed".equals(target.focus())){var m=draft.modules.get("crop_info");return dev.hudinfo.config.CropOptions.read(m==null?null:m.settings).estimateMode()==dev.hudinfo.config.CropOptions.EstimateMode.CUSTOM;}
        if(browser&&target.focus()!=null&&(target.route()==Route.PREVIEW&&java.util.Set.of("hudinfo.preview.option.tooltip","hudinfo.preview.option.scale","hudinfo.preview.option.mode").contains(target.focus())||target.route()==Route.INTERACTION&&java.util.Set.of("hudinfo.container.option.scale","hudinfo.container.option.x","hudinfo.container.option.y").contains(target.focus())))return false;
        return true;
    }

    private static void pageFields(List<Target> targets, String owner, Route route, String title, String aliases,
            List<String> pages) {
        for (int page = 0; page < pages.size(); page++) {
            for (String property : pages.get(page).split(" ")) {
                if (property.isBlank()) continue;
                String field = property.substring(property.lastIndexOf('.') + 1);
                String keywords = field.replaceAll("([a-z])([A-Z])", "$1 $2").replace('_', ' ');
                targets.add(item(owner + ".field." + property, route == Route.PREVIEW ? Section.CONTAINERS : Section.INFORMATION, title, route, null, page,
                    "hudinfo." + property, aliases + " " + keywords));
            }
        }
    }
    private static void properties(List<Target> targets, String id, Section section, String title, Route route,
            String context, String aliases, boolean indicator) {
        targets.add(new Target(id + ".enabled", section, title, route, context, 0, route == Route.NATIVE_COMPONENT ? "hudinfo.studio.field.adapter" : "hudinfo.enabled", aliases + " enabled visibility увімкнути видимість"));
        targets.add(new Target(id + ".scale", section, title, route, context, 0, "hudinfo.scale", aliases + " scale масштаб"));
        targets.add(new Target(id + ".anchor", section, title, route, context, 0, "hudinfo.anchor", aliases + " anchor якір"));
        targets.add(new Target(id + ".position_x", section, title, route, context, 0, "hudinfo.vanilla.x", aliases + " position x horizontal положення горизонталь"));
        targets.add(new Target(id + ".position_y", section, title, route, context, 0, "hudinfo.vanilla.y", aliases + " position y vertical положення вертикаль"));
        if (route == Route.COMPONENT || indicator)
            targets.add(new Target(id + ".opacity", section, title, route, context, 0, "hudinfo.opacity", aliases + " opacity transparency прозорість"));
        if (indicator) {
            targets.add(new Target(id + ".style", section, title, route, context, 0, "hudinfo.indicator.mode", aliases + " indicator style індикатор стиль"));
            targets.add(new Target(id + ".color", section, title, route, context, 0, "hudinfo.indicator.color", aliases + " color colour колір індикатор"));
        }
    }
    private StudioSettings() {}
}