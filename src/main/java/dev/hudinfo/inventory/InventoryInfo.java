package dev.hudinfo.inventory;

import dev.hudinfo.config.*;
import dev.hudinfo.module.ScreenWidgetModule;
import dev.hudinfo.studio.UiComponent;
import dev.hudinfo.theme.ThemeStyle;
import java.util.Set;
import java.util.function.Predicate;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

public final class InventoryInfo implements ScreenWidgetModule,UiComponent {
    public static final String ID="inventory_ui";
    private final ConfigStore configs;
    private SearchSession searchSession;
    private record SearchSession(java.lang.ref.WeakReference<Screen> screen,
                                 java.lang.ref.WeakReference<AbstractContainerMenu> menu,
                                 java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> world,
                                 java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientPacketListener> connection,
                                 java.util.UUID personalOwner,
                                 Class<? extends Screen> screenType, long resources, String text) {}
    private record ModeSession(java.lang.ref.WeakReference<Screen> screen,java.lang.ref.WeakReference<AbstractContainerMenu> menu,
        java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> world,java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientPacketListener> connection,
        dev.hudinfo.inventory.container.ContainerPresentationController.Mode mode,String savedMode){}
    private ModeSession modeSession;
    public void rememberPresentation(AbstractContainerScreen<?> screen,dev.hudinfo.inventory.container.ContainerPresentationController.Mode mode,String savedMode){
        var client=Minecraft.getInstance();modeSession=new ModeSession(new java.lang.ref.WeakReference<>(screen),new java.lang.ref.WeakReference<>(screen.getMenu()),new java.lang.ref.WeakReference<>(client.level),new java.lang.ref.WeakReference<>(client.getConnection()),mode,savedMode);
    }
    public void forgetPresentation(Screen screen){if(modeSession!=null&&modeSession.screen().get()==screen)modeSession=null;}
    private void restorePresentation(AbstractContainerScreen<?> screen){
        var previous=modeSession;modeSession=null;var client=Minecraft.getInstance();
        if(previous!=null&&previous.screen().get()==screen&&previous.menu().get()==screen.getMenu()&&previous.world().get()==client.level&&previous.connection().get()==client.getConnection())
            container.presentation().restoreSelection(previous.mode(),previous.savedMode());
    }
    private net.minecraft.client.KeyMapping presentationKey;
    public void presentationKey(net.minecraft.client.KeyMapping key){presentationKey=key;}
    public boolean presentationKeyMatches(net.minecraft.client.input.KeyEvent event){if(presentationKey==null||!presentationKey.matches(event))return false;
        var host=net.minecraft.client.Minecraft.getInstance().gui.screen();
        return !event.isSelection() || host==null ||
            !(host.getFocused() instanceof net.minecraft.client.gui.components.EditBox ||
              dev.hudinfo.nearby.NearbyPanel.owns(host.getFocused()));
    }
    // Paired own-control releases outlive a Screen re-init, but never become profile/world data.
    private int presentationReleases;
    private static int presentationButtonBit(int button){return button>=0&&button<Integer.SIZE?1<<button:0;}
    private record ModeGesture(AbstractContainerScreen<?> screen, AbstractContainerMenu menu, Rect origin,
                               Predicate<Rect> foreignFree) {}
    private ModeGesture modeGesture;
    private int modeButtons;

    public boolean allowPresentationPress(Screen screen, MouseButtonEvent event) {
        int bit = presentationButtonBit(event.button());
        presentationReleases &= ~bit;
        modeButtons &= ~bit;
        if (modeButtons == 0 || !sameModeGesture(screen)) {
            clearModeGesture();
            return true;
        }
        if (bit == 0 || !modeGesture.origin().contains(event.x(), event.y())
            || !modeGesture.foreignFree().test(modeGesture.origin())) return true;
        modeButtons |= bit;
        capturePresentationRelease(event.button());
        return false;
    }

    public void captureModePress(AbstractContainerScreen<?> screen, MouseButtonEvent event, Rect bounds,
                                 Predicate<Rect> foreignFree) {
        int bit = presentationButtonBit(event.button());
        if (bit == 0) return;
        if (!sameModeGesture(screen)) {
            clearModeGesture();
            modeGesture = new ModeGesture(screen, screen.getMenu(), bounds, foreignFree);
        }
        modeButtons |= bit;
        capturePresentationRelease(event.button());
    }

    private boolean sameModeGesture(Screen screen) {
        var player = Minecraft.getInstance().player;
        return modeGesture != null && modeGesture.screen() == screen && player != null
            && player.containerMenu == modeGesture.menu() && modeGesture.screen().getMenu() == modeGesture.menu();
    }

    public boolean allowPresentationDrag(MouseButtonEvent event) {
        return (modeButtons & presentationButtonBit(event.button())) == 0;
    }

    private void clearModeGesture() {
        modeGesture = null;
        modeButtons = 0;
    }
    public void capturePresentationRelease(int button){presentationReleases|=presentationButtonBit(button);}
    public boolean solePanelRelease() {
        return modeButtons == 0 && presentationReleases ==
            presentationButtonBit(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
    }
    public boolean presentationPressPending(boolean ownLeftPress){return (presentationReleases&~(ownLeftPress?presentationButtonBit(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT):0))!=0;}
    /** History consumed this release before the normal mode listener. */
    public void retireModalModeRelease(Screen host, MouseButtonEvent event) {
        if (sameModeGesture(host) && (modeButtons & presentationButtonBit(event.button())) != 0)
            allowPresentationRelease(event);
    }

    public boolean allowPresentationRelease(MouseButtonEvent event) {
        int bit = presentationButtonBit(event.button());
        modeButtons &= ~bit;
        if (modeButtons == 0) clearModeGesture();
        if ((presentationReleases & bit) == 0) return true;
        presentationReleases &= ~bit;
        return false;
    }
    public void prunePresentationReleases(Minecraft client){int held=0;if(dev.hudinfo.inventory.container.PresentationLease.down(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT))held|=presentationButtonBit(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);if(dev.hudinfo.inventory.container.PresentationLease.down(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT))held|=presentationButtonBit(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);if(dev.hudinfo.inventory.container.PresentationLease.down(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE))held|=presentationButtonBit(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE);presentationReleases&=held;clearModeGesture();}
    private final dev.hudinfo.theme.ThemeManager themes;
    private long styleRevision=-1;
    private final java.util.Map<dev.hudinfo.inventory.studio.InventoryPart,ThemeStyle> panelStyles=new java.util.EnumMap<>(dev.hudinfo.inventory.studio.InventoryPart.class);
    private final InventoryData data=new InventoryData();
    private boolean contentsIncluded=true;
    public boolean contentsIncluded(){return contentsIncluded;}
    public void contentsIncluded(boolean value){contentsIncluded=value;}
    private InventoryCategory.Catalog categories;
    private InventoryScreenAdapter adapter;
    private dev.hudinfo.inventory.recipe.RecipeBookAdapter recipeBook;
    public dev.hudinfo.inventory.recipe.RecipeBookAdapter recipeBook(){return recipeBook;}
    private dev.hudinfo.inventory.creative.CreativeScreenAdapter creative;
    private dev.hudinfo.inventory.container.ContainerScreenAdapter container;
    public dev.hudinfo.inventory.container.ContainerScreenAdapter container(){return container;}
    private long containerRevision=-1;private boolean containerEnabled;
    public boolean containersAvailable(){if(containerRevision!=revision()){containerRevision=revision();containerEnabled=ContainerScreenOptions.active(settings().settings)||settings().enabled;}return configs.current().enabled&&containerEnabled;}
    private HudConfig presentationConfig(){var app=dev.hudinfo.HudInfoClient.instance();return app==null||app.configs()!=configs?configs.current():app.hudPreview().effective(configs).config();}
    public ThemeStyle resolveStyle(HudConfig.Module module){return themes.resolve(presentationConfig(),module);}
    public void containerSorting(String id,InventoryOptions.Sort sort){var next=ConfigStore.copy(configs.current());ContainerScreenOptions.edit(next.module(ID).settings,id).addProperty("sortingMode",sort.name());try{configs.save(next);}catch(java.io.IOException ex){dev.hudinfo.HudInfoClient.LOG.warn("Could not save container sorting",ex);}}
    private final dev.hudinfo.inventory.preview.ContainerPreview preview;
    public InventoryInfo(ConfigStore configs,dev.hudinfo.theme.ThemeManager themes,java.util.function.BooleanSupplier healthy){this.configs=configs;this.themes=themes;preview=new dev.hudinfo.inventory.preview.ContainerPreview(configs,this,themes,healthy);}
    public dev.hudinfo.inventory.preview.ContainerPreview preview(){return preview;}
    @Override public String id(){return ID;}
    @Override public Descriptor descriptor(){return new Descriptor(ID,Kind.SCREEN_WIDGET,Space.SCREEN_LOCAL,Set.of(Capability.THEME,Capability.SCALE,Capability.OPACITY,Capability.VISIBILITY));}
    public InventoryCategory.Catalog categories(){if(categories==null)categories=InventoryCategory.builtins();return categories;}
    public InventoryData data(){return data;}
    public InventoryScreenAdapter adapter(){return adapter;}
    public boolean presentationAvailable(){return configs.current().enabled&&settings().enabled;}
    public boolean vanilla(){if(adapter!=null)return adapter.presentation().vanilla();return InventoryOptions.read(settings().settings).mode()==InventoryOptions.Mode.VANILLA;}
    /** In 26.3 showsActiveEffects reports space for the strip, not whether there is anything to draw. */
    public static boolean effectsVisible(InventoryScreen screen) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return screen.showsActiveEffects() && (player == null || !player.getActiveEffects().isEmpty());
    }
    public boolean available(){return configs.current().enabled&&settings().enabled&&!vanilla();}
    public boolean creativeAvailable(){return configs.current().enabled&&(settings().enabled||CreativeOptions.active(settings().settings));}
    @Override public boolean enabled(HudConfig config){return config.enabled&&(config.module(ID).enabled||CreativeOptions.active(config.module(ID).settings)||(config==configs.current()?containersAvailable():ContainerScreenOptions.active(config.module(ID).settings)));}
    public dev.hudinfo.inventory.creative.CreativeScreenAdapter creative(){return creative;}
    public ThemeStyle creativeStyle(dev.hudinfo.inventory.studio.InventoryPart part){var m=new HudConfig.Module();var j=CreativeOptions.section(settings().settings);try{m.themeOverride=dev.hudinfo.theme.ThemeId.valueOf(j.get("themeOverride").getAsString());}catch(RuntimeException ignored){}try{m.themeOverride=dev.hudinfo.theme.ThemeId.valueOf(j.getAsJsonObject("panelThemes").get(part.key()).getAsString());}catch(RuntimeException ignored){}return resolveStyle(m);}
    public void creativeSorting(InventoryOptions.Sort value){var next=ConfigStore.copy(configs.current());CreativeOptions.edit(next.module(ID).settings).addProperty("sortingMode",value.name());try{configs.save(next);}catch(java.io.IOException ex){dev.hudinfo.HudInfoClient.LOG.warn("Could not save Creative sorting",ex);}}
    private long presentationRevision(){return presentationConfig().module(ID)==configs.current().module(ID)?0:dev.hudinfo.HudInfoClient.instance().hudPreview().effective(configs).previewRevision()<<32;}
    public long revision(){return configs.inventoryRevision()^presentationRevision();}
    public long styleRevision(){return styleRevision("survival");}
    public long styleRevision(String context){return configs.inventoryContext(context).style()^presentationRevision();}
    public long revision(String context){return configs.inventoryContext(context).geometry()^presentationRevision();}
    public long informationRevision(String context){return configs.inventoryContext(context).information();}public long resourceRevision(){return themes.resourceRevision();}
    public dev.hudinfo.theme.ThemeId theme(dev.hudinfo.inventory.studio.InventoryPart part){try{return dev.hudinfo.theme.ThemeId.valueOf(settings().settings.getAsJsonObject("panelThemes").get(part.key()).getAsString());}catch(RuntimeException ignored){return settings().themeOverride==null?presentationConfig().theme:settings().themeOverride;}}
    public ThemeStyle style(dev.hudinfo.inventory.studio.InventoryPart part){if(styleRevision!=styleRevision()){styleRevision=styleRevision();panelStyles.clear();for(var id:dev.hudinfo.inventory.studio.InventoryPart.values()){var m=settings();try{var theme=dev.hudinfo.theme.ThemeId.valueOf(m.settings.getAsJsonObject("panelThemes").get(id.key()).getAsString());m=new HudConfig.Module();m.themeOverride=theme;}catch(RuntimeException ignored){}panelStyles.put(id,resolveStyle(m));}}return panelStyles.get(part);}
    public HudConfig.Module settings(){return presentationConfig().module(ID);}
    public void sorting(InventoryOptions.Sort value){
        var next=ConfigStore.copy(configs.current());next.module(ID).settings.addProperty("sortingMode",value.name());
        try{configs.save(next);}catch(java.io.IOException ex){dev.hudinfo.HudInfoClient.LOG.warn("Could not save InventoryUI sorting",ex);}
    }
    @Override public boolean supports(Screen screen){return screen.getClass()==InventoryScreen.class||screen.getClass()==net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class||dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.find(screen).isPresent();}
    public void rememberSearch(Screen screen, String query) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return;
        if (query.isEmpty()) {
            if (searchSession != null && searchSession.screen().get() == screen) searchSession = null;
            return;
        }
        var client = Minecraft.getInstance();
        var world = client.level;
        if (world == null || client.getConnection() == null) return;
        searchSession = new SearchSession(new java.lang.ref.WeakReference<>(screen),
            new java.lang.ref.WeakReference<>(container.getMenu()), new java.lang.ref.WeakReference<>(world),
            new java.lang.ref.WeakReference<>(client.getConnection()), personalOwner(client, container),
            screen.getClass(), resourceRevision(), query);
    }

    private String takeSearch(Screen screen) {
        var previous = searchSession;
        if (previous == null) return "";
        searchSession = null;
        var client = Minecraft.getInstance();
        if (!(screen instanceof AbstractContainerScreen<?> container) || previous.screenType() != screen.getClass()
                || client.level == null || previous.world().get() != client.level
                || client.getConnection() == null || previous.connection().get() != client.getConnection()) return "";
        boolean sameMenu = previous.menu().get() == container.getMenu();
        if (previous.screen().get() == screen && sameMenu) return previous.text();
        // Polytone can rebuild the personal inventory before the theme reload listener runs.
        boolean reloading = previous.resources() != resourceRevision()
            || client.gui.overlay() instanceof net.minecraft.client.gui.screens.LoadingOverlay;
        boolean samePersonalInventory = previous.personalOwner() != null
            && previous.personalOwner().equals(personalOwner(client, container));
        // Only text is restored. The current menu always supplies a freshly built slot index.
        return reloading && (sameMenu || samePersonalInventory) ? previous.text() : "";
    }

    private static java.util.UUID personalOwner(Minecraft client, AbstractContainerScreen<?> screen) {
        var player = client.player;
        return screen.getClass() == InventoryScreen.class && player != null
            && screen.getMenu() == player.inventoryMenu && screen.getMenu() == player.containerMenu
            ? player.getUUID() : null;
    }

    private net.minecraft.client.gui.components.EditBox searchField(Screen screen) {
        if (adapter != null && adapter.isScreen(screen)) return adapter.search();
        if (creative != null && creative.isScreen(screen)) return creative.search();
        if (container != null && container.isScreen(screen)) return container.search();
        return null;
    }

    @Override public void attach(Screen screen) {
        // InventoryScreen may synchronously redirect to Creative during init. Its late AFTER_INIT must not replace the live Creative adapter.
        if (!supports(screen) || Minecraft.getInstance().gui.screen()!=screen) return;
        var query = takeSearch(screen);
        clear();
        var type = dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.find(screen);
        if (type.isPresent()) {
            var descriptor = type.get();
            if (containersAvailable() && (ContainerScreenOptions.active(settings().settings)
                    || dev.hudinfo.inventory.container.ContainerPresentationController.supportsControl(descriptor.id()))) {
                container = new dev.hudinfo.inventory.container.ContainerScreenAdapter((AbstractContainerScreen<?>) screen, this, descriptor);
                if (dev.hudinfo.inventory.recipe.RecipeBookAdapter.supportedContext(descriptor.id())
                        && screen instanceof net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen<?> recipeScreen) {
                    recipeBook = new dev.hudinfo.inventory.recipe.RecipeBookAdapter(recipeScreen, this, descriptor.id());
                }
                container.bind();
                restorePresentation((AbstractContainerScreen<?>)screen);
            }
        } else if (screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen creativeScreen) {
            if (creativeAvailable()) {
                creative = new dev.hudinfo.inventory.creative.CreativeScreenAdapter(creativeScreen, this);
                creative.bind();
            }
        } else if (presentationAvailable()) {
            var inventoryScreen = (InventoryScreen) screen;
            adapter = new InventoryScreenAdapter(inventoryScreen, this);
            recipeBook = new dev.hudinfo.inventory.recipe.RecipeBookAdapter(inventoryScreen, this, null);
            adapter.bind();
        }
        // Re-init of this exact Screen keeps the query. Focus and gesture authority are reacquired.
        var newSearch = searchField(screen);
        if (newSearch != null && !query.isEmpty()) newSearch.setValue(query);
    }
    @Override public void detach(Screen screen){if(adapter!=null && adapter.isScreen(screen)||creative!=null&&creative.isScreen(screen)||container!=null&&container.isScreen(screen))clear();}
    @Override public void tick(Minecraft client,HudConfig.Module settings){
        if (client.gui.screen() == null && client.gui.overlay() == null){searchSession = null;modeSession=null;}
        if(recipeBook!=null)recipeBook.prepare();
        if(container!=null){if(!container.isScreen(client.gui.screen())||client.player==null||!containersAvailable()){clear();return;}container.tick();if(recipeBook!=null)recipeBook.verify();return;}
        if(creative!=null){if(!creative.isScreen(client.gui.screen())||client.player==null||!creativeAvailable()){clear();return;}creative.tick();return;}
        if(adapter!=null){if(!adapter.isScreen(client.gui.screen()) || client.player==null){clear();return;}adapter.tick();if(recipeBook!=null)recipeBook.verify();}
    }
    @Override public void renderWidget(Screen screen,GuiGraphicsExtractor graphics,ThemeStyle style,int mx,int my){
        if(adapter!=null && adapter.isScreen(screen))adapter.render(graphics,style,mx,my);
        if(creative!=null&&creative.isScreen(screen))creative.render(graphics,mx,my);
        if(container!=null&&container.isScreen(screen))container.render(graphics,mx,my);
    }
    private void clear(){clearModeGesture();if(recipeBook!=null)recipeBook.close();recipeBook=null;if(adapter!=null)adapter.close();adapter=null;if(creative!=null)creative.close();creative=null;if(container!=null)container.close();container=null;data.clear();}
    @Override public void onDisable(Minecraft client){clear();searchSession=null;}
    @Override public void onWorldLeave(){contentsIncluded=true;clear();searchSession=null;modeSession=null;preview.close();presentationReleases=0;}
    @Override public void onResourcesReloaded(){if(recipeBook!=null)recipeBook.invalidate();data.invalidate();if(adapter!=null)adapter.invalidate();if(creative!=null)creative.invalidate();if(container!=null)container.invalidate();preview.invalidate();}
}
