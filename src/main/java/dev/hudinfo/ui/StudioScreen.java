package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.HudConfig;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Navigation and property context for the existing editors, on a single parent draft. */
public class StudioScreen extends ConfigScreen implements StudioScaleOwner {
    public net.minecraft.client.gui.navigation.ScreenRectangle tooltipControl(net.minecraft.client.gui.navigation.ScreenRectangle nativeBounds){for(var r:fieldRows.values())if(nativeBounds.left()>=r.left()&&nativeBounds.right()<=r.right()&&nativeBounds.top()>=r.top()&&nativeBounds.top()<r.bottom())return r;return nativeBounds;}
    private List<net.minecraft.client.gui.navigation.ScreenRectangle> tooltipObstacles;
    public StudioTooltipPositioner tooltipPositioner(net.minecraft.client.gui.navigation.ScreenRectangle bounds){
        if(tooltipObstacles==null){var regions=new java.util.ArrayList<net.minecraft.client.gui.navigation.ScreenRectangle>(fieldRows.values());for(var child:children())if(child instanceof AbstractWidget w&&w.visible)regions.add(new net.minecraft.client.gui.navigation.ScreenRectangle(w.getX(),w.getY(),w.getWidth(),w.getHeight()));tooltipObstacles=List.copyOf(regions);}
        return new StudioTooltipPositioner(tooltipControl(bounds),tooltipObstacles);
    }
    private StudioSettings.Section section;
    private String query = "";
    private record SearchReturn(String query, String group, String result, int offset) {}
    private SearchReturn searchReturn;
    /** View state only: no configuration copies, world references or second transaction store. */
    private record Navigation(String selected,int page,int scroll,int offset,InspectorTab tab,Pane pane,
        boolean focus,boolean manualView,boolean demo,int scenario,double zoom,double cx,double cy,double overviewZoom,double ox,double oy,
        java.util.Set<String> folded,String widget,String inventoryContext,boolean group,String selector,
        double inventoryZoom,double ix,double iy,String property,boolean advanced,int widgetNode) {}
    private final java.util.Map<StudioSettings.Section,Navigation> navigation=new java.util.EnumMap<>(StudioSettings.Section.class);
    private Navigation searchOrigin;private StudioSettings.Section searchOriginSection;
    private Component searchBreadcrumb;
    private Navigation navigationState(){return new Navigation(selected,page,treeScroll,inspectorOffset,inspectorTab,compactPane,
        focusSelected,manualCanvasView,demo,scenarioIndex,canvasMagnification,canvasCenterX,canvasCenterY,overviewZoom,overviewX,overviewY,
        java.util.Set.copyOf(foldedTree),focusTarget!=null&&focusTarget.startsWith("section.")?selected:focusTarget,canvasContext,canvasGroup,canvasSelector,inventoryMagnification,inventoryCenterX,inventoryCenterY,inventoryPropertyFocus,advancedProperties,widgetNode);}
    private void restoreNavigation(Navigation n){selected=n.selected();page=n.page();treeScroll=n.scroll();lastTreeSelection=selected;
        inspectorOffset=n.offset();inspectorTab=n.tab();compactPane=n.pane();focusSelected=n.focus();manualCanvasView=n.manualView();
        // A profile can move the selected part while another section owns the canvas.
        // Restore an explicit pan/zoom verbatim, otherwise frame its new bounds.
        focusPending=focusSelected&&!manualCanvasView;
        demo=n.demo();scenarioIndex=n.scenario();setCanvasView(n.zoom(),n.cx(),n.cy());overviewZoom=n.overviewZoom();overviewX=n.ox();overviewY=n.oy();
        foldedTree.clear();foldedTree.addAll(n.folded());focusTarget=n.widget();canvasContext=n.inventoryContext();canvasGroup=n.group();
        canvasSelector=n.selector();inventoryPropertyFocus=n.property();advancedProperties=n.advanced();
        if(widgetNode!=n.widgetNode()){widgetNode=n.widgetNode();invalidateSearch();}
        inventoryMagnification=n.inventoryZoom();inventoryCenterX=n.ix();inventoryCenterY=n.iy();inspectorFocus=null;}
    private void navigate(StudioSettings.Section next){
        if(searchOrigin!=null){section=searchOriginSection;restoreNavigation(searchOrigin);searchOrigin=null;}
        catalog.endFiles();
        if(next==StudioSettings.Section.THEMES)catalog.editing(false);
        navigation.put(section,navigationState());section=next;query="";searchReturn=null;searchGroup=null;searchBreadcrumb=null;
        choosingSection=false;choosingScenario=false;choosingInspectorCategory=false;
        var previous=navigation.get(next);if(previous!=null)restoreNavigation(previous);else{
            selected=null;page=treeScroll=inspectorOffset=0;lastTreeSelection=null;inspectorTab=InspectorTab.BASIC;compactPane=Pane.COMPONENTS;
            inventoryPropertyFocus=null;manualCanvasView=false;focusSelected=false;focusPending=false;setCanvasView(1,Double.NaN,Double.NaN);
            overviewZoom=1;overviewX=overviewY=Double.NaN;focusTarget="section."+next.name();
        }
        rebuildWidgets();setInitialFocus();
    }
    private void leaveSearch(){query="";searchGroup=null;searchReturn=null;searchBreadcrumb=null;
        if(searchOrigin!=null){section=searchOriginSection;restoreNavigation(searchOrigin);searchOrigin=null;}
        rebuildWidgets();setInitialFocus();}

    private String selected;
    private String focusTarget;
    private List<StudioSettings.Target> visibleTargets = List.of();
    private int page, inspectorOffset;
    net.minecraft.world.entity.EquipmentSlot equipmentOrderSlot=net.minecraft.world.entity.EquipmentSlot.HEAD;
    private int treeCapacity, treeMaxOffset, treeRight, treeTop, treeBottom;
    private boolean browsingTree;
    private String inspectorFocus;
    private Component displayedScope=Component.empty();
    private SurvivalEditorPreview.Group survivalSelection = SurvivalEditorPreview.Group.SURFACE;
    private EditBox search;
    private record SearchEntry(StudioSettings.Target target, String text, String caption, String fullCaption) {
        static SearchEntry describe(StudioSettings.Target target, String text, String label, String property) {
            if (target.focus() == null) return new SearchEntry(target, text, "", "");
            return new SearchEntry(target, text, StudioSettings.normalize(property),
                StudioSettings.normalize(label).replace(" · ", " "));
        }
    }
    private java.util.Set<String> directFields = java.util.Set.of();
    private record SearchKey(net.minecraft.locale.Language language, long resources,
                             long configRevision, int categories) {}
    private record SearchIndex(SearchKey key, List<SearchEntry> entries) {}
    private SearchIndex searchIndex;
    private SearchWork searchWork;
    private boolean searchPending, focusFirstResult, updatingQuery;
    private static final java.util.regex.Pattern CAMEL_CASE = java.util.regex.Pattern.compile("([a-z])([A-Z])");

    private SearchKey searchKey() {
        return new SearchKey(net.minecraft.locale.Language.getInstance(), app.themes().resourceRevision(),
            app.configs().revision(), app.inventoryInfo().categories().revision());
    }

    private void invalidateSearch() {
        searchIndex = null;
        searchWork = null;
    }

    // Inspector descriptors consult the current draft, level and resource manager. Stay on
    // the client thread and yield between owners. Publish only a complete, ordered index.
    private final class SearchWork {
        private final SearchKey key;
        private final StudioSettings.SearchLabels labels = new StudioSettings.SearchLabels();
        private SearchExpansion expansion;
        private final java.util.LinkedHashMap<String,SearchEntry> entries = new java.util.LinkedHashMap<>();
        private int next;
        SearchWork(SearchKey key) { this.key = key; }

        private boolean advance(long budget) {
            long start = System.nanoTime();
            if (expansion == null) expansion = new SearchExpansion(StudioSettings.available(app, draft));
            while (System.nanoTime() - start < budget) {
                if (expansion.more()) expansion.expand();
                else if (next < expansion.results.size()) {
                    int stop = Math.min(next + 16, expansion.results.size());
                    while (next < stop) indexEntry(entries, expansion.results.get(next++), labels);
                } else return true;
            }
            return false;
        }
    }

    private void prepareSearch() {
        if (searchIndex != null) return;
        if (query.isBlank() && (search == null || !search.isFocused())) {
            searchWork = null;
            return;
        }
        var key = searchKey();
        if (searchWork == null || !key.equals(searchWork.key)) {
            searchWork = new SearchWork(key);
            return;
        }
        if (searchWork.advance(query.isBlank() ? 2_000_000L : 5_000_000L)) {
            searchIndex = new SearchIndex(key, List.copyOf(searchWork.entries.values()));
            searchWork = null;
        }
    }
    private String searchGroup;
    private boolean choosingScenario;
    private boolean choosingSection;
    private boolean worldBackdrop = true;
    private boolean reducedMotion = net.minecraft.client.Minecraft.getInstance().options.screenEffectScale().get() == 0;
    private final java.util.Set<String> foldedTree = new java.util.HashSet<>();
    private int treeScroll;
    private String lastTreeSelection;
    private boolean desktopTree;
    private long transitionStarted;
    public int gameWidth(){return minecraft.getWindow().getGuiScaledWidth();}
    public int gameHeight(){return minecraft.getWindow().getGuiScaledHeight();}
    public boolean projectsActualHud(){return canvas!=null&&!demo&&minecraft.level!=null&&!readOnlyCanvas();}
    public StudioViewport actualViewport(){return projectsActualHud()?canvas.viewport():null;}
    public boolean projectsEffects(){
        return (!focusSelected()||"effect_info".equals(canvasSelection())||nativeCanvasSelection()==dev.hudinfo.vanilla.VanillaPart.EFFECTS)
            && !projectionHidden(dev.hudinfo.vanilla.VanillaPart.EFFECTS);
    }
    public boolean effectReplacement(net.minecraft.client.gui.GuiGraphicsExtractor g){return app.effectInfo().consumeVanillaReplacement(g,canvasDraft(),canvasDraft().module("effect_info").enabled);}
    public HudConfig projectionConfig(){return canvasDraft();}
    public boolean projectsNative(dev.hudinfo.vanilla.VanillaPart part){return showNativeInCanvas(part);}
    boolean worldBackdrop(){ return worldBackdrop && minecraft.level != null; }

    private boolean focusSelected;private boolean focusPending;private boolean manualCanvasView;private double overviewZoom=1,overviewX=Double.NaN,overviewY=Double.NaN;
    boolean autoFocusCanvas(){return focusSelected()&&!manualCanvasView;}
    boolean consumeCanvasFocus(){boolean pending=focusPending;focusPending=false;return pending;}
    void focusView(){manualCanvasView=false;if(!focusSelected){overviewZoom=canvasMagnification;overviewX=canvasCenterX;overviewY=canvasCenterY;}focusSelected=true;focusPending=true;}
    void showAllCanvas(){examples.followSelection();if(focusSelected){focusSelected=false;focusPending=false;setCanvasView(overviewZoom,overviewX,overviewY);}else {manualCanvasView=false;setCanvasView(1,Double.NaN,Double.NaN);}scenarioIndex=SCENARIOS.indexOf(dev.hudinfo.studio.DemoContext.ALL);rebuildWidgets();}
    /** Only a supported queue gets reserved space. Reuse it for clipping, hit testing and drawing. */
    static final class NoticeSpace {
        private final int left,top,fullWidth,fullHeight;
        private final double aspect;
        private int width,height;
        NoticeSpace(int left,int top,int width,int height,double aspect) {
            this.left=left; this.top=top;
            fullWidth=width; fullHeight=height;
            this.aspect=aspect;
            update();
        }
        int width(){return width;}
        int height(){return height;}
        boolean update() {
            int h=dev.hudinfo.notification.NativeNotifications.studioToastHeight();
            int w=h==0?0:dev.hudinfo.notification.NativeNotifications.studioToastWidth();
            int freeWidth=fullWidth,freeHeight=fullHeight;
            if (w>0 && fullWidth>=w+8 && fullHeight>=h+8) {
                int beside=fullWidth-w-8, above=fullHeight-h-8;
                if (beside>=240 && (above<110 || Math.min(beside,fullHeight*aspect)>=Math.min(fullWidth,above*aspect)))
                    freeWidth=beside;
                else if(above>=70) freeHeight=above;
            }
            if(freeWidth==width && freeHeight==height)return false;
            width=freeWidth; height=freeHeight;
            return true;
        }
        dev.hudinfo.notification.NativeNotifications.Box area(double w,double h) {
            if(fullWidth-width>=w+8 && fullHeight>=h+8)
                return new dev.hudinfo.notification.NativeNotifications.Box(left+width+4,top+4,w,h);
            if(fullHeight-height>=h+8 && fullWidth>=w+8)
                return new dev.hudinfo.notification.NativeNotifications.Box(left+4,top+height+4,w,h);
            return null;
        }
    }
    public dev.hudinfo.notification.NativeNotifications.Box studioToastArea(double w,double h){
        if(canvas!=null)return canvas.toastArea(w,h);
        var space=inventoryPane!=null?inventoryPane.notices:previewCanvas!=null?previewCanvas.notices:null;
        if(space!=null){
            var area=space.area(w,h);
            if(area!=null)return area;
        }
        if(width>=720&&columnWidth>0){double left=treeRight+8,right=inspectorLeft-8;return right-left>=w&&height-footerReserve-contentTop>=h?new dev.hudinfo.notification.NativeNotifications.Box(left,height-footerReserve-h-4,w,h):null;}double y=contentTop-toastReserve();return w<=width-8&&h<=Math.max(32,height-footerReserve-y-40)?new dev.hudinfo.notification.NativeNotifications.Box((width-w)/2,y,w,h):null;}
    private int lastToastReserve;private long widgetResources=-1;private net.minecraft.locale.Language widgetLanguage;
    private final java.util.Map<AbstractWidget,Integer> captionLimits=new java.util.IdentityHashMap<>();
    @Override public void tick() {
        super.tick();
        int reserve = toastReserve();
        boolean refresh = reserve != lastToastReserve || widgetResources != app.themes().resourceRevision()
            || widgetLanguage != net.minecraft.locale.Language.getInstance();
        boolean publish = searchPending && searchIndex != null && !query.isBlank()
            && !isDragging() && (canvas == null || !canvas.dragging())
            && (inventoryPane == null || !inventoryPane.dragging());
        if (!refresh && !publish) return;
        lastToastReserve = reserve;
        boolean typing = getFocused() == search;
        if (typing) focusTarget = "search";
        else if (!searchPending || selected == null)
            focusTarget = rows.entrySet().stream().filter(e -> e.getValue() == getFocused())
                .map(java.util.Map.Entry::getKey).findFirst().orElse(focusTarget);
        boolean moveToFirst = publish && focusFirstResult && typing;
        updatingQuery = typing && !refresh;
        try {
            rebuildWidgets();
            if (!searchPending) {
                focusFirstResult = false;
                if (moveToFirst && selected != null) focusTarget = selected;
            }
            setInitialFocus();
        } finally {
            updatingQuery = false;
        }
        if (focusSelected && !manualCanvasView) focusPending = true;
    }
    private int toastReserve(){if(width>=720||compactPane==Pane.CANVAS)return 0;return Math.min(Math.max(64,height-240),dev.hudinfo.notification.NativeNotifications.studioToastHeight());}

    public void menuContext(String id){section=StudioSettings.Section.SETTINGS;selected="component."+id;focusSelected=true;focusPending=true;}
    String menuRole;
    String selectedMenuRole(String id){var roles=dev.hudinfo.menu.MenuOptions.buttons(id);return roles.stream().anyMatch(i->i.role().equals(menuRole))?menuRole:roles.isEmpty()?null:roles.getFirst().role();}
    void selectMenuRole(String id,String role){menuRole=role;}
    private TrialAdmission localPreview(String id) {
        if("notifications".equals(id))return new TrialAdmission(TrialKind.NOTIFICATIONS,true,"hudinfo.notice.try_help");
        if("nearby_access".equals(id)||"inventory_guard".equals(id)||dev.hudinfo.menu.MenuOptions.previewOnly(id))
            return new TrialAdmission(TrialKind.CANVAS,true,"hudinfo.menu.preview_only");
        return null;
    }

    private TrialAdmission selectedTrialAdmission() {
        String id = menuSelection();
        var local = localPreview(id);
        return local != null ? local : trialAdmission(id);
    }

    private void trySelectedMenu() {
        String id = menuSelection();
        var local = localPreview(id);
        if (local == null) {
            if (trialKind(id) == TrialKind.MENU) app.tryMenuDraft(this,id);
            else app.tryHudDraft(this);
            return;
        }
        if (local.kind() == TrialKind.NOTIFICATIONS) {
            errorKey = local.reason();
            demo = minecraft.level == null || dev.hudinfo.notification.NativeNotifications.actual() == null;
        } else demo = true;
        focusView();
        choosePane(Pane.CANVAS);
    }
    public boolean nearbySelected(){return "nearby_access".equals(menuSelection());}
    String menuSelection(){var target=current();return target!=null&&dev.hudinfo.menu.MenuOptions.isMenu(target.context())?target.context():null;}
    boolean focusSelected(){return focusSelected&&!readOnlyCanvas()&&section!=StudioSettings.Section.THEMES&&query.isBlank();}
    // A linked status stays editable under its own ID. Only its visual owner is shared.
    dev.hudinfo.vanilla.VanillaPart nativePreviewOwner() {
        var part=nativeCanvasSelection();
        if(part==null)return null;
        return switch(part){
            case HUNGER, ARMOR, AIR -> dev.hudinfo.vanilla.VanillaPreview.replacedByComposition(canvasDraft(),part)
                ? dev.hudinfo.vanilla.VanillaPart.HEALTH : part;
            default -> part;
        };
    }
    private final java.util.EnumMap<dev.hudinfo.vanilla.VanillaPart,Boolean> projectionVisibility =
        new java.util.EnumMap<>(dev.hudinfo.vanilla.VanillaPart.class);
    private HudConfig visibilityDraft;
    private int visibilityTick;
    public boolean projectionHidden(dev.hudinfo.vanilla.VanillaPart part) {
        var config=canvasDraft();
        int tick=minecraft.player==null?0:minecraft.player.tickCount;
        if (config!=visibilityDraft || tick!=visibilityTick) {
            visibilityDraft=config;
            visibilityTick=tick;
            projectionVisibility.clear();
        }
        var known=projectionVisibility.get(part);
        if(known!=null)return known;
        boolean hidden=dev.hudinfo.vanilla.PresentationVisibility.hidden(config,part);
        projectionVisibility.put(part,hidden);
        return hidden;
    }
    String nativeVisibility(dev.hudinfo.vanilla.VanillaPart part) {
        var config=canvasDraft();
        if (!config.enabled) return "native_fallback";
        var options=dev.hudinfo.vanilla.VanillaOptions.read(config,part);
        if (options.enabled() && !options.visible()) return "disabled";
        if (projectionHidden(part)) return "rule";
        if (part.tab() && (app.vanillaHud().panels().tabs().foreignOwner() ||
            !app.vanillaHud().panels().tabs().safeGeometry(config,gameWidth(),gameHeight(),false))) return "native_fallback";
        if ((part.message()||part.tab()||part.contextual())&&!app.vanillaHud().panels().present(part)) return "no_data";
        boolean custom = part.panel()
            ? options.enabled() && !dev.hudinfo.vanilla.NativePanelOptions.read(config,part).text("panelStyle").equals("VANILLA")
            : dev.hudinfo.vanilla.StatusOptions.read(config,part).custom();
        return custom?"custom_status":options.enabled()?"native_pixels":"native_fallback";
    }
    boolean showNativeInCanvas(dev.hudinfo.vanilla.VanillaPart part){
        if (!demoCanvas() && projectionHidden(part)) return false;
        var selection=nativeCanvasSelection();
        boolean selectedPart=part==selection;
        // Tab fields and title lines are rendered by their composite owner.
        if(selection!=null && demoCanvas()){
            selectedPart|=part==dev.hudinfo.vanilla.VanillaPart.PLAYER_LIST&&selection.tabChild();
            selectedPart|=part==dev.hudinfo.vanilla.VanillaPart.TITLES&&(selection==dev.hudinfo.vanilla.VanillaPart.TITLE||selection==dev.hudinfo.vanilla.VanillaPart.SUBTITLE);
        }
        if(minecraft.level==null)return demoCanvas()&&selectedPart;
        if(focusSelected()){
            if(part==dev.hudinfo.vanilla.VanillaPart.HEALTH)return nativePreviewOwner()==part;
            if(part==selection&&nativePreviewOwner()!=part)return false;
            return selectedPart;
        }
        if(!demo&&part.tab()&&!minecraft.options.keyPlayerList.isDown())return false;
        return !demo || scenarioIndex==0 || !part.panel() || selectedPart;
    }
    private int matchingProperties;
    private java.util.Map<String, List<StudioSettings.Target>> groupedMatches = java.util.Map.of();
    private ContainerPreviewCanvas previewCanvas;
    private boolean advancedProperties;
    // The inspector and canvas always use the same saved scope.
    boolean editingContainerGroup() { return canvasGroup; }
    private enum Pane { COMPONENTS, CANVAS, INSPECTOR }
    private enum InspectorTab { ALL, BASIC, APPEARANCE, PLACEMENT, BEHAVIOR, ADVANCED }
    private static final List<InspectorTab> INSPECTOR_TASKS = List.of(InspectorTab.BASIC, InspectorTab.APPEARANCE, InspectorTab.PLACEMENT, InspectorTab.BEHAVIOR, InspectorTab.ADVANCED, InspectorTab.ALL);
    private InspectorTab inspectorTab = InspectorTab.BASIC;
    private boolean choosingInspectorCategory;
    private Pane compactPane = Pane.CANVAS;
    private StudioCanvas canvas;
    final StudioExamples examples = new StudioExamples();
    int examplesWidth() { return Math.max(84, 50 + dev.hudinfo.theme.NativeTypography.font().width("888/888")); }

    private void exampleButtons(int left, int top, int width) {
        for (int direction : new int[]{-1, 1}) {
            String id = direction < 0 ? "previous" : "next";
            var arrow = viewButton(left + width - (direction < 0 ? examplesWidth() : 22), top, 22,
                Component.literal(direction < 0 ? "←" : "→"), () -> {
                    if (canvas != null) canvas.turnExamples(direction);
                });
            arrow.setHeight(20);
            arrow.visible = arrow.active = false;
            rows.put("canvas.examples." + id, arrow);
        }
    }
    void updateExamples(int page, int count, boolean available) {
        for (int direction : new int[]{-1,1}) {
            String id = direction < 0 ? "previous" : "next";
            var arrow = (net.minecraft.client.gui.components.Button)rows.get("canvas.examples." + id);
            if (arrow == null) continue;
            arrow.visible = count > 1;
            arrow.active = arrow.visible && available;
            if (!arrow.visible) continue;
            var label = Component.translatable("hudinfo.studio.examples." + id, page + 1, count);
            StudioChrome.value(arrow, direction < 0 ? "←" : "→", label.copy().append(". ").append(
                Component.translatable("hudinfo.studio.examples.hint")));
        }
    }
    private StudioInventoryCanvas inventoryPane;
    private String canvasContext = "survival";
    private boolean canvasGroup;
    private String canvasSelector;
    private int canvasPage;
    private InventoryLayoutEditor lastInventorySelection;
    private InventoryLayoutEditor inventoryProperties;
    private String inventoryPropertyFocus;
    private String lastInventoryContext;
    private boolean demo = true;
    private boolean grid;
    private double canvasMagnification = 1;
    private double canvasCenterX = Double.NaN, canvasCenterY = Double.NaN;

    double canvasMagnification() { return canvasMagnification; }
    double canvasCenterX() { return Double.isNaN(canvasCenterX) ? gameWidth() * .5 : canvasCenterX; }
    double canvasCenterY() { return Double.isNaN(canvasCenterY) ? gameHeight() * .5 : canvasCenterY; }

    void setCanvasView(double magnification, double x, double y) {
        canvasMagnification = Math.clamp(magnification, .1, 64);
        canvasCenterX = x;
        canvasCenterY = y;
    }
    /** Explicit pointer/zoom intent is view state, never a draft edit or auto-focus request. */
    void setManualCanvasView(double magnification,double x,double y){manualCanvasView=true;focusPending=false;setCanvasView(magnification,x,y);}
    private String captionSelection;private StudioSettings.Section captionSection;private boolean captionDemo;private net.minecraft.locale.Language captionLanguage;
    private Component canvasCaption;
    Component canvasCaption(){
        var language=net.minecraft.locale.Language.getInstance();boolean example=demoCanvas();
        if(canvasCaption==null||captionSection!=section||!java.util.Objects.equals(selected,captionSelection)||captionDemo!=example||captionLanguage!=language){
            captionSelection=selected;captionSection=section;captionDemo=example;captionLanguage=language;
            var target=current();canvasCaption=Component.translatable(example?"hudinfo.studio.demo_state":"hudinfo.studio.actual_state")
                .append(" · ").append(target==null?section.label():target.label());
        }
        return canvasCaption;
    }
    private double inventoryMagnification = 1;
    private double inventoryCenterX = Double.NaN, inventoryCenterY = Double.NaN;
    double inventoryMagnification() { return inventoryMagnification; }
    private dev.hudinfo.inventory.preview.PreviewLayout.Rect inventoryFit;
    private int inventoryFitWidth, inventoryFitHeight;

    dev.hudinfo.inventory.preview.PreviewLayout.Rect inventoryFitBounds(InventoryLayoutEditor editor) {
        if (inventoryFit == null || inventoryFitWidth != editor.width || inventoryFitHeight != editor.height || inventoryMagnification == 1 && Double.isNaN(inventoryCenterX)) {
            inventoryFit = editor.embeddedFitBounds();
            inventoryFitWidth = editor.width;
            inventoryFitHeight = editor.height;
        }
        return inventoryFit;
    }

    double inventoryCenterX(dev.hudinfo.inventory.preview.PreviewLayout.Rect fit) {
        return Double.isNaN(inventoryCenterX) ? fit.x() + fit.width() * .5 : inventoryCenterX;
    }

    double inventoryCenterY(dev.hudinfo.inventory.preview.PreviewLayout.Rect fit) {
        return Double.isNaN(inventoryCenterY) ? fit.y() + fit.height() * .5 : inventoryCenterY;
    }

    void setInventoryView(double magnification, double x, double y) {
        if (magnification == 1 && x == 0 && y == 0) inventoryFit = null;
        inventoryMagnification = Math.clamp(magnification, .55, 8);
        inventoryCenterX = x == 0 && y == 0 ? Double.NaN : x;
        inventoryCenterY = x == 0 && y == 0 ? Double.NaN : y;
    }

    private int footerReserve = 61;
    private final java.util.Set<String> locked = new java.util.HashSet<>();
    private Component profileLabel = Component.empty();
    private int contentTop;
    private int inspectorLeft;
    private int inspectorTop;
    private int contentLeft;
    private int columnWidth;
    private int sectionRail;
    private int canvasStart;
    private boolean desktopToolbar;
    private StudioProfilePanel profilePanel;
    private HudConfig profileSample;
    private boolean inventorySample;
    private boolean compactCanvasTools;
    private ButtonState toolbar;
    private record ButtonState(net.minecraft.client.gui.components.Button undo,
                               net.minecraft.client.gui.components.Button redo) {}
    private StudioChrome chrome;
    private record PropertyCaption(java.util.List<net.minecraft.util.FormattedCharSequence> lines, String source, int sourceWidth, int left, int width) {}
    private final java.util.Map<String,net.minecraft.client.gui.navigation.ScreenRectangle> fieldRows=new java.util.LinkedHashMap<>();private String highlightedProperty;private long highlightUntil;private int captionLineLimit=Integer.MAX_VALUE;
    private final java.util.Map<AbstractWidget, PropertyCaption> propertyLabels = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, AbstractWidget> rows = new java.util.LinkedHashMap<>();

    public StudioScreen(HudInfoClient app, Screen parent, HudConfig initial, Consumer<HudConfig> saved) {
        this(app, parent, initial, saved, StudioSettings.Section.HUD);
    }

    StudioScreen(HudInfoClient app, Screen parent, HudConfig initial, Consumer<HudConfig> saved,
            StudioSettings.Section section) {
        super("hudinfo.unified.studio", app, parent, initial, saved);
        this.section = section;
        enableHistory();
    }

    private List<StudioSettings.Target> targets() {
        searchPending = false;
        if (query.isBlank()) {
            return StudioSettings.navigation(app, draft).stream()
                .filter(t -> t.section() == section && listed(t))
                .filter(t -> !(parent instanceof HudEditorScreen) || !t.opensHudCanvas())
                .toList();
        }
        var key = searchKey();
        if (searchIndex != null && !key.equals(searchIndex.key())) invalidateSearch();
        if (searchIndex == null) {
            searchPending = true;
            directFields = java.util.Set.of();
            groupedMatches = java.util.Map.of();
            matchingProperties = 0;
            return List.of();
        }
        String[] terms = StudioSettings.searchTerms(query);
        // A shared component alias should never bury the exact localized name of a field.
        String requested = String.join(" ", terms);
        var exact = new java.util.ArrayList<StudioSettings.Target>();
        var related = new java.util.ArrayList<StudioSettings.Target>();
        for (var entry : searchIndex.entries()) {
            if (!StudioSettings.matches(entry.text(), terms)) continue;
            (entry.caption().equals(requested) || entry.fullCaption().equals(requested) ? exact : related).add(entry.target());
        }
        if (exact.size() > 8) {
            related.addAll(0, exact);
            exact.clear();
        }
        directFields = exact.stream().map(StudioSettings.Target::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
        groupedMatches = related.stream().collect(java.util.stream.Collectors.groupingBy(StudioScreen::searchOwner,
            java.util.LinkedHashMap::new, java.util.stream.Collectors.toList()));
        matchingProperties = related.size() + exact.size();
        if (searchGroup != null) return groupedMatches.getOrDefault(searchGroup, List.of());
        if (matchingProperties <= 8) exact.addAll(related);
        else for (var group : groupedMatches.values())
            exact.add(group.stream().filter(target -> target.focus() == null).findFirst().orElse(group.getFirst()));
        return List.copyOf(exact);
    }



    /** Legacy links and the current inspector can name the same property. Combine the search terms
     * while preserving distinct menu roles and local/group scope, including their deep links. */
    private void indexEntry(java.util.Map<String,SearchEntry> entries, StudioSettings.Target target,
                            StudioSettings.SearchLabels labels) {
        if (!target.searchable() || parent instanceof HudEditorScreen && target.opensHudCanvas()) return;
        String id = target.id();
        String key = target.focus() != null && !id.contains(".field.button.")
            && switch (target.route()) {
                case COMPONENT, NATIVE_COMPONENT, ENTITY, EFFECT, CROP -> true;
                default -> false;
            } ? searchOwner(target) + "|" + target.focus() : id;
        var previous = entries.get(key);
        String property = labels.property(target);
        String label = labels.label(target, property);
        var text = labels.text(target, label);
        if (previous == null) entries.put(key, SearchEntry.describe(target, text, label, property));
        else {
            boolean modern = target.route() == StudioSettings.Route.COMPONENT || target.route() == StudioSettings.Route.NATIVE_COMPONENT;
            var preferred = modern && !id.startsWith("hud.") ? target : previous.target();
            String combined = previous.text() + " " + text;
            entries.put(key, preferred == target ? SearchEntry.describe(target, combined, label, property)
                : new SearchEntry(preferred, combined, previous.caption(), previous.fullCaption()));
        }
    }

    private static String searchOwner(StudioSettings.Target target) {
        if (target.route() == StudioSettings.Route.BROWSER_COMPONENT) return "browser";
        String context = target.context();
        if (context != null) {
            if (context.startsWith("group:")) context = context.substring(6);
            int separator = context.indexOf('|');
            if (separator >= 0) context = context.substring(0, separator);
        }
        String family = switch (target.route()) {
            case INVENTORY_COMPONENT, INVENTORY_LAYOUT, INVENTORY -> "inventory";
            case CONTAINER_COMPONENT, CONTAINER -> "container";
            case ENTITY, EFFECT, CROP -> "COMPONENT";
            default -> target.route().name();
        };
        if (target.route() == StudioSettings.Route.ENTITY || target.route() == StudioSettings.Route.EFFECT
                || target.route() == StudioSettings.Route.CROP)
            context = target.route().name().toLowerCase(java.util.Locale.ROOT) + "_info";
        return family + ":" + (context == null ? target.title() : context);
    }

    List<StudioSettings.Target> searchTargets(List<StudioSettings.Target> targets) {
        var expansion = new SearchExpansion(targets);
        while (expansion.more()) expansion.expand();
        return expansion.results;
    }

    private final class SearchExpansion {
        final java.util.ArrayList<StudioSettings.Target> results;
        final java.util.ArrayList<StudioSettings.Target> owners = new java.util.ArrayList<>();
        private final java.util.EnumMap<StudioSettings.Route, java.util.Map<String,java.util.Set<String>>> byContext =
            new java.util.EnumMap<>(StudioSettings.Route.class);
        private List<StudioProperties.Property<?>> menuProperties;
        private int cursor;

        SearchExpansion(List<StudioSettings.Target> targets) {
            results = new java.util.ArrayList<>(targets);
            for (var target : targets) {
                if (target.focus() != null)
                    byContext.computeIfAbsent(target.route(), ignored -> new java.util.HashMap<>())
                        .computeIfAbsent(target.context(), ignored -> new java.util.HashSet<>()).add(target.focus());
                else if (component(target)) owners.add(target);
            }
        }

        boolean more() { return cursor < owners.size(); }
        private List<StudioProperties.Property<?>> menuProperties() {
            if (menuProperties == null) menuProperties = MenuBindings.properties();
            return menuProperties;
        }

        void expand() {
            var owner = owners.get(cursor++);
            var contexts = byContext.get(owner.route());
            var existing = contexts == null ? new java.util.HashSet<String>()
                : new java.util.HashSet<>(contexts.getOrDefault(owner.context(), java.util.Set.of()));
            var registered = switch (owner.id()) {
                case "indicator.global" -> List.<StudioProperties.Property<?>>of(StudioProperties.GLOBAL_REVERSE);
                case "component.block_info" -> java.util.stream.Stream.concat(java.util.stream.Stream.of(StudioProperties.BLOCK_MODE),InformationBindings.properties("block_info").stream()).toList();
                case "component.entity_info" -> InformationBindings.properties("entity_info");
                case "component.item_tooltip" -> TooltipBindings.properties();
                case "component.main_menu", "component.pause_menu" -> menuProperties().stream().filter(p->p.target().context().equals(owner.context())).toList();
                case "component.environment_info" -> StudioProperties.ENVIRONMENT;
                case "component.interaction_info" -> List.<StudioProperties.Property<?>>of(StudioProperties.WORLD_OFFERS);
                default -> List.<StudioProperties.Property<?>>of();
            };
            for (var property : registered) {
                String focus = property.target().focus();
                if (!existing.contains(focus) && property.available().test(draft)) {
                    existing.add(focus);
                    results.add(property.target());
                }
            }
            for (var field : StudioInspector.fields(StudioScreen.this, owner,true)) {
                String key = field.key();
                if (("item_tooltip".equals(owner.context())&&field.role()==StudioInspector.Role.ACTION) || !field.available() || field.role()==StudioInspector.Role.NAVIGATION&&!key.equals("hudinfo.studio.safe_preview")||field.role()==StudioInspector.Role.CONTEXT||field.role()==StudioInspector.Role.STATUS || !key.startsWith("hudinfo.") && !key.equals("@inventory_mode") || !existing.add(key)) continue;
                String raw = key.equals("hudinfo.indicator.width") ? "numeric width точна ширина"
                    : key.equals("@inventory_mode") ? "mode режим" : key.substring(key.lastIndexOf('.') + 1);
                String alias = CAMEL_CASE.matcher(raw).replaceAll("$1 $2").replace('_', ' ');
                results.add(new StudioSettings.Target(owner.id() + ".field." + (key.startsWith("hudinfo.")?key.substring(8):"inventoryMode"),
                    owner.section(), owner.title(), owner.route(), owner.context(), field.widgetPage(), key,
                    owner.aliases() + " " + alias + ("hudinfo.food.world_mode".equals(key)
                        ? " food world mode їжа режим у світі" : "")));
            }
        }
    }
    private int focusWidth=-1,focusHeight=-1,focusGameWidth=-1,focusGameHeight=-1;
    private long focusResources=-1;
    private net.minecraft.locale.Language focusLanguage;
    @Override protected void init() {
        if(transitionStarted==0)transitionStarted=System.nanoTime();
        // Neutral widget rebuilds retain the camera. Geometry/resource changes are explicit refit causes.
        long resources=app.themes().resourceRevision();var language=net.minecraft.locale.Language.getInstance();
        if(focusSelected&&focusWidth>=0&&(focusWidth!=width||focusHeight!=height||focusGameWidth!=gameWidth()
            ||focusGameHeight!=gameHeight()||focusResources!=resources||focusLanguage!=language))focusPending=true;
        focusWidth=width;focusHeight=height;focusGameWidth=gameWidth();focusGameHeight=gameHeight();focusResources=resources;focusLanguage=language;
        // Only the search responder can rebuild without editing the draft or changing the editor context.
        // Search cache already tracks language/resources/config; view-only rebuilds keep it.
        lastToastReserve=toastReserve();
        rows.clear();
        causeButton=null;causeReason=null;causeFields=null;
        widgetResources=app.themes().resourceRevision();widgetLanguage=net.minecraft.locale.Language.getInstance();captionLineLimit=Integer.MAX_VALUE;captionLimits.clear();
        propertyLabels.clear();fieldRows.clear();tooltipObstacles=null;
        if (inventoryPane != null && inventoryPane.dragging() || canvas != null && canvas.dragging()) finishCanvasGesture();
        canvas = null;
        inventoryPane = null;
        previewCanvas = null;
        inventoryProperties = null;
        profileLabel = activeProfileLabel();
        chrome = new StudioChrome(font, draft, app.themes());
        chrome.reducedMotion = reducedMotion;
        boolean wide = width >= 720;
        boolean compact = width < 640;
        int w = Math.min(1120, width - 16), x = (width - w) / 2;
        contentLeft = x;
        int tabs = wide ? 7 : 4;
        int tab = (w - 4 * (tabs - 1)) / tabs;
        desktopToolbar = width >= 640;
        int toolWidth = Math.max(64, Math.min(w / 4, Math.max(font.width(Component.translatable("hudinfo.studio.undo")),
            font.width(Component.translatable("hudinfo.studio.redo"))) + 12));
        int tryWidth = Math.min(width / 3, 132);
        int historyRight = x + w - (desktopToolbar && !appliesToParent() ? tryWidth + 8 : 0);
        int searchLeft = desktopToolbar ? x + Math.max(150,(int)Math.ceil(font.width(Component.translatable("hudinfo.studio.title"))*1.35)+12) : x;
        int toolbarY = desktopToolbar ? 12 : 24;
        int headerShift=desktopToolbar?Math.max(0,chrome.headerBottom(width)+4-48):0;
        var previousSearch = searchReturn;
        int resultWidth = previousSearch == null ? 0 : Math.min(font.width(Component.translatable("hudinfo.studio.search_restore"))+18, width / 4);
        int toolbarAvailable=historyRight-searchLeft-2*toolWidth-8;
        boolean inlineStatus=desktopToolbar&&width>=860&&!appliesToParent();
        String measuredMenu = inlineStatus ? menuSelection() : null;
        var measuredAdmission = inlineStatus ? selectedTrialAdmission() : null;
        int statusWidth=inlineStatus?Math.clamp(font.width(trialStatus(measuredAdmission))+14,120,Math.max(120,toolbarAvailable/2)):0;
        int searchWidth=Math.max(40,toolbarAvailable-resultWidth-(inlineStatus?statusWidth+8:0));
        String requestedText = previousSearch == null ? query : previousSearch.query();
        // The native EditBox owns the selection, caret and horizontal text scroll.
        // Updating the list must not turn a middle-of-string edit into an append.
        if (updatingQuery && search != null && search.getValue().equals(requestedText)) {
            search.setPosition(searchLeft, toolbarY);
            search.setWidth(searchWidth);
            addRenderableWidget(search);
        } else {
            search = addRenderableWidget(chrome.input(searchLeft, toolbarY, searchWidth,
                Component.translatable("hudinfo.studio.search")));
            search.setMaxLength(80);
            search.setHint(Component.translatable("hudinfo.studio.search"));
            search.setValue(requestedText);
        }
        if (previousSearch != null) rows.put("search.restore", viewButton(searchLeft + search.getWidth() + 4,
            toolbarY, resultWidth - 4, Component.translatable("hudinfo.studio.search_restore"), this::restoreSearch));
        search.setResponder(value -> {
            focusFirstResult = false;
            if (searchPending && !query.isBlank() && !value.isBlank() && searchGroup == null) {
                query = value;
                selected = null;
                page = 0;
                focusTarget = "search";
                return;
            }
            // A new query returns to the view that started it, including a previous search result.
                if(query.isBlank()&&!value.isBlank()){searchOrigin=navigationState();searchOriginSection=section;focusSelected=false;focusPending=false;setCanvasView(1,Double.NaN,Double.NaN);}
            if(value.isBlank()&&searchOrigin!=null){leaveSearch();return;}
            searchReturn = null;
            searchBreadcrumb=null;
            query = value;
            if(!value.isBlank())canvasGroup=false;
            searchGroup = null;
            if (width < 720) compactPane = Pane.COMPONENTS;
            page = 0;
            selected = null;
            focusTarget = "search";
            updatingQuery = true;
            try {
                rebuildWidgets();
            } finally {
                updatingQuery = false;
            }
        });
        var undo = button(historyRight - 2 * toolWidth - 4, toolbarY, toolWidth, Component.translatable("hudinfo.studio.undo"), () -> replayDraft(true));
        var redo = button(historyRight - toolWidth, toolbarY, toolWidth, Component.translatable("hudinfo.studio.redo"), () -> replayDraft(false));
        toolbar = new ButtonState(undo, redo);
        rows.put("undo", undo);
        rows.put("redo", redo);
        boolean focusCanvas = !wide && compactPane == Pane.CANVAS && query.isBlank();
        boolean focusPane = focusCanvas || compact && compactPane == Pane.INSPECTOR && query.isBlank();
        boolean profilePreview = section == StudioSettings.Section.PROFILES && query.isBlank();
        // Desktop sections use the top navigation, leaving three working columns.
        boolean desktopNav = false;
        int navigationWidth=java.util.Arrays.stream(StudioSettings.Section.values())
            .mapToInt(c->font.width(c.label())+44).max().orElse(120);
        sectionRail = desktopNav ? Math.min(Math.max(116,navigationWidth),Math.max(116,width/5)) : 0;
        for (var category : StudioSettings.Section.values()) {
            if (focusPane || compact && !choosingSection) continue;
            int index = category.ordinal();
            var control = viewButton(desktopNav ? x : x + (index % tabs) * (tab + 4),
                desktopNav ? 57 + index * 26 : (compact ? 70 : 48+headerShift) + (index / tabs) * 22, desktopNav ? sectionRail - 10 : tab, category.label(), () -> {
                navigate(category);
            });
            StudioChrome.mark(control, desktopNav ? StudioChrome.Role.ROW : StudioChrome.Role.TAB, category == section && query.isBlank());
            if (wide) StudioChrome.icon(control, StudioChrome.Icon.valueOf(category.name()));
            if(category==StudioSettings.Section.THEMES||category==StudioSettings.Section.PROFILES)
                tooltip(control,"hudinfo.studio.scope_help."+category.name().toLowerCase(java.util.Locale.ROOT));
            rows.put("section." + category.name(), control);
        }

        if (compact && !focusPane) {
            var sections = viewButton(x, 48, w, section.label().copy().append("  ⌄"), () -> { choosingSection = !choosingSection; rebuildWidgets(); });
            rows.put("sections", sections);
        }
        visibleTargets = targets();
        var matches = visibleTargets;
        if (selected == null && query.isBlank() && section == StudioSettings.Section.HUD) {
            selected = matches.stream().filter(t -> t.route() == StudioSettings.Route.NATIVE_COMPONENT && "HEALTH".equals(t.context()))
                .findFirst().map(StudioSettings.Target::id).orElse(null);
            if (selected != null) focusView();
        }
        if (query.isBlank()) groupedMatches = java.util.Map.of();
        boolean hud = menuSelection()!=null || section == StudioSettings.Section.HUD || section == StudioSettings.Section.INFORMATION
            || section == StudioSettings.Section.THEMES;
        int start = focusPane ? 48 : wide ? 76+headerShift : compact ? (choosingSection ? 117 : 73) : 95+headerShift;
        // Keep paging and grouped-search navigation above the status and Save/Cancel rows.
        int footerBase = (focusCanvas ? 47 : 65) + (!query.isBlank() && searchGroup != null ? 24 : 0);
        footerReserve = footerNoticeKey() == null ? footerBase
            : footerBase + font.split(Component.translatable(footerNoticeKey()), w).size() * 10;
        var highlighted = current();
        if (highlighted == null && !matches.isEmpty()) highlighted = matches.getFirst();
        boolean searchPreview = wide && !query.isBlank() && highlighted != null && highlighted.route() == StudioSettings.Route.PREVIEW;
        boolean inventory = !"nearby_access".equals(menuSelection())&&!"inventory_guard".equals(menuSelection())&&minecraft.level!=null&&(section == StudioSettings.Section.INVENTORY || section == StudioSettings.Section.CONTAINERS || searchPreview
            || profilePreview && inventorySample);
        boolean integratedCanvas = hud || inventory || searchPreview || profilePreview || !query.isBlank();
        if (!wide && integratedCanvas) {
            int paneWidth = (w - 8) / 3;
            for (var pane : Pane.values()) {
                var control = viewButton(x + pane.ordinal() * (paneWidth + 4), start, paneWidth,
                    paneLabel(pane), () -> {
                        choosePane(pane);
                    });
                StudioChrome.mark(control, StudioChrome.Role.TAB, pane == compactPane);
                tooltip(control, "hudinfo.studio.pane_help." + pane.name().toLowerCase(java.util.Locale.ROOT));
                rows.put("pane." + pane.name(), control);
            }
            start += 25;
        }
        contentTop = start+toastReserve();
        boolean showTree = !integratedCanvas || wide || compactPane == Pane.COMPONENTS || !compact && compactPane != Pane.CANVAS;
        boolean showInspector = (!integratedCanvas || wide || compactPane == Pane.INSPECTOR || !compact && compactPane != Pane.CANVAS)
            && (!compact || query.isBlank() || compactPane==Pane.INSPECTOR);
        if (compact && query.isBlank() && !integratedCanvas) {
            int backWidth = (w - 4) / 2;
            rows.put("pane.COMPONENTS", viewButton(x, start, backWidth, paneLabel(Pane.COMPONENTS), () -> choosePane(Pane.COMPONENTS)));
            rows.put("pane.INSPECTOR", viewButton(x + backWidth + 4, start, backWidth, paneLabel(Pane.INSPECTOR), () -> choosePane(Pane.INSPECTOR)));
            contentTop += 25;
            showTree = compactPane != Pane.INSPECTOR;
            showInspector = compactPane == Pane.INSPECTOR;
        }
        int treeLeft = x + sectionRail;
        int headingTop = Math.max(desktopNav ? 77 : 0,contentTop + 16);
        int listRowHeight=Math.max(24,dev.hudinfo.theme.NativeTypography.lineHeight(font)*2+6);
        desktopTree = (integratedCanvas || section==StudioSettings.Section.SETTINGS) && query.isBlank() && section != StudioSettings.Section.PROFILES;
        int count = Math.max(1, (height - headingTop - footerReserve - (desktopTree ? 0 : 27)) / listRowHeight);
        treeCapacity = count;
        treeMaxOffset = Math.max(0, matches.size() - count);
        if (!searchPending) page = Math.clamp(page, 0, treeMaxOffset);
        for (int index = 0; !desktopTree && !browsingTree && selected != null && index < matches.size(); index++) {
            if (matches.get(index).id().equals(selected)) {
                if (index < page || index >= page + count) page = Math.min(index, treeMaxOffset);
                break;
            }
        }
        var shown = searchPending ? List.<StudioSettings.Target>of() : matches.subList(page, Math.min(matches.size(), page + count));
        final String currentSelection = selected;
        if (!searchPending && matches.stream().noneMatch(t -> t.id().equals(currentSelection))) selected = shown.isEmpty() ? null : shown.getFirst().id();
        boolean previewSelected = current() != null && current().section() == StudioSettings.Section.CONTAINERS
            && (current().route() == StudioSettings.Route.PREVIEW || current().route() == StudioSettings.Route.BROWSER_COMPONENT);
        int listWidth = wide && (integratedCanvas || section==StudioSettings.Section.SETTINGS) ? Math.min(165,Math.max(120,width/6)) : compact ? w : w / 2 - 3;
        treeRight = showTree ? treeLeft + listWidth : treeLeft;
        treeTop = headingTop;
        treeBottom = height - footerReserve + 20;
        int inspectorWidth = wide && section==StudioSettings.Section.SETTINGS&&!integratedCanvas ? w-listWidth-12 : wide && integratedCanvas ? Math.min(240,Math.max(170,width/4)) : compact ? w : w - listWidth - 6;
        inspectorLeft = compact ? x : x + w - inspectorWidth;
        columnWidth = inspectorWidth;
        inspectorTop = contentTop + 33; // Leave room for Actual availability/provenance above the first control.
        if (profilePreview && inventorySample && minecraft.level!=null) {
            inventoryProperties = new InventoryLayoutEditor(app, this, profileSample, null, true);
            inventoryProperties.mount(gameWidth(), gameHeight(), true);
        } else if (inventory && integratedCanvas && !previewSelected) prepareInventoryEditor();
        if (integratedCanvas && (wide || compactPane == Pane.CANVAS)) {
            int canvasLeft = wide ? treeLeft + listWidth + 8 : x;
            canvasStart = canvasLeft;
            int canvasWidth = wide ? inspectorLeft - canvasLeft - 6 : w;
            boolean scenarioMenu = !inventory && choosingScenario && !profilePreview;
            boolean showTools = !compact || compactCanvasTools;
            boolean stackedInventoryTools=!scenarioMenu&&!compact&&canvasWidth<440;
            int top = contentTop + (scenarioMenu ? 116 : stackedInventoryTools ? 72 : wide && !inventory && !profilePreview && !previewSelected ? 48 : profilePreview || previewSelected ? 24 : scenarioMenu ? 116 : stackedInventoryTools ? 72 : showTools ? 48 : 24);
            int canvasHeight = Math.max(1, height - top - footerReserve);
            if (previewSelected) previewCanvas = new ContainerPreviewCanvas(this, canvasLeft, top, canvasWidth, canvasHeight);
            else if (inventory) mountInventory(canvasLeft, top, canvasWidth, canvasHeight);
            else {
                canvas = new StudioCanvas(this, canvasLeft, top, canvasWidth, canvasHeight);
                if (demoCanvas() && !focusSelected() && !readOnlyCanvas() && minecraft.level != null)
                    exampleButtons(canvasLeft,top,canvasWidth);
            }
            if (profilePreview) {
                rows.put("profile.preview.back", button(canvasLeft, contentTop, canvasWidth, Component.translatable("hudinfo.studio.profile_preview_toggle"), () -> { if(profilePanel!=null)profilePanel.togglePreviewWorking(); }));
            } else {
            boolean showCanvasInspector = inventory && !compact && !previewSelected;
            int option = inventory && !showCanvasInspector ? (canvasWidth - 4) / 2 : (canvasWidth - 8) / 3;
            int primary = stackedInventoryTools?canvasWidth:Math.max(option, Math.min(canvasWidth / 2,
                2 * Math.max(font.width(Component.translatable("hudinfo.studio.actual_state")),
                font.width(Component.translatable("hudinfo.studio.demo_state"))) + 26));
            int remaining = canvasWidth - primary - (inventory && !showCanvasInspector ? 4 : 8);
            int contextWidth = stackedInventoryTools?(canvasWidth-4)/2:inventory && !showCanvasInspector&&!compact ? remaining : remaining / 2;
            int half = (primary - 2) / 2;
            var actualMode = viewButton(canvasLeft, contentTop, half, Component.translatable("hudinfo.studio.actual_state"), () -> setDemo(false));
            var demoMode = viewButton(canvasLeft + half + 2, contentTop, primary - half - 2, Component.translatable("hudinfo.studio.demo_state"), () -> setDemo(true));
            StudioChrome.mark(actualMode, StudioChrome.Role.TAB, !demo);
            StudioChrome.mark(demoMode, StudioChrome.Role.TAB, demo);
            tooltip(actualMode, "hudinfo.studio.preview_help.actual");
            tooltip(demoMode, inventory ? "hudinfo.studio.preview_help.demo" : "hudinfo.studio.preview_help.demo_hud");
            rows.put("preview.actual", actualMode);
            rows.put("preview.demo", demoMode);
            if (!previewSelected || !wide) {
            var scenario = viewButton(stackedInventoryTools?canvasLeft:canvasLeft + primary + 4, contentTop+(stackedInventoryTools?24:0), contextWidth, previewSelected ? paneLabel(Pane.INSPECTOR) : inventory ? inventoryCapability() : canvasScenarioLabel(), () -> {
                if (previewSelected) {
                    choosePane(Pane.INSPECTOR);
                    return;
                }
                if (inventory) { chooseInventoryContext(); return; }
                choosingScenario = !choosingScenario;
                rebuildWidgets();
                setInitialFocus();
            });
            scenario.active = inventory || demo || canvas != null;
            StudioChrome.mark(scenario, previewSelected ? StudioChrome.Role.ACTION : StudioChrome.Role.SELECT, false);
            rows.put("canvas.scenario", scenario);
            }
            if (scenarioMenu) {
                int span = (canvasWidth - 8) / 3;
                for (int i = 0; i <= SCENARIOS.size(); i++) {
                    int optionIndex = i;
                    var context = SCENARIOS.get(Math.min(i,SCENARIOS.size()-1));
                    var choice = viewButton(canvasLeft + (i % 3) * (span + 4), contentTop + 24 + (i / 3) * 22,
                        span, i==SCENARIOS.size()?Component.translatable("hudinfo.studio.focus_selected"):scenarioLabel(context), () -> {
                            if(optionIndex==SCENARIOS.size())focusView();else {if(focusSelected){focusSelected=false;setCanvasView(overviewZoom,overviewX,overviewY);}scenarioIndex=optionIndex;}
                            choosingScenario = false;
                            focusTarget = "canvas.scenario";
                            rebuildWidgets();
                            setInitialFocus();
                        });
                    StudioChrome.mark(choice, StudioChrome.Role.TAB, focusSelected?i==SCENARIOS.size():i == scenarioIndex);
                    rows.put("canvas.scenario." + i, choice);
                }
            }
            if ((canvas != null || inventoryPane != null) && !scenarioMenu && showTools) {
                int toolCount=wide && canvas!=null?7:5;
                int span = (canvasWidth - 4*(toolCount-1)) / toolCount;
                int projectionToolbarY = contentTop + (stackedInventoryTools?48:24);
                rows.put("canvas.zoom_out", viewButton(canvasLeft, projectionToolbarY, span, Component.translatable("hudinfo.studio.zoom_out"),
                    () -> adjustCanvasZoom(.8)));
                rows.put("canvas.zoom_in", viewButton(canvasLeft + span + 4, projectionToolbarY, span, Component.translatable("hudinfo.studio.zoom_in"),
                    () -> adjustCanvasZoom(1.25)));
                rows.put("canvas.fit", viewButton(canvasLeft + 2 * (span + 4), projectionToolbarY, span, Component.translatable("hudinfo.studio.zoom_fit"),
                    this::fitCanvas));
                rows.get("canvas.fit").setTooltip(Tooltip.create(Component.translatable("hudinfo.studio.canvas_view_help")));
                rows.put("canvas.all",viewButton(canvasLeft+3*(span+4),projectionToolbarY,span,Component.translatable("hudinfo.studio.zoom_all"),this::showAllCanvas));
                rows.put("canvas.focus", viewButton(canvasLeft + 4 * (span + 4), projectionToolbarY, span, Component.translatable("hudinfo.studio.zoom_focus"),
                    this::focusCanvasSelection));
            }
            if (wide && canvas != null && !scenarioMenu && showTools) {
                int span=(canvasWidth-24)/7;
                var backdrop=viewButton(canvasLeft+5*(span+4),contentTop+(stackedInventoryTools?48:24),span,Component.literal("▧"),()->{worldBackdrop=!worldBackdrop;rebuildWidgets();});
                tooltip(backdrop,worldBackdrop?"hudinfo.studio.backdrop.world":"hudinfo.studio.backdrop.neutral");
                StudioChrome.mark(backdrop,StudioChrome.Role.TAB,worldBackdrop);rows.put("canvas.backdrop",backdrop);
                var motion=viewButton(canvasLeft+6*(span+4),contentTop+(stackedInventoryTools?48:24),span,Component.literal("≈"),()->{reducedMotion=!reducedMotion;rebuildWidgets();});
                tooltip(motion,reducedMotion?"hudinfo.studio.motion.off":"hudinfo.studio.motion.on");
                StudioChrome.mark(motion,StudioChrome.Role.TAB,!reducedMotion);rows.put("canvas.motion",motion);
            }
            for(var action:java.util.Map.of("canvas.zoom_out",StudioChrome.Icon.ZOOM_OUT,"canvas.zoom_in",StudioChrome.Icon.ZOOM_IN,"canvas.fit",StudioChrome.Icon.FIT,"canvas.all",StudioChrome.Icon.ALL,"canvas.focus",StudioChrome.Icon.FOCUS,"canvas.backdrop",StudioChrome.Icon.BACKDROP,"canvas.motion",StudioChrome.Icon.MOTION).entrySet()){
                var widget=rows.get(action.getKey());if(widget instanceof net.minecraft.client.gui.components.Button button){var label=button.getMessage();StudioChrome.iconOnly(button,action.getValue(),label);if(button.getWidth()>=font.width(Component.translatable("hudinfo.studio.fit_short"))+30&&action.getKey().equals("canvas.fit"))button.setMessage(Component.translatable("hudinfo.studio.fit_short"));else if(button.getWidth()>=font.width(Component.translatable("hudinfo.studio.focus_short"))+30&&action.getKey().equals("canvas.focus"))button.setMessage(Component.translatable("hudinfo.studio.focus_short"));if(!action.getKey().equals("canvas.backdrop")&&!action.getKey().equals("canvas.motion"))button.setTooltip(Tooltip.create(label));}
            }
            if (rows.containsKey("canvas.fit")) tooltip((net.minecraft.client.gui.components.Button) rows.get("canvas.fit"), "hudinfo.studio.canvas_zoom_help");
            if (rows.containsKey("canvas.focus")) tooltip((net.minecraft.client.gui.components.Button) rows.get("canvas.focus"), "hudinfo.studio.canvas_zoom_help");
            if (!inventory || showCanvasInspector || compact) viewButton(stackedInventoryTools?canvasLeft+contextWidth+4:canvasLeft + primary + contextWidth + 8, contentTop+(stackedInventoryTools?24:0), stackedInventoryTools?canvasWidth-contextWidth-4:remaining - contextWidth,
                Component.translatable(inventory&&!compact ? "hudinfo.studio.pane.inspector" : compact ? "hudinfo.studio.canvas_tools" : grid ? "hudinfo.studio.grid_on" : "hudinfo.studio.grid_off"), () -> {
                    if (inventory&&!compact) { openInventoryInspector(); return; }
                    if (compact) { compactCanvasTools = !compactCanvasTools; rebuildWidgets(); return; }
                    grid = !grid; rebuildWidgets();
                });
            }
        }
        for (int i = 0; showTree && !desktopTree && (section != StudioSettings.Section.PROFILES || !query.isBlank()) && i < shown.size(); i++) {
            var target = shown.get(i);
            var group = groupedMatches.get(searchOwner(target));
            boolean direct = !query.isBlank() && directFields.contains(target.id());
            boolean expandGroup = !direct && !query.isBlank() && searchGroup == null && group != null && group.size() > 1
                && matchingProperties > 8;
            Component caption = direct && directFields.size()==1 ? target.propertyLabel()
                    : expandGroup ? Component.translatable(target.title()).append("  ›")
                : !query.isBlank() && (searchGroup != null || dev.hudinfo.widget.WidgetOptions.custom(target.context()) && target.focus()!=null) ? (searchGroup==null?target.label().copy().append(" · ").append(target.propertyLabel()):target.propertyLabel()) : target.label();

            var control = viewButton(treeLeft, headingTop + i * listRowHeight, listWidth, caption, () -> {
                if (expandGroup) {
                    searchGroup = searchOwner(target);
                    page = 0;
                    selected = null;
                    rebuildWidgets();
                    return;
                }
                boolean fromSearch=!query.isBlank();
                if(!fromSearch)selectEditorTarget(target);
                if(fromSearch)inspectorOffset = 0;
                choosingInspectorCategory = false;
                focusTarget = target.id();
                if (fromSearch || target.route() == StudioSettings.Route.EQUIPMENT || target.opensHudCanvas()) open(target);
                else if (target.route() == StudioSettings.Route.PREVIEW) {
                    inspectorOffset = 0;
                    advancedProperties = false;
                    choosePane(Pane.INSPECTOR);
                } else if (compact) choosePane(Pane.INSPECTOR);
                else rebuildWidgets();
            });
            control.setHeight(listRowHeight-2);StudioChrome.mark(control, StudioChrome.Role.ROW, target.id().equals(selected));
            if (wide) {
                if (target.route() == StudioSettings.Route.NATIVE_COMPONENT) StudioChrome.icon(control, StudioChrome.Icon.HUD);
                else if (target.route() == StudioSettings.Route.CONTAINER_COMPONENT || target.route() == StudioSettings.Route.PREVIEW
                    || target.route() == StudioSettings.Route.BROWSER_COMPONENT) StudioChrome.icon(control, StudioChrome.Icon.CONTAINERS);
                else if (target.route() == StudioSettings.Route.COMPONENT) StudioChrome.icon(control, StudioChrome.Icon.COMPONENT);
            }
            if (!query.isBlank() || font.width(caption) > listWidth - 12)
                control.setTooltip(Tooltip.create(!query.isBlank() ? target.breadcrumb().append(" · ").append(target.propertyLabel()) : caption));
            rows.put(target.id(), control);
        }
        if (showTree && desktopTree && !themeCatalog()) mountTree(matches, treeLeft, headingTop, listWidth, height - footerReserve);
        if (showTree && searchGroup != null && !query.isBlank()) {
            rows.put("search.back", viewButton(x, height - footerReserve + 24, listWidth,
                Component.translatable("gui.back"), () -> {
                    searchGroup = null;
                    selected = null;
                    page = 0;
                    rebuildWidgets();
                }));
        }
        if (showTree && !desktopTree && treeMaxOffset > 0 && (section != StudioSettings.Section.PROFILES || !query.isBlank())) {
            int bottom = Math.min(headingTop + count * listRowHeight + 2, height - footerReserve);
            int half = (listWidth - 4) / 2;
            var earlier = viewButton(treeLeft, bottom, half, Component.translatable("hudinfo.studio.tree_earlier"),
                () -> scrollTree(-treeCapacity, "tree.earlier"));
            var later = viewButton(treeLeft + half + 4, bottom, listWidth - half - 4, Component.translatable("hudinfo.studio.tree_later"),
                () -> scrollTree(treeCapacity, "tree.later"));
            earlier.active = page > 0;
            later.active = page < treeMaxOffset;
            rows.put("tree.earlier", earlier);
            rows.put("tree.later", later);
        }
        if (parent instanceof HudEditorScreen && section == StudioSettings.Section.HUD && query.isBlank()) {
            rows.put("return.hud", viewButton(x + listWidth + 6, 95, w - listWidth - 6,
                Component.translatable("hudinfo.studio.return_hud"), this::onClose));
        }
        var target = current();
        if (section == StudioSettings.Section.PROFILES && query.isBlank()) {
            if (profilePanel == null) profilePanel = new StudioProfilePanel(this);
            profilePanel.mount(showTree, showInspector, treeLeft, contentTop + 4, listWidth,
                inspectorLeft, inspectorTop, inspectorWidth, height - footerReserve);
        }
        if(themeCatalog()){
            treeMaxOffset=0;
            catalog.mountThemes(showTree,showInspector,treeLeft,contentTop+4,listWidth,
                inspectorLeft,inspectorTop,inspectorWidth,height-footerReserve);
        }
        displayedScope=target==null||component(target)?Component.empty():target.scope(draft);
        if(themeCatalog()&&!catalog.editing()){
            // The preview and inspector use the same effective choice.
        }else if(showInspector&&widgetFiles()){
            catalog.mountFiles("widget",inspectorLeft,inspectorTop,inspectorWidth,height-footerReserve);
        }else if (showInspector && inventoryProperties != null && inventoryPropertyFocus != null) {
            inventoryInspector(inspectorLeft, inspectorTop, inspectorWidth);
        } else if (showInspector && target != null && component(target)) {
            addInspector(target, inspectorLeft, parent instanceof HudEditorScreen ? Math.max(140, inspectorTop) : inspectorTop, inspectorWidth);
        } else if (showInspector && target != null && section != StudioSettings.Section.PROFILES) {
            var edit = button(inspectorLeft, inspectorTop + 12, inspectorWidth,
                Component.translatable(target.route() == StudioSettings.Route.ENABLE
                    ? draft.enabled ? "options.on" : "options.off" : "hudinfo.studio.open_setting"), () -> {
                focusTarget = "inspect";
                open(target);
            });
            rows.put("inspect", edit);
        }
        // Resolving search results can select another component while rebuilding this same toolbar.
        var mountAdmission = appliesToParent() ? null
                : measuredAdmission != null && java.util.Objects.equals(measuredMenu, menuSelection())
                ? measuredAdmission : selectedTrialAdmission();
        if (mountAdmission!=null) {
            var trial=button(x+w-tryWidth,desktopToolbar?toolbarY:1,tryWidth,trialCaption(mountAdmission),this::trySelectedMenu);
            rows.put("trial",trial);
            StudioChrome.mark(trial,StudioChrome.Role.PRIMARY,false);
            var admission=mountAdmission;
            int noteX=inlineStatus?searchLeft+searchWidth+resultWidth+8:x;
            int noteY=inlineStatus?toolbarY:height-44;
            var note=viewButton(noteX,noteY,inlineStatus?statusWidth:x+w-noteX,trialStatus(admission),()->{});
            note.setHeight(Math.max(16,dev.hudinfo.theme.NativeTypography.lineHeight(font)+6));StudioChrome.mark(note,StudioChrome.Role.STATUS,false);
            StudioChrome.value(note,Component.translatable(admission.reason()).getString(),Component.translatable(admission.reason()));
            note.setTooltip(Tooltip.create(trialHint(admission)));rows.put("trial.info",note);
        }
        refreshHistoryButtons(mountAdmission);
        if (!appliesToParent() && section == StudioSettings.Section.SETTINGS && menuSelection()==null && (target==null||!component(target))) {
            var restore = button(inspectorLeft, Math.min(height-footerReserve-22, contentTop + 60), columnWidth, Component.translatable("hudinfo.studio.restore_draft"),
                this::restoreDraft);
            restore.setTooltip(Tooltip.create(Component.translatable("hudinfo.draft.open_current_help")));
        }
        int footerStart = children().size();
        footer();
        for (int index = footerStart; index < children().size(); index++) {
            if (children().get(index) instanceof AbstractWidget widget
                && widget.getMessage().getContents() instanceof TranslatableContents label) {
                rows.put("footer." + label.getKey(), widget);
            }
        }
    }

    private static final List<dev.hudinfo.studio.DemoContext> SCENARIOS = List.of(
        dev.hudinfo.studio.DemoContext.ALL, dev.hudinfo.studio.DemoContext.NORMAL, dev.hudinfo.studio.DemoContext.COMBAT,
        dev.hudinfo.studio.DemoContext.FOOD, dev.hudinfo.studio.DemoContext.TARGET, dev.hudinfo.studio.DemoContext.CROPS,
        dev.hudinfo.studio.DemoContext.EFFECTS, dev.hudinfo.studio.DemoContext.ENVIRONMENT, dev.hudinfo.studio.DemoContext.TOOLS);
    private int scenarioIndex = 1;

    private Component canvasScenarioLabel() { if(focusSelected())return Component.translatable("hudinfo.studio.focus_selected");return scenarioLabel(SCENARIOS.get(scenarioIndex)); }

    private static Component scenarioLabel(dev.hudinfo.studio.DemoContext context) {
        return Component.translatable("hudinfo.indicator.demo." + context.name().toLowerCase(java.util.Locale.ROOT));
    }
    private Component paneLabel(Pane pane) { return Component.translatable(
        "hudinfo.studio.pane." + pane.name().toLowerCase(java.util.Locale.ROOT)); }
    private void choosePane(Pane pane) {
        // Profile context keeps its selected preview while changing compact panes.
        if (pane == Pane.INSPECTOR && compactPane == Pane.CANVAS && inventoryPane != null && section != StudioSettings.Section.PROFILES) {
            selected = inventoryTarget();
            inspectorOffset = 0;
            inventoryPropertyFocus = "";
        }
        compactPane = pane;
        focusTarget = "pane." + pane.name();
        rebuildWidgets();
    }
    private record PlanKey(HudConfig draft, int width, int height, int tick, long resources,
                           dev.hudinfo.studio.DemoContext scenario, boolean preset, boolean gameplayOnly) {}
    private PlanKey actualKey, demoKey;
    private dev.hudinfo.hud.HudLayoutPlan actualPlan, demoPlan;

    dev.hudinfo.hud.HudLayoutPlan hudPlan(boolean sample) {
        int width=gameWidth(),height=gameHeight();
        if(minecraft.level==null){var list=app.hud().elements().stream().filter(e->menuSelection()!=null&&menuSelection().equals(e.id())).toList();var positions=new java.util.LinkedHashMap<String,dev.hudinfo.hud.HudGeometry.Bounds>();for(var element:list)if(sample||element.visibleInStudio(minecraft))positions.put(element.id(),app.hud().bounds(element,draft,width,height,sample));return focusedPlan(new dev.hudinfo.hud.HudLayoutPlan(list.stream().filter(e->positions.containsKey(e.id())).toList(),positions,java.util.List.of(),positions.keySet(),java.util.Map.of()));}
        var player = minecraft.player;
        var scenario = sample ? canvasScenario() : dev.hudinfo.studio.DemoContext.ALL;
        var config = sample ? canvasDraft() : draft;
        var key = new PlanKey(config, width, height, !sample && player != null ? player.tickCount : 0,
            app.themes().resourceRevision(), scenario, sample && readOnlyCanvas(),
            sample ? readOnlyCanvas() || section==StudioSettings.Section.THEMES
                : !focusSelected() || (menuSelection()==null && !"item_tooltip".equals(canvasSelection())));
        if (sample) {
            if (!key.equals(demoKey)) {
                demoPlan = app.hud().studioPlan(config, width, height, scenario, true, key.preset(), key.gameplayOnly());
                demoKey = key;
            }
            return focusedPlan(demoPlan);
        }
        if (!key.equals(actualKey)) {
            actualPlan = app.hud().studioPlan(draft, width, height, scenario, false,false,key.gameplayOnly());
            actualKey = key;
        }
        return focusedPlan(actualPlan);
    }

    private dev.hudinfo.hud.HudLayoutPlan focusedSource,focusedResult;private String focusedId;
private dev.hudinfo.hud.HudLayoutPlan focusedPlan(dev.hudinfo.hud.HudLayoutPlan plan){
    if(!focusSelected()) return plan;
    String id=canvasSelection();
    if(focusedSource==plan&&java.util.Objects.equals(focusedId,id))return focusedResult;
    focusedSource=plan;
    focusedId=id;
    // Saved geometry also exists for absent panels. Focus filters the resolved
    // scene, it must never promote a hidden sample to live data.
    var visible=id!=null&&plan.visible().contains(id)?java.util.Set.of(id):java.util.Set.<String>of();
    focusedResult=new dev.hudinfo.hud.HudLayoutPlan(
        plan.order().stream().filter(e->visible.contains(e.id())).toList(),plan.positions(),
        plan.nativeRegions(),visible,plan.diagnostics());
    return focusedResult;
}
    void invalidateHudPlan() {
        actualKey = null; projectionVisibility.clear();
        demoKey = null;
    }

    private void setDemo(boolean sample) {
        if (demo == sample) return;
        demo = sample;
        examples.followSelection();
        if (sample) revealDemoSubject(canvasSelection());
        if(focusSelected()&&!manualCanvasView)focusPending=true;
        choosingScenario = false;
        rebuildWidgets();
        setInitialFocus();
    }

    boolean demoCanvas() { return readOnlyCanvas() || demo; }
    boolean readOnlyCanvas() { return section == StudioSettings.Section.PROFILES||themeCatalog()&&catalog.previewing(); }
    private boolean characterSample;
    private HudConfig characterProjection;
    private HudConfig positionResetPreview;
    void previewPositionReset(){positionResetPreview=StudioPositionReset.proposal(this);demo=true;focusSelected=false;manualCanvasView=false;invalidateHudPlan();rebuildWidgets();}
    void cancelPositionReset(){positionResetPreview=null;invalidateHudPlan();rebuildWidgets();}
    void confirmPositionReset() {
        // End any pending Inspector edit before recording the reset as one history entry.
        try { flushEdits(); }
        catch (java.io.IOException ex) { errorKey="hudinfo.error.save"; return; }
        previewPositionReset();
        minecraft.gui.setScreen(ConfigScreen.studioDialog(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            positionResetPreview = null;
            minecraft.gui.setScreen(this);
            if (yes) edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,
                    () -> StudioPositionReset.apply(this, draft));
            invalidateHudPlan();
            rebuildWidgets();
        }, Component.translatable("hudinfo.studio.reset_positions"),
           Component.translatable("hudinfo.studio.reset_positions_help"),
           Component.translatable("hudinfo.draft.apply"), Component.translatable("gui.cancel"))));
    }
    boolean positionResetPreview(){return positionResetPreview!=null;}
    HudConfig canvasDraft() {
        if(positionResetPreview!=null&&"studio.reset_positions".equals(selected))return positionResetPreview;
        if(themeCatalog()&&catalog.previewing())return catalog.sample();
        if(section==StudioSettings.Section.PROFILES&&profileSample!=null)return profileSample;
        if(!demoCanvas() || !characterSample || nativeCanvasSelection()!=dev.hudinfo.vanilla.VanillaPart.HEALTH)return app.library()==null?draft:app.library().effective(draft);
        if(characterProjection==null){
            characterProjection=dev.hudinfo.config.ConfigStore.copy(draft);
            var part=dev.hudinfo.vanilla.VanillaPart.HEALTH;
            dev.hudinfo.vanilla.VitalOptions.edit(characterProjection,part).addProperty("portraitPanel",true);
            dev.hudinfo.vanilla.VitalOptions.edit(characterProjection,part).addProperty("portrait",true);
            dev.hudinfo.vanilla.StatusOptions.edit(characterProjection,part,"behavior").addProperty("custom",true);
        }
        return characterProjection;
    }
    Component profileWorkingLabel(){return activeProfileLabel();}
    void profilePreviewSample(HudConfig sample){profileSample=sample;}

    void showProfileSample(HudConfig sample, boolean inventory) {
        profileSample = sample;
        inventorySample = inventory;
        setCanvasView(1, Double.NaN, Double.NaN);
        setInventoryView(1, 0, 0);
        choosePane(Pane.CANVAS);
    }
    boolean canvasGrid() { return grid; }
    dev.hudinfo.studio.DemoContext canvasScenario() {
        return section==StudioSettings.Section.PROFILES?dev.hudinfo.studio.DemoContext.PROFILE:section==StudioSettings.Section.THEMES?dev.hudinfo.studio.DemoContext.NORMAL:demo && !readOnlyCanvas() && !focusSelected() ? SCENARIOS.get(scenarioIndex) : dev.hudinfo.studio.DemoContext.ALL;
    }
    String canvasSelection() {
        var current = current();
        if(current==null||current.route()!=StudioSettings.Route.COMPONENT)return null;
        if("food_info".equals(current.context()))return null; // Food forecasts are painted on the existing native hunger row.
        return current.context();
    }
    void focusNativeChild(String child){inspectorFocus="hudinfo.vital."+child;inspectorOffset=0;refreshInspector();}
    void selectHudCanvas(String id) {
        var target = StudioSettings.available(app, draft).stream().filter(candidate -> candidate.id().equals(id))
            .findFirst().orElse(null);
        if (target == null) return;
        section = target.section();
        selected = id;
        inspectorOffset = 0;
        if (current() == null) {
            var targets = new java.util.ArrayList<>(visibleTargets);
            targets.add(target);
            visibleTargets = List.copyOf(targets);
        }
    }
    private Component activeProfileLabel() {
        String external=dev.hudinfo.studio.ContentLibrary.reference(draft,"profile");
        if(external!=null&&app.library()!=null){var entry=app.library().choice(draft,"profile",external);return entry==null?Component.translatable("hudinfo.content.source_missing"):catalog.entryName(entry);}
        try {
            var entry = dev.hudinfo.studio.ProfileManager.activeSummary(draft);
            if (entry != null) return dev.hudinfo.studio.BuiltinPresets.find(entry.id())
                    .map(preset -> Component.translatable(preset.nameKey())).orElse(Component.literal(entry.name()));
        } catch (java.io.IOException | RuntimeException invalidCatalog) {
            return Component.translatable("hudinfo.profile.error");
        }
        return Component.translatable("hudinfo.studio.default_profile");
    }
    private String positionOwner(String id) {
        return dev.hudinfo.config.SharedTargetPlacement.active(draft,id) ? "target.shared" : id;
    }
    boolean canvasLocked(String id) { return locked.contains(positionOwner(id)); }
    void toggleCanvasLock(String id) {
        String owner=positionOwner(id);
        if (!locked.add(owner)) locked.remove(owner);
    }
    dev.hudinfo.vanilla.VanillaPart nativeCanvasSelection() {
        var target = current();
        if(target!=null&&target.route()==StudioSettings.Route.COMPONENT&&"food_info".equals(target.context()))return dev.hudinfo.vanilla.VanillaPart.HUNGER;
        return target == null || target.route() != StudioSettings.Route.NATIVE_COMPONENT ? null
            : dev.hudinfo.vanilla.VanillaPart.valueOf(target.context());
    }
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        // Focus the highlighted search result without activating a setting.
        if (getFocused()==search && !query.isBlank() && (event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN
                || event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_RETURN
                || event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER)) {
            if (searchPending) {
                focusFirstResult = true;
                return true;
            }
            var row=rows.get(selected);
            if(row!=null&&row.active&&row.visible){setInitialFocus(row);return true;}
        }
        if(event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE){
            if(choosingInspectorCategory||choosingScenario||choosingSection){choosingInspectorCategory=choosingScenario=choosingSection=false;rebuildWidgets();return true;}
            if(searchReturn!=null){restoreSearch();return true;}
            if(!query.isBlank()||searchOrigin!=null){leaveSearch();return true;}
        }
        if(desktopTree && getFocused() instanceof AbstractWidget treeFocus && !(treeFocus instanceof EditBox) && treeFocus.getX()>=contentLeft+sectionRail && treeFocus.getX()<treeRight && (event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP || event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN)){
            treeScroll=Math.clamp(treeScroll+(event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP?-8:8),0,treeMaxOffset);rebuildWidgets();return true;
        }

        if (!(getFocused() instanceof EditBox) && (event.modifiers() & com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL) != 0
            && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_Z) {
            replayDraft((event.modifiers() & com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT) == 0);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void mouseMoved(double x, double y) {
        super.mouseMoved(x, y);
        if (inventoryPane != null && inventoryPane.dragging() && minecraft.isWindowActive())
            inventoryPane.moved(StudioCoordinates.logical(x), StudioCoordinates.logical(y));
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        event=StudioCoordinates.event(event);dx=StudioCoordinates.logical(dx);dy=StudioCoordinates.logical(dy);
        if (inventoryPane != null && inventoryPane.drag(event, dx, dy)) return true;
        if (canvas != null && canvas.drag(event)) return true;
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        event=StudioCoordinates.event(event);
        if (inventoryPane != null && inventoryPane.release(event)) {
            String reason = inventoryPane.rejectedDrop();
            if (inventoryPropertyFocus != null || reason != null) rebuildWidgets();
            if (reason != null && inventoryPane != null) inventoryPane.explainDrop(reason);
            return true;
        }
        if (inventoryPane != null && inventoryPane.dragging()) return true;
        if (canvas != null && canvas.release(event)) {
            focusTarget = selected;
            rebuildWidgets();
            return true;
        }
        return super.mouseReleased(event);
    }
    private void restoreDraft() {
        minecraft.gui.setScreen(ConfigScreen.studioDialog(new net.minecraft.client.gui.screens.ConfirmScreen(accept -> {
            if (accept) try { loadCurrentDraft(); }
            catch (java.io.IOException failure) { errorKey = "hudinfo.draft.reload_error"; }
            minecraft.gui.setScreen(this);
        }, Component.translatable("hudinfo.studio.restore_draft"), Component.translatable("hudinfo.draft.reload_confirm"),
            Component.translatable("hudinfo.draft.reload"), Component.translatable("gui.cancel"))));
    }

    private boolean catalogDraft(ConfigScreen.TrialAdmission admission){
        return admission.kind()==TrialKind.HUD && query.isBlank()
            && (section==StudioSettings.Section.PROFILES || section==StudioSettings.Section.THEMES);
    }

    private Component trialCaption(ConfigScreen.TrialAdmission admission){
        return Component.translatable(switch(admission.kind()){
            case CANVAS, NOTIFICATIONS -> "hudinfo.menu.preview_action";
            case MENU -> "hudinfo.studio.try_screen";
            case HUD -> catalogDraft(admission) ? "hudinfo.studio.try_draft" : "hudinfo.studio.try_hud";
        });
    }

    private Component trialReason(ConfigScreen.TrialAdmission admission){
        if (admission.kind()==TrialKind.MENU && admission.reason().equals("hudinfo.studio.try_hud_no_changes"))
            return Component.translatable("hudinfo.studio.try_screen_empty");
        if (admission.kind()==TrialKind.MENU && admission.reason().equals("hudinfo.menu.try_context"))
            return Component.translatable(minecraft.level==null?"hudinfo.menu.world_required":"hudinfo.studio.try_title_needed");
        return Component.translatable(admission.reason());
    }

    private Component trialHint(ConfigScreen.TrialAdmission admission){
        if (catalogDraft(admission) && (admission.available() || admission.reason().equals("hudinfo.studio.try_hud_no_changes"))) {
            var note=Component.translatable("hudinfo.studio.try_draft_help");
            if (admission.available()) note.append("\n").append(app.hudTrialHint());
            return note;
        }
        if (admission.available() && admission.kind()==TrialKind.MENU && "chat".equals(menuSelection()))
            return app.chatTrialHint();
        if (admission.available() && (admission.kind()==TrialKind.HUD || admission.kind()==TrialKind.MENU))
            return app.hudTrialHint();
        return trialReason(admission);
    }
    private net.minecraft.network.chat.MutableComponent trialStatus(ConfigScreen.TrialAdmission admission){
        // Preview-only components can open the canvas; they do not start a live trial.
        if (admission.available() && admission.kind()==TrialKind.CANVAS)
            return Component.translatable("hudinfo.studio.try_canvas");
        if (admission.available() && admission.kind()==TrialKind.NOTIFICATIONS)
            return Component.translatable("hudinfo.studio.try_notice");
        return admission.available()?Component.translatable("hudinfo.studio.try_ready")
                :Component.translatable("hudinfo.studio.try_status",trialReason(admission));
    }

    private void refreshHistoryButtons(ConfigScreen.TrialAdmission admission) {
        var trial=rows.get("trial");
        if (trial!=null) {
            if (admission==null) admission=selectedTrialAdmission();
            // Use one projection for the button and status. Revalidate on activation.
            trial.setMessage(trialCaption(admission));
            trial.active=admission.available();
            trial.setTooltip(Tooltip.create(trialHint(admission)));
            var info=rows.get("trial.info");
            if(info!=null){var explanation=trialStatus(admission);if((!desktopToolbar||width<860)&&dirtyCount>0)explanation.append(" · ").append(Component.translatable("hudinfo.studio.dirty_count",dirtyCount));info.setMessage(explanation);info.visible=width>=860||footerNoticeKey()==null;StudioChrome.value((net.minecraft.client.gui.components.Button)info,explanation.getString(),trialHint(admission));info.setTooltip(Tooltip.create(trialHint(admission)));}
        }
        if (toolbar == null) return;
        toolbar.undo().active = canUndo();
        toolbar.redo().active = canRedo();
    }

    @Override protected void setInitialFocus() {
        var focused = "search".equals(focusTarget) ? search : rows.get(focusTarget);
        if (focused != null && focused.active && focused.visible) {
            setInitialFocus(focused);
            if (focused == search && !updatingQuery) search.moveCursorToEnd(false);
        } else super.setInitialFocus();
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        event=StudioCoordinates.event(event);
        if (inventoryPane != null && inventoryPane.dragging() || canvas != null && canvas.dragging()) return true;
        boolean handled = super.mouseClicked(event, doubleClick);
        if (readOnlyCanvas()) {
            if(!handled && event.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE){
                if(inventoryPane!=null&&inventoryPane.click(event,doubleClick))return true;
                if(canvas!=null&&canvas.click(event))return true;
            }
            return handled;
        }
        if (!handled && inventoryPane != null && inventoryPane.click(event, doubleClick)) return true;
        if (!handled && canvas != null && canvas.click(event)) {
            if (!canvas.dragging()) rebuildWidgets();
            return true;
        }
        if (minecraft.gui.screen() == this && getFocused() instanceof AbstractWidget widget && !children().contains(widget)) {
            var next = rows.get(focusTarget);
            setFocused(null);
            if (next != null) setInitialFocus(next);
        }
        return handled;
    }

    @Override public void setFocused(net.minecraft.client.gui.components.events.GuiEventListener listener) {
        super.setFocused(listener);
        if (listener != null && listener == search) focusTarget = "search";
        else if (listener != null) rows.forEach((id, widget) -> { if (widget == listener) focusTarget = id; });
    }

    private StudioSettings.Target current() {
        return visibleTargets.stream().filter(t -> t.id().equals(selected)).findFirst().orElse(null);
    }

    private void restoreSearch() {
        var previous = searchReturn;
        if (previous == null) return;
        searchReturn = null;
        query = previous.query();
        focusSelected=false;focusPending=false;setCanvasView(1,Double.NaN,Double.NaN);
        searchGroup = previous.group();
        selected = previous.result();
        page = previous.offset();
        focusTarget = selected;
        if (width < 720) compactPane = Pane.COMPONENTS;
        rebuildWidgets();
        setInitialFocus();
    }

    private void open(StudioSettings.Target target) {
        if (!"studio.reset_positions".equals(target.id())) positionResetPreview = null;
        if(target.id().startsWith("library.")){openContentLibrary(target.id().substring(8));return;}
        catalog.endFiles();
        if(target.route()==StudioSettings.Route.THEME){
            if(target.id().equals("theme.preset")){openContentLibrary("theme");return;}
            catalog.editing(true);
        }
        if("custom_widgets".equals(target.context())){section=StudioSettings.Section.HUD;query="";searchGroup=null;selected="widgets.manage";inspectorOffset=0;inspectorFocus=target.focus();inspectorTab=InspectorTab.ALL;compactPane=Pane.INSPECTOR;focusTarget=selected;rebuildWidgets();setInitialFocus();return;}
        characterSample = target.id().equals("hud.character");
        characterProjection = null;
        if(target.route()==StudioSettings.Route.EQUIPMENT&&target.focus()!=null&&"equipment_info".equals(target.context())&&java.util.Set.of("hudinfo.equipment.option.enableItemComparison","hudinfo.comparison.mode","hudinfo.equipment.threshold").contains(target.focus())){open(new StudioSettings.Target("component.item_tooltip.field."+target.focus().substring(8),StudioSettings.Section.INFORMATION,"hudinfo.module.item_tooltip",StudioSettings.Route.COMPONENT,"item_tooltip",0,target.focus(),target.aliases()));return;}
        if (!query.isBlank()) {searchReturn = new SearchReturn(query, searchGroup, target.id(), page);searchBreadcrumb=target.breadcrumb();}
        if (target.route() == StudioSettings.Route.INDICATOR) {
            query = "";
            searchGroup = null;
            compactPane = Pane.INSPECTOR;
            openIndicatorProperty(target.context(), target.focus());
            rebuildWidgets();
            setInitialFocus();
            return;
        }
        if (target.route() == StudioSettings.Route.PROFILES) {
            profileSample = null;
            section = StudioSettings.Section.PROFILES;
            query = "";
            searchGroup = null;
            compactPane = Pane.INSPECTOR;
            if (profilePanel == null) profilePanel = new StudioProfilePanel(this);
            profilePanel.focus(target.focus());
            focusTarget = target.focus();
            rebuildWidgets();
            setInitialFocus();
            return;
        }
        if (target.route() == StudioSettings.Route.ENTITY || target.route() == StudioSettings.Route.EFFECT
                || target.route() == StudioSettings.Route.CROP) {
            query = "";
            searchGroup = null;
            section = StudioSettings.Section.INFORMATION;
            selected = "component." + target.route().name().toLowerCase(java.util.Locale.ROOT) + "_info";
            focusTargetPreview(target);
            compactPane = Pane.INSPECTOR;
            inspectorFocus = target.focus();
            focusTarget = target.focus();
            inspectorOffset = 0;
            rebuildWidgets();
            setInitialFocus();
            return;
        }
        if (target.route() == StudioSettings.Route.FOOD || target.route() == StudioSettings.Route.MODULES) {
            query = "";
            searchGroup = null;
            inspectorOffset = 0;
            inspectorFocus = target.focus();
            if (target.route() == StudioSettings.Route.FOOD) selectCanvasComponent("component.food_info");
            else if (target.context() == null) {
                section = StudioSettings.Section.HUD;
                selected = "hud.modules";
            } else selectCanvasComponent("component." + target.context());
            focusTarget = inspectorFocus;
            compactPane = Pane.INSPECTOR;
            rebuildWidgets();
            setInitialFocus();
            return;
        }
        if (target.route() == StudioSettings.Route.EQUIPMENT) {
            query = "";
            searchGroup = null;
            section = StudioSettings.Section.INFORMATION;
            selected = "component." + (target.context() == null ? "equipment_info" : target.context());
            focusTargetPreview(target);
            compactPane = Pane.INSPECTOR;
            inspectorFocus = target.focus();
            focusTarget = target.focus();
            inspectorOffset = 0;
            rebuildWidgets();
            setInitialFocus();
            return;
        }
        if (target.route() == StudioSettings.Route.INVENTORY || target.route() == StudioSettings.Route.CONTAINER) {
            section = target.section();
            String context = target.context();
            canvasGroup = target.route() == StudioSettings.Route.CONTAINER && context.startsWith("group:");
            String newContext = context.replaceFirst("^group:", "");
            if (!canvasContext.equals(newContext)) setInventoryView(1, 0, 0);
            canvasContext = newContext;
            
            canvasSelector = null;
            inventoryPropertyFocus = null;
            selected = inventoryTarget();
            query = "";
            searchGroup = null;
            compactPane = Pane.INSPECTOR;
            inspectorFocus = target.focus();
            focusTarget = target.focus();
            rebuildWidgets();
            setInitialFocus();
            return;
        }
        if (followInventoryContext(target) && canvasGroup) {
                String context=target.context().substring("group:".length());
                section=StudioSettings.Section.CONTAINERS;query="";searchGroup=null;canvasContext=context;canvasGroup=true;
                selected="container."+context;compactPane=Pane.INSPECTOR;inspectorFocus=target.focus();focusTarget=target.focus();inspectorOffset=0;inspectorTab=InspectorTab.ALL;
                rebuildWidgets();setInitialFocus();return;
        }
        if (component(target)) {
            if(dev.hudinfo.widget.WidgetOptions.custom(target.context())&&target.page()>0&&target.focus()!=null){
                widgetNode=target.page()-1;
                invalidateSearch();
            }
            if(target.id().contains(".field.button.")){String suffix=target.id().substring(target.id().indexOf(".field.button.")+14);menuRole=suffix.substring(0,suffix.lastIndexOf('.'));}
            if("item_tooltip".equals(target.context())&&target.focus()!=null){advancedProperties=true;tooltipScope=target.focus().startsWith("hudinfo.tooltip.group_")?"GROUP":target.focus().startsWith("hudinfo.tooltip.global_")?"GLOBAL":"LOCAL";}
            choosingInspectorCategory = false;
            section = target.section();
            if (target.route() == StudioSettings.Route.PREVIEW && target.focus() != null) advancedProperties = true;
            searchGroup = null;
            compactPane = Pane.INSPECTOR;
            query = "";
            selected = target.route() == StudioSettings.Route.NATIVE_COMPONENT ? "native." + dev.hudinfo.vanilla.VanillaPart.valueOf(target.context()).id : target.route() == StudioSettings.Route.INTERACTION ? "interaction" : target.route() == StudioSettings.Route.THEME ? ("studio".equals(target.context())?"studio.appearance":"theme.preset") : target.route() == StudioSettings.Route.PREVIEW ? "preview" : target.id().contains(".field.") ? target.id().substring(0,target.id().indexOf(".field."))
                : target.id().contains(".") && target.focus()!=null && target.route()!=StudioSettings.Route.INVENTORY_COMPONENT
                ? target.id().substring(0,target.id().lastIndexOf('.')) : target.id();
            inspectorFocus = target.focus();
            focusTargetPreview(target);
            focusTarget = target.focus() == null ? selected : target.focus();
            rebuildWidgets();
            return;
        }
        if (target.route() == StudioSettings.Route.ENABLE) {
            if (!query.isBlank() && !"inspect".equals(focusTarget)) {
                focusTarget = "inspect";
                rebuildWidgets();
                return;
            }
            draft.enabled = !draft.enabled;
            rebuildWidgets();
            return;
        }
        if (target.opensHudCanvas()) {
            hudCanvas(target.route() == StudioSettings.Route.NATIVE_HUD ? dev.hudinfo.vanilla.VanillaPart.HOTBAR : null, target.context());
            return;
        }
        if (target.route() == StudioSettings.Route.INVENTORY_LAYOUT) {
            var context = target.context() == null ? new String[]{"survival"} : target.context().split("[|]", 2);
            openInventoryCanvas(context[0].replace("group:", ""), context[0].startsWith("group:"),
                context.length == 2 ? context[1] : null, target.page());
            if (target.focus() != null) {
                inventoryPropertyFocus = target.focus();
                focusTarget = target.focus();
                compactPane = Pane.INSPECTOR;
                rebuildWidgets();
            }
            return;
        }
        Screen editor = switch (target.route()) {
            case HUD, NATIVE_HUD -> throw new IllegalStateException();
            case INDICATOR -> throw new IllegalStateException();
            case MODULES -> throw new IllegalStateException();
            case INVENTORY -> throw new IllegalStateException();
            case INVENTORY_LAYOUT -> throw new IllegalStateException();
            case CONTAINER -> throw new IllegalStateException();
            case PREVIEW -> throw new IllegalStateException();
            case INTERACTION -> throw new IllegalStateException();
            case THEME -> throw new IllegalStateException();
            case PROFILES -> throw new IllegalStateException();
            case CONTROLS -> new KeyBindsScreen(this, minecraft.options);
            case EQUIPMENT -> throw new IllegalStateException();
            case ENTITY, EFFECT -> throw new IllegalStateException();
            case FOOD -> throw new IllegalStateException();
            case CROP -> throw new IllegalStateException();
            case COMPONENT, NATIVE_COMPONENT, INVENTORY_COMPONENT, CONTAINER_COMPONENT, BROWSER_COMPONENT, ENABLE -> throw new IllegalStateException();
        };
        minecraft.gui.setScreen(editor);
    }

    private static boolean listed(StudioSettings.Target target) {
        if ((target.route() == StudioSettings.Route.ENTITY || target.route() == StudioSettings.Route.EFFECT
                || target.route() == StudioSettings.Route.CROP) && target.focus() == null) return false;
        if (target.id().contains(".field.") || target.route() == StudioSettings.Route.EQUIPMENT && target.focus() != null || target.id().equals("indicator.global.reverse")) return false;
        if (target.route() == StudioSettings.Route.THEME) return target.id().equals("theme.preset")||target.id().equals("studio.appearance");
        if (target.route() == StudioSettings.Route.PROFILES) return target.id().equals("profiles.apply");
        return !component(target) || target.focus() == null || target.route() == StudioSettings.Route.INVENTORY_COMPONENT;
    }
    private static boolean component(StudioSettings.Target t) {
        return t.route()==StudioSettings.Route.COMPONENT || t.route()==StudioSettings.Route.NATIVE_COMPONENT
            || t.route()==StudioSettings.Route.INVENTORY_COMPONENT || t.route()==StudioSettings.Route.CONTAINER_COMPONENT
            || t.route()==StudioSettings.Route.BROWSER_COMPONENT || t.route()==StudioSettings.Route.PREVIEW || t.route()==StudioSettings.Route.THEME || t.route()==StudioSettings.Route.INTERACTION || t.route()==StudioSettings.Route.MODULES;
    }

    void hudCanvas(dev.hudinfo.vanilla.VanillaPart part, String id) {
        if (parent instanceof HudEditorScreen existing) {
            if (part != null) existing.openNativePart(part);
            else existing.openComponent(id);
            onClose();
            return;
        }
        query = "";
        if (part != null) selectCanvasComponent("native." + part.id);
        else if (id != null) selectCanvasComponent("component." + id);
        else section = StudioSettings.Section.HUD;
        choosePane(Pane.CANVAS);
    }

    /** An explicit selection must have an example, even if the previous scenario filtered it out.
     * Keep an applicable scenario, manual view and Actual untouched. This never writes a setting. */
    private void revealDemoSubject(String id) {
        if (!demo || focusSelected || id == null || readOnlyCanvas()
                || SCENARIOS.get(scenarioIndex).includes(id)) return;
        if (dev.hudinfo.menu.MenuOptions.isMenu(id) || "item_tooltip".equals(id)) {
            focusView();
            return;
        }
        if (net.minecraft.client.Minecraft.getInstance().level == null || dev.hudinfo.config.PointerOptions.IDS.contains(id)
                || app.hud().elements().stream().noneMatch(e -> e.id().equals(id))) return;
        var context = switch (id) {
            case "entity_info", "block_info", "interaction_info" -> dev.hudinfo.studio.DemoContext.TARGET;
            case "crop_info" -> dev.hudinfo.studio.DemoContext.CROPS;
            case "effect_info" -> dev.hudinfo.studio.DemoContext.EFFECTS;
            case "environment_info" -> dev.hudinfo.studio.DemoContext.ENVIRONMENT;
            case "equipment_main_hand", "equipment_off_hand" -> dev.hudinfo.studio.DemoContext.TOOLS;
            case "equipment_armor" -> dev.hudinfo.studio.DemoContext.COMBAT;
            default -> dev.hudinfo.studio.DemoContext.ALL;
        };
        scenarioIndex = SCENARIOS.indexOf(context);
    }

    private void focusTargetPreview(StudioSettings.Target target) {
        examples.followSelection();
        if (target.route() == StudioSettings.Route.COMPONENT) revealDemoSubject(target.context());
        else if (selected != null && selected.startsWith("component."))
            revealDemoSubject(selected.substring("component.".length()));
        if (focusSelected && !manualCanvasView) focusPending = true;
    }
    /** Tree, search and property deep links select the same editable screen. */
    private boolean followInventoryContext(StudioSettings.Target target) {
        if (target.context() == null || (target.route() != StudioSettings.Route.INVENTORY_COMPONENT
                && target.route() != StudioSettings.Route.CONTAINER_COMPONENT)) return false;
        String context = target.context().replaceFirst("^group:", "");
        if (!canvasContext.equals(context)) setInventoryView(1, 0, 0);
        canvasContext = context;
        canvasGroup = target.context().startsWith("group:");
        canvasSelector = null;
        inventoryPropertyFocus = null;
        return true;
    }
    private void selectEditorTarget(StudioSettings.Target target) {
        followInventoryContext(target);
        if(java.util.Objects.equals(selected,target.id())){focusTargetPreview(target);return;}
        section=target.section();selected=target.id();inspectorOffset=0;inspectorFocus=null;focusTarget=selected;
        focusTargetPreview(target);
    }
    private StudioCanvas.Placement proposal;
    boolean supportsPlacement(String id){
        return id!=null && !"food_info".equals(id) && !dev.hudinfo.menu.MenuOptions.isMenu(id)
            && !dev.hudinfo.config.SharedTargetPlacement.active(draft,id)
            && app.hud().elements().stream().anyMatch(element -> element.id().equals(id));
    }
    boolean placementPreviewActive(){return proposal!=null&&proposal.matches(this);}
    dev.hudinfo.hud.HudGeometry.Bounds placementPreviewBounds(){return placementPreviewActive()?proposal.after():null;}
    Component proposalLabel(){
        var a=proposal.before();var b=proposal.after();
        return Component.translatable("hudinfo.studio.safe_location",Math.round(a.x()),Math.round(a.y()),Math.round(b.x()),Math.round(b.y()));
    }
    void cancelSafePlacement(){
        proposal=null;errorKey=null;inspectorFocus="hudinfo.studio.safe_preview";focusTarget=inspectorFocus;
        rebuildWidgets();setInitialFocus();
    }
    void safePlacement(){
        var current=StudioCanvas.propose(this);
        if(placementPreviewActive()){
            // A changed size, input item, target or neighboring reservation invalidates the preview.
            if(!proposal.equals(current)){proposal=null;errorKey="hudinfo.studio.safe_changed";rebuildWidgets();return;}
            proposal=null;
            edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->{
                var part=current.part();
                var options=part==null?null:dev.hudinfo.vanilla.VanillaOptions.read(draft,part);
                var layout=part==null?draft.module(current.id()).layout:options.layout();
                var box=current.after();
                dev.hudinfo.hud.HudGeometry.move(layout,box,box.x(),box.y(),current.width(),current.height());
                if(options!=null)options.positioned(layout).write(draft,part);
            });
            try{flushEdits();}catch(java.io.IOException failure){errorKey="hudinfo.error.save";}
            inspectorFocus="hudinfo.studio.safe_preview";
        }else{
            proposal=null;
            if(current==null)errorKey="hudinfo.studio.safe_unavailable";
            else if(current.before().equals(current.after()))errorKey="hudinfo.studio.safe_clear";
            else{proposal=current;errorKey=null;inspectorFocus="hudinfo.studio.safe_location";}
        }
        focusTarget=proposal==null?"hudinfo.studio.safe_preview":"hudinfo.studio.safe_apply";
        rebuildWidgets();setInitialFocus();
    }
    StudioScreen selectCanvasComponent(String id) {
        if (id == null) return this;
        StudioSettings.available(app, draft).stream().filter(target -> target.id().equals(id)).findFirst().ifPresent(target -> {
            selectEditorTarget(target);
        });
        return this;
    }

    StudioScreen openIndicatorProperty(String owner,String property) {
        selectCanvasComponent("global".equals(owner)?"indicator.global":"component."+owner);
        inspectorFocus=property;focusTarget=property;
        return this;
    }
    void storageCanvasView(boolean focus){focusSelected=focus;focusPending=focus;rebuildWidgets();setInitialFocus();}
    boolean storageBrowserSelected(){return current()!=null&&current().route()==StudioSettings.Route.BROWSER_COMPONENT;}
    StudioScreen openBrowserNavigation() { return openBrowserProperty("hudinfo.browser.navigation"); }

    StudioScreen openBrowserProperty(String property) {
        section = StudioSettings.Section.CONTAINERS;
        selected = "browser";
        inspectorFocus = property;
        focusTarget = inspectorFocus;
        return this;
    }

    SurvivalEditorPreview.Group survivalSelection() { return survivalSelection; }

    void selectSurvivalGroup(SurvivalEditorPreview.Group group) {
        survivalSelection = group;
        section = StudioSettings.Section.INVENTORY;
        selected = "inventory.mode";
        focusTarget = "hudinfo.studio.selected_group";
        inspectorFocus = focusTarget;
    }

    StudioScreen openNativeProperty(dev.hudinfo.vanilla.VanillaPart part, String property) {
        selectCanvasComponent("native." + part.id);
        inspectorFocus = property;
        focusTarget = property;
        return this;
    }
    StudioScreen openContainerProperty(String id, String property) {
        section = StudioSettings.Section.CONTAINERS;
        selected = "container." + id;
        inspectorFocus = property;
        focusTarget = property;
        return this;
    }
    String tooltipScope="LOCAL";
    void tooltipScope(String scope){tooltipScope=scope;refreshInspector();}
    boolean advancedProperties() { return advancedProperties; }

    void toggleAdvancedProperties() {
        advancedProperties = !advancedProperties;
        inspectorOffset = 0;
        rebuildWidgets();
        setInitialFocus();
    }

    void showPreviewCanvas() { choosePane(Pane.CANVAS); }

    void openMinecraftControls() { minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options)); }

    AbstractWidget studioSegments(int x, int y, int width, Component[] labels, int selected,
            java.util.function.IntConsumer apply) {
        AbstractWidget first = null;
        int widest=java.util.Arrays.stream(labels).mapToInt(font::width).max().orElse(0)+14;
        int columns=Math.max(1,Math.min(labels.length,(width+3)/Math.max(1,widest+3)));
        int span=(width-3*(columns-1))/columns;
        for(int i=0;i<labels.length;i++){
            int index=i;
            var option=button(x+i%columns*(span+3),y+i/columns*23,span,labels[i],()->apply.accept(index));
            StudioChrome.mark(option,StudioChrome.Role.TAB,i==selected);
            option.setTooltip(Tooltip.create(labels[i]));
            if(first==null)first=option;
        }
        return java.util.Objects.requireNonNull(first,"A segment must exist");
    }

    private int palettePage,lastPaletteSelection=-2;
    AbstractWidget studioPaletteSamples(int x,int y,int width,Component[] labels,int selected,
            java.util.function.IntConsumer apply,java.util.function.IntFunction<dev.hudinfo.theme.InterfacePalette> palette) {
        int columns=width>=165?2:1,span=(width-4*(columns-1))/columns,perPage=columns*2;
        if(selected!=lastPaletteSelection){palettePage=Math.max(0,selected)/perPage;lastPaletteSelection=selected;}
        int pages=(labels.length+perPage-1)/perPage;palettePage=Math.clamp(palettePage,0,Math.max(0,pages-1));
        AbstractWidget first=null;
        for(int j=0;j<perPage&&palettePage*perPage+j<labels.length;j++){
            int index=palettePage*perPage+j;var option=button(x+j%columns*(span+4),y+j/columns*54,span,labels[index],()->apply.accept(index));
            option.setHeight(50);StudioChrome.mark(option,StudioChrome.Role.TAB,index==selected);StudioChrome.palette(option,palette.apply(index));option.setTooltip(Tooltip.create(labels[index]));rows.put("theme.palette."+index,option);if(first==null)first=option;
        }
        if(pages>1){var prev=button(x,y+108,(width-4)/2,Component.literal("‹ "+(palettePage+1)+" / "+pages),()->{palettePage=Math.max(0,palettePage-1);refreshInspector();});prev.active=palettePage>0;rows.put("theme.previous",prev);var next=button(x+(width+4)/2,y+108,(width-4)/2,Component.literal("›"),()->{palettePage=Math.min(pages-1,palettePage+1);refreshInspector();});next.active=palettePage<pages-1;rows.put("theme.next",next);}
        return java.util.Objects.requireNonNull(first);
    }

    void previewAdvanced() {
        section = StudioSettings.Section.CONTAINERS;
        selected = "preview";
        query = "";
        searchGroup = null;
        inspectorOffset = 0;
        advancedProperties = false;
        choosePane(Pane.INSPECTOR);
    }
    private void prepareInventoryEditor() {
        if(section==StudioSettings.Section.INVENTORY)canvasGroup=false;
        if (section == StudioSettings.Section.INVENTORY && !canvasContext.equals("survival") && !canvasContext.equals("creative"))
            canvasContext = "survival";
        if (section == StudioSettings.Section.CONTAINERS && dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.byId(canvasContext).isEmpty())
            {canvasContext = "storage_27";canvasGroup=false;}
        var editor = switch (canvasContext) {
            case "survival" -> new InventoryLayoutEditor(app, this, draft, value -> {}, false, false);
            case "creative" -> new InventoryLayoutEditor(app, this, draft, value -> {}, false, true);
            default -> new InventoryLayoutEditor(app, this, draft, value -> {}, canvasContext, canvasGroup);
        };
        if (canvasSelector != null) editor.openProperty(canvasSelector, canvasPage);
        else if (lastInventorySelection != null && canvasContext.equals(lastInventoryContext)) editor.retainSelection(lastInventorySelection);
        // Chrome has its own resolution. Solve and edit the same workspace as the game.
        editor.mount(gameWidth(), gameHeight(), demo);
        inventoryProperties = editor;
        lastInventorySelection = editor;
        lastInventoryContext = canvasContext;
    }

    private void adjustCanvasZoom(double factor) {
        if (canvas != null) canvas.adjustZoom(factor);
        else if (inventoryPane != null) inventoryPane.adjustZoom(factor);
    }

    private void fitCanvas() {
        manualCanvasView=false;
        if (canvas != null && !canvas.dragging()) canvas.fitContent();
        else if (inventoryPane != null && !inventoryPane.dragging()) {
            setInventoryView(1, 0, 0);
            rebuildWidgets();
            setInitialFocus();
        }
    }

    private void focusCanvasSelection() {
        if (canvas != null) {focusView();rebuildWidgets();}
        else if (inventoryPane != null) inventoryPane.focusSelection();
    }

    private void mountInventory(int left, int top, int width, int height) {
        inventoryPane = new StudioInventoryCanvas(this, inventoryProperties, left, top, width, height);
    }

    private void inventoryInspector(int x, int y, int width) {
        var editor = inventoryProperties;
        editor.embeddedPage(canvasPage);
        var controls = editor.embeddedProperties();
        int count = Math.max(1, (height - y - footerReserve - 25) / 24);
        for (int index = 0; index < controls.size(); index++) {
            var control = controls.get(index);
            if (InventoryLayoutEditor.embeddedPropertyKey(control).equals(inventoryPropertyFocus))
                inspectorOffset = index;
        }
        inventoryPropertyFocus = "";
        inspectorOffset = Math.clamp(inspectorOffset, 0, Math.max(0, controls.size() - count));
        for (int index = 0; index < count && index + inspectorOffset < controls.size(); index++) {
            var control = controls.get(index + inspectorOffset);
            int top = y + index * 24;
            if ("@inventory_mode".equals(InventoryLayoutEditor.embeddedPropertyKey(control))) {
                var field=StudioInspector.modeField(this,canvasContext,canvasGroup);
                rows.put(field.key(),field.add().place(x,top,width));
                continue;
            }
            if (control instanceof ValueSlider number) {
                var proxy = addRenderableWidget(valueSlider(x, top, width, number.propertyKey(), number.minimum(),
                    number.maximum(), number.step(), number.amount(), v -> {
                        var before = editor.embeddedDraft();
                        number.setAmount(v);
                        applyInventoryCanvas(editor, before);
                    }));
                proxy.studioChrome(chrome);
                proxy.active = number.active;
                rows.put(number.propertyKey(), proxy);
            } else if (control instanceof net.minecraft.client.gui.components.Button action) {
                var proxy = button(x, top, width, action.getMessage(), () -> {
                    var before = editor.embeddedDraft();
                    action.onPress(null);
                    applyInventoryCanvas(editor, before);
                    rebuildWidgets();
                });
                proxy.active = action.active;
                rows.put(InventoryLayoutEditor.embeddedPropertyKey(action), proxy);
            }
        }
        int pager = height - footerReserve;
        button(x, pager, width / 2 - 2, Component.translatable("hudinfo.studio.field_next"), () -> {
            inspectorOffset++;
            if (inspectorOffset >= Math.max(1, controls.size() - count + 1)) inspectorOffset = 0;
            rebuildWidgets();
        }).active = controls.size() > count;
        button(x + width / 2 + 2, pager, width / 2 - 2, Component.translatable("hudinfo.studio.canvas_settings"), () -> {
            canvasPage = (canvasPage + 1) % 4;
            inspectorOffset = 0;
            rebuildWidgets();
        });
    }

    private Component groupCaption() {
        return Component.translatable("hudinfo.studio.scope.group")
            .append(" · ").append(Component.translatable("hudinfo.studio.container_group."+StudioContainerBindings.group(canvasContext)));
    }
    private Component inventoryCapability() {
        if(canvasGroup && section==StudioSettings.Section.CONTAINERS)return groupCaption();
        String id = canvasContext;
        String key = switch (id) {
            case "survival" -> "hudinfo.creative.survival";
            case "creative" -> "hudinfo.creative.context";
            default -> "hudinfo.containers.type." + id;
        };
        return Component.translatable(key);
    }

    private void chooseInventoryContext() {
        var choices=section==StudioSettings.Section.INVENTORY?List.of("survival","creative"):
            dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.all().stream().map(d->d.id()).toList();
        choose("hudinfo.studio.canvas_context",choices,canvasContext,id->Component.translatable(id.equals("survival")?"hudinfo.creative.survival":id.equals("creative")?"hudinfo.creative.context":"hudinfo.containers.type."+id),id->{
            canvasContext=id;setInventoryView(1,0,0);canvasGroup=false;canvasSelector=null;selected=inventoryTarget();rebuildWidgets();
        });
    }
    void choose(String key,List<String> choices,String current,java.util.function.Function<String,Component> label,Consumer<String> commit){
        minecraft.gui.setScreen(new StudioChoiceScreen(this,Component.translatable(key,""),choices,current,label,value->{
            edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->commit.accept(value));refreshInspector();
        }));
    }
    private String inventoryTarget() {
        return switch (canvasContext) {
            case "survival" -> "inventory.mode";
            case "creative" -> "inventory.creative";
            default -> "container." + canvasContext;
        };
    }

    private void openInventoryInspector() {
        query = "";
        selected = inventoryTarget();
        inspectorOffset = 0;
        inventoryPropertyFocus = "";
        choosePane(Pane.INSPECTOR);
    }

    void applyInventoryCanvas(InventoryLayoutEditor editor, HudConfig before) {
        var after = editor.embeddedDraft();
        if (dev.hudinfo.config.ConfigDocument.write(before).equals(dev.hudinfo.config.ConfigDocument.write(after))) return;
        var changed = inventoryCanvasMutation(before, after);
        var document = dev.hudinfo.config.ConfigDocument.write(draft);
        for (var leaf : changed.changes()) StudioInventoryBindings.put(document, leaf.path(), leaf.after());
        edit(dev.hudinfo.config.PreviewSession.Intent.EDIT, () -> draft = dev.hudinfo.config.ConfigDocument.read(document));
        canvasSelector = null;
    }

    static void legacyInventoryCanvas(ConfigScreen parent, String id, boolean group, String selector) {
        var studio = new StudioScreen(parent.app, parent, parent.draft, value -> parent.draft = value);
        studio.openInventoryCanvas(id, group, selector, 0);
        net.minecraft.client.Minecraft.getInstance().gui.setScreen(studio);
    }

    void inventoryCanvas(boolean creative, String id) {
        openInventoryCanvas(id == null ? creative ? "creative" : "survival" : id, id!=null && id.equals(canvasContext) && canvasGroup, null, 0);
    }

    void openInventoryCanvas(String id, boolean group, String selector, int propertyPage) {
        if (!canvasContext.equals(id)) setInventoryView(1, 0, 0);
        canvasContext = id;
        canvasGroup = group;
        canvasSelector = selector;
        inventoryPropertyFocus = null;
        canvasPage = propertyPage;
        section = id.equals("survival") || id.equals("creative") ? StudioSettings.Section.INVENTORY : StudioSettings.Section.CONTAINERS;
        query = "";
        selected = inventoryTarget();
        compactPane = Pane.CANVAS;
        focusTarget = "pane.CANVAS";
        if (minecraft.gui.screen() == this) rebuildWidgets();
    }

    StudioScreen openInventoryProperty(boolean creative,String key){selectCanvasComponent(creative?"inventory.creative":"inventory.mode");inspectorFocus=key;return this;}

    private String treeGroup(StudioSettings.Target target) {
        String id = target.context() == null ? target.id() : target.context().toLowerCase(java.util.Locale.ROOT);
        if(target.section()==StudioSettings.Section.SETTINGS){
            return switch(id){
                case "external_providers","recipe_integration" -> "compatibility";
                case "chat","notifications" -> "communication";
                case "main_menu","pause_menu","death_screen","loading_screen","multiplayer_screen","statistics_screen","advancements_screen" -> "screens";
                default -> target.route()==StudioSettings.Route.MODULES?"diagnostics":"general";
            };
        }
        if(id.equals("external_providers"))return "compatibility";
        if (target.route() == StudioSettings.Route.NATIVE_COMPONENT) {
            if (java.util.Set.of("health","armor","hunger","air","experience","level").contains(id)) return "vitals";
            if (java.util.Set.of("hotbar","item_name","offhand").contains(id)) return "equipment";
            return "messages";
        }
        if(java.util.Set.of("main_menu","pause_menu","death_screen","loading_screen","multiplayer_screen","statistics_screen").contains(id))return "screens";
        if (id.startsWith("equipment")) return "equipment";
        if (target.route() == StudioSettings.Route.COMPONENT) return "context";
        if (target.route() == StudioSettings.Route.INVENTORY_COMPONENT || target.route() == StudioSettings.Route.CONTAINER_COMPONENT) return "inventory";
        return "general";
    }
    private void componentItem(net.minecraft.client.gui.components.Button button,StudioSettings.Target target){String id=target.context()==null?target.id():target.context();var item=switch(id){case "crop_info"->net.minecraft.world.item.Items.WHEAT;case "block_info"->net.minecraft.world.item.Items.GRASS_BLOCK;case "environment_info"->net.minecraft.world.item.Items.COMPASS;case "interaction_info"->net.minecraft.world.item.Items.IRON_PICKAXE;case "equipment_main_hand"->net.minecraft.world.item.Items.IRON_SWORD;case "equipment_off_hand"->net.minecraft.world.item.Items.SHIELD;case "equipment_info","equipment_armor"->net.minecraft.world.item.Items.DIAMOND_HELMET;case "ARMOR"->net.minecraft.world.item.Items.IRON_CHESTPLATE;case "HUNGER"->net.minecraft.world.item.Items.COOKED_CHICKEN;case "EXPERIENCE","LEVEL"->net.minecraft.world.item.Items.EXPERIENCE_BOTTLE;case "BOSS_BAR"->net.minecraft.world.item.Items.DRAGON_HEAD;case "MOUNT_HEALTH","MOUNT_JUMP"->net.minecraft.world.item.Items.SADDLE;case "ATTACK"->net.minecraft.world.item.Items.IRON_SWORD;case "OFFHAND"->net.minecraft.world.item.Items.SHIELD;case "storage_27","storage_54"->net.minecraft.world.item.Items.CHEST;case "shulker"->net.minecraft.world.item.Items.SHULKER_BOX;case "hopper"->net.minecraft.world.item.Items.HOPPER;case "dispenser"->net.minecraft.world.item.Items.DISPENSER;case "furnace"->net.minecraft.world.item.Items.FURNACE;case "blast_furnace"->net.minecraft.world.item.Items.BLAST_FURNACE;case "smoker"->net.minecraft.world.item.Items.SMOKER;case "brewing"->net.minecraft.world.item.Items.BREWING_STAND;case "crafting"->net.minecraft.world.item.Items.CRAFTING_TABLE;case "stonecutter"->net.minecraft.world.item.Items.STONECUTTER;case "smithing"->net.minecraft.world.item.Items.SMITHING_TABLE;case "anvil"->net.minecraft.world.item.Items.ANVIL;case "grindstone"->net.minecraft.world.item.Items.GRINDSTONE;case "loom"->net.minecraft.world.item.Items.LOOM;case "cartography"->net.minecraft.world.item.Items.CARTOGRAPHY_TABLE;case "enchanting"->net.minecraft.world.item.Items.ENCHANTING_TABLE;case "recipe_integration"->net.minecraft.world.item.Items.KNOWLEDGE_BOOK;case "effect_info"->net.minecraft.world.item.Items.POTION;case "food_info"->net.minecraft.world.item.Items.COOKED_BEEF;default->null;};if(item!=null)StudioChrome.item(button,item);}
    private StudioChrome.Icon componentIcon(StudioSettings.Target t){String id=t.context()==null?t.id():t.context();return switch(id.toUpperCase(java.util.Locale.ROOT)){
        case "HEALTH"->StudioChrome.Icon.HEART;case "ARMOR"->StudioChrome.Icon.ARMOR;case "HUNGER"->StudioChrome.Icon.FOOD;
        case "AIR"->StudioChrome.Icon.AIR;case "EXPERIENCE","LEVEL"->StudioChrome.Icon.XP;
        case "EFFECT_INFO","EFFECTS"->StudioChrome.Icon.EFFECT;
        case "CROP_INFO"->StudioChrome.Icon.CROP;case "BLOCK_INFO"->StudioChrome.Icon.BLOCK;case "ENTITY_INFO"->StudioChrome.Icon.ENTITY;
        case "FOOD_INFO"->StudioChrome.Icon.FOOD;case "ENVIRONMENT_INFO"->StudioChrome.Icon.CLOCK;
        case "EQUIPMENT_OFF_HAND","OFFHAND"->StudioChrome.Icon.SHIELD;case "EQUIPMENT_ARMOR","EQUIPMENT_INFO"->StudioChrome.Icon.ARMOR;
        case "EQUIPMENT_MAIN_HAND","INTERACTION_INFO","ATTACK_INDICATOR"->StudioChrome.Icon.POINTER;
        case "CHAT","ACTION_BAR","TITLE","SUBTITLE","NOTIFICATIONS","TOASTS"->StudioChrome.Icon.CHAT;
        case "GUI_CURSOR","CURSOR","CROSSHAIR"->StudioChrome.Icon.POINTER;
        case "MAIN_MENU","PAUSE_MENU","DEATH_SCREEN","MULTIPLAYER_SCREEN","STATISTICS_SCREEN","TITLES","SCOREBOARD","PLAYER_LIST","TAB_HEADER","TAB_ROWS","TAB_NAME","TAB_SCORE","TAB_FOOTER"->StudioChrome.Icon.MENU;case "TAB_AVATAR","MOUNT_HEALTH","MOUNT_JUMP"->StudioChrome.Icon.ENTITY;case "BOSS_BAR"->StudioChrome.Icon.HEART;case "TAB_PING","ATTACK"->StudioChrome.Icon.POINTER;case "LOADING_SCREEN"->StudioChrome.Icon.CLOCK;case "INVENTORY_GUARD"->StudioChrome.Icon.SHIELD;
        default->switch(t.route()){case HUD,NATIVE_HUD,MODULES->StudioChrome.Icon.HUD;case ENTITY->StudioChrome.Icon.ENTITY;case CROP->StudioChrome.Icon.CROP;case EFFECT->StudioChrome.Icon.EFFECT;case EQUIPMENT->StudioChrome.Icon.ARMOR;case INVENTORY_LAYOUT,INVENTORY,INVENTORY_COMPONENT->StudioChrome.Icon.INVENTORY;case CONTAINER_COMPONENT,CONTAINER,PREVIEW,BROWSER_COMPONENT->StudioChrome.Icon.CONTAINERS;case CONTROLS->StudioChrome.Icon.SETTINGS;default->switch(t.section()){case THEMES->StudioChrome.Icon.THEMES;case PROFILES->StudioChrome.Icon.PROFILES;case SETTINGS->StudioChrome.Icon.SETTINGS;case INVENTORY->StudioChrome.Icon.INVENTORY;case CONTAINERS->StudioChrome.Icon.CONTAINERS;case INFORMATION->StudioChrome.Icon.INFORMATION;default->t.route()==StudioSettings.Route.NATIVE_COMPONENT?StudioChrome.Icon.HUD:StudioChrome.Icon.INFORMATION;};};};}
    private Component treeState(StudioSettings.Target t){
        if(t.route()==StudioSettings.Route.NATIVE_COMPONENT){var o=dev.hudinfo.vanilla.VanillaOptions.read(draft,dev.hudinfo.vanilla.VanillaPart.valueOf(t.context()));return Component.translatable(o.enabled()?"options.on":"options.off").append(" · ").append(Component.translatable(o.visible()?"hudinfo.studio.state.visible":"hudinfo.studio.state.hidden"));}
        if(t.route()==StudioSettings.Route.COMPONENT){var m=draft.modules.get(t.context());return Component.translatable(m!=null&&m.enabled?"options.on":"options.off").append(" · ").append(Component.translatable(m!=null&&(m.styleOverride!=null||m.themeOverride!=null)?"hudinfo.studio.scope.local":"hudinfo.studio.scope.inherited"));}
        return t.scope(draft);
    }
    private boolean tabPartsExpanded;
    private record TreeEntry(String group, StudioSettings.Target target) {}
    // Half-open rectangles, shared by wrapping and the actual focusable controls.
    private record TreeRow(int start,int right,boolean eye,boolean expand) {
        static final int ACTION=20;
        int end(){return right-(eye?ACTION:0)-(expand?ACTION:0);}
        int width(){return end()-start;}
        static TreeRow measure(StudioSettings.Target t,int left,int span) {
            boolean nativePart=t.route()==StudioSettings.Route.NATIVE_COMPONENT;
            boolean child=nativePart&&dev.hudinfo.vanilla.VanillaPart.valueOf(t.context()).tabChild();
            return new TreeRow(left+(child?18:8),left+span-6,
                nativePart||t.route()==StudioSettings.Route.COMPONENT,nativePart&&"PLAYER_LIST".equals(t.context()));
        }
    }

    private void mountTree(List<StudioSettings.Target> matches, int left, int top, int span, int bottom) {
        var groups = new java.util.LinkedHashMap<String, java.util.List<StudioSettings.Target>>();
        for (var t : matches) groups.computeIfAbsent(treeGroup(t), k -> new java.util.ArrayList<>()).add(t);
        if (!java.util.Objects.equals(lastTreeSelection, selected)) {
            matches.stream().filter(t -> t.id().equals(selected)).findFirst().ifPresent(t -> foldedTree.remove(treeGroup(t)));
        }
        var entries = new java.util.ArrayList<TreeEntry>();
        for (var group : groups.entrySet()) {
            entries.add(new TreeEntry(group.getKey(), null));
            if(!java.util.Objects.equals(lastTreeSelection,selected)&&group.getValue().stream().anyMatch(t->t.id().equals(selected)&&t.route()==StudioSettings.Route.NATIVE_COMPONENT&&dev.hudinfo.vanilla.VanillaPart.valueOf(t.context()).tabChild()))tabPartsExpanded=true;
            if (!foldedTree.contains(group.getKey())) for (var t : group.getValue()) {if(t.route()==StudioSettings.Route.NATIVE_COMPONENT&&dev.hudinfo.vanilla.VanillaPart.valueOf(t.context()).tabChild()&&!tabPartsExpanded)continue;entries.add(new TreeEntry(group.getKey(),t));}
        }
        int[] rowHeights=new int[entries.size()];
        var plans=new TreeRow[entries.size()];
        for(int index=0;index<entries.size();index++){
            var t=entries.get(index).target();
            if(t==null){rowHeights[index]=Math.max(24,font.split(Component.translatable("hudinfo.studio.tree."+entries.get(index).group()),Math.max(24,span-20)).size()*dev.hudinfo.theme.NativeTypography.lineHeight(font)+8);continue;}
            var plan=plans[index]=TreeRow.measure(t,left,span);
            int available=Math.max(20,plan.width()-28);
            rowHeights[index]=Math.max(24,font.split(t.label(),available).size()*dev.hudinfo.theme.NativeTypography.lineHeight(font)+8);
        }
        int availableHeight=Math.max(24,bottom-top),tail=0;
        treeMaxOffset=entries.size();
        while(treeMaxOffset>0&&tail+rowHeights[treeMaxOffset-1]<=availableHeight)tail+=rowHeights[--treeMaxOffset];
        treeMaxOffset=Math.max(0,Math.min(treeMaxOffset,entries.size()-1));
        treeScroll=Math.clamp(treeScroll,0,treeMaxOffset);
        int capacity=0,used=0;
        for(int index=treeScroll;index<entries.size()&&used+rowHeights[index]<=availableHeight;index++){used+=rowHeights[index];capacity++;}
        capacity=Math.max(1,capacity);
        if (!java.util.Objects.equals(lastTreeSelection, selected)) for (int i=0;i<entries.size();i++)
            if (entries.get(i).target()!=null && entries.get(i).target().id().equals(selected) && (i<treeScroll || i>=treeScroll+capacity)) treeScroll=Math.max(0,i-1);
        lastTreeSelection = selected;
        treeScroll = Math.clamp(treeScroll,0,treeMaxOffset);
        int nextY=top;
        for (int i=treeScroll;i<entries.size();i++) {
            int rowHeight=rowHeights[i];if(nextY+rowHeight>bottom)break;
            var entry=entries.get(i); int y=nextY;nextY+=rowHeight;
            if (entry.target()==null) {
                var label=Component.literal(foldedTree.contains(entry.group())?"▸ ":"▾ ").append(Component.translatable("hudinfo.studio.tree."+entry.group()));
                var header=viewButton(left,y,span-6,label,()->{if(!foldedTree.add(entry.group()))foldedTree.remove(entry.group());rebuildWidgets();});
                header.setHeight(rowHeight-2);StudioChrome.mark(header,StudioChrome.Role.ROW,false);rows.put("tree.group."+entry.group(),header);
            } else {
                var t=entry.target();
                var plan=plans[i];
                var row=viewButton(plan.start(),y,plan.width(),t.label(),()->{
                    selectEditorTarget(t);
                    rebuildWidgets();
                });
                row.setHeight(rowHeight-2);StudioChrome.icon(row,componentIcon(t));componentItem(row,t);row.setTooltip(Tooltip.create(t.breadcrumb().append(" · ").append(treeState(t))));StudioChrome.mark(row,StudioChrome.Role.ROW,t.id().equals(selected));rows.put(t.id(),row);
                if(plan.expand()){
                    var name = Component.translatable(tabPartsExpanded?"hudinfo.studio.parts_close":"hudinfo.studio.parts_open");
                    var expand=addRenderableWidget(chrome.treeAction(plan.end(),y,TreeRow.ACTION,rowHeight-2,
                        tabPartsExpanded?StudioChrome.Icon.COLLAPSE:StudioChrome.Icon.EXPAND,tabPartsExpanded?"-":"+",name,b->{
                            tabPartsExpanded=!tabPartsExpanded;
                            if(!tabPartsExpanded&&selected!=null&&selected.startsWith("native.tab_"))selected="native.player_list";
                            focusTarget="tree.player_list.parts";
                            rebuildWidgets();
                        }));
                    rows.put("tree.player_list.parts",expand);
                }
                if(plan.eye()){
                    boolean on=t.route()==StudioSettings.Route.NATIVE_COMPONENT?dev.hudinfo.vanilla.VanillaOptions.read(draft,dev.hudinfo.vanilla.VanillaPart.valueOf(t.context())).visible():draft.modules.getOrDefault(t.context(),new HudConfig.Module()).enabled;
                    var name=t.label().copy().append(" · ").append(Component.translatable("hudinfo.vanilla.visible",Component.translatable(on?"options.on":"options.off")));
                    var eye=addRenderableWidget(chrome.treeAction(plan.right()-TreeRow.ACTION,y,TreeRow.ACTION,rowHeight-2,
                        on?StudioChrome.Icon.EYE:StudioChrome.Icon.HIDDEN,on?"◉":"╱",name,b->{
                            edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->{
                                if(t.route()==StudioSettings.Route.NATIVE_COMPONENT){var part=dev.hudinfo.vanilla.VanillaPart.valueOf(t.context());var o=dev.hudinfo.vanilla.VanillaOptions.read(draft,part);new dev.hudinfo.vanilla.VanillaOptions(true,!o.visible(),o.positioned(),o.anchor(),o.x(),o.y(),o.scale()).write(draft,part);}
                                else draft.module(t.context()).enabled=!on;
                            });
                            focusTarget="visibility."+t.id();
                            rebuildWidgets();
                        }));
                    rows.put("visibility."+t.id(),eye);
                }
            }
        }
        treeBottom=bottom;
    }
    private void scrollTree(int delta, String focus) {
        int next = Math.clamp(page + delta, 0, treeMaxOffset);
        if (next == page) return;
        page = next;
        browsingTree = true;
        try {
            focusTarget = focus;
            rebuildWidgets();
            setInitialFocus();
        } finally {
            browsingTree = false;
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        x=StudioCoordinates.logical(x);y=StudioCoordinates.logical(y);
        if((themeCatalog()||widgetFiles()||section==StudioSettings.Section.PROFILES&&query.isBlank()&&catalog.files("profile"))
                &&catalog.scroll(themeCatalog(),x,y,vertical))return true;
        if (profilePanel != null && section == StudioSettings.Section.PROFILES && query.isBlank()
            && profilePanel.scroll(x, y, vertical)) return true;
        if (vertical != 0 && treeMaxOffset > 0 && x >= contentLeft && x < treeRight && y >= treeTop && y < treeBottom) {
            if (desktopTree) { treeScroll = Math.clamp(treeScroll + (vertical > 0 ? -2 : 2), 0, treeMaxOffset); rebuildWidgets(); }
            else scrollTree(vertical > 0 ? -1 : 1, focusTarget);
            return true;
        }
        var target = current();
        if (inventoryPane != null && inventoryPane.scroll(x, y, horizontal, vertical)) return true;
        if (canvas != null && canvas.scroll(x, y, vertical)) return true;
        if (vertical != 0 && target != null && component(target) && x >= inspectorLeft && y >= inspectorTop && y < height - 49) {
            int next = Math.max(0, inspectorOffset + (vertical > 0 ? -1 : 1));
            if (next != inspectorOffset) {
                inspectorOffset = next;
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }
    // A reason opens a view or focuses a control. It must never run that control.
    private net.minecraft.client.gui.components.Button causeButton;
    private String causeReason;
    private java.util.Set<String> causeFields;
    private void mountCause(StudioSettings.Target target, List<StudioInspector.Field> fields) {
        if (demoCanvas() || !query.isBlank() || searchBreadcrumb!=null) return;
        if (target.route()!=StudioSettings.Route.NATIVE_COMPONENT) {
            String id=canvasSelection();
            if(id==null || dev.hudinfo.config.PointerOptions.IDS.contains(id)
                    || dev.hudinfo.menu.MenuOptions.isMenu(id) || id.equals("item_tooltip")
                    || app.hud().elements().stream().noneMatch(e->id.equals(e.id()))) return;
        }
        causeFields=fields.stream().map(StudioInspector.Field::key).collect(java.util.stream.Collectors.toSet());
        int space=width<640 && (columnWidth<190 || height<300)?Math.max(40,columnWidth-98):columnWidth;
        causeButton=viewButton(inspectorLeft,contentTop+20,space,Component.empty(),this::followCause);
        causeButton.setHeight(20);
        StudioChrome.mark(causeButton,StudioChrome.Role.ROW,false);
        rows.put("visibility.cause",causeButton);
        refreshCause();
    }
    private String causeField(String reason) {
        boolean vanilla=nativeCanvasSelection()!=null;
        if (!draft.enabled) return "inspect";
        return switch(reason){
            case "disabled" -> vanilla?"hudinfo.vanilla.visible":"hudinfo.enabled";
            case "transparent" -> "hudinfo.opacity";
            case "equipment_disabled" -> "hudinfo.enabled";
            case "equipment_owned" -> "hudinfo.equipment.panel.duplicates";
            case "offhand_owned" -> "hudinfo.panel.allowDuplicateEquipment";
            case "native_fallback" -> "hudinfo.studio.field.adapter";
            case "rule" -> vanilla?"hudinfo.visibility.rule":"hudinfo.indicator.rule";
            case "hidden" -> switch(canvasSelection()) {
                case "block_info" -> StudioProperties.BLOCK_MODE.target().focus();
                case "environment_info" -> StudioProperties.ENVIRONMENT_MODE.target().focus();
                case "effect_info" -> "hudinfo.vanilla.visible";
                default -> "hudinfo.enabled";
            };
            case "off_screen","off_screen_clamped" -> "hudinfo.studio.return_viewport";
            case "native_reserved","native_adjusted","peer_adjusted" -> "hudinfo.anchor";
            case "priority_collision" -> "hudinfo.indicator.priority";
            case "locked" -> "hudinfo.studio.lock_position";
            case "error" -> "hudinfo.module."+canvasSelection();
            default -> null;
        };
    }
    private void refreshCause(){
        if(causeButton==null)return;
        var part=nativeCanvasSelection();
        String id=part==null?canvasSelection():part.id;
        String reason=part==null?app.hud().studioVisibility(draft,id,gameWidth(),gameHeight(),hudPlan(false)):nativeVisibility(part);
        if(!"error".equals(reason)&&canvasLocked(id))reason="locked";
        if(reason.equals(causeReason))return;
        causeReason=reason;
        String field=causeField(reason);
        String action=switch(reason){
            case "no_target","no_data" -> "cause_demo";
            case "target_owned" -> "cause_owner";
            case "equipment_disabled","equipment_owned","offhand_owned" -> "cause_control";
            default -> field!=null&&(!draft.enabled || causeFields.contains(field) || reason.equals("error") ||
                    reason.equals("hidden")&&"effect_info".equals(id))?"cause_control":null;
        };
        causeButton.active=causeButton.visible=action!=null;
        if(action==null)return;
        var state=Component.translatable("hudinfo.studio.visibility."+reason);
        var hint=state.copy().append("\n").append(Component.translatable("hudinfo.studio."+action));
        StudioChrome.value(causeButton,"› "+state.getString(),hint);
        causeButton.setTooltip(Tooltip.create(hint));
    }
    private void followCause(){
        if(causeButton==null||!causeButton.active)return;
        String why=causeReason;
        String field=causeField(why);
        choosingInspectorCategory=false;
        if(why.equals("no_data")||why.equals("no_target")){
            focusView();
            compactPane=Pane.CANVAS;
            focusTarget="preview.demo";
            setDemo(true);
            return;
        }
        if(why.equals("target_owned")){
            selectCanvasComponent("component.crop_info");
            focusView();
            compactPane=Pane.CANVAS;
            refreshInspector();
            return;
        }
        if(!draft.enabled)selectCanvasComponent("settings.enabled");
        else if(why.equals("error"))selectCanvasComponent("hud.modules");
        else if(why.equals("equipment_disabled"))selectCanvasComponent("component.equipment_info");
        else if(why.equals("equipment_owned"))selectCanvasComponent("component.equipment_armor");
        else if(why.equals("offhand_owned"))selectCanvasComponent("native."+dev.hudinfo.vanilla.VanillaPart.OFFHAND.id);
        else if(why.equals("hidden")&&"effect_info".equals(canvasSelection())){
            var effects=dev.hudinfo.vanilla.VanillaPart.EFFECTS;
            selectCanvasComponent("native."+effects.id);
            if("rule".equals(nativeVisibility(effects)))field="hudinfo.visibility.rule";
        }
        compactPane=Pane.INSPECTOR;
        inspectorOffset=0;
        inspectorFocus="inspect".equals(field)?null:field;
        focusTarget=field;
        refreshInspector();
    }
    private void addInspector(StudioSettings.Target target,int x,int y,int width) {
        List<StudioInspector.Field> fields=new java.util.ArrayList<>(StudioInspector.fields(this,target));
        mountCause(target,fields);
        if(causeButton!=null){inspectorTop=contentTop+42;y=Math.max(y,inspectorTop);}
        if (target.route() == StudioSettings.Route.PREVIEW && height >= 260) {
            int middle = Math.max(24, width / 2 - 2);
            var basic = viewButton(x, y, middle, Component.translatable("hudinfo.studio.inspector.basic"),
                () -> { if (advancedProperties) toggleAdvancedProperties(); });
            var advanced = viewButton(x + middle + 4, y, width - middle - 4, Component.translatable("hudinfo.studio.inspector.advanced"),
                () -> { if (!advancedProperties) toggleAdvancedProperties(); });
            StudioChrome.mark(basic, StudioChrome.Role.TAB, !advancedProperties);
            StudioChrome.mark(advanced, StudioChrome.Role.TAB, advancedProperties);
            rows.put("preview.basic", basic);
            rows.put("preview.advanced", advanced);
            fields = fields.stream().filter(field -> !field.key().equals("hudinfo.studio.inspector.basic")
                && !field.key().equals("hudinfo.studio.inspector.advanced")).toList();
            y += 28;
        } else {
            // Search, tree and canvas navigation can all change the available fields.
            // Keep a useful tab across selections, including conditional field changes.
            var availableTabs = java.util.EnumSet.of(InspectorTab.ALL);
            for (var field : fields) availableTabs.add(category(field));
            if (!availableTabs.contains(inspectorTab)) {
                inspectorTab = availableTabs.contains(InspectorTab.BASIC) ? InspectorTab.BASIC : InspectorTab.ALL;
                inspectorOffset = 0;
                choosingInspectorCategory = false;
            }
            if (inspectorFocus != null) {
                var requested = inspectorFocus.equals("hudinfo.studio.numeric_opacity") ? (target.route() == StudioSettings.Route.CONTAINER_COMPONENT ? "hudinfo.inventory.opacity" : "hudinfo.opacity")
                    : inspectorFocus.equals("hudinfo.studio.numeric_width") ? "hudinfo.indicator.width"
                    : inspectorFocus.endsWith(".exact") ? inspectorFocus.substring(0, inspectorFocus.length()-6) : inspectorFocus;
                var match = fields.stream().filter(field -> field.key().equals(requested)).findFirst();
                if (match.isPresent()) {
                    inspectorTab = category(match.get());
                    inspectorFocus = requested;
                }
            }
            if(width>=190 && this.height>=300){
                int cell=(width-8)/3;
                for(var category:INSPECTOR_TASKS){
                    int index=INSPECTOR_TASKS.indexOf(category);
                    var tab=viewButton(x+index%3*(cell+4),y+index/3*22,cell,Component.translatable("hudinfo.studio.tab."+category.name().toLowerCase(java.util.Locale.ROOT)),()->{
                        inspectorTab=category;inspectorOffset=0;choosingInspectorCategory=false;focusTarget="inspector.category";rebuildWidgets();setInitialFocus();
                    });
                    tab.active = availableTabs.contains(category);
                    StudioChrome.mark(tab,StudioChrome.Role.TAB,category==inspectorTab);rows.put("inspector.category."+category.name(),tab);tab.setTooltip(Tooltip.create(Component.translatable("hudinfo.studio.task."+category.name().toLowerCase(java.util.Locale.ROOT))));
                    if(category==inspectorTab)rows.put("inspector.category",tab);
                }
                y+=50;
            } else {
            boolean inlineCategory=this.width<640;
            var categoryControl = viewButton(inlineCategory?x+width-90:x, inlineCategory?y-18:y, inlineCategory?90:width, inspectorCategoryLabel(inspectorTab), () -> {
                choosingInspectorCategory = !choosingInspectorCategory;
                focusTarget = "inspector.category";
                rebuildWidgets();
                setInitialFocus();
            });
            StudioChrome.mark(categoryControl, StudioChrome.Role.SELECT, choosingInspectorCategory);
            rows.put("inspector.category", categoryControl);
            if (choosingInspectorCategory) {
                y += 23;
                int columns = width >= 200 ? 3 : 2;
                int span = (width - 4*(columns-1)) / columns;
                for (var category : INSPECTOR_TASKS) {
                    int index = INSPECTOR_TASKS.indexOf(category);
                    var choice = viewButton(x + index % columns * (span + 4), y + index / columns * 22, span, inspectorCategoryLabel(category), () -> {
                        choosingInspectorCategory = false;
                        inspectorTab = category;
                        inspectorOffset = 0;
                        focusTarget = "inspector.category";
                        rebuildWidgets();
                        setInitialFocus();
                    });
                    choice.active = availableTabs.contains(category);
                    StudioChrome.mark(choice, StudioChrome.Role.TAB, category == inspectorTab);
                }
                return;
            }
            if(!inlineCategory)y += 33;
            }

        }
        if (target.route() != StudioSettings.Route.PREVIEW && inspectorTab != InspectorTab.ALL) fields = fields.stream().filter(field -> category(field) == inspectorTab).toList();
        fields = fields.stream().sorted(java.util.Comparator.comparingInt(StudioScreen::inspectorPriority)).toList();
        var shownFields = fields;
        int count=0;for(int i=0;inspectorFocus!=null&&i<fields.size();i++)if(fields.get(i).key().equals(inspectorFocus)){inspectorOffset=i;highlightedProperty=inspectorFocus;highlightUntil=System.nanoTime()+1_800_000_000L;break;}inspectorFocus=null;inspectorOffset=Math.clamp(inspectorOffset,0,Math.max(0,fields.size()-1));int cursor=y;
        for (int i=inspectorOffset; i<fields.size(); i++) {
            var field=fields.get(i);
            String title=Component.translatable(field.key(), "").getString();
            int lines=java.util.Set.of("hudinfo.status.custom","hudinfo.studio.field.adapter","hudinfo.vanilla.visible").contains(field.key())?0:Math.max(1,font.split(Component.literal(title),Math.max(30,width-28)).size());
            captionLineLimit=Integer.MAX_VALUE;
            int controlY=cursor+lines*dev.hudinfo.theme.NativeTypography.lineHeight(font)+2;
            var oldChildren=new java.util.HashSet<>(children());
            var oldCaptions=new java.util.HashSet<>(propertyLabels.keySet());
            var widget=field.add().place(x,controlY,width);
            var added=children().stream().filter(c->!oldChildren.contains(c)).filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).toList();
            int actualLines=propertyLabels.entrySet().stream().filter(e->!oldCaptions.contains(e.getKey())).mapToInt(e->e.getValue().lines().size()).max().orElse(lines);
            int shift=(actualLines-lines)*dev.hudinfo.theme.NativeTypography.lineHeight(font);
            if(shift!=0)for(var child:added)child.setY(child.getY()+shift);
            int bottom=added.stream().mapToInt(child->child.getY()+child.getHeight()).max().orElse(widget.getY()+widget.getHeight());
            int rowHeight=bottom-cursor+5;
            if(cursor+rowHeight>height-footerReserve-4 && count>0){
                for(var child:added){removeWidget(child);propertyLabels.remove(child);captionLimits.remove(child);}
                rows.entrySet().removeIf(e->added.contains(e.getValue()));
                break;
            }
            if(!field.available())for(var child:added){child.active=false;}widget.active&=field.available();rows.put(field.key(),widget);
            fieldRows.put(field.key(),new net.minecraft.client.gui.navigation.ScreenRectangle(x,cursor,width,rowHeight));
            cursor+=rowHeight;count++;
        }
        count=Math.max(1,count);final int pageCount=count;
        if(fields.size()>count){
            int top=height-footerReserve;
            var up = viewButton(x, top, width/2-2, Component.literal("↑"), () -> {
                inspectorOffset = Math.max(0, inspectorOffset - pageCount);
                focusTarget = shownFields.get(inspectorOffset).key();
                rebuildWidgets();
                setInitialFocus();
            });
            var down = viewButton(x+width/2+2, top, width/2-2, Component.literal("↓"), () -> {
                inspectorOffset = Math.min(shownFields.size() - pageCount, inspectorOffset + pageCount);
                focusTarget = shownFields.get(inspectorOffset).key();
                rebuildWidgets();
                setInitialFocus();
            });
            tooltip(up, "hudinfo.studio.previous_fields");
            tooltip(down, "hudinfo.studio.next_fields");
            up.active = inspectorOffset > 0;
            down.active = inspectorOffset < shownFields.size()-count;
            rows.put("inspector.prev", up);
            rows.put("inspector.next", down);
        }
    }
    private static int inspectorPriority(StudioInspector.Field field) {
        if(field.key().equals("hudinfo.widget.node"))return -25;
        if(field.key().equals("hudinfo.widget.binding"))return -24;
        if(field.key().equals("hudinfo.widget.identity"))return -29;
        if(field.key().equals("hudinfo.widget.name"))return -28;
        if(field.key().equals("hudinfo.widget.library"))return -27;
        if(field.key().equals("hudinfo.widget.add_type"))return -22;
        if(field.key().equals("hudinfo.widget.add"))return -21;
        if(field.key().startsWith("hudinfo.widget.node_"))return -20;

        String key = field.key();
        if(key.equals("hudinfo.visibility.vitals_hide")||key.equals("hudinfo.visibility.vitals_show")||key.equals("hudinfo.a2.group_scope"))return 80;
        if(key.startsWith("hudinfo.visibility.")||key.equals("hudinfo.menu.local_visibilityDefault")||key.equals("hudinfo.menu.selected_button"))return 20;
        if(key.equals("hudinfo.context.contextDemo"))return -15;
        if(key.equals("hudinfo.target.shared"))return -14;
        if (key.equals("hudinfo.theme.select")) return -21;
        if (key.equals("hudinfo.enabled") || key.equals("hudinfo.vanilla.visible")) return -30;
        if (key.equals("hudinfo.status.custom")) return -20;
        if (key.equals("hudinfo.indicator.mode")) return -4;
        if (key.equals("hudinfo.indicator.color")) return -3;
        if (key.equals("hudinfo.indicator.textColor")) return -2;
        if (key.equals("hudinfo.indicator.warning") || key.equals("hudinfo.indicator.critical")) return -1;
        return 0;
    }

    private static Component inspectorCategoryLabel(InspectorTab category) {
        return Component.translatable("hudinfo.studio.inspector." + category.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static InspectorTab category(StudioInspector.Field field) {
        if (field.key().startsWith("hudinfo.studio.reset_positions")) return InspectorTab.BASIC;
        if(field.key().startsWith("hudinfo.widget.")&&!java.util.Set.of("hudinfo.widget.duplicate","hudinfo.widget.remove","hudinfo.widget.copy_id").contains(field.key())){
            if(field.key().equals("hudinfo.widget.explicit")||field.key().equals("hudinfo.widget.coexistence")||field.key().equals("hudinfo.widget.hide_missing"))return InspectorTab.BEHAVIOR;
            if(java.util.Set.of("hudinfo.widget.width","hudinfo.widget.padding","hudinfo.widget.gap","hudinfo.widget.direction").contains(field.key()))return InspectorTab.PLACEMENT;
            if(field.key().equals("hudinfo.widget.color")||field.key().equals("hudinfo.widget.card"))return InspectorTab.APPEARANCE;
            if(field.key().equals("hudinfo.widget.description")||field.key().equals("hudinfo.widget.source"))return InspectorTab.ADVANCED;
            return InspectorTab.BASIC;
        }

        // Task routing changes presentation only, preserving canonical binding/search identities.
        String taskKey=field.key();
        if(field.action()&&companionOwner(taskKey)!=null)return InspectorTab.BASIC;
        if(taskKey.equals("hudinfo.indicator.group") || taskKey.equals("hudinfo.anchor") || taskKey.startsWith("hudinfo.studio.safe_"))return InspectorTab.PLACEMENT;
        if(taskKey.startsWith("hudinfo.menu.preset_"))return InspectorTab.BASIC;
        if(java.util.Set.of("hudinfo.visibility.vitals_hide","hudinfo.visibility.vitals_show","hudinfo.a2.group_scope").contains(taskKey))return InspectorTab.ADVANCED;
        if(taskKey.startsWith("hudinfo.visibility."))return InspectorTab.BEHAVIOR;
        if(taskKey.equals("hudinfo.studio.field.adapter")&&field.category()==null)return InspectorTab.PLACEMENT;
        if(java.util.Set.of("hudinfo.studio.lock_position","hudinfo.studio.return_viewport").contains(taskKey))return InspectorTab.PLACEMENT;
        if(java.util.Set.of("hudinfo.status.custom","hudinfo.indicator.mode","hudinfo.theme.select").contains(taskKey))return InspectorTab.BASIC;
        if(field.category()!=null)return InspectorTab.valueOf(field.category());
        if(field.key().startsWith("hudinfo.studio.menu."))return StudioAppearance.FIELDS.contains(field.key().substring("hudinfo.studio.menu.".length()))?InspectorTab.APPEARANCE:InspectorTab.BASIC;
        if(field.key().startsWith("hudinfo.visibility.")||field.key().equals("hudinfo.menu.local_visibilityDefault")||field.key().equals("hudinfo.menu.selected_button"))return InspectorTab.BASIC;
        if(field.key().startsWith("hudinfo.storage.")){String k=field.key().substring("hudinfo.storage.".length());if(java.util.Set.of("knownLayout","knownRows").contains(k))return InspectorTab.PLACEMENT;if(java.util.Set.of("liveColor","historyColor","unavailableColor","knownEntryStyle").contains(k))return InspectorTab.APPEARANCE;if(java.util.Set.of("knownOrder","knownSearchStyle").contains(k))return InspectorTab.BEHAVIOR;if(k.equals("inherit"))return InspectorTab.ADVANCED;return InspectorTab.BASIC;}
        if(field.role()==StudioInspector.Role.CONTEXT)return InspectorTab.BASIC;
        if(field.key().startsWith("hudinfo.menu.")){String leaf=field.key().substring(field.key().lastIndexOf('_')+1);if(java.util.Set.of("menuStyle","contextMode","contextProvider","preferredProvider","showRecipes","showUses").contains(leaf))return InspectorTab.BASIC;var descriptor=dev.hudinfo.menu.MenuOptions.FIELDS.stream().filter(f->f.key().equals(leaf)).findFirst();return descriptor.map(f->f.scope().equals("behavior")?InspectorTab.BEHAVIOR:f.scope().equals("layout")?InspectorTab.PLACEMENT:InspectorTab.APPEARANCE).orElse(InspectorTab.ADVANCED);}
        if(field.key().startsWith("hudinfo.context."))return InspectorTab.BASIC;if(field.key().startsWith("hudinfo.panel.")){String leaf=field.key().substring(14);if(java.util.Set.of("panelStyle","showTitle","showPercent","showScores","opacity").contains(leaf))return InspectorTab.BASIC;if(java.util.Set.of("panelWidth","panelHeight","padding","gap","textScale","textAlign","group","priority","horizontal","titlePosition","autoWidth","maxHeight","longText","maxWidth","offsetX","offsetY","columns","maxRows","columnWidth","rowHeight","rowGap","columnGap","fieldGap","outerPadding","nameWidth","iconSize","rows","iconScale","iconGap").contains(leaf))return InspectorTab.PLACEMENT;if(leaf.equals("showValue")||leaf.equals("showCount")||leaf.equals("showDurabilityBar")||leaf.equals("showDurabilityNumber")||leaf.equals("showName")||leaf.equals("allowDuplicateEquipment")||leaf.equals("valueFormat")||leaf.equals("demoPlayers")||leaf.equals("pingMode")||leaf.equals("showPart")||leaf.equals("demoBosses")||leaf.equals("reverse")||leaf.equals("demoMessage")||leaf.equals("reducedMotion"))return InspectorTab.BEHAVIOR;return InspectorTab.APPEARANCE;}
        String key = field.key();
        if (field.role() == StudioInspector.Role.NAVIGATION) return InspectorTab.ADVANCED;
        if (key.equals("hudinfo.scale") || key.startsWith("hudinfo.vanilla.x") || key.startsWith("hudinfo.vanilla.y")
                || key.contains("position") || key.contains("viewport") || key.contains("anchor") || key.contains("z_order"))
            return InspectorTab.PLACEMENT;
        if (key.contains("theme") || key.contains("opacity") || key.contains("indicator.") && !key.contains("rule")
                && !key.contains("priority") && !key.contains("optional")) return InspectorTab.APPEARANCE;
        if (key.startsWith("@category:") || key.contains("rule") || key.contains("priority") || key.contains("optional") || key.contains("interaction"))
            return InspectorTab.BEHAVIOR;
        if (field.action()) return InspectorTab.ADVANCED;
        return InspectorTab.BASIC;
    }
    <W extends AbstractWidget> W inspectorWidget(W widget){return addRenderableWidget(widget);}
    net.minecraft.client.gui.Font inspectorFont(){return font;}
    void profileControl(String key, AbstractWidget widget) { rows.put(key, widget); }
    void showProfileInspector() { choosePane(Pane.INSPECTOR); }
    void labelInspector(AbstractWidget widget, Component label) {
        labelInspector(widget, label, null, widget.getX(), widget.getWidth());
    }

    void labelInspector(AbstractWidget widget, Component label, Component source, int left, int width) {
        String sourceText="";if(source!=null){String key=source.getContents() instanceof TranslatableContents t?t.getKey():"";sourceText=Component.translatable(key.startsWith("hudinfo.studio.scope.")?key+".short":"hudinfo.studio.scope.short").getString();}
        int right=source==null?0:font.width(sourceText)+8;String full=label.getString().strip();if(full.startsWith("hudinfo."))full=Component.translatable("hudinfo.studio.property_generic").getString();var lines=font.split(Component.literal(full),Math.max(20,width-right-3));int lineLimit=captionLimits.computeIfAbsent(widget,k->captionLineLimit);if(lines.size()>lineLimit){lines=new java.util.ArrayList<>(lines.subList(0,lineLimit));lines.set(lines.size()-1,net.minecraft.util.FormattedCharSequence.composite(lines.getLast(),Component.literal("…").getVisualOrderText()));}propertyLabels.put(widget,new PropertyCaption(lines,sourceText,right,left,width));
        if(widget instanceof net.minecraft.client.gui.components.Button){String value=widget.getMessage().getString();String prefix=label.getString().strip();if(!prefix.isEmpty()&&value.startsWith(prefix)&&value.length()>prefix.length()){String shortValue=value.substring(prefix.length()).replaceFirst("^[\\s:·]+","");if(!shortValue.isBlank())StudioChrome.value((net.minecraft.client.gui.components.Button)widget,shortValue);}}
        widget.setTooltip(Tooltip.create(Component.literal(full+(source==null?"":" · "+source.getString()))));
    }

    void updateInspectorSource(AbstractWidget widget, Component label, Component source) {
        var old = propertyLabels.get(widget);
        if (old != null) labelInspector(widget, label, source, old.left(), old.width());
    }
    AbstractWidget inspectorControl(String key) { return rows.get(key); }
    void focusInspector(AbstractWidget widget){setInitialFocus(widget);}
    @Override protected void draftChanged(dev.hudinfo.config.PreviewSession.Mutation change) {
        proposal = null;
        positionResetPreview = null;
        characterProjection = null;
        if(app.library()!=null)app.library().invalidate();
        catalog.invalidate();
        if(app.customWidgets()!=null)app.customWidgets().synchronize(draft);
        if(chrome!=null)chrome.refresh(draft);
        boolean repaintOnly=!characterSample && change.intent()==dev.hudinfo.config.PreviewSession.Intent.EDIT
            && !change.changes().isEmpty() && effectiveChanges().size()==change.changes().size()
            && effectiveChanges().stream().allMatch(this::localPaintChange);
        if(!repaintOnly){
            app.vanillaHud().status().editorGeometryChanged();
            invalidateSearch();
            actualKey = null; projectionVisibility.clear();
            demoKey = null;
            if(focusSelected&&!manualCanvasView&&(canvas==null||!canvas.dragging()))focusPending=true;
        }
        dirtyCount = change.dirty().size();
        // Undo and Redo rebuild the controls immediately after reconciliation.
        if (!replayingHistory()) refreshHistoryButtons(null);
    }
    private boolean localPaintChange(StudioSources.ResolvedChange change) {
        var storage=change.storage();
        if(!change.resolverVerified()||storage.scope()!=dev.hudinfo.config.PreviewSession.Scope.LOCAL
            ||storage.before()==null||storage.after()==null||!storage.before().isJsonPrimitive()
            ||!storage.after().isJsonPrimitive()||!storage.before().getAsString().matches("[0-9a-fA-F]{6}")
            ||!storage.after().getAsString().matches("[0-9a-fA-F]{6}"))return false;
        var before=change.before();var after=change.after();
        if(before.source()!=StudioBindings.Source.LOCAL||before.source()!=after.source()
            ||before.availability()!=StudioProperties.Availability.EDITABLE||before.availability()!=after.availability())return false;
        var binding=StudioSources.bindingForPath(draft,storage.path());
        return binding!=null&&binding.metadata().effects().equals(java.util.Set.of(StudioBindings.Effect.DRAW));
    }
    @Override protected void loadCurrentDraft() throws java.io.IOException {
        super.loadCurrentDraft();
        characterProjection = null;
        actualKey = null; projectionVisibility.clear();
        demoKey = null;
        dirtyCount = 0;
    }
    private int dirtyCount;
    private int widgetNode;
    private dev.hudinfo.widget.WidgetDefinition.Kind widgetAddKind=dev.hudinfo.widget.WidgetDefinition.Kind.TEXT;
    dev.hudinfo.widget.WidgetDefinition.Kind widgetAddKind(){return widgetAddKind;}
    void nextWidgetAddKind(){var values=dev.hudinfo.widget.WidgetDefinition.Kind.values();widgetAddKind=values[(widgetAddKind.ordinal()+1)%values.length];refreshInspector();}
    int widgetNode(){return widgetNode;}
    void widgetNode(int index){widgetNode=Math.max(0,index);invalidateSearch();refreshInspector();}
    private boolean roomForWidget(){
        if(draft.modules.keySet().stream().filter(dev.hudinfo.widget.WidgetOptions::custom).count()
            <dev.hudinfo.widget.WidgetDefinition.MAX_INSTANCES)return true;
        errorKey="hudinfo.widget.instance_limit";return false;
    }
    void widgetFromFile(dev.hudinfo.studio.ContentLibrary.Entry entry){
        var id=dev.hudinfo.widget.WidgetOptions.moduleId(entry.id());
        if(!dev.hudinfo.widget.WidgetOptions.valid(id,draft.modules.get(id))){
            if(!roomForWidget())return;
            edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->dev.hudinfo.widget.WidgetOptions.activate(draft,entry.id(),false));
        }
        widgetOpen(id);
    }
    void widgetCreate(int variant){
        if(!roomForWidget())return;
        String identity="local:"+java.util.UUID.randomUUID();
        var value=dev.hudinfo.widget.WidgetDefinition.example(identity,Component.translatable("hudinfo.widget.template."+variant).getString(),variant);
        try{var next=app.library().stage(draft,"widget","widget-"+identity.substring(6)+".json",value,false);
            String id=dev.hudinfo.widget.WidgetOptions.activate(next,identity,false);
            edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->draft=next);widgetOpen(id);
        }catch(java.io.IOException|RuntimeException e){widgetError(e);}
    }
    void widgetError(Exception e){errorKey="hudinfo.error.save";org.slf4j.LoggerFactory.getLogger("ArchUI/Widgets").warn("Widget draft unchanged: {}",e.getMessage());}
    void widgetOpen(String id){app.customWidgets().synchronize(draft);invalidateSearch();section=StudioSettings.Section.HUD;selected="component."+id;inspectorOffset=0;inspectorTab=InspectorTab.ALL;focusTarget=selected;widgetNode=0;focusPending=true;rebuildWidgets();}
    void widgetMutate(String id,java.util.function.Consumer<com.google.gson.JsonObject> mutation){
        widgetEdit(id,data->{mutation.accept(data);return widgetNode;});
    }
    // Stage first. An unsuccessful change must leave both the tree and its selection intact.
    void widgetEdit(String id,java.util.function.ToIntFunction<com.google.gson.JsonObject> mutation){
        var m=draft.modules.get(id);String identity=dev.hudinfo.widget.WidgetOptions.reference(m);var entry=identity==null?null:app.library().widgetEntry(draft,identity);if(entry==null)return;
        var value=entry.data();int selection=mutation.applyAsInt(value);String filename=entry.path()!=null?entry.path().getFileName().toString():"widget-"+identity.substring(identity.indexOf(':')+1)+".json";
        // Pending imports retain their exact target filename, including arbitrary safe names.
        if(draft.uiStudio instanceof com.google.gson.JsonObject ui&&ui.get("externalPending") instanceof com.google.gson.JsonArray ops)for(var raw:ops){var op=raw.getAsJsonObject();if("widget".equals(op.get("kind").getAsString())&&!op.get("delete").getAsBoolean()&&identity.equals(op.getAsJsonObject("data").get("id").getAsString()))filename=op.get("filename").getAsString();}
        try{var next=app.library().stageEdit(draft,entry,filename,value);draft=next;widgetNode=selection;invalidateSearch();}catch(java.io.IOException|RuntimeException e){widgetError(e);}
    }
    void widgetDuplicate(String id){if(!roomForWidget())return;String old=dev.hudinfo.widget.WidgetOptions.reference(draft.modules.get(id));var entry=app.library().widgetEntry(draft,old);if(entry==null)return;
        var value=entry.data();String identity="local:"+java.util.UUID.randomUUID();value.addProperty("id",identity);value.addProperty("displayName",entry.name().substring(0,Math.min(65,entry.name().length()))+" (2)");
        try{var next=app.library().stage(draft,"widget","widget-"+identity.substring(6)+".json",value,false);String added=dev.hudinfo.widget.WidgetOptions.activate(next,identity,false);edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->draft=next);widgetOpen(added);}catch(java.io.IOException|RuntimeException e){widgetError(e);}
    }
    void widgetRemove(String id){minecraft.gui.setScreen(ConfigScreen.studioDialog(new net.minecraft.client.gui.screens.ConfirmScreen(yes->{minecraft.gui.setScreen(this);if(yes){edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->draft.modules.remove(id));selected="widgets.manage";rebuildWidgets();}},Component.translatable("hudinfo.widget.remove"),Component.translatable("hudinfo.widget.remove_help"))));}
    private final LibraryScreen catalog = new LibraryScreen(this);
    LibraryScreen catalog(){return catalog;}
    private boolean themeCatalog(){return section==StudioSettings.Section.THEMES&&query.isBlank()&&app.library()!=null;}
    private boolean widgetFiles(){
        var target=current();
        return section==StudioSettings.Section.HUD&&query.isBlank()&&catalog.files("widget")&&target!=null
            &&("custom_widgets".equals(target.context()) || dev.hudinfo.widget.WidgetOptions.custom(target.context()));
    }
    net.minecraft.client.gui.components.Button catalogRow(int x,int y,int width,Component text,Runnable run){
        return inspectorWidget(chrome.catalogButton(x,y,width,text,b->{setInitialFocus(b);run.run();}));
    }
    void catalogFilter(){focusTarget="content.filter";rebuildWidgets();}
    void catalogList(){focusTarget="content.theme";rebuildWidgets();setInitialFocus();}
    void catalogSelect(){
        inspectorOffset=0;inventoryPropertyFocus=null;focusTarget="content.apply";
        actualKey=null;projectionVisibility.clear();demoKey=null;
        if(width<640)compactPane=Pane.INSPECTOR;
        refreshInspector();
    }
    void catalogPreview(){actualKey=null;projectionVisibility.clear();demoKey=null;if(width<720)compactPane=Pane.CANVAS;refreshInspector();}
    void catalogEdit(boolean menu){
        catalog.editing(true);selected=menu?"studio.appearance":"theme.preset";
        inspectorTab=InspectorTab.ALL;inspectorOffset=0;inspectorFocus=null;compactPane=Pane.INSPECTOR;
        refreshInspector();
    }
    void selectExternalProfile(String id){
        if(profilePanel==null)profilePanel=new StudioProfilePanel(this);
        profilePanel.selectFile(id);
    }
    void openContentLibrary(String kind){
        if(app.library()==null){errorKey="hudinfo.content.unavailable";return;}
        if(!query.isBlank()){searchReturn=new SearchReturn(query,searchGroup,"library."+kind,page);searchBreadcrumb=null;}
        query="";searchGroup=null;choosingSection=false;inventoryPropertyFocus=null;inspectorFocus=null;
        inspectorOffset=treeScroll=page=0;catalog.endFiles();
        if(kind.equals("profile")){
            section=StudioSettings.Section.PROFILES;selected="profiles.apply";
            if(profilePanel==null)profilePanel=new StudioProfilePanel(this);
            profilePanel.focusFiles();compactPane=Pane.COMPONENTS;
        }else if(kind.equals("widget")){
            section=StudioSettings.Section.HUD;
            var target=current();
            String id=target==null?null:target.context();
            String ref=id!=null&&dev.hudinfo.widget.WidgetOptions.custom(id)?dev.hudinfo.widget.WidgetOptions.reference(draft.modules.get(id)):null;
            catalog.beginFiles(kind,ref);compactPane=Pane.INSPECTOR;
        }else{
            section=StudioSettings.Section.THEMES;selected="theme.preset";
            catalog.chooseKind(kind);compactPane=Pane.COMPONENTS;
        }
        refreshInspector();
    }
    // Keep the property reachable when its local-only action disappears or is disabled.
    static String companionOwner(String key){
        if(key.startsWith("hudinfo.environment.") && key.endsWith(".inherit"))
            return key.substring(0,key.length()-8);
        return switch(key) {
            case "hudinfo.block_info.inherit_mode" -> StudioProperties.BLOCK_MODE.target().focus();
            case "hudinfo.food.barForecast.inherit","hudinfo.food.barForecast.reset" -> "hudinfo.food.barForecast";
            case "hudinfo.interaction.world_offers.reset" -> StudioProperties.WORLD_OFFERS.target().focus();
            default -> null;
        };
    }
    void afterLeafAction(String owner){
        focusTarget=owner;
        if(!rows.containsKey(owner))inspectorFocus=owner;
    }
    void refreshInspector(){rebuildWidgets(); setInitialFocus();}

    @Override protected net.minecraft.client.gui.components.Button createButton(int x, int y, int width,
            Component label, net.minecraft.client.gui.components.Button.OnPress press) {
        return chrome.button(x, y, width, label, press);
    }

    ValueSlider styledSlider(ValueSlider slider) { return slider.studioChrome(chrome); }
    StudioChrome chrome() { return chrome; }

    EditBox studioInput(int x, int y, int width, Component label) {
        return chrome.input(x, y, width, label);
    }

    void chooseColor(String current, Consumer<String> choose, boolean auto) {
        chooseColor(current,choose,auto,"FFFFFF",null);
    }
    void chooseColor(String current, Consumer<String> choose, boolean auto, String reset, Runnable inherit) {
        minecraft.gui.setScreen(new StudioColorDialog(this,current,choose,auto,reset,inherit));
    }

    EditBox studioInput(int x, int y, int width, Component label, java.util.function.Consumer<EditBox> finish) {
        return chrome.input(x, y, width, label, finish);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        StudioTooltipPositioner.lastTooltip=null;StudioTooltipPositioner.lastControl=null;
        prepareSearch();
        if (canvas != null && worldBackdrop()) canvas.workspace(g); else chrome.workspace(g, width, height);
        if (width >= 720 && (canvas != null || inventoryPane != null || previewCanvas != null)) {
            if (sectionRail > 0) chrome.panel(g, contentLeft - 4, 48, sectionRail - 5, height - footerReserve - 44);
            chrome.panel(g, contentLeft + sectionRail - 3, sectionRail > 0 ? 55 : contentTop - 4,
                treeRight - contentLeft - sectionRail + 6, height - footerReserve - (sectionRail > 0 ? 51 : contentTop - 8));
            chrome.panel(g, inspectorLeft - 5, contentTop - 4, columnWidth + 9, height - footerReserve - contentTop + 8);
        }
        if (canvas != null) canvas.draw(g,mx,my);
        if (inventoryPane != null) inventoryPane.draw(g, mx, my);
        if (previewCanvas != null) previewCanvas.draw(g);
        if(desktopTree && treeMaxOffset>0){int track=Math.max(20,treeBottom-treeTop);g.fill(treeRight-3,treeTop,treeRight-1,treeBottom,chrome.line);int thumb=Math.max(12,track/4),pos=treeTop+(track-thumb)*treeScroll/treeMaxOffset;g.fill(treeRight-3,pos,treeRight-1,pos+thumb,chrome.accent);}
        refreshCause();
        super.extractRenderState(g, mx, my, dt);
        chrome.transition(g,contentLeft,contentTop,Math.max(1,width-contentLeft*2),Math.max(1,height-footerReserve-contentTop),transitionStarted);
        if (desktopTree && !themeCatalog() && width >= 720) g.text(font, Component.translatable("hudinfo.studio.pane.components"), contentLeft + sectionRail + 3, sectionRail > 0 ? 62 : contentTop - 1, chrome.text, false);
        var title = Component.translatable("hudinfo.studio.title");
        if (desktopToolbar) {g.pose().pushMatrix();try{g.pose().translate(contentLeft,6).scale(1.35f);g.text(font,title,0,0,chrome.text,false);}finally{g.pose().popMatrix();}}
        else g.centeredText(font, title, width / 2, 8, chrome.text);
        footerNotice(g);
        if (width >= 640) {
            int profileWidth = desktopToolbar ? search.getX() - contentLeft - 10 : Math.max(20, width / 2 - 70);
            g.text(font, font.plainSubstrByWidth(profileLabel.getString(), profileWidth),
                contentLeft, desktopToolbar ? 24 : 8, chrome.muted, false);
        }
        if (dirtyCount > 0 && footerNoticeKey() == null && desktopToolbar && width>=860) g.text(font, Component.translatable("hudinfo.studio.dirty_count", dirtyCount), contentLeft, height - 39, chrome.warning, false);
        propertyLabels.forEach((widget, caption) -> {
            int top=widget.getY()-caption.lines().size()*dev.hudinfo.theme.NativeTypography.lineHeight(font)-2;
            for(int i=0;i<caption.lines().size();i++)g.text(font,caption.lines().get(i),caption.left(),top+i*dev.hudinfo.theme.NativeTypography.lineHeight(font),chrome.muted,false);
            if (caption.sourceWidth() > 0) {
                int right = caption.left() + caption.width();
                int start = right - caption.sourceWidth();
                g.fill(start, top - 1, right, top + 8, chrome.surface);
                g.text(font, caption.source(), start + 5, top, chrome.muted, false);
            }
        });
        if(highlightedProperty!=null&&System.nanoTime()<highlightUntil){var r=fieldRows.get(highlightedProperty);if(r!=null)g.outline(r.left()-2,r.top()-2,r.width()+4,r.height()+4,chrome.accentLight);}
        int x = contentLeft;
        int split = inspectorLeft;
        var target = current();
        int headerWidth=width<640&&rows.containsKey("inspector.category")?Math.max(40,columnWidth-98):columnWidth;
        if (canvas==null && headerWidth>=100 && query.isBlank() && (compactPane==Pane.INSPECTOR||width>=640&&compactPane!=Pane.CANVAS)
                && target != null && target.context() != null && dev.hudinfo.config.PointerOptions.IDS.contains(target.context())) {
            var sample = dev.hudinfo.config.PointerOptions.read(draft, target.context());
            if (sample.shape() != dev.hudinfo.config.PointerOptions.Shape.VANILLA) {
                int sampleX = split + headerWidth - 18, sampleY = contentTop + 16;
                headerWidth-=38;
                g.fill(sampleX-16,sampleY-16,sampleX+16,sampleY+16,chrome.background);
                if (target.context().equals(dev.hudinfo.config.PointerOptions.CROSSHAIR))
                    dev.hudinfo.hud.CrosshairStyle.draw(g, sampleX, sampleY, sample, sample.color());
                else {
                    int size=(int)Math.round(16*sample.size());
                    int dx=sample.shape()==dev.hudinfo.config.PointerOptions.Shape.ARROW?-size/4:0;
                    dev.hudinfo.hud.MenuCursor.sample(g,sampleX+dx,sampleY+dev.hudinfo.hud.MenuCursor.hotspot(sample.shape(),size)-size/2,sample);
                }
            }
        }
        if (width >= 720 && (canvas != null || inventoryPane != null || previewCanvas != null)) {
            var caption = Component.translatable("hudinfo.studio.pane.canvas");
            if (sectionRail != 0) g.text(font, caption, canvasStart, contentTop - 12, chrome.muted, false);
        }
        if (target == null && !query.isBlank()) {
            int y=treeTop;
            for(var line:font.split(Component.translatable(searchPending ? "hudinfo.studio.searching" : "hudinfo.studio.no_results"),Math.max(40,treeRight-x-sectionRail-8))){
                if(y+dev.hudinfo.theme.NativeTypography.lineHeight(font)>height-footerReserve)break;
                g.text(font,line,x+sectionRail,y,chrome.muted,false);
                y+=dev.hudinfo.theme.NativeTypography.lineHeight(font);
            }
        } else if (!query.isBlank() && searchGroup != null && target != null) {
            g.text(font, font.plainSubstrByWidth(target.breadcrumb().getString(), columnWidth), contentLeft, contentTop, chrome.muted, false);
        } else if (target != null && (width >= 720 || compactPane == Pane.INSPECTOR || width >= 640 && compactPane != Pane.CANVAS)) {
            int y = contentTop;
            var heading = target.route() == StudioSettings.Route.CONTAINER_COMPONENT && canvasGroup ? groupCaption()
                : target.route() == StudioSettings.Route.PROFILES && profilePanel != null ? profilePanel.title() : target.label();
            for (var line : font.split(heading.copy(), headerWidth)) {
                if (y >= contentTop + 20) break;
                g.text(font, line, split, y, chrome.text, false);
                y += 10;
            }
            if(searchBreadcrumb!=null)g.text(font,font.plainSubstrByWidth(searchBreadcrumb.getString(),headerWidth),split,contentTop+20,chrome.muted,false);
            else if(!component(target)&&section!=StudioSettings.Section.PROFILES)
                g.text(font,font.plainSubstrByWidth(displayedScope.getString(),headerWidth),split,contentTop+22,chrome.muted,false);
            else if(causeButton!=null&&causeButton.visible){ /* rendered by the focusable reason control */ }
            else if (target.route() == StudioSettings.Route.NATIVE_COMPONENT && !demo) {
                var part = dev.hudinfo.vanilla.VanillaPart.valueOf(target.context());
                String key=nativeVisibility(part);
                var label = Component.translatable("hudinfo.studio.visibility." + key);
                g.text(font, font.plainSubstrByWidth(label.getString(), headerWidth), split, contentTop + 20, chrome.muted, false);
            } else if (target.route() == StudioSettings.Route.COMPONENT && draft.modules.containsKey(target.context())) {
                var label = demo ? Component.translatable("hudinfo.studio.demo_status")
                    : Component.translatable("hudinfo.studio.visibility."
                        + app.hud().studioVisibility(draft, target.context(), gameWidth(), gameHeight(), hudPlan(false)));
                g.text(font, font.plainSubstrByWidth(label.getString(), headerWidth), split, contentTop + 20, chrome.muted, false);
            }
        }
    }
}


