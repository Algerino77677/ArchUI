package dev.hudinfo.ui;

import com.google.gson.*;
import dev.hudinfo.config.*;
import dev.hudinfo.vanilla.*;
import java.util.*;
import net.minecraft.network.chat.Component;

/** Value provenance follows a leaf's real owner; screen location is not a value source. */
final class StudioSources {
    record ResolvedValue(JsonElement value, StudioBindings.Source source, StudioProperties.Availability availability) {
        ResolvedValue(JsonElement value, StudioBindings.Source source) {
            this(value, source, StudioProperties.Availability.EDITABLE);
        }
    }
    record ResolvedChange(String id, PreviewSession.Change storage, ResolvedValue before, ResolvedValue after,
                          boolean resolverVerified) {}

    // The paths below are fixed by the same schema as the controls. Only descriptors are shared.
    // Never retain a screen, a language, a draft, an effective value, or a user-supplied path.
    private static final class Paths {
        record Inventory(boolean creative, StudioInventoryBindings.Field field, StudioBindings.Binding binding) {}
        static final Map<String, StudioProperties.Property<?>> PROPERTIES;
        static final Map<String, StudioBindings.Binding> STYLES, PANELS;
        static final Map<String, String> STYLE_OWNER;
        static final Map<String, Inventory> INVENTORY;
        static {
            var properties = new HashMap<String, StudioProperties.Property<?>>();
            for (var p : StudioProperties.ALL) properties.putIfAbsent(p.storagePath(),p);
            PROPERTIES = Map.copyOf(properties);

            var owners = new ArrayList<String>();
            owners.add("global");
            owners.addAll(StudioBindings.MODULES);
            for (var part : VanillaPart.values()) owners.add("native."+part.id);
            var styles = new HashMap<String, StudioBindings.Binding>();
            var ownerByPath = new HashMap<String, String>();
            for (String owner : owners) for (var b : StudioBindings.styles(owner)) {
                styles.putIfAbsent(b.path(),b);
                if (!"global".equals(owner)) ownerByPath.putIfAbsent(b.path(),owner);
            }
            STYLES = Map.copyOf(styles);
            STYLE_OWNER = Map.copyOf(ownerByPath);

            var panels = new HashMap<String, StudioBindings.Binding>();
            for (var part : VanillaPart.values()) if (part.panel())
                for (var b : StudioPanelBindings.fields(part)) panels.putIfAbsent(b.path(),b);
            PANELS = Map.copyOf(panels);

            var inventory = new HashMap<String, Inventory>();
            for (boolean creative : new boolean[]{false,true}) for (var field : StudioInventoryBindings.FIELDS) {
                var b = StudioInventoryBindings.binding(creative,field);
                if (creative == b.path().startsWith("modules.inventory_ui.settings.creative."))
                    inventory.putIfAbsent(b.path(),new Inventory(creative,field,b));
            }
            INVENTORY = Map.copyOf(inventory);
        }
    }

    static List<ResolvedChange> resolveChanges(JsonElement previous, JsonElement next, List<PreviewSession.Change> changes) {
        if (!(previous instanceof JsonObject left) || !(next instanceof JsonObject right)
                || !left.has("modules") || !right.has("modules")) return List.of();
        var before = ConfigDocument.read(left);
        var after = ConfigDocument.read(right);
        before.validate();
        after.validate();
        return changes.stream().map(change -> resolveChange(before, after, change)).toList();
    }

    private static ResolvedChange resolveChange(HudConfig before, HudConfig after, PreviewSession.Change change) {
        var path = change.path();
        var property = Paths.PROPERTIES.get(path);
        if (property != null) {
            var old = property.resolve(before);
            var next = property.resolve(after);
            return new ResolvedChange(property.id(), change, resolved(old), resolved(next), true);
        }
        var oldBinding = bindingForPath(before, path);
        var newBinding = bindingForPath(after, path);
        if (oldBinding == null) oldBinding = newBinding;
        if (newBinding == null) newBinding = oldBinding;
        if (oldBinding != null) return new ResolvedChange(newBinding.id(), change,
            bindingValue(before, oldBinding), bindingValue(after, newBinding), true);
        if (path.startsWith("modules.") && path.contains(".layout.") && !path.startsWith("modules.inventory_ui.")) {
            return new ResolvedChange(path, change, layoutValue(before, path), layoutValue(after, path), true);
        }
        var oldCanvas = StudioEffectiveOptions.resolve(before, path);
        var newCanvas = StudioEffectiveOptions.resolve(after, path);
        if (oldCanvas != null && newCanvas != null)
            return new ResolvedChange(path, change, oldCanvas, newCanvas, true);
        var oldSource = change.before() == null ? StudioBindings.Source.DEFAULT : storedScope(change.scope());
        var newSource = change.after() == null ? StudioBindings.Source.DEFAULT : storedScope(change.scope());
        return new ResolvedChange(path, change, new ResolvedValue(change.before(), oldSource,
            StudioProperties.Availability.UNSUPPORTED_IN_CURRENT_MODE),
            new ResolvedValue(change.after(), newSource, StudioProperties.Availability.UNSUPPORTED_IN_CURRENT_MODE), false);
    }

    private static ResolvedValue bindingValue(HudConfig config, StudioBindings.Binding binding) {
        var source = binding.source().apply(config);
        var value = binding.read().apply(config);
        // An editor may show Inherit, but the runtime receives a concrete theme.
        if (binding.path().endsWith(".themeOverride") && source == StudioBindings.Source.GLOBAL)
            value = GSON.toJsonTree(config.theme);
        return new ResolvedValue(value, source, bindingAvailable(config, binding.path())
            ? StudioProperties.Availability.EDITABLE : StudioProperties.Availability.UNSUPPORTED_IN_CURRENT_MODE);
    }

    private static boolean bindingAvailable(HudConfig config, String path) {
        var owner = Paths.STYLE_OWNER.get(path);
        if (owner != null) return StudioBindings.applicable(config,owner,path.substring(path.lastIndexOf('.')+1));
        var inventory = Paths.INVENTORY.get(path);
        return inventory == null || StudioInventoryBindings.available(config,inventory.creative(),inventory.field());
    }

    private static ResolvedValue layoutValue(HudConfig config, String path) {
        String[] keys = path.split("[.]", 4);
        var module = config.modules.get(keys[1]);
        if (module == null) return new ResolvedValue(null, StudioBindings.Source.DEFAULT);
        if (keys[3].equals("group")) return module.layout.group == null
            ? new ResolvedValue(new JsonPrimitive(0), StudioBindings.Source.DEFAULT)
            : new ResolvedValue(new JsonPrimitive(module.layout.group), StudioBindings.Source.LOCAL);
        return new ResolvedValue(StudioInventoryBindings.value(GSON.toJsonTree(module.layout).getAsJsonObject(), keys[3]),
            StudioBindings.Source.LOCAL);
    }

    private static final Gson GSON = new Gson();
    private static ResolvedValue resolved(StudioProperties.Effective<?> value) {
        return new ResolvedValue(GSON.toJsonTree(value.value()), switch (value.source()) {
            case GLOBAL -> StudioBindings.Source.GLOBAL;
            case GROUP -> StudioBindings.Source.GROUP;
            case LOCAL -> StudioBindings.Source.LOCAL;
            case INHERITED -> StudioBindings.Source.DEFAULT;
        }, value.availability());
    }

    private static StudioBindings.Source storedScope(PreviewSession.Scope scope) {
        return switch (scope) {
            case GLOBAL -> StudioBindings.Source.GLOBAL;
            case GROUP -> StudioBindings.Source.GROUP;
            case LOCAL -> StudioBindings.Source.LOCAL;
        };
    }

    static StudioBindings.Binding bindingForPath(HudConfig config, String path) {
        var style = Paths.STYLES.get(path);
        if (style != null) return style;

        if(path.startsWith("modules.")) {
            String owner=path.split("[.]",3)[1];
            var candidates=new java.util.ArrayList<StudioBindings.Binding>();
            if(owner.startsWith("equipment_"))candidates.addAll(StudioBindings.equipment(owner));
            if(owner.equals("block_info")||owner.equals("entity_info"))candidates.addAll(InformationBindings.fields(owner));
            if(owner.equals("block_info")&&path.contains(".infoCardStyle."))
                for(String scope:java.util.List.of("LOCAL","GROUP"))candidates.addAll(InfoCardBindings.fields(scope));
            if(dev.hudinfo.menu.MenuOptions.isMenu(owner)){
                for(String scope:java.util.List.of("LOCAL","GROUP"))candidates.addAll(MenuBindings.fields(owner,scope));
                for(var item:dev.hudinfo.menu.MenuOptions.buttons(owner))candidates.addAll(MenuBindings.buttons(owner,item.role()));
            }
            for(var binding:candidates)if(binding.path().equals(path))return binding;
        }
        String prefix = "modules.inventory_ui.settings.containers.";
        if (path.startsWith(prefix)) {
            var scope = path.substring(prefix.length()).split("[.]", 4);
            boolean group = scope[0].equals("groups");
            if (scope.length < (group ? 3 : 2)) return null;
            var adapters = dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.all();
            var adapter = adapters.stream().filter(d -> group ? d.group().equals(scope[1]) : d.id().equals(scope[0]))
                .findFirst().orElse(null);
            if (adapter == null) return null;
            for (var field : StudioContainerBindings.fields(adapter.id(), group)) {
                var binding = StudioContainerBindings.binding(config, adapter.id(), group, field);
                if (binding.path().equals(path)) return binding;
            }
            return null;
        }
        if (path.startsWith("vanillaHud.")) return Paths.PANELS.get(path);
        if (path.startsWith("indicatorTheme.nativePanelGroups.")) {
            // A panel may have moved to a different group in either side of this edit.
            for (var part : VanillaPart.values()) if (part.panel()) {
                int id = NativePanelOptions.read(config,part).integer("group");
                for (var b : StudioPanelBindings.groupFields(part,id)) if (b.path().equals(path)) return b;
            }
        }
        var inventory = Paths.INVENTORY.get(path);
        return inventory == null ? null : inventory.binding();
    }

    static StudioBindings.Binding binding(StudioSettings.Target t,HudConfig d) {
        String focus=t.focus();if(focus==null)return null;
        if(t.route()==StudioSettings.Route.NATIVE_COMPONENT&&VanillaPart.valueOf(t.context()).panel())return StudioPanelBindings.fields(VanillaPart.valueOf(t.context())).stream().filter(b->b.control().equals(focus)).findFirst().orElse(null);
        String owner=t.route()==StudioSettings.Route.NATIVE_COMPONENT?"native."+VanillaPart.valueOf(t.context()).id:t.context();
        if(owner!=null&&(owner.equals("global")||StudioBindings.MODULES.contains(owner)||owner.startsWith("native."))){
            String key=focus.startsWith("hudinfo.indicator.")?focus.substring(18):focus.startsWith("hudinfo.studio.inherit_")?focus.substring(23):null;
            if(key!=null)for(var b:StudioBindings.styles(owner))if(b.control().equals("hudinfo.indicator."+key))return b;
        }
        if(owner!=null&&(t.route()==StudioSettings.Route.EQUIPMENT || t.route()==StudioSettings.Route.COMPONENT&&owner.startsWith("equipment_")))for(var b:StudioBindings.equipment(owner))if(b.control().equals(focus))return b;
        if(t.route()==StudioSettings.Route.CONTAINER||t.route()==StudioSettings.Route.CONTAINER_COMPONENT){
            boolean group=t.context().startsWith("group:");String id=t.context().replace("group:","");
            for(var field:StudioContainerBindings.fields(id,group))if(field.control().equals(focus))return StudioContainerBindings.binding(d,id,group,field);
        }
        if(t.route()==StudioSettings.Route.INVENTORY||t.route()==StudioSettings.Route.INVENTORY_COMPONENT){
            for(var field:StudioInventoryBindings.FIELDS)if(field.control().equals(focus))return StudioInventoryBindings.binding("creative".equals(t.context()),field);
        }
        return null;
    }
    static Component scope(StudioSettings.Target target,HudConfig draft) {
        if(target.route()==StudioSettings.Route.PROFILES)return Component.translatable("hudinfo.studio.scope.profile");
        if(target.route()==StudioSettings.Route.CONTROLS)return Component.translatable("hudinfo.studio.scope.minecraft");
        if (target.id().equals(StudioProperties.BLOCK_MODE.id())) return label(StudioProperties.BLOCK_MODE.resolve(draft).source() == StudioProperties.Source.LOCAL ? StudioBindings.Source.LOCAL : StudioBindings.Source.DEFAULT);
        for (var property : StudioProperties.ENVIRONMENT) {
            if (target.id().equals(property.id())) return label(property.resolve(draft).source() == StudioProperties.Source.LOCAL
                ? StudioBindings.Source.LOCAL : StudioBindings.Source.DEFAULT);
        }
        var binding=binding(target,draft);if(binding!=null)return label(bindingValue(draft,binding).source());
        String path=path(target,draft);if(path==null)return label(StudioBindings.Source.GLOBAL);
        var effective = StudioEffectiveOptions.resolve(draft, path);
        return label(effective == null ? source(draft,path) : effective.source());
    }
    static Component label(StudioBindings.Source source){return Component.translatable("hudinfo.studio.scope."+(source==StudioBindings.Source.DEFAULT?"inherited":source.name().toLowerCase(Locale.ROOT)));}
    static StudioBindings.Source source(HudConfig draft,String path){
        var doc=ConfigDocument.write(draft);
        if(StudioInventoryBindings.value(doc,path)!=null)return path.contains(".containers.groups.")?StudioBindings.Source.GROUP:path.startsWith("modules.")||path.startsWith("vanillaHud.")?StudioBindings.Source.LOCAL:StudioBindings.Source.GLOBAL;
        String prefix="modules.inventory_ui.settings.containers.";
        if(path.startsWith(prefix)&&!path.startsWith(prefix+"groups.")){
            String rest=path.substring(prefix.length());int dot=rest.indexOf('.');String id=rest.substring(0,dot),leaf=rest.substring(dot+1);
            if(StudioInventoryBindings.value(doc,prefix+"groups."+StudioContainerBindings.group(id)+"."+leaf)!=null)return StudioBindings.Source.GROUP;
            if((leaf.startsWith("containerPreview.")||leaf.startsWith("panelThemes."))&&StudioInventoryBindings.value(doc,"modules.inventory_ui.settings."+leaf)!=null)return StudioBindings.Source.GLOBAL;
        }
        if(path.startsWith(prefix+"groups.")){String rest=path.substring((prefix+"groups.").length());String leaf=rest.substring(rest.indexOf('.')+1);if((leaf.startsWith("containerPreview.")||leaf.startsWith("panelThemes."))&&StudioInventoryBindings.value(doc,"modules.inventory_ui.settings."+leaf)!=null)return StudioBindings.Source.GLOBAL;}
        String creative="modules.inventory_ui.settings.creative.";
        if(path.startsWith(creative)){String leaf=path.substring(creative.length());if((leaf.startsWith("containerPreview.")||leaf.startsWith("panelThemes."))&&StudioInventoryBindings.value(doc,"modules.inventory_ui.settings."+leaf)!=null)return StudioBindings.Source.GLOBAL;}
        if(path.endsWith(".themeOverride"))return StudioBindings.Source.GLOBAL;
        return StudioBindings.Source.DEFAULT;
    }
    static String path(StudioSettings.Target t,HudConfig d){
        var binding=binding(t,d);if(binding!=null)return binding.path();
        var registered = StudioProperties.ALL.stream().filter(property -> property.id().equals(t.id())).findFirst();
        if (registered.isPresent()) return registered.get().storagePath();
        if(t.focus()==null)return null;String key=t.focus();
        if(key.equals("hudinfo.target.shared"))return "modules.block_info.settings.targetPlacement.shared";
        if(dev.hudinfo.config.SharedTargetPlacement.active(d,t.context())&&java.util.Set.of("hudinfo.anchor","hudinfo.vanilla.x","hudinfo.vanilla.y").contains(key))return "modules.block_info.settings.targetPlacement."+(key.equals("hudinfo.anchor")?"anchor":key.endsWith(".x")?"x":"y");
        if (t.id().equals("inventory.layout.field.composition_scale"))
            return "modules.inventory_ui.settings.presentation.nativeWidgets.surface.scale";
        if(t.route()==StudioSettings.Route.INVENTORY_LAYOUT)return StudioCanvasRoutes.fields(d).stream().filter(f->f.target().id().equals(t.id())).map(StudioCanvasRoutes.Field::path).findFirst().orElse(null);
        if(t.route()==StudioSettings.Route.INVENTORY&&key.startsWith("@category:"))return "modules.inventory_ui.settings."+("creative".equals(t.context())?"creative.":"")+"disabledCategories";
        if(t.route()==StudioSettings.Route.MODULES && key.startsWith("hudinfo.module.")) return "modules."+key.substring("hudinfo.module.".length())+".enabled";
        if(t.route()==StudioSettings.Route.NATIVE_COMPONENT){
            String prefix="vanillaHud."+VanillaPart.valueOf(t.context()).id+".";
            if (key.startsWith("hudinfo.vital.") && dev.hudinfo.vanilla.VitalOptions.FIELDS.contains(key.substring("hudinfo.vital.".length())))
                return prefix+"status.vital."+key.substring("hudinfo.vital.".length());
            String leaf=switch(key){case "hudinfo.studio.field.adapter"->"enabled";case "hudinfo.vanilla.visible"->"visible";case "hudinfo.scale"->"scale";case "hudinfo.anchor"->"anchor";case "hudinfo.vanilla.x"->"x";case "hudinfo.vanilla.y"->"y";case "hudinfo.opacity"->"status.theme.opacity";case "hudinfo.indicator.group"->"status.layout.group";case "hudinfo.status.toughness_option"->"status.behavior.toughness";case "hudinfo.status.saturation"->"status.behavior.saturationUnavailable";default->key.startsWith("hudinfo.status.")&&!key.endsWith("reset")?"status.behavior."+key.substring(15):null;};return leaf==null?null:prefix+leaf;
        }
        if(t.route()==StudioSettings.Route.COMPONENT&&!"global".equals(t.context())){
            String leaf=switch(key){case "hudinfo.enabled"->"enabled";case "hudinfo.scale"->"layout.scale";case "hudinfo.opacity"->"layout.opacity";case "hudinfo.anchor"->"layout.anchor";case "hudinfo.vanilla.x"->"layout.x";case "hudinfo.vanilla.y"->"layout.y";case "hudinfo.local_theme"->"themeOverride";case "hudinfo.fit_small"->"layout.fitSmallScreens";case "hudinfo.z_order"->"layout.zIndex";case "hudinfo.indicator.rule"->"context.rule";case "hudinfo.indicator.priority"->"context.priority";case "hudinfo.indicator.threshold"->"context.threshold";case "hudinfo.indicator.optional"->"context.optional";case "hudinfo.indicator.group"->"layout.group";case "hudinfo.food.mode"->"settings.displayMode";case "hudinfo.food.world_mode"->"settings.worldMode";default->key.startsWith("hudinfo.food.option.")?"settings."+key.substring(20):null;};return leaf==null?null:"modules."+t.context()+"."+leaf;
        }
        if(t.route()==StudioSettings.Route.THEME){String leaf=switch(key){case "hudinfo.theme.select"->"theme";case "hudinfo.background_opacity"->"customStyle.backgroundOpacity";case "hudinfo.text_opacity"->"customStyle.textOpacity";case "hudinfo.padding"->"customStyle.padding";case "hudinfo.text_scale"->"customStyle.textScale";case "hudinfo.border_width"->"customStyle.borderWidth";case "hudinfo.indicator_opacity"->"customStyle.indicatorOpacity";case "hudinfo.shadow"->"customStyle.textShadow";default->key.startsWith("hudinfo.color.")?"customStyle."+key.substring(14):null;};return leaf;}
        String prefix=null,leaf=null;
        if(t.route()==StudioSettings.Route.ENTITY){prefix="modules.entity_info.settings.";leaf=switch(key){case "hudinfo.entity.mode"->"displayMode";case "hudinfo.entity.maximum_distance"->"maximumDistance";case "hudinfo.entity.hide_delay"->"hideDelay";default->key.startsWith("hudinfo.entity.option.")?key.substring(22):null;};}
        if(t.route()==StudioSettings.Route.EFFECT){prefix="modules.effect_info.settings.";leaf=switch(key){case "hudinfo.effect.displayMode"->"displayMode";case "hudinfo.effect.direction"->"direction";case "hudinfo.effect.sorting"->"sorting";case "hudinfo.effect.columns"->"columns";case "hudinfo.effect.spacing"->"spacing";case "hudinfo.effect.maximum"->"maximumVisible";case "hudinfo.effect.threshold"->"warningThreshold";default->key.startsWith("hudinfo.effect.option.")?key.substring(22):null;};}
        if(t.route()==StudioSettings.Route.CROP){prefix="modules.crop_info.settings.";leaf=switch(key){case "hudinfo.crop.mode"->"displayMode";case "hudinfo.crop.maximum_distance"->"maximumDistance";case "hudinfo.crop.hide_delay"->"hideDelay";case "hudinfo.crop.estimate_mode"->"estimateMode";case "hudinfo.crop.assumed_speed"->"assumedRandomTickSpeed";case "hudinfo.crop.assumptions_option"->"showAssumptions";default->key.startsWith("hudinfo.crop.option.")?key.substring(20):null;};}
        if(t.route()==StudioSettings.Route.PREVIEW){prefix="modules.inventory_ui.settings.containerPreview.";leaf=key.equals("hudinfo.enabled")?"enabled":key.startsWith("hudinfo.preview.option.")?key.substring(23):key.equals("hudinfo.browser.default_order")?"browser.order":null;}
        if(t.route()==StudioSettings.Route.INTERACTION){prefix="modules.inventory_ui.settings.containerInteraction.";leaf=key.startsWith("hudinfo.container.option.")?key.substring(25):null;}
        if(prefix!=null&&leaf!=null)return prefix+leaf;
        if(t.route()==StudioSettings.Route.BROWSER_COMPONENT)return switch(key){case "hudinfo.browser.enabled"->"modules.inventory_ui.settings.containerPreview.browser.enabled";case "hudinfo.browser.navigation"->"modules.inventory_ui.settings.containerPreview.browser.navigation";case "hudinfo.browser.visibility.hover"->"modules.inventory_ui.settings.containerPreview.browser.hover";case "hudinfo.browser.visibility.pinned"->"modules.inventory_ui.settings.containerPreview.browser.pinned";default->null;};
        return null;
    }
    private StudioSources(){}
}
