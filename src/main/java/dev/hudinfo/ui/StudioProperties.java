package dev.hudinfo.ui;

import com.google.gson.JsonObject;
import dev.hudinfo.config.EquipmentOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.config.PointerOptions;
import dev.hudinfo.studio.IndicatorStyle;
import dev.hudinfo.vanilla.StatusOptions;
import dev.hudinfo.vanilla.VanillaPart;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** Describes existing bindings on an editor draft. The option owners still resolve and validate stored data. */
final class StudioProperties {
    enum Source { GLOBAL, GROUP, LOCAL, INHERITED }
    enum Domain { PROVIDER, GEOMETRY, STYLE }
    enum Availability { EDITABLE, UNSUPPORTED_IN_CURRENT_MODE }
    record Effective<T>(String id, String owner, T value, Source source, Availability availability,
                        java.util.Set<Domain> invalidates) {}

    record Property<T>(StudioSettings.Target target, String storagePath, Class<T> type, String validator,
            Function<HudConfig,T> read, BiConsumer<HudConfig,T> write, Predicate<HudConfig> available,
            Function<HudConfig,Source> source, java.util.function.Consumer<HudConfig> inherit) {
        String id() { return target.id(); }
        Effective<T> resolve(HudConfig config) {
            var resolvedSource = source == null ? storagePath.startsWith("modules.")
                ? StudioSources.source(config, storagePath) == StudioBindings.Source.LOCAL ? Source.LOCAL : Source.INHERITED
                : Source.GLOBAL : source.apply(config);
            var domains = storagePath.contains(".settings.") ? java.util.Set.of(Domain.PROVIDER, Domain.GEOMETRY)
                : java.util.Set.of(Domain.STYLE, Domain.GEOMETRY);
            return new Effective<>(id(), target.context(), read.apply(config), resolvedSource,
                available.test(config) ? Availability.EDITABLE : Availability.UNSUPPORTED_IN_CURRENT_MODE, domains);
        }
        void reset(HudConfig config) {
            if (inherit == null) throw new IllegalStateException("No leaf reset for " + id());
            inherit.accept(config);
        }
    }

    private static final String GLOBAL = "global";
    private static final String MAIN_HAND = "equipment_main_hand";
    private static final Predicate<HudConfig> ALWAYS = draft -> true;

    static final Property<Boolean> MAIN_HAND_NUMBERS = equipment("showNumbers", EquipmentOptions::showNumbers,
        "show numbers numbers числа показувати числа");
    static final Property<Boolean> MAIN_HAND_BAR = equipment("showDurabilityBar", EquipmentOptions::showDurabilityBar,
        "durability bar міцність смуга міцності");

    static final Property<Boolean> GLOBAL_REVERSE = new Property<>(
        new StudioSettings.Target("indicator.global.reverse", StudioSettings.Section.HUD, "hudinfo.indicator.global",
            StudioSettings.Route.INDICATOR, GLOBAL, 0, "hudinfo.indicator.reverse",
            "global indicator reverse напрямок індикатор глобальний інверсія"),
        "indicatorTheme.reverse", Boolean.class, "IndicatorStyle.normalize",
        draft -> globalStyle(draft).reverse(),
        (draft,value)->StudioBindings.style("global","reverse").set(draft,value), draft -> globalStyle(draft).bar(), null, null);

    static final Property<IndicatorStyle.Mode> ARMOR_STYLE = new Property<>(
        new StudioSettings.Target("native.armor.style", StudioSettings.Section.HUD, VanillaPart.ARMOR.key(),
            StudioSettings.Route.NATIVE_COMPONENT, VanillaPart.ARMOR.name(), 0, "hudinfo.indicator.mode",
            "armor armour indicator style броня броні стиль індикатор"),
        "vanillaHud.armor.status.theme.mode", IndicatorStyle.Mode.class, "StatusOptions.validate",
        draft -> StatusOptions.read(draft, VanillaPart.ARMOR).style().mode(),
        (draft, mode) -> {
            if (!StatusOptions.supported(VanillaPart.ARMOR, mode) || mode == IndicatorStyle.Mode.LEGACY)
                throw new IllegalArgumentException("Unsupported Armor style: " + mode);
            StatusOptions.edit(draft, VanillaPart.ARMOR, "theme").addProperty("mode", mode.name());
        }, ALWAYS,
        draft -> {
            var local = armorTheme(draft);
            if (local != null && local.has("mode")) return Source.LOCAL;
            return draft.indicatorTheme != null && draft.indicatorTheme.has("mode") ? Source.GLOBAL : Source.INHERITED;
        },
        draft -> {
            var local = armorTheme(draft);
            if (local != null) local.remove("mode");
        });

    static final Property<dev.hudinfo.config.BlockInfoOptions> BLOCK_MODE = new Property<>(
        new StudioSettings.Target("component.block_info.field.block_info.mode", StudioSettings.Section.INFORMATION,
            "hudinfo.module.block_info", StudioSettings.Route.COMPONENT, "block_info", 0, "hudinfo.block_info.mode",
            "block info display mode блок режим відображення"),
        "modules.block_info.settings.displayMode", dev.hudinfo.config.BlockInfoOptions.class, "BlockInfoOptions.read",
        draft -> dev.hudinfo.config.BlockInfoOptions.read(settings(draft, "block_info")),
        (draft, mode) -> draft.module("block_info").settings.addProperty("displayMode", mode.name()), ALWAYS,
        draft -> settings(draft, "block_info").has("displayMode") ? Source.LOCAL : Source.INHERITED,
        draft -> draft.module("block_info").settings.remove("displayMode"));

    static final Property<dev.hudinfo.config.EnvironmentOptions.Mode> ENVIRONMENT_MODE = environment(
        "displayMode", "mode", dev.hudinfo.config.EnvironmentOptions.Mode.class,
        dev.hudinfo.config.EnvironmentOptions::mode, (json, value) -> json.addProperty("displayMode", value.name()),
        "environment display mode довкілля режим відображення");
    static final Property<Boolean> ENVIRONMENT_BLOCK = environment(
        "blockLight", "showBlockLight", Boolean.class, dev.hudinfo.config.EnvironmentOptions::blockLight,
        (json, value) -> json.addProperty("blockLight", value), "block light світло блоків");
    static final Property<Boolean> ENVIRONMENT_SKY = environment(
        "skyLight", "showSkyLight", Boolean.class, dev.hudinfo.config.EnvironmentOptions::skyLight,
        (json, value) -> json.addProperty("skyLight", value), "sky light skylight світло неба");

    private static <T> Property<T> environment(String leaf, String control, Class<T> type,
            Function<dev.hudinfo.config.EnvironmentOptions,T> read, BiConsumer<JsonObject,T> write, String aliases) {
        String id = "environment_info";
        String key = "hudinfo.environment." + control;
        return new Property<>(new StudioSettings.Target("component." + id + ".field.environment." + control,
            StudioSettings.Section.INFORMATION, "hudinfo.module." + id, StudioSettings.Route.COMPONENT, id, 0, key, aliases),
            "modules." + id + ".settings." + leaf, type, "EnvironmentOptions.read",
            draft -> read.apply(dev.hudinfo.config.EnvironmentOptions.read(settings(draft, id))),
            (draft, value) -> write.accept(draft.module(id).settings, value), ALWAYS,
            draft -> settings(draft, id).has(leaf) ? Source.LOCAL : Source.INHERITED,
            draft -> draft.module(id).settings.remove(leaf));
    }

    static final List<Property<?>> ENVIRONMENT = List.of(ENVIRONMENT_MODE, ENVIRONMENT_BLOCK, ENVIRONMENT_SKY);

    static final Property<Boolean> WORLD_OFFERS = new Property<>(
        new StudioSettings.Target("component.interaction_info.world_offers", StudioSettings.Section.INFORMATION,
            "hudinfo.module.interaction_info", StudioSettings.Route.COMPONENT, "interaction_info", 0,
            "hudinfo.interaction.world_offers", "villager trades offers world селянин торги пропозиції"),
        "modules.interaction_info.settings.showWorldOffers", Boolean.class, "InteractionInfo.showWorldOffers",
        draft -> dev.hudinfo.interaction.InteractionInfo.showWorldOffers(draft.modules.get("interaction_info")),
        (draft, value) -> draft.module("interaction_info").settings.addProperty("showWorldOffers", value), ALWAYS,
        draft -> settings(draft, "interaction_info").has("showWorldOffers") ? Source.LOCAL : Source.INHERITED,
        draft -> draft.module("interaction_info").settings.remove("showWorldOffers"));

    static final List<Property<?>> POINTERS = pointers();

    private static List<Property<?>> pointers() {
        var result = new java.util.ArrayList<Property<?>>();
        for (String owner : List.of(PointerOptions.CROSSHAIR, PointerOptions.CURSOR)) {
            var cross = owner.equals(PointerOptions.CROSSHAIR);
            for (String field : cross
                    ? List.of("shape","size","thickness","gap","color","opacity","outline","contextual","contextMarks","friendly","hostile","neutral","player","block","visible")
                    : List.of("shape","size","color","opacity","outline","hover","pressed","visible")) {
                String key = "hudinfo.pointer." + field;
                var target = new StudioSettings.Target("component." + owner + ".field.pointer." + field,
                    StudioSettings.Section.HUD, "hudinfo.module." + owner,
                    StudioSettings.Route.COMPONENT, owner, 0, key, (cross ? "crosshair aim приціл " : "cursor pointer курсор ") + field);
                result.add(new Property<>(target, "vanillaHud." + owner + "." + field, com.google.gson.JsonElement.class,
                    "PointerOptions.read", draft -> pointerValue(PointerOptions.read(draft, owner), field),
                    (draft, value) -> PointerOptions.edit(draft, owner).add(field, value.deepCopy()),
                    draft -> pointerApplicable(PointerOptions.read(draft, owner), field),
                    draft -> {
                        var values = PointerOptions.section(draft, owner);
                        return values != null && values.has(field) ? Source.LOCAL : Source.INHERITED;
                    }, draft -> {
                        var values = PointerOptions.section(draft, owner);
                        if (values != null) values.remove(field);
                    }));
            }
        }
        return List.copyOf(result);
    }

    private static boolean pointerApplicable(PointerOptions options, String field) {
        if (field.equals("shape")||field.equals("visible")) return true;
        if (options.shape() == PointerOptions.Shape.VANILLA) return false;
        return switch (field) {
            case "gap", "thickness" -> options.shape() != PointerOptions.Shape.DOT;
            case "friendly", "hostile", "neutral", "player", "block", "contextMarks" -> options.contextual();
            default -> true;
        };
    }

    static com.google.gson.JsonPrimitive pointerValue(PointerOptions options, String field) {
        return switch (field) {
            case "shape" -> new com.google.gson.JsonPrimitive(options.shape().name());
            case "color" -> new com.google.gson.JsonPrimitive(options.color());
            case "friendly" -> new com.google.gson.JsonPrimitive(options.friendly());
            case "hostile" -> new com.google.gson.JsonPrimitive(options.hostile());
            case "neutral" -> new com.google.gson.JsonPrimitive(options.neutral());
            case "player" -> new com.google.gson.JsonPrimitive(options.player());
            case "block" -> new com.google.gson.JsonPrimitive(options.block());
            case "hover" -> new com.google.gson.JsonPrimitive(options.hover());
            case "pressed" -> new com.google.gson.JsonPrimitive(options.pressed());
            case "visible" -> new com.google.gson.JsonPrimitive(options.visible());
            case "contextual" -> new com.google.gson.JsonPrimitive(options.contextual());
            case "contextMarks" -> new com.google.gson.JsonPrimitive(options.contextMarks());
            case "outline" -> new com.google.gson.JsonPrimitive(options.outline());
            case "thickness" -> new com.google.gson.JsonPrimitive(options.thickness());
            case "gap" -> new com.google.gson.JsonPrimitive(options.gap());
            case "opacity" -> new com.google.gson.JsonPrimitive(options.opacity());
            default -> new com.google.gson.JsonPrimitive(options.size());
        };
    }

    static final List<Property<?>> ALL = all();
    private static List<Property<?>> all() {
        var result=new java.util.ArrayList<Property<?>>();
        result.addAll(List.of(MAIN_HAND_NUMBERS,MAIN_HAND_BAR,GLOBAL_REVERSE,ARMOR_STYLE,BLOCK_MODE));
        result.addAll(ENVIRONMENT);
        result.add(WORLD_OFFERS);
        result.addAll(POINTERS);
        result.addAll(InformationBindings.properties("entity_info"));result.addAll(InformationBindings.properties("block_info"));
        result.addAll(AdaptiveProperties.properties());
        result.addAll(TooltipBindings.properties());
        result.addAll(MenuBindings.properties());
        var seen=new java.util.HashSet<String>();result.forEach(p->seen.add(p.storagePath()));
        var owners=new java.util.ArrayList<>(StudioBindings.MODULES);owners.add("global");
        for(var part:VanillaPart.values())if(StatusOptions.supported(part))owners.add("native."+part.id);
        for(String owner:owners)for(var binding:StudioBindings.styles(owner))if(seen.add(binding.path())){
            boolean nativePart=owner.startsWith("native.");
            String id=nativePart?owner:owner.equals("global")?"indicator.global":"component."+owner;
            String title=nativePart?StudioBindings.part(owner).key():owner.equals("global")?"hudinfo.indicator.global":"hudinfo.module."+owner;
            var target=new StudioSettings.Target(id+".field."+binding.control().substring(8),StudioSettings.Section.HUD,title,
                nativePart?StudioSettings.Route.NATIVE_COMPONENT:StudioSettings.Route.COMPONENT,
                nativePart?StudioBindings.part(owner).name():owner,0,binding.control(),owner+" "+binding.control());
            result.add(new Property<>(target,binding.path(),com.google.gson.JsonElement.class,"IndicatorStyle / StatusOptions",
                binding.read(),binding.write(),draft -> StudioBindings.applicable(draft, owner, binding.path().substring(binding.path().lastIndexOf('.') + 1)),draft->switch(binding.source().apply(draft)){
                    case LOCAL->Source.LOCAL;case GLOBAL->Source.GLOBAL;default->Source.INHERITED;},binding.inherit()));
        }
        for(String owner:List.of("equipment_main_hand","equipment_off_hand","equipment_armor","equipment_info"))
            for(var binding:StudioBindings.equipment(owner))if(seen.add(binding.path())){
                String key=binding.path().substring(binding.path().lastIndexOf('.')+1);
                var target=new StudioSettings.Target(owner+".equipment."+key,StudioSettings.Section.INFORMATION,"hudinfo.module."+owner,
                    StudioSettings.Route.EQUIPMENT,owner,StudioBindings.equipmentPage(key),binding.control(),owner+" "+key);
                result.add(new Property<>(target,binding.path(),com.google.gson.JsonElement.class,"EquipmentOptions.read",
                    binding.read(),binding.write(),ALWAYS,draft->binding.source().apply(draft)==StudioBindings.Source.LOCAL?Source.LOCAL:Source.INHERITED,binding.inherit()));
            }
        return List.copyOf(result);
    }

    private static Property<Boolean> equipment(String key, Function<EquipmentOptions,Boolean> read, String aliases) {
        return new Property<>(
            new StudioSettings.Target("equipment.main_hand." + key, StudioSettings.Section.INFORMATION,
                "hudinfo.module." + MAIN_HAND, StudioSettings.Route.EQUIPMENT, MAIN_HAND, 0,
                "hudinfo.equipment.option." + key, "equipment main hand спорядження основна рука " + aliases),
            "modules." + MAIN_HAND + ".settings." + key, Boolean.class, "EquipmentOptions.read",
            draft -> {
                var module = draft.modules.get(MAIN_HAND);
                return read.apply(EquipmentOptions.read(module == null ? null : module.settings));
            },(draft,value)->StudioBindings.setEquipment(draft,MAIN_HAND,key,value), ALWAYS, null, null);
    }

    private static IndicatorStyle globalStyle(HudConfig draft) {
        return IndicatorStyle.read(draft.indicatorTheme, null, draft.indicatorLayout, null);
    }

    private static JsonObject armorTheme(HudConfig draft) {
        return StatusOptions.child(StatusOptions.section(draft, VanillaPart.ARMOR), "theme");
    }

    private static JsonObject settings(HudConfig config, String id) {
        var module = config.modules.get(id);
        return module == null ? new JsonObject() : module.settings;
    }

    private StudioProperties() {}
}