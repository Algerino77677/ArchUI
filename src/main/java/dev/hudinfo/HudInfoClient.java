package dev.hudinfo;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.config.ConfigStore;
import dev.hudinfo.hud.HudManager;
import dev.hudinfo.hud.HudGeometry.Bounds;
import dev.hudinfo.hud.HudLayoutPlan;
import dev.hudinfo.theme.NativeTypography;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.hudinfo.module.DemoHudElement;
import dev.hudinfo.module.ModuleRegistry;
import dev.hudinfo.theme.ThemeManager;
import dev.hudinfo.ui.ConfigScreen;
import dev.hudinfo.ui.SettingsScreen;
import dev.hudinfo.equipment.EquipmentInfo;
import dev.hudinfo.equipment.EquipmentHudElement;
import dev.hudinfo.entity.EntityInfo;
import dev.hudinfo.effect.EffectInfo;
import dev.hudinfo.food.FoodInfo;
import dev.hudinfo.food.FoodMeter;
import dev.hudinfo.crop.CropInfo;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import dev.hudinfo.inventory.container.PresentationLease;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HudInfoClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("HUDInfo");
    private final ModuleRegistry registry = new ModuleRegistry();
    private final ThemeManager themes = new ThemeManager();
    private ConfigStore configs;
    private dev.hudinfo.studio.ContentLibrary library;
    public dev.hudinfo.studio.ContentLibrary library(){return library;}
    private final dev.hudinfo.config.PreviewSession.Runtime hudPreview = new dev.hudinfo.config.PreviewSession.Runtime();
    private dev.hudinfo.studio.ProfileManager profiles;
    private dev.hudinfo.widget.WidgetRuntime customWidgets;
    public dev.hudinfo.widget.WidgetRuntime customWidgets(){return customWidgets;}
    private HudManager hud;
    private dev.hudinfo.vanilla.VanillaHud vanillaHud;
    public dev.hudinfo.vanilla.VanillaHud vanillaHud(){return vanillaHud;}
    public net.minecraft.network.chat.Component studioKeyLabel(){return settingsKey.getTranslatedKeyMessage();}
    public net.minecraft.network.chat.Component trialKeyLabel(){return trialReturnKey.getTranslatedKeyMessage();}
    /** Chat owns text input. Only the dedicated trial shortcut returns directly from that screen. */
    public Component chatTrialHint() {
        if (!trialReturnKey.isUnbound() && !trialReturnKey.saveString().startsWith("key.mouse."))
            return Component.translatable("hudinfo.studio.try_shared_key", trialKeyLabel());
        if (settingsKey.isUnbound() && trialReturnKey.isUnbound())
            return Component.translatable("hudinfo.studio.try_chat_unbound");
        var back = settingsKey.isUnbound() ? trialKeyLabel() : studioKeyLabel();
        return Component.translatable("hudinfo.studio.try_chat_close", back);
    }

    public net.minecraft.network.chat.Component hudTrialHint(){
        if (settingsKey.isUnbound() && trialReturnKey.isUnbound())
            return net.minecraft.network.chat.Component.translatable("hudinfo.studio.try_no_keys");
        var back = trialReturnKey.isUnbound() ? studioKeyLabel() : trialKeyLabel();
        if (settingsKey.isUnbound() || back.equals(studioKeyLabel()))
            return net.minecraft.network.chat.Component.translatable("hudinfo.studio.try_shared_key", back);
        return net.minecraft.network.chat.Component.translatable("hudinfo.studio.try_keys", back, studioKeyLabel());
    }
    public net.minecraft.network.chat.Component studioEntryHint(){
        return settingsKey.isUnbound()
            ? net.minecraft.network.chat.Component.translatable("hudinfo.menu.studio_entry_unbound")
            : net.minecraft.network.chat.Component.translatable("hudinfo.menu.studio_entry_help",studioKeyLabel());
    }
    private KeyMapping settingsKey;
    private KeyMapping trialReturnKey;
    private ConfigScreen hudTrial;
    private boolean trialReturnHeld;
    private String menuTrialId;
    private boolean trialSuspended;
    private record PausedTrial(java.lang.ref.WeakReference<net.minecraft.client.player.LocalPlayer> player, long revision) {}
    private PausedTrial pausedTrial;
    private TrialBadge trialBadge;
    private java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> trialLevel = new java.lang.ref.WeakReference<>(null);
    private KeyMapping containerModeKey;
    private EquipmentInfo equipment;
    private final dev.hudinfo.interaction.InteractionInfo interactionInfo = new dev.hudinfo.interaction.InteractionInfo();
    public dev.hudinfo.interaction.InteractionInfo interactionInfo() { return interactionInfo; }
    private final EntityInfo entityInfo = new EntityInfo();
    private final EffectInfo effectInfo = new EffectInfo();
    private static HudInfoClient instance;
    public static HudInfoClient instance() { return instance; }
    private FoodInfo foodInfo;
    private final FoodMeter foodMeter = new FoodMeter(this);
    public FoodMeter foodMeter() { return foodMeter; }
    private final dev.hudinfo.hud.MenuCursor menuCursor = new dev.hudinfo.hud.MenuCursor();
    private final dev.hudinfo.config.PointerOptions.Cache pointers = new dev.hudinfo.config.PointerOptions.Cache();
    public dev.hudinfo.hud.MenuCursor menuCursor() { return menuCursor; }
    public dev.hudinfo.config.PointerOptions pointer(String id) {
        return pointers.get(hudPreview.effective(configs).config(), id);
    }
    private final CropInfo cropInfo = new CropInfo();
    private dev.hudinfo.block.BlockInfo blockInfo;
    public dev.hudinfo.block.BlockInfo blockInfo() { return blockInfo; }
    private dev.hudinfo.inventory.InventoryInfo inventoryInfo;
    public dev.hudinfo.inventory.InventoryInfo inventoryInfo(){return inventoryInfo;}
    public boolean tryingSettings() { return hudTrial != null; }
    public ConfigStore configs() { return configs; }
    public dev.hudinfo.config.PreviewSession.Runtime hudPreview() { return hudPreview; }
    public ThemeManager themes() { return themes; }
    public dev.hudinfo.studio.ProfileManager profiles() { return profiles; }
    public ModuleRegistry registry() { return registry; }
    public HudManager hud() { return hud; }
    public EquipmentInfo equipment() { return equipment; }
    public EntityInfo entityInfo() { return entityInfo; }
    public EffectInfo effectInfo() { return effectInfo; }
    public FoodInfo foodInfo() { return foodInfo; }
    public CropInfo cropInfo() { return cropInfo; }

    @Override public void onInitializeClient() {
        instance = this;
        dev.hudinfo.ui.FancyMenuCompatibility.init();
        configs = new ConfigStore(FabricLoader.getInstance().getConfigDir().resolve("hudinfo.json"));
        configs.load();
        try{library=new dev.hudinfo.studio.ContentLibrary(FabricLoader.getInstance().getGameDir());library.initialize();configs.externalLibrary(library);}
        catch(java.io.IOException error){LOG.error("ArchUI content library unavailable;legacy/native presentation retained",error);}
        profiles = new dev.hudinfo.studio.ProfileManager(configs,()->java.util.Set.copyOf(Minecraft.getInstance().getResourcePackRepository().getSelectedIds()));
        vanillaHud=new dev.hudinfo.vanilla.VanillaHud(configs,themes);
        vanillaHud.previewRuntime(hudPreview);
        vanillaHud.register();
        equipment = new EquipmentInfo(configs);
        registry.register(equipment);
        registry.register(new dev.hudinfo.tooltip.TooltipPreview());
        registry.register(new EquipmentHudElement(equipment, EquipmentHudElement.Part.MAIN_HAND));
        registry.register(new EquipmentHudElement(equipment, EquipmentHudElement.Part.OFF_HAND));
        registry.register(new EquipmentHudElement(equipment, EquipmentHudElement.Part.ARMOR));
        registry.register(new DemoHudElement("demo_status", false));
        registry.register(new DemoHudElement("demo_target", true));
        for (String id : new String[]{"entity_info", "food_info", "effect_info", "crop_info"}) registry.reserve(id);
        registry.register(entityInfo);
        registry.register(effectInfo);
        foodInfo = new FoodInfo(configs);
        registry.register(foodInfo);

        registry.register(cropInfo);
        inventoryInfo=new dev.hudinfo.inventory.InventoryInfo(configs,themes,()->!registry.failed("inventory_ui"));
        registry.register(inventoryInfo);
        customWidgets=new dev.hudinfo.widget.WidgetRuntime(library,registry);
        customWidgets.tick(configs.current(),false);
        hud = new HudManager(registry, themes, configs, vanillaHud);
        hud.runtimeConfig(() -> hudPreview.effective(configs));
        blockInfo = new dev.hudinfo.block.BlockInfo(position -> {
            var client = Minecraft.getInstance();
            var snapshot = cropInfo.snapshot();
            return registry.active(cropInfo) && snapshot != null && snapshot.position() == position
                && !cropInfo.stale() && (client.gui.screen() instanceof dev.hudinfo.ui.StudioScreen ? cropInfo.visibleInStudio(client) : cropInfo.visible(client)) && hud.contextAllows(cropInfo, hudPreview.effective(configs).config(), false);
        });
        registry.register(blockInfo);
        registry.register(interactionInfo);
        for(String id:dev.hudinfo.menu.MenuOptions.IDS)registry.register(new dev.hudinfo.menu.MenuPreview(id));
        hud.interactionInfo(interactionInfo);
        registry.register(new dev.hudinfo.environment.EnvironmentInfo());
        var category = KeyMapping.Category.register(id("general"));
        dev.hudinfo.protection.InventoryProtection.keys(category);
        settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hudinfo.settings", InputConstants.KEY_F7, category));
        trialReturnKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hudinfo.trialReturn", InputConstants.KEY_F8, category));
        containerModeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hudinfo.containerMode", InputConstants.UNKNOWN.getValue(), category));
        inventoryInfo.presentationKey(containerModeKey);
        inventoryInfo.preview().browser().knownKey(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hudinfo.knownContents", InputConstants.UNKNOWN.getValue(), category)));
        inventoryInfo.preview().key(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hudinfo.pinPreview", InputConstants.KEY_P, category)));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            dev.hudinfo.inventory.container.PresentationLease.reconcileFocus(client);
            if(client.gui.screen()==null)inventoryInfo.prunePresentationReleases(client);
            boolean enabled = configs.current().enabled;
            if (hudTrial != null) {
                if (menuTrialId==null&&client.level == null || client.level != trialLevel.get()) finishHudTrial();
                else if (!enabled || !supportsHudTrialScreen(client)) suspendHudTrial(client);
                else if (pausedTrial != null && client.gui.screen() == null) resumeHudTrial(client);
            }
            dev.hudinfo.nearby.NearbyStations.tick(client);
            dev.hudinfo.advancement.AdvancementData.tick();
            dev.hudinfo.menu.NativeMenus.refresh();
            dev.hudinfo.chat.ChatPresentation.tick(client);
            dev.hudinfo.notification.NativeNotifications.tick(client);
            if(registry.observeWorld(client)){
                hud.clearRuntime();
                vanillaHud.resourcesReloaded();
                customWidgets.bindings.clear();
            }
            vanillaHud.tick(client);
            if(enabled)dev.hudinfo.interaction.ContainerKnowledge.tick();else dev.hudinfo.interaction.ContainerKnowledge.clear();
            inventoryInfo.preview().browser().tickKnown();
            dev.hudinfo.tooltip.TooltipPresentation.tick();
            if (client.level == null&&menuTrialId==null || !enabled) hudPreview.clear();
            var gameplay=hudPreview.effective(configs).config();
            customWidgets.tick(gameplay,client.gui.screen() instanceof ConfigScreen
                ||client.gui.screen() instanceof net.minecraft.client.gui.screens.ConfirmScreen);
            registry.tick(client,gameplay);
            registry.guard(inventoryInfo, "container preview", () -> {
                inventoryInfo.preview().syncPinBinding();
                if (enabled) inventoryInfo.preview().tick(client);
                else inventoryInfo.preview().suspend();
            });
            if (!enabled) hud.clearRuntime();
            dev.hudinfo.protection.InventoryProtection.lifecycle(client);
            // F8 is a contextual return shortcut,not another global settings mapping.
            boolean returnDown=hudTrial!=null&&trialReturnKey.isDown();
            // Queued native key clicks preserve taps shorter than one client tick. Outside Try they are only drained.
            while(trialReturnKey.consumeClick())if(hudTrial!=null&&client.gui.screen()==null&&!InputConstants.isKeyDown(InputConstants.KEY_F3))openSettings(client);
            if(returnDown&&!trialReturnHeld&&client.gui.screen()==null&&!InputConstants.isKeyDown(InputConstants.KEY_F3))openSettings(client);
            trialReturnHeld=returnDown;
            while (settingsKey.consumeClick()) if (client.gui.screen() == null) {
                boolean control = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                    || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
                boolean shift = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                    || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
                openSettings(client, control && shift);
            }
            // Open container screens own their key events. Drain global clicks without replaying
            // one after a close/reopen or a passEvents screen's already handled event.
            while(containerModeKey.consumeClick()){}
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            finishHudTrial();
            dev.hudinfo.interaction.MenuInteraction.clear();
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(client->HudElementRegistry.addLast(id("context_providers"),(graphics,delta)->{
            hud.renderDeferred(graphics);
            if (hudTrial != null && client.gui.screen() == null) drawTrialBadge(graphics, java.util.List.of());
        }));
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->dev.hudinfo.external.ContextProviders.clear());
        ClientLifecycleEvents.CLIENT_STOPPING.register(registry::stop);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> menuCursor.close());
        ClientTickEvents.END_CLIENT_TICK.register(client->menuCursor.tick(client,this));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> { finishHudTrial(); hudPreview.clear(); });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client->inventoryInfo.preview().close());
        // Draw first, then decide whether the existing vanilla effect layer has a complete replacement this frame.
        HudElementRegistry.attachElementBefore(VanillaHudElements.MOB_EFFECTS, id("information"), (graphics, delta) -> {
            if (!configs.current().enabled) return;
            Minecraft client = Minecraft.getInstance();
            effectInfo.beginFrame();
            if (!(client.gui.screen() instanceof ConfigScreen)) hud.render(graphics);
            if (client.level != null && client.player != null && !client.gui.hud.isHidden()) {
                var config = hudPreview.effective(configs).config();
                for (var module : registry.targets()) if (registry.active(module) && client.hitResult != null)
                    registry.guard(module, "target overlay", () -> module.renderTarget(graphics, client.hitResult, themes.resolve(config, config.module(module.id()))));
            }
        });
        HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, original -> (graphics, delta) -> {
            if(dev.hudinfo.vanilla.StudioNativeProjection.captureEffects(original,graphics,delta))return;
            if (!configs.current().enabled || !effectInfo.consumeVanillaReplacement(graphics, hudPreview.effective(configs).config(), registry.active(effectInfo))) original.extractRenderState(graphics, delta);
        });
        ItemTooltipCallback.EVENT.register((stack, context, flags, lines) -> {
            // Recipe search builds vanilla tooltip text on workers. GUI additions need the render thread.
            var client = Minecraft.getInstance();
            if (!client.isSameThread() || !configs.current().enabled) return;

            var screen = client.gui.screen();
            if (screen != null && inventoryInfo.supports(screen)
                    && dev.hudinfo.config.InventoryOptions.nativeItemTooltips(inventoryInfo.settings().settings)) {dev.hudinfo.tooltip.TooltipPresentation.capture(stack,lines);return;}
            if(dev.hudinfo.tooltip.TooltipPresentation.nativeInformation()){dev.hudinfo.tooltip.TooltipPresentation.capture(stack,lines);return;}
            if (lines.isEmpty() || stack.getOrDefault(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY,
                    net.minecraft.world.item.component.TooltipDisplay.DEFAULT).hideTooltip()) return;
            // The legacy preview still follows its surface and ownership rules.
            if (!(client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)
                    || inventoryInfo.creativeAvailable()) {
                registry.guard(inventoryInfo, "container preview tooltip", () -> inventoryInfo.preview().tooltip(stack, lines));
            }
            for (var module : registry.tooltips()) if (registry.active(module) && !(module.id().equals("food_info") && !dev.hudinfo.tooltip.TooltipPresentation.options().flag("showFood"))) registry.guard(module, "tooltip", () -> {
                var additions = new java.util.ArrayList<net.minecraft.network.chat.Component>();
                module.appendTooltip(stack, context, flags, themes.resolve(configs.current(), configs.current().module(module.id())), java.util.List.copyOf(lines), additions);
                lines.addAll(additions);
            });
            dev.hudinfo.tooltip.TooltipPresentation.augment(stack,lines);
            dev.hudinfo.tooltip.TooltipPresentation.capture(stack,lines);
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            // Native Inventory init can redirect synchronously to Creative. Ignore the obsolete outer init for every screen owner.
            if(client.gui.screen()!=screen)return;
            ScreenMouseEvents.allowMouseClick(screen).register((s,e)->{menuCursor.pressed(true);return true;});
            ScreenMouseEvents.allowMouseRelease(screen).register((s,e)->{menuCursor.pressed(false);return true;});
            ScreenEvents.afterForeground(screen).register((s,g,mx,my,d)->menuCursor.draw(client,this,s,g,mx,my));
            ScreenEvents.remove(screen).register(s->menuCursor.restore());
            dev.hudinfo.advancement.AdvancementPresentation.attach(screen);
            inventoryInfo.preview().browser().bindKnown(screen);
            dev.hudinfo.tooltip.TooltipPresentation.bind(screen);
            if (hudTrial != null && !supportsHudTrialScreen(client)) suspendHudTrial(client);
            ScreenKeyboardEvents.allowKeyPress(screen).register((current, event) -> {
                if (current != client.gui.screen() || current instanceof ConfigScreen
                        || current instanceof dev.hudinfo.ui.StudioScaleOwner || settingsKey.isUnbound()
                        || !event.hasControlDown() || !event.hasShiftDown() || !settingsKey.matches(event)) return true;
                openSettings(client, true);
                return false;
            });
            if(!(screen instanceof ConfigScreen))ScreenKeyboardEvents.allowKeyPress(screen).register((current,event)->{
                if(hudTrial!=null&&supportsHudTrialScreen(client)&&trialReturnKey.matches(event)&&event.modifiers()==0&&!InputConstants.isKeyDown(InputConstants.KEY_F3)){
                    trialReturnHeld=true;openSettings(client);return false;
                }
                return true;
            });
            dev.hudinfo.nearby.NearbyPanel.attach(screen);
            ScreenMouseEvents.allowMouseClick(screen).register(inventoryInfo::allowPresentationPress);
            ScreenMouseEvents.allowMouseDrag(screen).register((current,event,dx,dy)->inventoryInfo.allowPresentationDrag(event));
            ScreenMouseEvents.allowMouseRelease(screen).register((current,event)->inventoryInfo.allowPresentationRelease(event));
            if(screen.getClass()==net.minecraft.client.gui.screens.inventory.InventoryScreen.class)
                ScreenEvents.afterForeground(screen).register((current,graphics,mx,my,delta)->{
                    if (!configs.current().enabled) return;
                    var blocked = new java.util.ArrayList<Bounds>();
                    reserveSurvival(blocked, (AbstractContainerScreen<?>)current);
                    hud.renderInventory(graphics, blocked);
                });
            registry.guard(inventoryInfo,"container preview attach",()->inventoryInfo.preview().bind(screen));
            var station = screen instanceof AbstractContainerScreen<?> menu
                    && dev.hudinfo.interaction.StationInfo.station(menu) ? menu : null;
            var panel = station == null ? null : new dev.hudinfo.interaction.StationInfo();
            if (panel != null) {
                ScreenEvents.afterForeground(screen).register((current, graphics, mx, my, delta) ->
                        registry.guard(blockInfo, "station information", () ->
                                panel.render(client, station, graphics, hudPreview.effective(configs).config())));
            }
            if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container
                    && container.getMenu() instanceof net.minecraft.world.inventory.MerchantMenu
                    && dev.hudinfo.interaction.MenuInteraction.supports(container)) {
                var presentation = new dev.hudinfo.interaction.MenuCardBinding(container);
                ScreenEvents.afterForeground(screen).register((current, graphics, mx, my, delta) ->
                    registry.guard(interactionInfo, "menu information", () -> {
                        var config = hudPreview.effective(configs).config();
                        var settings = config.module(interactionInfo.id());
                        var reserved = new java.util.ArrayList<dev.hudinfo.inventory.preview.PreviewLayout.Rect>();
                        var adapter = dev.hudinfo.inventory.container.ContainerScreenAdapter.get(current);
                        if (adapter != null) reserved.addAll(adapter.informationObstacles());
                        var preview = inventoryInfo.preview();
                        if (preview.frame() != null) reserved.add(preview.frame().bounds());
                        else if (preview.card() != null) reserved.add(preview.card().bounds());
                        presentation.render(client, graphics, themes.resolve(config, settings), settings.layout.opacity,
                            config.enabled && settings.enabled, reserved);
                    }));
            }
            if(screen.getClass()==TitleScreen.class||screen.getClass()==PauseScreen.class)ScreenMouseEvents.allowMouseClick(screen).register((current,event)->dev.hudinfo.menu.NativeMenus.beforeInput(current));
            // Rebindable access at the title/pause screen without changing vanilla option menus.
            if (screen.getClass()==net.minecraft.client.gui.screens.advancements.AdvancementsScreen.class || screen instanceof TitleScreen || screen instanceof PauseScreen || screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen || dev.hudinfo.menu.ListScreens.id(screen)!=null) {
                ScreenKeyboardEvents.allowKeyPress(screen).register((current, event) -> {
                    if (settingsKey.matches(event)) { openSettings(client); return false; }
                    return true;
                });
                ScreenMouseEvents.allowMouseClick(screen).register((current, event) -> {
                    if (settingsKey.matchesMouse(event)) {
                        openSettings(client, event.hasControlDown() && event.hasShiftDown());
                        return false;
                    }
                    return true;
                });
            }
            for (var module : registry.widgets()) {
                registry.guard(module, "screen attach", () -> {
                    if (!registry.active(module) || !module.supports(screen)) return;
                    module.attach(screen);
                    ScreenEvents.remove(screen).register(current -> registry.guard(module, "screen detach", () -> module.detach(current)));
                    // 26.3 afterExtract runs AFTER extractDeferredElements; widgets must submit
                    // standard item/tooltips in the foreground phase so Minecraft can draw them.
                    ScreenEvents.afterForeground(screen).register((current, graphics, mx, my, delta) -> {
                        if (registry.active(module)) registry.guard(module, "screen widget", () -> module.renderWidget(current, graphics,
                            themes.resolve(configs.current(), configs.current().module(module.id())), mx, my));
                    });
                });
            }
            inventoryInfo.preview().browser().attachKnownEntry(screen);
            ScreenEvents.afterForeground(screen).register((v, g, mx, my, d) -> {
                inventoryInfo.preview().browser().renderKnown(v, g, mx, my, d);
                if (hudTrial != null && menuTrialId == null && client.gui.screen() == v
                        && v instanceof AbstractContainerScreen<?> menu
                        && supportsHudTrialScreen(client))
                    drawContainerTrial(g, menu, panel == null ? null : panel.placement());
            });
        });
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(id("themes"), (ResourceManagerReloadListener) manager -> {
            trialBadge = null;
            themes.resourcesReloaded();
            vanillaHud.resourcesReloaded();
            registry.resourcesReloaded();
        });
        LOG.info("ArchUI initialized with {} HUD elements for Minecraft 26.3", registry.hud().size());
    }
    /** A GUI can join a trial only while it owns the player's original current menu. */
    public boolean supportsHudTrialScreen(Minecraft client) {
        var screen = client.gui.screen();
        if(menuTrialId!=null)return menuTrialId.equals("advancements_screen")?screen!=null&&screen.getClass()==net.minecraft.client.gui.screens.advancements.AdvancementsScreen.class:menuTrialId.equals("chat")?screen!=null&&screen.getClass()==net.minecraft.client.gui.screens.ChatScreen.class:menuTrialId.equals(dev.hudinfo.menu.NativeMenus.id(screen))||menuTrialId.equals(dev.hudinfo.menu.ListScreens.id(screen));
        return screen == null || screen instanceof dev.hudinfo.inventory.preview.KnownStorageBrowser && client.player!=null && client.player.containerMenu==client.player.inventoryMenu || client.player != null && inventoryInfo.supports(screen)
            && screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> menuScreen
            && menuScreen.getMenu() == client.player.containerMenu;
    }

    public dev.hudinfo.config.PointerOptions menuPointer(Minecraft client) {
        return hudTrial != null && client.level == trialLevel.get() && supportsHudTrialScreen(client)
            ? pointer(dev.hudinfo.config.PointerOptions.CURSOR)
            : pointers.get(configs.current(), dev.hudinfo.config.PointerOptions.CURSOR);
    }

    public void tryHudDraft(ConfigScreen editor) {
        var client = Minecraft.getInstance();
        if (!editor.startAdmittedTrial(null, ConfigScreen.TrialKind.HUD)) return;
        hudTrial = editor;
        trialReturnHeld=trialReturnKey.isDown();
        trialSuspended = false;
        trialLevel = new java.lang.ref.WeakReference<>(client.level);
        try {
            client.gui.setScreen(null);
        } catch (RuntimeException ex) {
            finishHudTrial();
            throw ex;
        }
    }

    public void tryMenuDraft(ConfigScreen editor, String id) {
        var client = Minecraft.getInstance();
        if (!editor.startAdmittedTrial(id, ConfigScreen.TrialKind.MENU)) return;
        hudTrial = editor;
        menuTrialId = id;
        trialSuspended = false;
        trialLevel = new java.lang.ref.WeakReference<>(client.level);
        try {
            client.gui.setScreen(id.equals("advancements_screen")
                ? new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(client.getConnection().getAdvancements(),new PauseScreen(true))
                : id.equals("chat") ? new net.minecraft.client.gui.screens.ChatScreen("",false)
                : id.equals("multiplayer_screen") ? new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(new TitleScreen(false))
                : id.equals("main_menu") ? new TitleScreen(false) : new PauseScreen(true));
        } catch (RuntimeException ex) {
            finishHudTrial();
            throw ex;
        }
    }

    private void reserveSurvival(java.util.List<Bounds> blocked, AbstractContainerScreen<?> screen) {
        var a = (dev.hudinfo.mixin.InventoryScreenAccess)screen;
        blocked.add(new Bounds(a.hudinfo$left(), a.hudinfo$top(), a.hudinfo$width(), a.hudinfo$height(), 1));
        var adapter = inventoryInfo.adapter();
        if (adapter != null && adapter.isScreen(screen))
            for (var r : adapter.reservedAreas()) reserveTrial(blocked, r);
    }
    /** A read-only hint. A preview must never move a real HUD element, take input, or cover a menu. */
    private record TrialBadge(boolean active, Component label, int width, int height) {}

    // Run after foreground owners have placed their controls. No mouse listeners or screen references.
    private void drawContainerTrial(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, Bounds station) {
        var preview = inventoryInfo.preview();
        if (preview.browser().ownsKnownInput(menu) || dev.hudinfo.menu.MenuOwners.foreignUnknown(menu)) return;
        var blocked = new java.util.ArrayList<Bounds>();
        var a = (dev.hudinfo.mixin.InventoryScreenAccess)menu;
        if (menu instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) {
            reserveTrial(blocked, dev.hudinfo.inventory.creative.CreativeScreenAdapter.reserved(
                    a.hudinfo$left(), a.hudinfo$top(), a.hudinfo$width(), a.hudinfo$height()));
            var creative = inventoryInfo.creative();
            if (creative != null && creative.layout() != null)
                for (var r : creative.layout().bounds().values()) reserveTrial(blocked, r);
            if (creative != null && creative.nativeArea().active()) {
                var plan = creative.nativeArea().plan();
                reserveTrial(blocked, plan.bounds());
                for (var pane : plan.panes().values()) reserveTrial(blocked, pane.bounds());
            }
        } else if (menu.getClass() == net.minecraft.client.gui.screens.inventory.InventoryScreen.class) {
            reserveSurvival(blocked, menu);
        } else {
            blocked.add(new Bounds(a.hudinfo$left(), a.hudinfo$top(), a.hudinfo$width(), a.hudinfo$height(), 1));
            var adapter = dev.hudinfo.inventory.container.ContainerScreenAdapter.get(menu);
            if (adapter != null) {
                reserveTrial(blocked, adapter.compositionBounds());
                for (var r : adapter.browserReserved()) reserveTrial(blocked, r);
            }
        }
        for (var child : menu.children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget b && b.visible)
                blocked.add(new Bounds(b.getX(), b.getY(), b.getWidth(), b.getHeight(), 1));
            if (child instanceof net.minecraft.client.gui.screens.recipebook.RecipeBookComponent<?> book && book.isVisible()) {
                var area = dev.hudinfo.inventory.recipe.RecipeBookAdapter.visibleBook(menu, book);
                if (area == null) return;
                reserveTrial(blocked, area);
            }
        }
        if (station != null) blocked.add(station);
        if (preview.frame() != null) reserveTrial(blocked, preview.frame().bounds());
        else if (preview.card() != null) reserveTrial(blocked, preview.card().bounds());
        for (var r : dev.hudinfo.recipe.RecipeViewer.reservedAreas()) reserveTrial(blocked, r);
        for (var r : dev.hudinfo.protection.ProtectionControls.reserved()) reserveTrial(blocked, r);
        for (var r : dev.hudinfo.menu.MenuOwners.foreignAreas(menu)) reserveTrial(blocked, r);
        var chat = dev.hudinfo.chat.ChatPresentation.reservedBounds();
        if (chat != null) blocked.add(chat);
        blocked.addAll(dev.hudinfo.notification.NativeNotifications.gameplayReservations(g.guiWidth()));
        drawTrialBadge(g, blocked);
    }

    private static void reserveTrial(java.util.List<Bounds> blocked, dev.hudinfo.inventory.preview.PreviewLayout.Rect r) {
        if (r != null && r.width() > 0 && r.height() > 0)
            blocked.add(new Bounds(r.x(), r.y(), r.width(), r.height(), 1));
    }

    private void drawTrialBadge(GuiGraphicsExtractor g, java.util.List<Bounds> extra) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.level != trialLevel.get()
                || client.gui.hud.isHidden() || client.gui.overlay() != null || !configs.current().enabled) return;
        var font = NativeTypography.font();
        boolean active = !trialSuspended && hudPreview.active(configs);
        var badge = trialBadge;
        if (badge == null || badge.active() != active) {
            var key = trialReturnKey.isUnbound() ? settingsKey : trialReturnKey;
            String id = active ? "hudinfo.studio.preview_live" : "hudinfo.studio.preview_paused";
            var text = key.isUnbound() ? Component.translatable(id+"_unbound")
                    : Component.translatable(id, key.getTranslatedKeyMessage());
            badge = trialBadge = new TrialBadge(active,text,font.width(text)+14,NativeTypography.lineHeight(font)+6);
        }
        int w = badge.width(), h = badge.height(), screenWidth = g.guiWidth();
        if (w > screenWidth-8) return;
        var plan = hud.lastPlan();
        var external = dev.hudinfo.external.ContextProviders.reservations(g);
        // A bounded set of top positions, never an unbounded reflow on the render thread.
        int center = (screenWidth-w)/2;
        for (int lane = 0; lane < 3; lane++) {
            int top = 4+lane*(h+3);
            if (top+h > g.guiHeight()/3) break;
            for (int side = 0; side < 3; side++) {
                int left = side == 0 ? center : side == 1 ? 4 : screenWidth-w-4;
                var box = new Bounds(left,top,w,h,1);
                if (HudLayoutPlan.touchesNative(box,plan.nativeRegions()) || HudLayoutPlan.touchesNative(box,extra)
                        || HudLayoutPlan.touchesNative(box,external) || !clearOfCards(box,plan)) continue;
                g.fill(left,top,left+w,top+h,0xf010131d);
                g.fill(left,top,left+2,top+h,active ? 0xffb099ff : 0xffffce7d);
                g.text(font,badge.label(),left+8,NativeTypography.centeredY(font,top,h),0xfff7f5ff,false);
                return;
            }
        }
    }

    private static boolean clearOfCards(Bounds box, HudLayoutPlan plan) {
        for (String id:plan.visible()) {
            var b = plan.bounds(id);
            if (b != null && dev.hudinfo.studio.PanelPolicy.overlaps(box,b)) return false;
        }
        return true;
    }

    private void suspendHudTrial(Minecraft client) {
        if (hudTrial == null) return;
        // Only a direct trip through vanilla pause can restore this visual draft.
        // Other screens, including death and foreign settings, keep their own state.
        boolean pause = client.gui.screen() != null && client.gui.screen().getClass() == PauseScreen.class;
        if (!pause || !configs.current().enabled) pausedTrial = null;
        if (trialSuspended) return;
        if (pause && menuTrialId == null && client.player != null && hudPreview.active(configs))
            pausedTrial = new PausedTrial(new java.lang.ref.WeakReference<>(client.player), configs.revision());
        hudTrial.endHudTrial();
        trialBadge = null;
        trialSuspended = true;
    }

    private void resumeHudTrial(Minecraft client) {
        var pause = pausedTrial;
        pausedTrial = null;
        var player = client.player;
        if (player == null || player != pause.player().get() || !player.isAlive()
                || client.level != trialLevel.get() || configs.revision() != pause.revision()
                || player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()) return;
        trialSuspended = !hudTrial.startHudTrial();
        trialBadge = null;
    }

    private ConfigScreen finishHudTrial() {
        var editor = hudTrial;
        hudTrial = null;
        menuTrialId = null;
        trialLevel.clear();
        pausedTrial = null;
        trialBadge = null;
        trialSuspended = false;
        if (editor != null) editor.endHudTrial();
        return editor;
    }

    private static final SystemToast.SystemToastId STUDIO_BLOCKED=new SystemToast.SystemToastId(3500L);

    private boolean leaveContainerForStudio(Minecraft client) {
        if(!(client.gui.screen() instanceof AbstractContainerScreen<?> screen))return true;
        var risk=PresentationLease.transitionRisk(inventoryInfo,screen,false);
        if(risk==null&&PresentationLease.held())risk="gesture";
        if(risk!=null){
            String key=risk.equals("unavailable")?"hudinfo.a2.try.menu":"hudinfo.nearby."+risk;
            SystemToast.addOrUpdate(client.gui.toastManager(),STUDIO_BLOCKED,
                Component.translatable("hudinfo.menu.open_studio"),Component.translatable(key));
            return false;
        }
        // Use vanilla's close packet and bookkeeping. Never return to an obsolete menu instance.
        screen.onClose();
        return client.gui.screen()==null&&client.player!=null&&client.player.containerMenu==client.player.inventoryMenu;
    }

    public void openSettings(Minecraft client) { openSettings(client, false); }

    private void openSettings(Minecraft client, boolean recoverButtons) {
        if(client.gui.screen() instanceof ConfigScreen||client.gui.screen() instanceof dev.hudinfo.ui.StudioScaleOwner)return;
        if(!leaveContainerForStudio(client))return;
        if (recoverButtons) {
            dev.hudinfo.vanilla.PresentationVisibility.recover();
            dev.hudinfo.menu.NativeMenus.refresh();
        }
        var editor = finishHudTrial();
        if(editor!=null){client.gui.setScreen(editor);return;}
        var settings=new SettingsScreen(this,client.gui.screen());var menu=dev.hudinfo.menu.NativeMenus.id(client.gui.screen());if(menu==null){
            menu=dev.hudinfo.menu.ListScreens.id(client.gui.screen());
            if(menu!=null)dev.hudinfo.menu.ListScreens.leavingForStudio(client.gui.screen());
        }if(client.gui.screen()!=null&&client.gui.screen().getClass()==net.minecraft.client.gui.screens.advancements.AdvancementsScreen.class)menu="advancements_screen";if(menu!=null)settings.menuContext(menu);client.gui.setScreen(settings);
    }
    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("hudinfo", path); }
}
