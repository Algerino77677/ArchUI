package dev.hudinfo.module;

import dev.hudinfo.config.HudConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ModuleRegistry {
    private static final Logger LOG = LoggerFactory.getLogger("HUDInfo/Modules");
    public record Descriptor(String id, String nameKey, String descriptionKey, boolean available) {}
    private final Map<String, InfoModule> modules = new LinkedHashMap<>();
    private final Map<String, Descriptor> catalog = new LinkedHashMap<>();
    private final List<HudElement> hud = new ArrayList<>();
    private final List<TooltipModule> tooltips = new ArrayList<>();
    private final List<TargetOverlay> targets = new ArrayList<>();
    private final List<ScreenWidgetModule> widgets = new ArrayList<>();
    private final Set<String> active = new LinkedHashSet<>();
    private final Set<String> failed = new LinkedHashSet<>();
    private java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> world = new java.lang.ref.WeakReference<>(null);
    private boolean hadWorld;
    private long worldEpoch;
    private long observedTick;
    public long worldEpoch() { return worldEpoch; }
    public long observedTick() { return observedTick; }

    private long topologyRevision;
    public long topologyRevision(){return topologyRevision;}
    public void registerExternal(HudElement module){if(!dev.hudinfo.widget.WidgetOptions.custom(module.id())||modules.containsKey(module.id()))throw new IllegalArgumentException("Invalid external widget identity");modules.put(module.id(),module);hud.add(module);topologyRevision++;}
    public void unregisterExternal(String id){if(!dev.hudinfo.widget.WidgetOptions.custom(id))throw new IllegalArgumentException("Not external");var m=modules.remove(id);if(m!=null){if(active.remove(id))disable(m,Minecraft.getInstance());hud.remove(m);failed.remove(id);topologyRevision++;}}
    public void reserve(String id) {
        if (catalog.containsKey(id)) throw new IllegalArgumentException("Duplicate module: " + id);
        catalog.put(id, new Descriptor(id, "hudinfo.module." + id, "hudinfo.module." + id + ".description", false));
    }
    public void register(InfoModule module) {
        String id = module.id();
        if (!id.matches("[a-z0-9_]+") || modules.containsKey(id)) throw new IllegalArgumentException("Invalid/duplicate module: " + id);
        modules.put(id, module);
        catalog.put(id, new Descriptor(id, module.nameKey(), module.descriptionKey(), true));
        if (module instanceof HudElement value) hud.add(value);
        if (module instanceof TooltipModule value) tooltips.add(value);
        if (module instanceof TargetOverlay value) targets.add(value);
        if (module instanceof ScreenWidgetModule value) widgets.add(value);
    }
    public List<Descriptor> catalog() { return List.copyOf(catalog.values()); }
    public List<HudElement> hud() { return Collections.unmodifiableList(hud); }
    public List<TooltipModule> tooltips() { return Collections.unmodifiableList(tooltips); }
    public List<TargetOverlay> targets() { return Collections.unmodifiableList(targets); }
    public List<ScreenWidgetModule> widgets() { return Collections.unmodifiableList(widgets); }
    public boolean failed(String id) { return failed.contains(id); }
    public boolean active(InfoModule module) { return active.contains(module.id()) && !failed(module.id()); }

    public void guard(InfoModule module, String phase, Runnable action) {
        if (failed(module.id())) return;
        try { action.run(); }
        catch (RuntimeException | LinkageError ex) {quarantine(module,phase,ex);}
    }
    private void quarantine(InfoModule module,String phase,Throwable ex) {
        if(failed.add(module.id()))
            LOG.error("Module '{}' failed during {} and is isolated until restart. Configuration was not changed.", module.id(), phase, ex);
    }
    private boolean wanted(InfoModule module,HudConfig config) {
        if(!config.enabled||failed(module.id()))return false;
        try{return module.enabled(config);}
        catch(RuntimeException|LinkageError ex){quarantine(module,"availability",ex);return false;}
    }
    private void releaseWorld() {
        for(var m:modules.values())try{m.onWorldLeave();}
        catch(RuntimeException|LinkageError ex){quarantine(m,"world leave",ex);}
    }

    public boolean observeWorld(Minecraft client) {
        var level = client == null ? null : client.level;
        boolean hasWorld = level != null;
        if (hadWorld != hasWorld || world.get() != level) {
            if (hadWorld) releaseWorld();
            hadWorld = hasWorld;
            world = new java.lang.ref.WeakReference<>(level);
            worldEpoch++;
            observedTick = 0;
            return true;
        }
        return false;
    }
    public void tick(Minecraft client, HudConfig config) {
        observeWorld(client);
        if(hadWorld) observedTick++;
// Preserve the transition that releases active modules, even when disabled mid-world.
if(!config.enabled && active.isEmpty())return;
        for (InfoModule module : modules.values()) {
            boolean wanted = wanted(module,config);
            if (!wanted && active.remove(module.id())) disable(module, client);
            if (wanted && active.add(module.id())) guard(module, "enable", () -> module.onEnable(client));
            if (active(module)) guard(module, "data update", () -> module.observe(client, config.module(module.id()), worldEpoch, observedTick));
        }
    }
    private void disable(InfoModule module, Minecraft client) {
        // Cleanup is attempted even for a quarantined module, once per active lifecycle.
        try { module.onDisable(client); }
        catch (RuntimeException | LinkageError ex) { LOG.error("Module '{}' cleanup failed", module.id(), ex); }
    }
    public void resourcesReloaded() {
        modules.values().forEach(m -> guard(m, "resource reload", m::onResourcesReloaded));
    }
    public void stop(Minecraft client) {
        observeWorld(null);
        for (InfoModule module : modules.values()) if (active.remove(module.id())) disable(module, client);
    }
}
