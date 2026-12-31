package dev.hudinfo.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import dev.hudinfo.hud.Anchor;
import dev.hudinfo.inventory.studio.*;
import dev.hudinfo.inventory.container.*;
import dev.hudinfo.inventory.recipe.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.theme.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;

/** A plain Screen, never a container screen: editing cannot dispatch inventory operations. */
public final class InventoryLayoutEditor extends ConfigScreen {
    private InventoryPart selected=InventoryPart.GRID,dragging;
    private final EnumMap<InventoryPart,ThemeStyle> composedStyles=new EnumMap<>(InventoryPart.class);
    private Component demoBrewingStatus;
    private JsonObject composedStyleValues;private ThemeId composedTheme;private net.minecraft.locale.Language composedLanguage;private long composedResources=-1;
    private final EnumMap<InventoryPart,Component> composedLabels=new EnumMap<>(InventoryPart.class);private final EnumMap<InventoryPart,Integer> composedOffsets=new EnumMap<>(InventoryPart.class);private int composedSlotColor,composedInputColor,composedResultColor;
    private NativeSlotOptions.Part nativeSelected,nativeDragging;
    private NativeSlotLayout nativeSolved;
    private NativeSlotOptions nativeMeasured;
    private InventoryStudioLayout nativePanelsMeasured;
    private boolean controls=true,preview,resizing;
    private double grabX,grabY;
    private int page;
    private InventoryStudioLayout solved;
    private InventoryStudioOptions measured;
    private int measuredWidth,measuredHeight;
    private Button saveButton;
    private boolean embedded;
    private boolean demoItems;
    private net.minecraft.client.player.RemotePlayer sampleActor;
    private dev.hudinfo.menu.MenuOptions modelOptions;
    private boolean embeddedControls;
    private final boolean readOnlyPreview; private final boolean creativeContext;
    private String containerContext;
    private JsonObject containerOriginal,containerWorking;
    private boolean containerGroup;
    private RecipeBookLayout recipeGuide,recipeRuntime;private JsonObject recipeMeasured;private InventoryStudioLayout recipePanels;private NativeSlotLayout recipeNative;private NativeWidgetLayout recipeWidgets;private String recipeSelection;
    private boolean recipeContext(){return !creativeContext||containerContext!=null&&RecipeBookAdapter.supportedContext(containerContext);}
    public RecipeBookLayout recipeLayout(boolean guide){
        if(!recipeContext())return null;var raw=NativeWidgetOptions.section(settings());var panels=layout();var nativePlan=containerContext==null?nativeLayout():null;var widgets=containerContext==null?null:runtimeWidgetLayout();
        if(recipePanels!=panels||recipeNative!=nativePlan||recipeWidgets!=widgets||!Objects.equals(raw,recipeMeasured)||!Objects.equals(widgetSelected,recipeSelection)){
            recipePanels=panels;recipeNative=nativePlan;recipeWidgets=widgets;recipeSelection=widgetSelected;recipeMeasured=raw==null?null:raw.deepCopy();
            recipeRuntime=RecipeBookLayout.preview(settings(),width,height,containerContext,options(),panels,nativeBounds(),nativeReserved());var effective=settings().deepCopy();if(RecipeBookLayout.ROLE.equals(widgetSelected))NativeWidgetOptions.edit(effective,RecipeBookLayout.ROLE).addProperty("enabled",true);recipeGuide=RecipeBookLayout.preview(effective,width,height,containerContext,options(),panels,nativeBounds(),nativeReserved());
        }return guide?recipeGuide:recipeRuntime;
    }
    private void drawRecipeBook(GuiGraphicsExtractor g){var plan=recipeLayout(true);if(plan==null)return;int x=plan.source().x()+36,y=plan.source().y()+4;g.pose().pushMatrix();try{g.pose().translate(plan.bounds().x(),plan.bounds().y()).scale((float)plan.scale()).translate(-plan.source().x(),-plan.source().y());g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/recipe_book.png"),x,y,1,1,147,166,256,256);outline(g,new Rect(x+25,y+13,81,14),0xFF94A4B5);for(int i=0;i<20;i++)outline(g,new Rect(x+11+25*(i%5),y+31+25*(i/5),25,25),0xFF94A4B5);for(int i=0;i<5;i++)outline(g,new Rect(x-30,y+3+27*i,35,27),0xFF94A4B5);}finally{g.pose().popMatrix();}if(!preview){outline(g,plan.reserve(),RecipeBookLayout.ROLE.equals(widgetSelected)?0xFFFFD166:0xFF7986A0);var runtime=recipeLayout(false);if(!plan.valid()||runtime!=null&&!runtime.valid())g.text(font,text("error."+(!plan.valid()?plan.error():runtime.error())),4,78,0xFFFF8A80,false);}}
    private dev.hudinfo.inventory.creative.CreativeNativeLayout creativeNativeSolved,creativeNativeRuntime;private JsonObject creativeNativeMeasured,creativeNativeRuntimeMeasured;private InventoryStudioLayout creativeNativePanels,creativeNativeRuntimePanels;private String creativeNativeSelection;
    public dev.hudinfo.inventory.creative.CreativeNativeLayout creativeNativeLayout(boolean guide){
        if(!creativeContext||containerContext!=null)return null;if(CreativeOptions.presentation(settings())){
            var actual=creativeActual();var type=!demoItems&&actual!=null?((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)actual).getSelectedTab().getType():List.of("player","armor","offhand","trash").contains(widgetSelected==null?"":widgetSelected)?net.minecraft.world.item.CreativeModeTab.Type.INVENTORY:net.minecraft.world.item.CreativeModeTab.Type.CATEGORY;
            var raw=NativeWidgetOptions.section(settings());String key="presentation:"+type+":"+width+":"+height+":"+options().safeArea();
            if(!Objects.equals(key,creativeNativeSelection)||!Objects.equals(raw,creativeNativeMeasured)){creativeNativeSelection=key;creativeNativeMeasured=raw==null?null:raw.deepCopy();creativeNativeSolved=dev.hudinfo.inventory.creative.CreativeNativeLayout.presentation(settings(),width,height,(width-195)/2,options(),type);}return creativeNativeSolved;
        }var raw=NativeWidgetOptions.section(settings());var panels=layout();int left=(width-195)/2;
        if(!guide){if(creativeNativeRuntimePanels!=panels||!Objects.equals(raw,creativeNativeRuntimeMeasured)){creativeNativeRuntimePanels=panels;creativeNativeRuntimeMeasured=raw==null?null:raw.deepCopy();var a=dev.hudinfo.inventory.creative.CreativeNativeLayout.solve(settings(),width,height,left,options(),panels);var b=dev.hudinfo.inventory.creative.CreativeNativeLayout.solve(settings(),width,height,left,options(),panels,net.minecraft.world.item.CreativeModeTab.Type.INVENTORY);creativeNativeRuntime=a!=null&&!a.valid()?a:b!=null&&!b.valid()?b:a;}return creativeNativeRuntime;}
        if(creativeNativePanels!=panels||!Objects.equals(raw,creativeNativeMeasured)||!Objects.equals(widgetSelected,creativeNativeSelection)){creativeNativePanels=panels;creativeNativeMeasured=raw==null?null:raw.deepCopy();creativeNativeSelection=widgetSelected;var effective=settings().deepCopy();if(widgetSelected!=null)NativeWidgetOptions.edit(effective,widgetSelected).addProperty("enabled",true);var type=List.of("player","armor","offhand","trash").contains(widgetSelected==null?"":widgetSelected)?net.minecraft.world.item.CreativeModeTab.Type.INVENTORY:net.minecraft.world.item.CreativeModeTab.Type.CATEGORY;creativeNativeSolved=dev.hudinfo.inventory.creative.CreativeNativeLayout.solve(effective,width,height,left,options(),panels,type);}return creativeNativeSolved;
    }
    private net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen creativeActual(){
        var current=parent;for(int depth=0;depth<8&&current instanceof ConfigScreen config;depth++)current=config.parent;
        if(current instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen screen&&minecraft.player!=null&&minecraft.player.hasInfiniteMaterials()&&minecraft.player.containerMenu==screen.getMenu())return screen;
        return null;
    }

    private double creativeViewZoom=1;
    private boolean creativeCamera(){return creativeContext&&containerContext==null&&!embedded&&controls&&CreativeOptions.presentation(settings());}
    private double creativeCameraScale(){return creativeViewZoom*Math.max(.05,Math.min((width-12.)/width,(height-194.)/height));}
    private double creativeCameraX(){return (width-width*creativeCameraScale())/2;}
    private MouseButtonEvent creativeCameraEvent(MouseButtonEvent e){double s=creativeCameraScale();return new MouseButtonEvent((e.x()-creativeCameraX())/s,(e.y()-54)/s,new net.minecraft.client.input.MouseButtonInfo(e.button(),e.modifiers()));}
    private boolean creativeCameraClick(MouseButtonEvent e){
        if(e.button()!=InputConstants.MOUSE_BUTTON_LEFT||preview)return false;
        var plan=creativeNativeLayout(true);String hit=null;for(var p:plan.panes().entrySet())if(p.getValue().bounds().contains(e.x(),e.y()))hit=p.getKey();if(hit==null&&plan.bounds().contains(e.x(),e.y()))hit="surface";if(hit==null)return false;
        widgetSelected=hit;nativeSelected=null;rebuildWidgets();widgetDragging=hit;var r=creativeNativeLayout(true).group(hit);grabX=e.x()-r.x();grabY=e.y()-r.y();return true;
    }

    private List<net.minecraft.world.item.CreativeModeTab> creativeDemoTabs;
    private void drawCreativePresentation(GuiGraphicsExtractor g,int mx,int my){
        var plan=creativeNativeLayout(true);if(plan==null)return;
        var inherited=style(InventoryPart.GRID);var theme=ContainerPresentationOptions.style(settings(),inherited);theme.accent=CreativeOptions.visual(settings(),"resultColor",inherited).getAsString();
        var actual=creativeActual();var type=plan.type();int left=(width-195)/2,top=(height-136)/2;
        g.pose().pushMatrix();try{
            g.pose().translate(plan.bounds().x(),plan.bounds().y()).scale((float)plan.scale()).translate(-plan.source().x(),-plan.source().y());
            dev.hudinfo.inventory.creative.CreativePresentation.panel(g,font,theme,previewOpacity(),0,0,195,136);
            if(creativeDemoTabs==null)creativeDemoTabs=net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.stream().filter(net.minecraft.world.item.CreativeModeTab::shouldDisplay).limit(14).toList();
            var visibleTabs=!demoItems&&actual!=null?((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)actual).getTabsOnPage(((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)actual).getCurrentPage()):creativeDemoTabs;
            for(var tab:visibleTabs){boolean upper=tab.row()==net.minecraft.world.item.CreativeModeTab.Row.TOP;int x,y;if(!demoItems&&actual!=null){var box=((dev.hudinfo.inventory.creative.CreativeBridge)actual).hudinfo$tabBounds(tab);var origin=(dev.hudinfo.mixin.InventoryScreenAccess)actual;x=box.x();y=box.y();}else{x=tab.isAlignedRight()?195-27*(7-tab.column())+1:tab.column()*27;y=upper?-32:136;}boolean selected=!demoItems&&actual!=null?tab==((net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen)actual).getSelectedTab():tab==creativeDemoTabs.getFirst();dev.hudinfo.inventory.creative.CreativePresentation.tab(g,theme,previewOpacity(),x,y,26,32,selected,(int)CreativeOptions.presentationNumber(settings(),"tabPadding",1,0,4));g.item(tab.getIconItem(),x+5,y+(upper?13:5));}
            g.fill(81,5,163,16,ThemeStyle.argb(CreativeOptions.visual(settings(),"inputColor",inherited).getAsString(),1));g.fill(82,6,162,15,ThemeStyle.argb(theme.background,1));
            g.text(font,font.plainSubstrByWidth(Component.translatable("hudinfo.creative.search").getString(),78),83,6,0xFFD3DBE8,false);
        }finally{g.pose().popMatrix();}
        for(int i=type==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY?5:0;i<(type==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY?47:54);i++){
            int sx=dev.hudinfo.inventory.creative.CreativeNativeLayout.slotX(type,i),sy=dev.hudinfo.inventory.creative.CreativeNativeLayout.slotY(type,i);String role=dev.hudinfo.inventory.creative.CreativeNativeLayout.role(type,i);
            var box=plan.project(role,new Rect(left+sx-1,top+sy-1,18,18),left,top);
            g.pose().pushMatrix();try{g.pose().translate(box.x(),box.y()).scale(box.width()/18f);dev.hudinfo.inventory.creative.CreativePresentation.well(g,font,theme,0,0,18,18,type==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY&&i==46,CreativeOptions.visual(settings(),"slotColor",inherited).getAsString());
                var item=!demoItems&&actual!=null&&actual.getMenu().slots.size()>i?actual.getMenu().getSlot(i).getItem():demoItems?stack(i%9+9):net.minecraft.world.item.ItemStack.EMPTY;if(!item.isEmpty()){g.item(item,1,1);g.itemDecorations(font,item,1,1);}
            }finally{g.pose().popMatrix();}
        }
        var r=plan.bounds();if(!preview)outline(g,r,0xFFFFD166);
        g.text(font,Component.translatable(demoItems?"hudinfo.preset.sample":actual!=null?"hudinfo.studio.actual_state":"hudinfo.gui2.actual_unavailable"),r.x(),r.y()-12,demoItems?0xFFD3DBE8:0xFFFFD166,false);
    }
    private void drawCreativeNative(GuiGraphicsExtractor g){var plan=creativeNativeLayout(true);if(plan==null)return;var r=plan.bounds();g.fill(r.x(),r.y(),r.x()+r.width(),r.y()+r.height(),0xFF293545);g.text(font,Component.translatable("hudinfo.creative.native_group"),r.x()+3,r.y()+3,0xFFFFFFFF,false);int left=(width-195)/2,top=(height-136)/2;for(int i=plan.type()==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY?5:0;i<(plan.type()==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY?47:54);i++){String role=dev.hudinfo.inventory.creative.CreativeNativeLayout.role(plan.type(),i);var box=plan.project(role,new Rect(left+dev.hudinfo.inventory.creative.CreativeNativeLayout.slotX(plan.type(),i)-1,top+dev.hudinfo.inventory.creative.CreativeNativeLayout.slotY(plan.type(),i)-1,18,18),left,top);outline(g,box,0xFF94A4B5);}if(!preview){outline(g,r,"surface".equals(widgetSelected)?0xFFFFD166:0xFF7986A0);for(var e:plan.panes().entrySet())outline(g,e.getValue().bounds(),e.getKey().equals(widgetSelected)?0xFFFFD166:0xFF7986A0);var runtime=creativeNativeLayout(false);if(!plan.valid()||runtime!=null&&!runtime.valid())g.text(font,text("error."+(!plan.valid()?plan.error():runtime.error())),4,66,0xFFFF8A80,false);}}
    private List<String> nativeWidgetRoles=List.of();private List<NativeWidgetRegistry.Widget> nativeWidgetDefinitions=List.of();
    private String widgetSelected,widgetDragging;private NativeWidgetLayout widgetSolved;private JsonObject widgetMeasured;private String widgetMeasuredSelection;private boolean widgetMeasuredReady,widgetRuntimeReady;private NativeWidgetLayout widgetRuntimeSolved;private JsonObject widgetRuntimeMeasured;private InventoryStudioLayout widgetRuntimePanels;private InventoryStudioLayout widgetPanels;
    public InventoryLayoutEditor(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave,String containerId){
        this(app,parent,initial,onSave,containerId,false);
    }
    public InventoryLayoutEditor(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave,String containerId,boolean group){
        super("hudinfo.studio.editor",app,parent,initial,onSave);creativeContext=true;readOnlyPreview=false;containerContext=containerId;containerGroup=group;
        var descriptor=ContainerScreenAdapterRegistry.byId(containerId).orElseThrow();nativeWidgetRoles=new ArrayList<>(NativeWidgetRegistry.roles(descriptor));if(RecipeBookAdapter.supportedContext(containerId))nativeWidgetRoles.add(RecipeBookLayout.ROLE);nativeWidgetRoles=List.copyOf(nativeWidgetRoles);nativeWidgetDefinitions=NativeWidgetRegistry.widgets(descriptor);
        containerOriginal=containerValues();containerWorking=containerOriginal.deepCopy();
        settings().addProperty("inventoryMode","CUSTOM_GRID");settings().addProperty("interactiveSlots",true);studioContainer().add("inventoryStudio",options().write(null));
        rememberDraft(draftState());
    }
    void mount(int width, int height, boolean demo) {
        // Opening embedded Canvas must preserve the effective mode and sparse overrides.
        if (!embedded && containerContext != null) containerWorking = containerOriginal.deepCopy();
        embedded = true;
        demoItems = demo;
        if (!creativeContext && containerContext==null && draft.enabled)
            modelOptions=app.themes().menu(draft,dev.hudinfo.protection.InventoryProtection.ID);
        init(width, height);
    }

    void retainSelection(InventoryLayoutEditor previous) {
        selected = previous.selected;
        nativeSelected = previous.nativeSelected;
        widgetSelected = previous.widgetSelected;
        survivalSelected = previous.survivalSelected;
        if(previous.sampleActor!=null && previous.sampleActor.level()==net.minecraft.client.Minecraft.getInstance().level)
            sampleActor=previous.sampleActor;
        page = previous.page;
    }

    List<AbstractWidget> embeddedProperties() {
        embeddedControls = true;
        try { rebuildWidgets(); }
        finally { embeddedControls = false; }
        var result = children().stream().filter(AbstractWidget.class::isInstance)
            .map(AbstractWidget.class::cast).filter(widget -> widget.getY() >= height - 132 && widget.getY() < height - 40
                || page == 0 && Set.of("@inventory_mode", "hudinfo.studio.snap_grid", "hudinfo.studio.snap_panels").contains(embeddedPropertyKey(widget)))
            .filter(widget -> widget instanceof ValueSlider || widget instanceof Button button
                && button.getMessage().getContents() instanceof TranslatableContents label
                && !Set.of("hudinfo.profiles", "hudinfo.page", "hudinfo.studio.reset_all", "hudinfo.studio.reset_part").contains(label.getKey()))
            .toList();
        return result;
    }

    /** Canonical IDs for the same controls in the embedded and standalone editors. */
    static String embeddedPropertyKey(AbstractWidget widget) {
        if (widget instanceof ValueSlider slider) return slider.propertyKey();
        if (!(widget.getMessage().getContents() instanceof TranslatableContents text)) return "";
        String key = text.getKey();
        if (key.startsWith("hudinfo.anchor.")) return "@anchor";
        if (key.startsWith("hudinfo.inventory.value.") || key.startsWith("hudinfo.presentation.mode.")) return "@inventory_mode";
        if (key.equals("hudinfo.native_slots.horizontal") || key.equals("hudinfo.native_slots.vertical")) return "@native_orientation";
        return key;
    }

    void embeddedPage(int page) { this.page = page; }

    Component embeddedSelection() {
        if (trueSurvival()) return survivalGroupLabel(survivalSelected);
        if (widgetSelected != null) return Component.translatable("hudinfo.utility.component." + widgetSelected);
        if (nativeSelected != null) return Component.translatable(nativeSelected.translationKey());
        return Component.translatable(containerContext == null ? selected.translationKey() : ContainerScreenOptions.label(selected));
    }

    Rect embeddedFitBounds() {
        if (trueSurvival()) return survivalPreviewLayout().groups().get(SurvivalEditorPreview.Group.SURFACE);
        if(composedContainer()){Rect result=null;var plan=layout();for(var part:plan.ordered(options()))result=result==null?plan.get(part):RecipeBookLayout.union(result,plan.get(part));if(result!=null)return result;}
        if (containerContext != null) {
            var plan = widgetLayout();
            if (plan != null && plan.valid()) return plan.surface();
        } else if (creativeContext) {
            var plan = creativeNativeLayout(true);
            if (plan != null) return plan.bounds();
        }
        var nativeSurface = nativeBounds();
        var panels = layout();
        for (var part : panels.ordered(options())) {
            if (part != InventoryPart.PREVIEW && part != InventoryPart.PINNED)
                nativeSurface = RecipeBookLayout.union(nativeSurface, panels.get(part));
        }
        return nativeSurface;
    }

    Rect embeddedSelectionBounds() {
        Rect bounds = null;
        if (trueSurvival()) bounds = survivalPreviewLayout().groups().get(survivalSelected);
        else if (ContainerBrowserOptions.role(widgetSelected)) bounds = browserBounds(widgetSelected);
        else if (RecipeBookLayout.ROLE.equals(widgetSelected)) {
            var book = recipeLayout(true);
            if (book != null) bounds = book.bounds();
        } else if (widgetSelected != null) {
            if (containerContext != null) {
                var plan = widgetLayout();
                if (plan != null) bounds = plan.groups().get(widgetSelected);
            } else if (creativeContext) {
                var plan = creativeNativeLayout(true);
                if (plan != null) bounds = plan.group(widgetSelected);
            }
        } else if (nativeSelected != null) bounds = nativePartBounds(nativeSelected);
        else bounds = layout().get(selected);
        return bounds == null ? nativeBounds() : bounds;
    }

    boolean linkedSelection() {
        return trueSurvival() && survivalSelected != SurvivalEditorPreview.Group.SURFACE
            || nativeSelected != null && nativeOptions().linked(nativeSelected);
    }

    boolean embeddedNativeFallback() { return !validForSave(); }
    boolean embeddedDragging() { return survivalDrag != null || dragging != null || nativeDragging != null || widgetDragging != null; }

    HudConfig embeddedDraft() {
        var snapshot = ConfigStore.copy(draft);
        if (containerWorking != null && !containerWorking.equals(containerOriginal)) writeContainer(snapshot);
        return snapshot;
    }

    @Override protected net.minecraft.client.gui.components.Button createButton(int x,int y,int width,Component label,net.minecraft.client.gui.components.Button.OnPress press){return new StudioChrome(font,draft,app.themes()).button(x,y,Math.max(20,width),label,press);}
    private final Map<Integer,net.minecraft.world.item.ItemStack> samples=new HashMap<>();
    public InventoryLayoutEditor(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave){
        this(app,parent,initial,onSave,false);
    }
    public InventoryLayoutEditor(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave,boolean readOnlyPreview){
        this(app,parent,initial,onSave,readOnlyPreview,false);
    }
    public InventoryLayoutEditor(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave,boolean readOnlyPreview,boolean creativeContext){
        super("hudinfo.studio.editor",app,parent,initial,onSave);this.creativeContext=creativeContext;
        if(creativeContext)nativeWidgetRoles=dev.hudinfo.inventory.creative.CreativeNativeLayout.ROLES;else nativeWidgetRoles=List.of(RecipeBookLayout.ROLE);this.readOnlyPreview=readOnlyPreview;if(readOnlyPreview){controls=false;preview=true;return;}
        if(!creativeContext)draft.module("inventory_ui").enabled=true;settings().addProperty("inventoryMode","CUSTOM_GRID");if(!trueSurvival()){var j=options().write(InventoryStudioOptions.section(studioContainer()));j.addProperty("enabled",true);studioContainer().add("inventoryStudio",j);}
        rememberDraft(draftState());
    }
    private record SurvivalDrag(double mouseX, double mouseY, double scale, int originX, int originY) {}
    private SurvivalDrag survivalDrag;
    private boolean trueSurvival(){return !creativeContext&&containerContext==null&&ContainerPresentationOptions.read(settings()).enabled();}
    private record SurvivalCanvasGeometry(JsonElement presentation, int width, int height,
            SurvivalPresentationLayout layout) {}

    private SurvivalCanvasGeometry survivalCanvas;

    private int survivalWidth() { return embedded && parent instanceof StudioScreen s ? s.gameWidth() : width; }
    private int survivalHeight() { return embedded && parent instanceof StudioScreen s ? s.gameHeight() : height; }

    public SurvivalPresentationLayout survivalLayout() {
        // The Studio shell can have a different logical resolution from the player's inventory.
        int width = survivalWidth(), height = survivalHeight();
        var current = settings();
        var presentation = current.get(ContainerPresentationOptions.KEY);
        var cached = survivalCanvas;
        // The solver also validates the presentation capsule, including fields outside the surface.
        if (cached == null || width != cached.width() || height != cached.height()
                || !Objects.equals(presentation, cached.presentation())) {
            var layout = SurvivalPresentationLayout.solve(current, width, height);
            cached = new SurvivalCanvasGeometry(presentation == null ? null : presentation.deepCopy(),
                width, height, layout);
            survivalCanvas = cached;
        }
        return cached.layout();
    }
    private JsonObject survivalSurface(){return NativeWidgetOptions.edit(ContainerPresentationOptions.edit(settings()),"surface");}
    private SurvivalEditorPreview.Group survivalSelected = SurvivalEditorPreview.Group.SURFACE;
    private record SurvivalPreviewCache(SurvivalPresentationLayout layout, int viewportBottom,
            SurvivalEditorPreview view) {}
    private record SurvivalFooter(String notice, String validation, long resources, int width,
            List<FormattedCharSequence> lines, int validationLines) {
        int shift() { return Math.max(0, lines.size() - 1) * FOOTER_LINE_STEP; }
    }
    private SurvivalPreviewCache survivalPreviewCache;
    private SurvivalFooter survivalFooter;
    private final List<AbstractWidget> survivalLowerControls = new ArrayList<>(5);
    private int survivalFooterShift;

    private SurvivalFooter updateSurvivalFooter(SurvivalPresentationLayout plan) {
        String notice = footerNoticeKey();
        String validation = !plan.valid() && errorKey == null ? plan.error() : null;
        long resources = app.themes().resourceRevision();
        var footer = survivalFooter;
        if (footer == null || footer.resources() != resources || footer.width() != width
                || !Objects.equals(footer.notice(), notice) || !Objects.equals(footer.validation(), validation)) {
            int wrapWidth = Math.max(1, width - 12);
            var lines = new ArrayList<FormattedCharSequence>();
            if (validation != null) lines.addAll(font.split(text("error." + validation), wrapWidth));
            int validationLines = lines.size();
            if (notice != null) lines.addAll(font.split(Component.translatable(notice), wrapWidth));
            footer = new SurvivalFooter(notice, validation, resources, width, List.copyOf(lines), validationLines);
            survivalFooter = footer;
        }
        int shift = footer.shift();
        if (shift != survivalFooterShift) {
            for (var control : survivalLowerControls) {
                control.setY(control.getY() + survivalFooterShift - shift);
            }
            survivalFooterShift = shift;
        }
        return footer;
    }

    public SurvivalEditorPreview survivalPreviewLayout() {
        var plan = survivalLayout();
        int top = embedded ? 2 : 32;
        int bottom = embedded ? height - 2 : height - (controls ? 117 : 44) - updateSurvivalFooter(plan).shift();
        var cached = survivalPreviewCache;
        if (cached == null || cached.layout() != plan || cached.viewportBottom() != bottom) {
            var area = new Rect(6, top, Math.max(1, width - 12), Math.max(1, bottom - top));
            cached = new SurvivalPreviewCache(plan, bottom, SurvivalEditorPreview.fit(plan, survivalWidth(), survivalHeight(), area));
            survivalPreviewCache = cached;
        }
        return cached.view();
    }

    public SurvivalEditorPreview.Group survivalSelection() { return survivalSelected; }

    void selectSurvivalGroup(SurvivalEditorPreview.Group group) {
        survivalSelected = group;
    }

    InventoryLayoutEditor openProperty(String selector,int targetPage) {
        page=targetPage;controls=true;preview=false;
        widgetSelected=null;nativeSelected=null;
        if(selector.equals("surface"))survivalSelected=SurvivalEditorPreview.Group.SURFACE;
        else if(selector.startsWith("panel:"))selected=InventoryPart.valueOf(selector.substring(6));
        else if(selector.startsWith("native:"))nativeSelected=NativeSlotOptions.Part.valueOf(selector.substring(7));
        else if(selector.startsWith("widget:")) {
            String role=selector.substring(7);if(!widgetRoles().contains(role))throw new IllegalArgumentException(role);widgetSelected=role;
        }else throw new IllegalArgumentException(selector);
        return this;
    }
    private void syncSurvivalSelection() {
        if (trueSurvival() && parent instanceof StudioScreen studio) studio.selectSurvivalGroup(survivalSelected);
    }

    @Override public void onClose() {
        syncSurvivalSelection();
        super.onClose();
    }

    private AbstractWidget survivalFocus;
    private int survivalFocusIndex = -1;

    @Override public void setFocused(GuiEventListener listener) {
        super.setFocused(listener);
        if (listener instanceof AbstractWidget widget && trueSurvival()) {
            survivalFocus = widget;
            survivalFocusIndex = children().indexOf(widget);
        }
    }

    @Override protected void setInitialFocus() {
        var previous = survivalFocus;
        int index = survivalFocusIndex;
        super.setInitialFocus();
        if (previous != null && trueSurvival()) restoreSurvivalFocus(previous, index);
    }

    private void restoreSurvivalFocus(AbstractWidget previous, int index) {
        if (index >= 0 && index < children().size() && children().get(index) instanceof AbstractWidget widget
            && matchesSurvivalControl(previous, widget)) {
            setInitialFocus(widget);
            return;
        }
        for (var child : children()) {
            if (child instanceof AbstractWidget widget && matchesSurvivalControl(previous, widget)) {
                setInitialFocus(widget);
                return;
            }
        }
    }

    private static boolean matchesSurvivalControl(AbstractWidget previous, AbstractWidget widget) {
        if (!widget.isActive() || !widget.visible || previous.getClass() != widget.getClass()) return false;
        var oldLabel = previous.getMessage();
        var newLabel = widget.getMessage();
        return oldLabel.equals(newLabel) || oldLabel.getContents() instanceof TranslatableContents oldText
            && newLabel.getContents() instanceof TranslatableContents newText
            && oldText.getKey().equals(newText.getKey());
    }

    private void survivalControls() {
        if (readOnlyPreview) {
            button(width / 2 - 60, height - 24, 120, Component.translatable("gui.back"), this::onClose);
            return;
        }
        int w = Math.min(290, width - 20), x = (width - w) / 2, half = (w - 6) / 2;
        int toggleWidth = Math.min(112, width / 2 - 8);
        var group = button(4, 4, width - toggleWidth - 12,
            text("selected_group", survivalGroupLabel(survivalSelected)), () -> {
                var groups = SurvivalEditorPreview.Group.values();
                survivalSelected = groups[(survivalSelected.ordinal() + 1) % groups.length];
                rebuildWidgets();
            });
        tooltip(group, "hudinfo.studio.survival_group_help");
        button(width - toggleWidth - 4, 4, toggleWidth,
            text("toggle_controls", text(controls ? "hide_controls" : "show_controls")), () -> {
                controls = !controls;
                rebuildWidgets();
            });
        if (controls) {
            var p = NativeWidgetOptions.read(ContainerBrowserOptions.object(settings(), ContainerPresentationOptions.KEY), "surface");
            int y = height - 112;
            survivalLowerControls.add(addRenderableWidget(valueSlider(x, y, w, "hudinfo.studio.composition_scale",
                .5, 2, .05, survivalLayout().scale(), v -> survivalSurface().addProperty("scale", v))));
            survivalLowerControls.add(addRenderableWidget(valueSlider(x, y + 23, half, "hudinfo.studio.x",
                -1, 1, .005, p.x(), v -> survivalSurface().addProperty("x", v))));
            survivalLowerControls.add(addRenderableWidget(valueSlider(x + half + 6, y + 23, half, "hudinfo.studio.y",
                -1, 1, .005, p.y(), v -> survivalSurface().addProperty("y", v))));
            survivalLowerControls.add(button(x, y + 46, half, text("reset_part"), () -> {
                NativeWidgetOptions.reset(ContainerPresentationOptions.edit(settings()), "surface");
                rebuildWidgets();
            }));
            survivalLowerControls.add(button(x + half + 6, y + 46, half, text("reset_all"), this::resetSurvivalToVanilla));
        }
        footer();
        updateSurvivalFooter(survivalLayout());
    }

    private void resetSurvivalToVanilla() {
        ContainerPresentationOptions.edit(settings()).entrySet().clear();
        settings().addProperty("inventoryMode", "VANILLA");
        survivalFocus = null;
        survivalFocusIndex = -1;
        rebuildWidgets();
        setFocused(null);
        focusCurrentControl();
    }

    private void focusCurrentControl() {
        if (getFocused() instanceof AbstractWidget focused && children().contains(focused)
                && focused.visible && focused.isActive()) return;
        setFocused(null);
        for (var child : children()) {
            if (child instanceof AbstractWidget widget && widget.visible && widget.isActive()) {
                setInitialFocus(widget);
                return;
            }
        }
    }

    private Component survivalGroupLabel(SurvivalEditorPreview.Group group) {
        return text("group." + group.name().toLowerCase(Locale.ROOT));
    }

    private void drawModel(GuiGraphicsExtractor g,Rect area,double scale,int mx,int my) {
        if(minecraft.player==null || minecraft.level==null || area==null)return;
        boolean sample=embedded ? demoItems : readOnlyPreview;
        if(sample && (sampleActor==null || sampleActor.level()!=minecraft.level)) {
            sampleActor=new net.minecraft.client.player.RemotePlayer(minecraft.level,minecraft.player.getGameProfile());
            sampleActor.setId(-4142);
            sampleActor.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,stack(5).copy());
            sampleActor.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,stack(6).copy());
            sampleActor.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS,stack(7).copy());
            sampleActor.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET,stack(8).copy());
        }
        var context=dev.hudinfo.protection.ArmorVisibility.CANVAS;
        var prior=context.get();
        if(modelOptions!=null)context.set(modelOptions);
        try {
            NativeSlotAdapter.previewModel(g,area,scale,mx,my,sample?sampleActor:minecraft.player);
        } finally {
            if(prior==null)context.remove();else context.set(prior);
        }
    }

    private void survivalPreview(GuiGraphicsExtractor g, int mx, int my, float delta) {
        var plan = survivalLayout();
        var view = survivalPreviewLayout();
        var area = view.viewport();
        var r = view.canvas();
        g.fill(0, 0, width, height, 0xC0101721);
        g.enableScissor(area.x(), area.y(), area.x() + area.width(), area.y() + area.height());
        try {
            g.pose().pushMatrix();
            try {
                g.pose().translate(r.x(), r.y());
                new HudPainter(g, font, style(InventoryPart.GRID), previewOpacity()).panel(r.width(), r.height());
            } finally {
                g.pose().popMatrix();
            }
            for (var entry : view.slots().entrySet()) {
                var box = entry.getValue();
                outline(g, box, 0xFF94A4B5);
                var item = stack(entry.getKey());
                if (!item.isEmpty() && box.width() > 0) {
                    float scale = box.width() / 18f;
                    g.pose().pushMatrix();
                    try {
                        g.pose().translate(box.x() + scale, box.y() + scale).scale(scale);
                        new HudPainter(g, font, style(InventoryPart.GRID), previewOpacity())
                            .presentedItem(item, 0, 0, false, false);
                        g.itemDecorations(font, item, 0, 0);
                    } finally {
                        g.pose().popMatrix();
                    }
                }
            }
            var groups = view.groups();
            if (minecraft.player != null) {
                drawModel(g, groups.get(SurvivalEditorPreview.Group.MODEL),
                    plan.scale() * view.scale(), mx, my);
            }
            var recipe = groups.get(SurvivalEditorPreview.Group.RECIPE_BUTTON);
            g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace("recipe_book/button"),
                recipe.x(), recipe.y(), recipe.width(), recipe.height());
            outline(g, r, plan.valid() ? 0xFF7986A0 : 0xFFFF8A80);
            outline(g, groups.get(survivalSelected), 0xFFFFD166);
        } finally {
            g.disableScissor();
        }
        if (embedded) return;
        super.extractRenderState(g, mx, my, delta);
        var footer = survivalFooter;
        int firstLine = height - 39 - footer.shift();
        for (int i = 0; i < footer.lines().size(); i++) {
            int color = i < footer.validationLines() ? 0xFFFF8A80 : 0xFFFFA070;
            g.centeredText(font, footer.lines().get(i), width / 2, firstLine + i * FOOTER_LINE_STEP, color);
        }
        var hovered = view.hit(mx, my);
        if (hovered != null && survivalDrag == null)
            g.setTooltipForNextFrame(font, survivalGroupLabel(hovered), mx, my);
    }

    private JsonObject compiledContainerValues;
    private InventoryStudioOptions compiledContainerStudio;
    private InventoryOptions compiledContainerOptions;
    private boolean compiledContainerPresentation,compiledContainerValid,readingContainerFrame;
    private void compileContainer(){
        if(readingContainerFrame&&compiledContainerValues!=null)return;
        var raw=settings();if(raw==null)raw=new JsonObject();
        if(compiledContainerValues!=null&&compiledContainerValues.equals(raw))return;
        compiledContainerValues=raw.deepCopy();
        compiledContainerOptions=ContainerScreenOptions.read(raw,containerContext);
        compiledContainerValid=CreativeOptions.valid(raw);
        compiledContainerStudio=ContainerScreenOptions.studio(raw,containerContext);
        compiledContainerPresentation=ContainerScreenOptions.presentationActive(raw,containerContext);
    }
    private InventoryStudioOptions compiledStudio(){compileContainer();return compiledContainerStudio;}
    private boolean compiledValid(){compileContainer();return compiledContainerValid;}
    private InventoryOptions compiledOptions(){compileContainer();return compiledContainerOptions;}

    private JsonObject settings(){return containerContext!=null?containerWorking:creativeContext?CreativeOptions.edit(draft.module("inventory_ui").settings):draft.module("inventory_ui").settings;}
    private JsonObject containerValues(){return containerGroup?ContainerScreenOptions.group(draft.module("inventory_ui").settings,containerContext):ContainerScreenOptions.effective(draft.module("inventory_ui").settings,containerContext);}
    private JsonObject localContainer(){return containerGroup?ContainerScreenOptions.editGroup(draft.module("inventory_ui").settings,containerContext):ContainerScreenOptions.edit(draft.module("inventory_ui").settings,containerContext);}
    private void syncContainer() {
        if (containerContext == null || containerWorking.equals(containerOriginal)) return;
        writeContainer(draft);
        containerOriginal = containerWorking.deepCopy();
    }

    private void writeContainer(HudConfig target) {
        var settings = target.module("inventory_ui").settings;
        ContainerScreenOptions.saveCanvasEdits(settings,containerContext,containerGroup,containerOriginal,containerWorking,width,height);
    }
    private InventoryStudioOptions recommendedBase,recommendedValue;private int recommendedWidth=-1,recommendedHeight=-1;private boolean recommendedSaved;
    private InventoryStudioOptions recommendedContainer(){var base=compiledStudio();if(!ContainerScreenOptions.presentationActive(settings(),containerContext))return base;var p=settings().get("presentation");boolean saved=p instanceof JsonObject section&&section.get("inventoryStudio") instanceof JsonObject local&&!local.isEmpty();if(base!=recommendedBase||width!=recommendedWidth||height!=recommendedHeight||saved!=recommendedSaved){recommendedBase=base;recommendedWidth=width;recommendedHeight=height;recommendedSaved=saved;recommendedValue=dev.hudinfo.inventory.container.ContainerLayout.recommended(base,width,height,settings(),containerContext);}return recommendedValue;}
    public InventoryStudioOptions options(){return containerContext!=null?recommendedContainer():creativeContext?CreativeOptions.studio(settings()):InventoryStudioOptions.read(InventoryStudioOptions.section(studioContainer()));}
    public InventoryPart selected(){return selected;}
    public void select(InventoryPart p){widgetMeasuredReady=false;widgetRuntimeReady=false;widgetSelected=null;nativeSelected=null;selected=p;rebuildWidgets();}
    public void selectNative(NativeSlotOptions.Part p){if(!creativeContext){nativeSelected=p;rebuildWidgets();}}
    public NativeSlotOptions nativeOptions(){return NativeSlotOptions.read(NativeSlotOptions.section(settings()));}
    public NativeSlotLayout nativeLayout(){var n=nativeOptions();var panels=layout();if(nativeSolved==null||!n.equals(nativeMeasured)||panels!=nativePanelsMeasured){nativeMeasured=n;nativePanelsMeasured=panels;var blocked=new ArrayList<>(nativeReserved());if(InventoryOptions.read(settings()).mode()==InventoryOptions.Mode.CUSTOM_GRID)for(var p:panels.ordered(options()))blocked.add(panels.get(p));else{var r=dev.hudinfo.inventory.InventoryLayout.fit(width,height,nativeBounds().x(),176,true,false,draft.module("inventory_ui").layout.scale);if(r.visible())blocked.add(new Rect(r.x(),r.y(),r.width(),r.height()));}nativeSolved=NativeSlotLayout.solve(n,width,height,nativeBounds(),blocked,options().safeArea());}return nativeSolved;}
    public Rect nativePartBounds(NativeSlotOptions.Part p){var r=nativeLayout().groups().get(p);if(r!=null)return r;var n=nativeBounds();return switch(p){case ARMOR->new Rect(n.x()+7,n.y()+7,18,72);case OFFHAND->new Rect(n.x()+76,n.y()+61,18,18);case CRAFTING->new Rect(n.x()+97,n.y()+17,36,36);case RESULT->new Rect(n.x()+153,n.y()+27,18,18);case MODEL->new Rect(n.x()+26,n.y()+8,49,70);case RECIPE_BUTTON->new Rect(n.x()+104,n.y()+61,20,18);};}
    private void setNative(String key,Object value){var j=nativeOptions().write(NativeSlotOptions.section(settings()));var p=j.getAsJsonObject(nativeSelected.key());if(value instanceof Boolean b)p.addProperty(key,b);else if(value instanceof Number n)p.addProperty(key,n);else p.addProperty(key,value.toString());settings().add("nativeSlots",j);nativeSolved=null;}
    private void updateNative(NativeSlotOptions o){settings().add("nativeSlots",o.write(NativeSlotOptions.section(settings())));nativeSolved=null;}
    private void cycleSelection(){widgetMeasuredReady=false;widgetRuntimeReady=false;if(!widgetRoles().isEmpty()&&(widgetSelected!=null||(containerContext!=null||creativeContext)&&selected==InventoryPart.ITEM_INFO)){var roles=widgetRoles();int index=widgetSelected==null?-1:roles.indexOf(widgetSelected);widgetSelected=index+1<roles.size()?roles.get(index+1):null;if(widgetSelected==null)selected=InventoryPart.GRID;rebuildWidgets();return;}if(creativeContext){selected=InventoryPart.values()[(selected.ordinal()+1)%InventoryPart.values().length];if(containerContext==null&&selected==InventoryPart.PINNED)selected=InventoryPart.ITEM_INFO;rebuildWidgets();return;}if(nativeSelected!=null){int i=nativeSelected.ordinal()+1;nativeSelected=i<NativeSlotOptions.Part.values().length?NativeSlotOptions.Part.values()[i]:null;if(nativeSelected==null){widgetSelected=RecipeBookLayout.ROLE;selected=InventoryPart.GRID;}}else if(selected.ordinal()==InventoryPart.values().length-1)nativeSelected=NativeSlotOptions.Part.ARMOR;else selected=InventoryPart.values()[selected.ordinal()+1];rebuildWidgets();}
    public Rect nativeBounds(){if(containerContext!=null){int h=dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry.byId(containerContext).orElseThrow().imageHeight();return new Rect((width-176)/2,(height-h)/2,176,h);}return creativeContext?dev.hudinfo.inventory.creative.CreativeScreenAdapter.reserved((width-195)/2,(height-136)/2,195,136):new Rect((width-176)/2,(height-166)/2,176,166);}
    private java.util.List<Rect> nativeReserved(){if(creativeContext)return List.of();var n=nativeBounds();return width-n.x()-n.width()>=32?List.of(new Rect(n.x()+n.width(),n.y(),width-n.x()-n.width(),height-n.y())):List.of();}
    public InventoryStudioLayout layout(){var o=options();if(solved==null||!o.equals(measured)||width!=measuredWidth||height!=measuredHeight){measured=o;measuredWidth=width;measuredHeight=height;solved=containerContext!=null?(ContainerScreenOptions.presentationActive(settings(),containerContext)?dev.hudinfo.inventory.container.ContainerLayout.presentation(o,width,height,compiledOptions(),settings(),containerContext):dev.hudinfo.inventory.container.ContainerLayout.solve(o,width,height,nativeBounds(),compiledOptions())):creativeContext&&CreativeOptions.presentation(settings())?new InventoryStudioLayout(Map.of(),true,""):creativeContext?dev.hudinfo.inventory.creative.CreativeLayout.solve(o,width,height,nativeBounds(),CreativeOptions.read(settings())):InventoryStudioLayout.solve(o,width,height,nativeBounds(),nativeReserved(),InventoryOptions.read(settings()));}return solved;}
    private JsonObject studioContainer(){return containerContext!=null?ContainerScreenOptions.studioContainer(settings(),containerContext):settings();}
    private JsonObject studioData(){var j=options().write(InventoryStudioOptions.section(studioContainer()));j.addProperty("enabled",true);studioContainer().add("inventoryStudio",j);return j;}
    private JsonObject panel(){return studioData().getAsJsonObject("panels").getAsJsonObject(selected.key());}
    private void setPanel(String key,Object value){if(value instanceof Number n)panel().addProperty(key,n);else if(value instanceof Boolean b)panel().addProperty(key,b);else panel().addProperty(key,value.toString());solved=null;}
    private void setOption(String key,Object value){var j=studioData();if(value instanceof Boolean b)j.addProperty(key,b);else j.addProperty(key,(Number)value);solved=null;}
    private void update(InventoryStudioOptions o){studioContainer().add("inventoryStudio",o.write(InventoryStudioOptions.section(studioContainer())));solved=null;}
    private Component toggle(boolean value){return Component.translatable(value?"options.on":"options.off");}
    private Component text(String key,Object... values){return Component.translatable("hudinfo.studio."+key,values);}
    public void resetSelected(){if(ContainerBrowserOptions.role(widgetSelected)){var previews=ContainerPreviewOptions.section(settings());var layouts=ContainerBrowserOptions.object(previews,"browserLayout");if(layouts!=null)layouts.remove(widgetSelected);var themes=ContainerBrowserOptions.object(settings(),"panelThemes");if(themes!=null)themes.remove(widgetSelected);rebuildWidgets();return;}
        if(widgetSelected!=null&&containerContext==null){NativeWidgetOptions.reset(settings(),widgetSelected);widgetMeasuredReady=false;widgetRuntimeReady=false;rebuildWidgets();return;}
        if(widgetSelected!=null){syncContainer();NativeWidgetOptions.reset(localContainer(),widgetSelected);containerOriginal=containerValues();containerWorking=containerOriginal.deepCopy();widgetSolved=null;widgetMeasuredReady=false;widgetRuntimeReady=false;rebuildWidgets();return;}
        if(nativeSelected!=null){updateNative(nativeOptions().changed(nativeSelected,NativeSlotOptions.defaults(nativeSelected)));rebuildWidgets();return;}
        if(containerContext!=null){syncContainer();var local=localContainer();var geometry=ContainerScreenOptions.presentationActive(settings(),containerContext)?ContainerPresentationOptions.edit(local):local;if(geometry.has("inventoryStudio")&&geometry.getAsJsonObject("inventoryStudio").has("panels"))geometry.getAsJsonObject("inventoryStudio").getAsJsonObject("panels").remove(selected.key());if(local.has("panelThemes"))local.getAsJsonObject("panelThemes").remove(selected.key());containerOriginal=containerValues();containerWorking=containerOriginal.deepCopy();solved=null;}
        else{update(options().changed(selected,InventoryStudioOptions.defaults(selected)));if(settings().has("panelThemes")&&settings().get("panelThemes").isJsonObject())settings().getAsJsonObject("panelThemes").remove(selected.key());}
        rebuildWidgets();
    }
    public void resetInventory(){if(containerContext!=null){if(containerGroup)localContainer().entrySet().clear();else ContainerScreenOptions.resetLocal(draft.module("inventory_ui").settings,containerContext);containerOriginal=containerValues();containerWorking=containerOriginal.deepCopy();settings().addProperty("inventoryMode","VANILLA");solved=null;rebuildWidgets();return;}settings().remove("nativeSlots");settings().remove("nativeWidgets");var previews=ContainerPreviewOptions.section(settings());if(previews!=null)previews.remove("browserLayout");nativeSolved=null;settings().add("inventoryStudio",InventoryStudioOptions.read(null).write(null));settings().remove("panelThemes");settings().add("grid",InventoryGridOptions.read(null).write(null));settings().addProperty("inventoryMode","VANILLA");solved=null;rebuildWidgets();}
    private void mode(){var current=InventoryOptions.read(settings()).mode();settings().addProperty("inventoryMode",InventoryOptions.Mode.values()[(current.ordinal()+1)%InventoryOptions.Mode.values().length].name());if(InventoryOptions.read(settings()).mode()==InventoryOptions.Mode.CUSTOM_GRID)setOption("enabled",true);nativeSolved=null;rebuildWidgets();}
    @Override protected void init(){
        dragging=null;nativeDragging=null;widgetDragging=null;saveButton=null;
        survivalLowerControls.clear();
        survivalFooterShift = 0;
        if (embedded && !embeddedControls) {
            survivalDrag = null;
            return;
        }
        if(trueSurvival()){survivalDrag=null;survivalControls();return;}
        if(readOnlyPreview){button(width/2-60,height-24,120,Component.translatable("gui.back"),this::onClose);return;}
        button(width-27,4,23,Component.translatable(controls?"hudinfo.collapse":"hudinfo.expand"),()->{controls=!controls;rebuildWidgets();});if(!controls)return;
        int selectWidth=Math.min(170,Math.max(84,width/3-4));
        button(4,4,selectWidth,Component.translatable(widgetSelected!=null?"hudinfo.utility.component."+widgetSelected:containerContext!=null?ContainerScreenOptions.label(selected):creativeContext&&selected==InventoryPart.COUNTER?"hudinfo.creative.tabs":nativeSelected==null?selected.translationKey():nativeSelected.translationKey()),this::cycleSelection);
        button(selectWidth+8,4,Math.max(65,width-selectWidth-123),Component.translatable("hudinfo.inventory.value."+InventoryOptions.read(settings()).mode().name().toLowerCase(Locale.ROOT)),this::mode);
        button(width-107,4,76,text(preview?"bounds":"preview"),()->{preview=!preview;rebuildWidgets();});
        button(4,28,100,text("snap_grid",toggle(options().snapGrid())),()->{setOption("snapGrid",!options().snapGrid());rebuildWidgets();});
        button(108,28,Math.min(190,width-112),text("snap_panels",toggle(options().snapComponents())),()->{setOption("snapComponents",!options().snapComponents());rebuildWidgets();});
        int x=width/2-145,y=height-128;var p=options().panel(selected);
        button(x,y,70,Component.translatable("hudinfo.page",page+1,4),()->{page=(page+1)%4;rebuildWidgets();});
        button(x+74,y,70,text("reset_part"),this::resetSelected);button(x+148,y,70,text("reset_all"),this::resetInventory);
        button(x+222,y,68,Component.translatable("hudinfo.profiles"),()->{if(validForSave()){if(hasDraftChanges())syncContainer();minecraft.gui.setScreen(new ProfilesScreen(app,this,draft,next->{draft=ConfigStore.copy(next);if(containerContext!=null){containerOriginal=containerValues();containerWorking=containerOriginal.deepCopy();}solved=null;}));}});
        if(widgetSelected!=null)widgetControls(x,y);else if(nativeSelected!=null)nativeControls(x,y);
        else {
        if(page==0){slider(x,y+24,"scale",.5,2,.05,p.scale());slider(x+148,y+24,"padding",0,16,1,p.padding());slider(x,y+48,"width",selected.minWidth,600,1,p.width());slider(x+148,y+48,"height",selected.minHeight,600,1,p.height());}
        if(page==1){button(x,y+24,142,Component.translatable(p.anchor().translationKey()),()->{setPanel("anchor",p.anchor().next().name());rebuildWidgets();});button(x+148,y+24,142,text("relative",p.relative()==null?text("screen"):Component.translatable(containerContext!=null?ContainerScreenOptions.label(p.relative()):p.relative().translationKey())),()->{var all=InventoryPart.values();int index=p.relative()==null?-1:p.relative().ordinal();InventoryPart next=index+1==all.length?null:all[index+1];if(next==selected)next=index+2>=all.length?null:all[index+2];setPanel("relative",next==null?"SCREEN":next.name());rebuildWidgets();});addRenderableWidget(valueSlider(x,y+48,142,"hudinfo.studio.step",1,32,1,options().step(),v->setOption("step",v)));addRenderableWidget(valueSlider(x+148,y+48,142,"hudinfo.studio.safe",0,32,1,options().safeArea(),v->setOption("safeArea",v)));}
        if(page==2){button(x,y+24,142,text("visible",toggle(p.visible())),()->{setPanel("visible",!p.visible());rebuildWidgets();}).active=selected!=InventoryPart.GRID;button(x+148,y+24,142,text("theme",themeLabel()),()->{var j=settings().has("panelThemes")&&settings().get("panelThemes").isJsonObject()?settings().getAsJsonObject("panelThemes"):new JsonObject();ThemeId current=null;try{current=ThemeId.valueOf(j.get(selected.key()).getAsString());}catch(RuntimeException ignored){}if(current==ThemeId.CUSTOM)j.remove(selected.key());else j.addProperty(selected.key(),current==null?"VANILLA":current.next().name());settings().add("panelThemes",j);rebuildWidgets();});slider(x,y+48,"z",0,100,1,p.z());button(x+148,y+48,142,text("native_fixed"),()->{}).active=false;}
        if(page==3){slider(x,y+24,"x",-2,2,.005,p.x());slider(x+148,y+24,"y",-2,2,.005,p.y());button(x,y+48,290,text("drag_help"),()->{}).active=false;}
        }
        footer();saveButton=children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.getMessage().getString().equals(Component.translatable("hudinfo.save").getString())).findFirst().orElse(null);
    }
    private Component themeLabel(){try{return Component.translatable(ThemeId.valueOf(settings().getAsJsonObject("panelThemes").get(selected.key()).getAsString()).translationKey());}catch(RuntimeException ex){return Component.translatable("hudinfo.inventory.inherit");}}
    private void slider(int x,int y,String key,double min,double max,double step,double value){addRenderableWidget(valueSlider(x,y,142,"hudinfo.studio."+key,min,max,step,value,v->setPanel(key,v)));}
    private void nativeControls(int x,int y){var n=nativeOptions();var p=n.part(nativeSelected);boolean linked=n.linked(nativeSelected);
        if(page==0){var enabled=button(x,y+24,142,Component.translatable("hudinfo.native_slots.enabled",toggle(n.effective(nativeSelected))),()->{setNative("enabled",!p.enabled());rebuildWidgets();});enabled.active=!linked;var scale=nativeSlider(x+148,y+24,"scale",.5,2,.05,n.scale(nativeSelected));scale.active=!linked;
            if(linked){var hint=net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.native_slots.link_help"));enabled.setTooltip(hint);scale.setTooltip(hint);}
            if(nativeSelected==NativeSlotOptions.Part.ARMOR||nativeSelected==NativeSlotOptions.Part.CRAFTING){button(x,y+48,142,Component.translatable(nativeSelected==NativeSlotOptions.Part.CRAFTING?"hudinfo.native_slots.grid_2x2":p.horizontal()?"hudinfo.native_slots.horizontal":"hudinfo.native_slots.vertical"),()->{setNative("horizontal",!p.horizontal());rebuildWidgets();}).active=nativeSelected==NativeSlotOptions.Part.ARMOR;addRenderableWidget(valueSlider(x+148,y+48,142,"hudinfo.native_slots.gap",0,16,1,p.gap(),v->setNative("gap",v)));}
            else if(nativeSelected==NativeSlotOptions.Part.OFFHAND)hideEmpty(x,y+48,p);
            else if(nativeSelected==NativeSlotOptions.Part.MODEL)button(x,y+48,290,text("visible",toggle(p.visible())),()->{setNative("visible",!p.visible());rebuildWidgets();});
            else button(x,y+48,290,Component.translatable("hudinfo.native_slots.native_rules"),()->{}).active=false;
        }
        if(page==1){button(x,y+24,142,Component.translatable(p.anchor().translationKey()),()->{setNative("anchor",p.anchor().next().name());rebuildWidgets();}).active=!linked;
            if(nativeSelected.linkable())button(x+148,y+24,142,Component.translatable("hudinfo.native_slots.follow",toggle(p.followCrafting())),()->linkNative(!p.followCrafting()));else button(x+148,y+24,142,text("screen"),()->{}).active=false;
            addRenderableWidget(valueSlider(x,y+48,142,"hudinfo.studio.step",1,32,1,options().step(),v->setOption("step",v)));addRenderableWidget(valueSlider(x+148,y+48,142,"hudinfo.studio.safe",0,32,1,options().safeArea(),v->setOption("safeArea",v)));}
        if(page==2){if(nativeSelected==NativeSlotOptions.Part.MODEL){nativeSlider(x,y+24,"width",24,200,1,p.width());nativeSlider(x+148,y+24,"height",32,240,1,p.height());}else if(nativeSelected==NativeSlotOptions.Part.OFFHAND)hideEmpty(x,y+24,p);else button(x,y+24,290,Component.translatable("hudinfo.native_slots.native_rules"),()->{}).active=false;button(x,y+48,290,Component.translatable("hudinfo.native_slots.resources"),()->{}).active=false;}
        if(page==3){nativeSlider(x,y+24,"x",-2,2,.005,p.x());nativeSlider(x+148,y+24,"y",-2,2,.005,p.y());button(x,y+48,290,Component.translatable(linked?"hudinfo.native_slots.relative_help":"hudinfo.native_slots.drag_help"),()->{}).active=false;}
    }
    public void linkNative(boolean value){if(nativeSelected==null||!nativeSelected.linkable())return;var n=nativeOptions();var p=n.part(nativeSelected);var r=nativePartBounds(nativeSelected);NativeSlotOptions.Component next;
        if(value)next=new NativeSlotOptions.Component(false,p.anchor(),0,0,p.scale(),p.horizontal(),p.gap(),p.hideEmpty(),true,p.width(),p.height(),p.visible());
        else{var area=InventoryStudioLayout.safe(width,height,options().safeArea());next=p.linked(false).scaled(n.scale(nativeSelected)).moved((r.x()-area.x()-(area.width()-r.width())*p.anchor().x)/Math.max(1,area.width()),(r.y()-area.y()-(area.height()-r.height())*p.anchor().y)/Math.max(1,area.height()));}
        updateNative(n.changed(nativeSelected,next));rebuildWidgets();
    }
    private boolean composedContainer(){if(containerContext==null)return false;compileContainer();return compiledContainerPresentation;}
    private List<String> widgetRoles(){var all=new ArrayList<>(composedContainer()?List.<String>of():nativeWidgetRoles);all.add(ContainerBrowserOptions.HOVER);all.add(ContainerBrowserOptions.PINNED);return List.copyOf(all);}
    private JsonObject browserValuesRoot,browserValuesLocal,browserThemeRoot,browserThemeLocal,browserEffective;
    private JsonObject browserValues(){
        if(!creativeContext&&containerContext==null)return settings();var root=draft.module("inventory_ui").settings;var rp=ContainerPreviewOptions.section(root);var lp=ContainerPreviewOptions.section(settings());var rt=ContainerBrowserOptions.object(root,"panelThemes");var lt=ContainerBrowserOptions.object(settings(),"panelThemes");
        if(browserEffective==null||!Objects.equals(rp,browserValuesRoot)||!Objects.equals(lp,browserValuesLocal)||!Objects.equals(rt,browserThemeRoot)||!Objects.equals(lt,browserThemeLocal)){
            browserValuesRoot=rp==null?null:rp.deepCopy();browserValuesLocal=lp==null?null:lp.deepCopy();browserThemeRoot=rt==null?null:rt.deepCopy();browserThemeLocal=lt==null?null:lt.deepCopy();browserEffective=new JsonObject();browserEffective.add("containerPreview",ContainerScreenOptions.overlay(rp,lp));browserEffective.add("panelThemes",ContainerScreenOptions.overlay(rt,lt));
        }return browserEffective;
    }
    private ThemeStyle browserStyle(String role){var module=draft.module("inventory_ui");try{var id=ThemeId.valueOf(settings().get("themeOverride").getAsString());module=new HudConfig.Module();module.themeOverride=id;}catch(RuntimeException ignored){}try{var id=ThemeId.valueOf(browserValues().getAsJsonObject("panelThemes").get(role).getAsString());module=new HudConfig.Module();module.themeOverride=id;}catch(RuntimeException ignored){}return app.themes().resolve(draft,module);}
    public Rect browserBounds(String role){return ContainerBrowserOptions.layout(browserValues(),role).bounds(width,height,options().safeArea());}
    private void browserSet(String key,Object value){var j=ContainerBrowserOptions.geometry(settings(),widgetSelected);if(value instanceof Boolean b)j.addProperty(key,b);else if(value instanceof Number n)j.addProperty(key,n);else j.addProperty(key,value.toString());}
    private void browserSlider(int x,int y,String key,double min,double max,double step,double value){addRenderableWidget(valueSlider(x,y,142,"hudinfo.studio."+key,min,max,step,value,v->browserSet(key,v)));}
    private void browserControls(int x,int y){var p=ContainerBrowserOptions.layout(browserValues(),widgetSelected);
        if(page==0){button(x,y+24,142,Component.translatable("hudinfo.native_slots.enabled",toggle(p.enabled())),()->{browserSet("enabled",!p.enabled());rebuildWidgets();});browserSlider(x+148,y+24,"scale",.5,2,.05,p.scale());browserSlider(x,y+48,"width",100,600,1,p.width());browserSlider(x+148,y+48,"height",120,600,1,p.height());}
        if(page==1){button(x,y+24,142,Component.translatable(p.anchor().translationKey()),()->{browserSet("anchor",p.anchor().next().name());rebuildWidgets();});button(x+148,y+24,142,text("theme",Component.literal(browserTheme())),()->{var themes=ContainerBrowserOptions.editObject(settings(),"panelThemes");ThemeId next;try{next=ThemeId.valueOf(browserTheme()).next();}catch(RuntimeException ex){next=ThemeId.VANILLA;}if(next==ThemeId.CUSTOM)themes.remove(widgetSelected);else themes.addProperty(widgetSelected,next.name());rebuildWidgets();});browserSlider(x,y+48,"columns",1,16,1,p.columns());browserSlider(x+148,y+48,"spacing",0,12,1,p.spacing());}
        if(page==2){browserSlider(x,y+24,"x",-2,2,.005,p.x());browserSlider(x+148,y+24,"y",-2,2,.005,p.y());browserSlider(x,y+48,"cellSize",12,36,1,p.cellSize());addRenderableWidget(valueSlider(x+148,y+48,142,"hudinfo.preview.option.opacity",0,1,.05,ContainerPreviewOptions.read(ContainerPreviewOptions.section(browserValues())).opacity(),v->ContainerBrowserOptions.preview(settings()).addProperty("opacity",v)));}
        if(page==3){var policy=ContainerBrowserOptions.read(browserValues());String key=ContainerBrowserOptions.PINNED.equals(widgetSelected)?"pinned":"hover";boolean visible=key.equals("pinned")?policy.pinned():policy.hover();button(x,y+24,142,text("visible",toggle(visible)),()->{ContainerBrowserOptions.edit(settings()).addProperty(key,!visible);rebuildWidgets();});if (containerContext != null || creativeContext) {
            button(x+148,y+24,142,Component.translatable("hudinfo.browser.navigation",toggle(policy.navigation())),()->{ContainerBrowserOptions.edit(settings()).addProperty("navigation",!policy.navigation());rebuildWidgets();});
        } else {
            button(x + 148, y + 24, 142, Component.translatable("hudinfo.studio.target.browser_navigation"), () -> {
                var editor = new StudioScreen(app, this, draft, next -> draft = ConfigStore.copy(next)).openBrowserNavigation();
                minecraft.gui.setScreen(editor);

            });
        }addRenderableWidget(valueSlider(x,y+48,142,"hudinfo.studio.safe",0,32,1,options().safeArea(),v->setOption("safeArea",v)));button(x+148,y+48,142,text("reset_part"),this::resetSelected);}
    }
    private String browserTheme(){try{return settings().getAsJsonObject("panelThemes").get(widgetSelected).getAsString();}catch(RuntimeException ex){return "inherit";}}
    private void drawBrowser(GuiGraphicsExtractor g){for(String role:List.of(ContainerBrowserOptions.HOVER,ContainerBrowserOptions.PINNED)){var p=ContainerBrowserOptions.layout(browserValues(),role);if(!visibleBrowser(role,p))continue;var r=browserBounds(role);var theme=browserStyle(role);double alpha=ContainerPreviewOptions.read(ContainerPreviewOptions.section(browserValues())).opacity();g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y());new HudPainter(g,font,theme,alpha).panel(r.width(),r.height());}finally{g.pose().popMatrix();}g.text(font,Component.translatable("hudinfo.utility.component."+role),r.x()+4,r.y()+4,ThemeStyle.argb(theme.text,alpha*theme.textOpacity),false);int cell=(int)(p.cellSize()*p.scale()),gap=(int)(p.spacing()*p.scale());for(int i=0;i<27;i++){int cx=r.x()+4+i%p.columns()*(cell+gap),cy=r.y()+52+i/p.columns()*(cell+gap);if(cx+cell<=r.x()+r.width()-4&&cy+cell<r.y()+r.height()-32)outline(g,new Rect(cx,cy,cell,cell),0xFF94A4B5);}if(!preview){outline(g,r,role.equals(widgetSelected)?0xFFFFD166:0xFF7986A0);grip(g,r);}}}
    public void selectWidget(String role){if(!widgetRoles().contains(role))throw new IllegalArgumentException("Unsupported widget group");widgetSelected=role;nativeSelected=null;widgetSolved=null;widgetMeasuredReady=false;widgetRuntimeReady=false;rebuildWidgets();}
    private void widgetSet(String key,Object value){var j=NativeWidgetOptions.edit(settings(),widgetSelected);if(value instanceof Boolean b)j.addProperty(key,b);else if(value instanceof Number n)j.addProperty(key,n);else j.addProperty(key,value.toString());widgetSolved=null;widgetMeasuredReady=false;widgetRuntimeReady=false;}
    private NativeWidgetLayout runtimeWidgetLayout(){if(containerContext==null||widgetRoles().isEmpty())return null;var raw=NativeWidgetOptions.section(settings());var panels=layout();if(!widgetRuntimeReady||widgetRuntimePanels!=panels||!Objects.equals(raw,widgetRuntimeMeasured)){widgetRuntimeReady=true;widgetRuntimePanels=panels;widgetRuntimeMeasured=raw==null?null:raw.deepCopy();var d=ContainerScreenAdapterRegistry.byId(containerContext).orElseThrow();widgetRuntimeSolved=NativeWidgetLayout.solve(d,settings(),width,height,nativeBounds(),options(),panels,NativeWidgetRegistry.geometry(d));}return widgetRuntimeSolved;}
    public NativeWidgetLayout widgetLayout(){if(containerContext==null||widgetRoles().isEmpty())return null;var raw=NativeWidgetOptions.section(settings());var panels=layout();if(!widgetMeasuredReady||widgetPanels!=panels||!Objects.equals(raw,widgetMeasured)||!Objects.equals(widgetSelected,widgetMeasuredSelection)){
        widgetMeasuredReady=true;widgetMeasuredSelection=widgetSelected;widgetMeasured=raw==null?null:raw.deepCopy();widgetPanels=panels;var effective=settings().deepCopy();if(widgetSelected!=null&&!NativeWidgetOptions.read(effective,widgetSelected).enabled())NativeWidgetOptions.edit(effective,widgetSelected).addProperty("enabled",true);
        var descriptor=ContainerScreenAdapterRegistry.byId(containerContext).orElseThrow();widgetSolved=NativeWidgetLayout.solve(descriptor,effective,width,height,nativeBounds(),options(),panels,NativeWidgetRegistry.geometry(descriptor));
    }return widgetSolved;}
    private void widgetControls(int x,int y){if(ContainerBrowserOptions.role(widgetSelected)){browserControls(x,y);return;}var p=NativeWidgetOptions.read(settings(),widgetSelected);
        if(creativeContext&&containerContext==null&&CreativeOptions.presentation(settings())&&creativeNativeLayout(true).group(widgetSelected)==null){button(x,y+24,290,Component.translatable("hudinfo.creative.area_unavailable"),()->{}).active=false;return;}
        if(page==0){button(x,y+24,142,Component.translatable("hudinfo.native_slots.enabled",toggle(p.enabled())),()->{widgetSet("enabled",!p.enabled());rebuildWidgets();});addRenderableWidget(valueSlider(x+148,y+24,142,"hudinfo.studio.scale",.5,2,.05,p.scale(),v->widgetSet("scale",v)));button(x,y+48,290,Component.translatable(RecipeBookLayout.ROLE.equals(widgetSelected)?"hudinfo.recipe.grouped":"hudinfo.utility.grouped"),()->{}).active=false;}
        if(page==1){button(x,y+24,142,Component.translatable(p.anchor().translationKey()),()->{widgetSet("anchor",p.anchor().next().name());rebuildWidgets();});button(x+148,y+24,142,Component.translatable("hudinfo.studio.relative",Component.translatable(p.relative()==NativeWidgetOptions.Relative.SCREEN?"hudinfo.studio.screen":"hudinfo.utility.component.surface")),()->{widgetSet("relative",p.relative()==NativeWidgetOptions.Relative.SCREEN?"SURFACE":"SCREEN");rebuildWidgets();}).active=!widgetSelected.equals("surface")&&!widgetSelected.equals(RecipeBookLayout.ROLE);addRenderableWidget(valueSlider(x,y+48,142,"hudinfo.studio.step",1,32,1,options().step(),v->setOption("step",v)));addRenderableWidget(valueSlider(x+148,y+48,142,"hudinfo.studio.safe",0,32,1,options().safeArea(),v->setOption("safeArea",v)));}
        if(page==2){addRenderableWidget(valueSlider(x,y+24,142,"hudinfo.studio.x",-2,2,.005,p.x(),v->widgetSet("x",v)));addRenderableWidget(valueSlider(x+148,y+24,142,"hudinfo.studio.y",-2,2,.005,p.y(),v->widgetSet("y",v)));button(x,y+48,290,Component.translatable("hudinfo.utility.native_rules"),()->{}).active=false;}
        if(page==3){button(x,y+24,290,Component.translatable("hudinfo.unified.inherit"),this::resetSelected);button(x,y+48,290,Component.translatable("hudinfo.utility.fixed_size"),()->{}).active=false;}
    }
    private void drawContainerComposition(GuiGraphicsExtractor g){
        if(composedTheme!=draft.theme||composedLanguage!=net.minecraft.locale.Language.getInstance()||composedResources!=app.themes().resourceRevision()||!Objects.equals(composedStyleValues,settings())){composedTheme=draft.theme;composedLanguage=net.minecraft.locale.Language.getInstance();composedResources=app.themes().resourceRevision();composedStyleValues=settings().deepCopy();stationDemo.clear();demoBrewingStatus=null;composedStyles.clear();composedLabels.clear();composedOffsets.clear();}
        g.fill(0,0,width,height,0xFA10151E);
        var o=options();var plan=layout();var d=ContainerScreenAdapterRegistry.byId(containerContext).orElseThrow();
        composedSlotColor=ThemeStyle.argb(ContainerPresentationOptions.visual(settings(),"slotColor",style(InventoryPart.GRID)).getAsString(),previewOpacity());
        composedInputColor=ThemeStyle.argb(ContainerPresentationOptions.visual(settings(),"inputColor",style(InventoryPart.GRID)).getAsString(),previewOpacity());
        composedResultColor=ThemeStyle.argb(ContainerPresentationOptions.visual(settings(),"resultColor",style(InventoryPart.GRID)).getAsString(),previewOpacity());
        for(var part:plan.ordered(o)){
            var r=plan.get(part);var s=style(part);
            g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y());new HudPainter(g,font,s,previewOpacity()).panel(r.width(),r.height());}finally{g.pose().popMatrix();}
            double textScale=s.textScale*o.panel(part).scale();
            var caption=composedLabels.computeIfAbsent(part,key->Component.literal(font.substrByWidth(Component.translatable(key==InventoryPart.COUNTER?"hudinfo.containers.type."+containerContext:key==InventoryPart.GRID&&!d.storage()?"hudinfo.gui2.work":ContainerScreenOptions.label(key)),Math.max(1,(int)((r.width()-8)/textScale))).getString()));
            int offset=composedOffsets.computeIfAbsent(part,key->{if(key!=InventoryPart.COUNTER)return 0;String align=ContainerPresentationOptions.visual(settings(),"titleAlign",s).getAsString();int spare=Math.max(0,r.width()-8-(int)Math.ceil(font.width(caption)*textScale));return align.equals("CENTER")?spare/2:align.equals("END")?spare:0;});
            g.pose().pushMatrix();try{g.pose().translate(r.x()+4+offset,r.y()+3).scale((float)textScale);g.text(font,caption,0,0,ThemeStyle.argb(s.text,previewOpacity()*s.textOpacity),s.textShadow);}finally{g.pose().popMatrix();}
            if(!preview)outline(g,r,part==selected?0xFFFFD166:0xFF7986A0);
        }
        if(d.storage()){
            var r=plan.get(InventoryPart.GRID);var opt=compiledOptions().grid();var panel=o.panel(InventoryPart.GRID);
            int size=Math.max(18,(int)Math.round(opt.cellSize()*panel.scale())),gap=(int)Math.round(opt.spacing()*panel.scale());
            int columns=Math.max(1,Math.min(opt.columns(),(r.width()-2*panel.padding()+gap)/(size+gap)));
            for(int i=0;i<d.workSlots();i++)drawCompositionSlot(g,i,r.x()+panel.padding()+i%columns*(size+gap),r.y()+panel.padding()+14+i/columns*(size+gap),size);
        }else{
            var nativePlan=runtimeWidgetLayout();
            if(nativePlan!=null)for(var slot:nativePlan.slots().values()){var r=slot.rect();drawCompositionSlot(g,slot.id(),r.x(),r.y(),r.width());}
            if(nativePlan!=null&&d.id().equals("stonecutter")){
                g.pose().pushMatrix();try{var origin=nativePlan.surface();g.pose().translate(origin.x(),origin.y()).scale((float)nativePlan.scale());
                    for(int i=0;i<12;i++){int px=52+i%4*16,py=14+i/4*18;g.fill(px,py,px+16,py+18,i==0?0xFF6655AA:0xFF253044);g.outline(px,py,16,18,0xFF7F8DA3);}
                    g.fill(119,9,131,69,0xFF182030);g.fill(119,9,131,24,0xFF8294B0);
                }finally{g.pose().popMatrix();}
            }
            if(nativePlan!=null&&demoItems&&Set.of("loom","cartography","enchanting").contains(d.id())){
                g.pose().pushMatrix();try{var origin=nativePlan.surface();g.pose().translate(origin.x(),origin.y()).scale((float)nativePlan.scale());
                    if(d.id().equals("loom")){for(int i=0;i<16;i++){int px=60+i%4*14,py=13+i/4*14;g.fill(px,py,px+14,py+14,i==0?0xFF6655AA:0xFF253044);g.outline(px,py,14,14,0xFF7F8DA3);}g.fill(119,9,131,69,0xFF182030);g.fill(119,9,131,24,0xFF8294B0);g.item(stationDemoItem(0),143,9);}
                    else if(d.id().equals("cartography")){g.fill(64,8,168,80,0xFFBDAD84);g.item(stationDemoItem(0),105,28);g.text(font,DEMO_MAP,67,63,0xFF252525,false);}
                    else{g.item(stationDemoItem(2),20,14);for(int i=0;i<3;i++){g.fill(60,14+i*19,168,32+i*19,0xFF26324A);g.text(font,DEMO_OFFERS[i],65,19+i*19,0xFFB5C5EA,false);}}
                }finally{g.pose().popMatrix();}
            }
            if(nativePlan!=null){var r=nativePlan.surface();int x=r.x()+(int)Math.round(79*nativePlan.scale()),y=r.y()+(int)Math.round(34*nativePlan.scale());
                if(d.id().equals("anvil")){var name=NativeWidgetRegistry.widgets(d).stream().filter(w->w.type()==NativeWidgetRegistry.Type.TEXT_INPUT).findFirst().orElseThrow().source();var target=nativePlan.renderBounds(new NativeWidgetRegistry.Widget("name",NativeWidgetRegistry.Type.TEXT_INPUT,name,"",true,false,Set.of()));
                    g.fill(target.x(),target.y(),target.x()+target.width(),target.y()+target.height(),0xFF111827);g.text(font,Component.translatable("hudinfo.gui2.name"),target.x()+2,target.y()+2,0xFFDDDDDD,false);
                }else if(Set.of("furnace","blast_furnace","smoker","brewing").contains(d.id())){
                    String mode=ContainerPresentationOptions.visual(settings(),"progressStyle",style(InventoryPart.GRID)).getAsString();
                    g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y()).scale((float)nativePlan.scale());
                        if(d.id().equals("brewing")){ContainerScreenAdapter.drawBrewingProgress(g,mode,demoItems?.45:0,demoItems?.75:0,0,0,style(InventoryPart.GRID));if(demoItems){if(demoBrewingStatus==null)demoBrewingStatus=Component.literal(font.substrByWidth(ContainerScreenAdapter.brewingStatusLabel(1),156).getString());g.text(font,demoBrewingStatus,10,75,ThemeStyle.argb(style(InventoryPart.GRID).text,1),false);}}
                        else{ContainerScreenAdapter.drawProgress(g,mode,demoItems?.45:0,79,34,26,14,false,style(InventoryPart.GRID));
                        ContainerScreenAdapter.drawProgress(g,mode,demoItems?.75:0,55,37,16,14,true,style(InventoryPart.GRID));}
                    }finally{g.pose().popMatrix();}
                }
            }
        }
        for(var part:List.of(InventoryPart.PREVIEW,InventoryPart.PINNED)){
            var r=plan.get(part);var panel=o.panel(part);int size=(int)Math.round(18*panel.scale());int start=d.workSlots()+(part==InventoryPart.PINNED?27:0),count=part==InventoryPart.PINNED?9:27;
            for(int i=0;i<count;i++)drawCompositionSlot(g,start+i,r.x()+panel.padding()+i%9*size,r.y()+panel.padding()+14+i/9*size,size);
        }
        var title=plan.get(InventoryPart.COUNTER);
        if(!demoItems)g.text(font,Component.translatable("hudinfo.gui2.actual_unavailable"),title.x()+4,title.y()+17,0xFFFFD166,false);
        if (!preview && !readOnlyPreview) for (var part : plan.ordered(o)) grip(g, plan.get(part));
        drawBrowser(g);
    }
    private static final Component DEMO_MAP=Component.translatable("hudinfo.gui4.demo.map");
    private static final Component[] DEMO_OFFERS={Component.translatable("hudinfo.gui4.demo.offer",1),Component.translatable("hudinfo.gui4.demo.offer",2),Component.translatable("hudinfo.gui4.demo.offer",3)};
    private final Map<Integer,net.minecraft.world.item.ItemStack> stationDemo=new HashMap<>();
    private net.minecraft.world.item.ItemStack stationDemoItem(int id){return stationDemo.computeIfAbsent(id,this::createStationDemoItem);}
    private net.minecraft.world.item.ItemStack createStationDemoItem(int id){
        var I=net.minecraft.world.item.Items.AIR;
        var items=switch(containerContext){
            case "brewing"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.POTION,net.minecraft.world.item.Items.POTION,net.minecraft.world.item.Items.POTION,net.minecraft.world.item.Items.NETHER_WART,net.minecraft.world.item.Items.BLAZE_POWDER};
            case "crafting"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.OAK_PLANKS,net.minecraft.world.item.Items.OAK_LOG,I,I,I,I,I,I,I,I};
            case "smithing"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE,net.minecraft.world.item.Items.DIAMOND_SWORD,net.minecraft.world.item.Items.NETHERITE_INGOT,net.minecraft.world.item.Items.NETHERITE_SWORD};
            case "stonecutter"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.DEEPSLATE,net.minecraft.world.item.Items.POLISHED_DEEPSLATE_STAIRS};
            case "grindstone"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.DIAMOND_SWORD,net.minecraft.world.item.Items.DIAMOND_SWORD,net.minecraft.world.item.Items.DIAMOND_SWORD};
            case "loom"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.BANNER.pick(net.minecraft.world.item.DyeColor.WHITE),net.minecraft.world.item.Items.DYE.pick(net.minecraft.world.item.DyeColor.RED),I,net.minecraft.world.item.Items.BANNER.pick(net.minecraft.world.item.DyeColor.WHITE)};
            case "cartography"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.FILLED_MAP,net.minecraft.world.item.Items.PAPER,net.minecraft.world.item.Items.FILLED_MAP};
            case "enchanting"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.DIAMOND_SWORD,net.minecraft.world.item.Items.LAPIS_LAZULI,net.minecraft.world.item.Items.BOOK};
            case "anvil"->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.DIAMOND_SWORD,net.minecraft.world.item.Items.DIAMOND_SWORD,net.minecraft.world.item.Items.DIAMOND_SWORD};
            default->new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.RAW_IRON,net.minecraft.world.item.Items.COAL,net.minecraft.world.item.Items.IRON_INGOT};
        };
        if(id>=items.length||items[id]==I)return net.minecraft.world.item.ItemStack.EMPTY;
        var item=new net.minecraft.world.item.ItemStack(items[id]);
        if(containerContext.equals("brewing")&&id<3)item.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.world.item.alchemy.Potions.WATER));
        return item;
    }
    private void drawCompositionSlot(GuiGraphicsExtractor g,int id,int x,int y,int size){
        var s=style(InventoryPart.GRID);var descriptor=ContainerScreenAdapterRegistry.byId(containerContext).orElseThrow();g.outline(x,y,size,size,id<descriptor.workSlots()&&!descriptor.storage()?descriptor.role(id)==ContainerScreenAdapterRegistry.Role.OUTPUT?composedResultColor:composedInputColor:composedSlotColor);
        net.minecraft.world.item.ItemStack item=net.minecraft.world.item.ItemStack.EMPTY;
        if(demoItems){var d=ContainerScreenAdapterRegistry.byId(containerContext).orElseThrow();
            if(id<d.workSlots()&&!d.storage())item=stationDemoItem(id);
            else if(id%9<3)item=stack(9+id%9);
        }
        if(!item.isEmpty()){g.pose().pushMatrix();try{g.pose().translate(x+2,y+2).scale((size-4)/16f);new HudPainter(g,font,s,previewOpacity()).presentedItem(item,0,0,false,false);g.itemDecorations(font,item,0,0);}finally{g.pose().popMatrix();}}
    }
    private void drawWidgetGroups(GuiGraphicsExtractor g){var wl=widgetLayout();if(wl==null)return;var root=wl.surface();g.fill(root.x(),root.y(),root.x()+root.width(),root.y()+root.height(),0xFF293545);
        for(var def:nativeWidgetDefinitions)if(def.type()!=NativeWidgetRegistry.Type.SURFACE){var source=def.source();var r=new Rect(root.x()+(int)Math.round(source.x()*wl.scale()),root.y()+(int)Math.round(source.y()*wl.scale()),Math.max(1,(int)Math.round(source.width()*wl.scale())),Math.max(1,(int)Math.round(source.height()*wl.scale())));outline(g,r,0xFF77899B);g.text(font,net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(Component.literal(def.id()),Math.max(1,r.width()-4))),r.x()+2,r.y()+2,0xFFFFFFFF,false);}
        for(var box:wl.slots().values()){var r=box.rect();g.fill(r.x(),r.y(),r.x()+r.width(),r.y()+r.height(),0xFF141B23);outline(g,r,0xFF94A4B5);}
        if(!preview){for(var entry:wl.groups().entrySet())outline(g,entry.getValue(),entry.getKey().equals(widgetSelected)?0xFFFFD166:0xFF7986A0);if(!wl.valid())g.text(font,text("error."+wl.error()),4,66,0xFFFF8A80,false);}
    }
    private void hideEmpty(int x,int y,NativeSlotOptions.Component p){button(x,y,290,Component.translatable("hudinfo.native_slots.hide_empty",toggle(p.hideEmpty())),()->{setNative("hideEmpty",!p.hideEmpty());rebuildWidgets();});}
    private ValueSlider nativeSlider(int x,int y,String key,double min,double max,double step,double value){return addRenderableWidget(valueSlider(x,y,142,"hudinfo.studio."+key,min,max,step,value,v->setNative(key,v)));}
    // Hover and pin are successive views of the same item. While editing
    // either, never draw or hit the other card on top of the selection.
    private boolean visibleBrowser(String role,ContainerBrowserOptions.Geometry p){
        return ContainerBrowserOptions.role(widgetSelected)?role.equals(widgetSelected):p.enabled();
    }
    private boolean nativeBrowserPreview(){
        if(!embedded||!ContainerBrowserOptions.role(widgetSelected))return false;
        return (containerContext!=null?compiledOptions():creativeContext?CreativeOptions.read(settings()):InventoryOptions.read(settings())).mode()==InventoryOptions.Mode.VANILLA;
    }
    private boolean browserValid(){for(String role:List.of(ContainerBrowserOptions.HOVER,ContainerBrowserOptions.PINNED)){var p=ContainerBrowserOptions.layout(browserValues(),role);if(!p.enabled())continue;var r=browserBounds(role);var book=recipeLayout(false);if(book!=null&&book.valid()&&r.intersects(book.reserve()))return false;var safe=InventoryStudioLayout.safe(width,height,options().safeArea());if(r.x()<safe.x()||r.y()<safe.y()||r.x()+r.width()>safe.x()+safe.width()||r.y()+r.height()>safe.y()+safe.height()||r.intersects(nativeBounds())||nativeReserved().stream().anyMatch(r::intersects))return false;if(containerContext!=null&&compiledOptions().mode()==InventoryOptions.Mode.VANILLA||containerContext==null&&creativeContext&&CreativeOptions.read(settings()).mode()==InventoryOptions.Mode.VANILLA)continue;for(var part:layout().ordered(options()))if((containerContext!=null||part!=InventoryPart.PREVIEW&&part!=InventoryPart.PINNED)&&r.intersects(layout().get(part)))return false;if(containerContext!=null){var nativePlan=runtimeWidgetLayout();if(nativePlan!=null&&(r.intersects(nativePlan.surface())||nativePlan.groups().values().stream().anyMatch(r::intersects)))return false;}else if(creativeContext){var nativePlan=creativeNativeLayout(false);if(nativePlan!=null&&(r.intersects(nativePlan.bounds())||nativePlan.panes().values().stream().anyMatch(pane->r.intersects(pane.bounds()))))return false;}else if(nativeLayout().groups().values().stream().anyMatch(r::intersects))return false;}return true;}
    private boolean validForSave(){if(trueSurvival())return survivalLayout().valid();if(!browserValid())return false;var book=recipeLayout(false);if(book!=null&&!book.valid()&&InventoryOptions.read(settings()).mode()==InventoryOptions.Mode.CUSTOM_GRID)return false;var mode=containerContext!=null?compiledOptions().mode():InventoryOptions.read(settings()).mode();if(creativeContext)return mode!=InventoryOptions.Mode.CUSTOM_GRID||(containerContext!=null?compiledValid():CreativeOptions.valid(settings()))&&layout().valid()&&(containerContext==null?creativeNativeLayout(false)==null||creativeNativeLayout(false).valid():runtimeWidgetLayout()==null||runtimeWidgetLayout().valid());return mode==InventoryOptions.Mode.VANILLA||(mode!=InventoryOptions.Mode.CUSTOM_GRID||InventoryStudioOptions.validData(InventoryStudioOptions.section(studioContainer()))&&layout().valid())&&NativeSlotOptions.valid(settings().get("nativeSlots"))&&nativeLayout().valid();}
    @Override protected JsonElement draftState() {
        if (containerWorking == null || containerWorking.equals(containerOriginal)) return configState(draft);
        var projected = ConfigStore.copy(draft);
        writeContainer(projected);
        return configState(projected);
    }
    @Override protected void save(){if(readOnlyPreview)return;if(!validForSave()){errorKey="hudinfo.studio.invalid";return;}syncSurvivalSelection();syncContainer();super.save();}
    public void commit(){save();}
    @Override public void tick(){super.tick();if(saveButton!=null)saveButton.active=!app.configs().readOnly()&&validForSave();}
    private boolean controlsAt(double x,double y){return !embedded&&controls&&(y<52||y>=height-132);}
    private static final int GRIP = 6;
    private static boolean onGrip(Rect r, double x, double y) {
        return r.contains(x, y) && x >= r.x() + r.width() - GRIP && y >= r.y() + r.height() - GRIP;
    }

    private void grip(GuiGraphicsExtractor g, Rect r) {
        if (preview || readOnlyPreview) return;
        int right = r.x() + r.width(), bottom = r.y() + r.height();
        g.fill(right - GRIP, bottom - GRIP, right, bottom, 0xFFFFD166);
    }

    // Keep the click's inset from the corner. Measuring from the moving origin
    // makes centered and right-anchored panels creep on every move event.
    private record ResizeStart(double mouseX, double mouseY, Rect box, int width, int height,
                               double x, double y, double scale) {
        int widthAt(double mouse, int minimum) {
            return (int)Math.clamp(Math.round(width + (mouse - mouseX) / scale), minimum, 600);
        }
        int heightAt(double mouse, int minimum) {
            return (int)Math.clamp(Math.round(height + (mouse - mouseY) / scale), minimum, 600);
        }
        double offsetX(int current, double anchor, int space) {
            return x + (current - box.width()) * anchor / Math.max(1, space);
        }
        double offsetY(int current, double anchor, int space) {
            return y + (current - box.height()) * anchor / Math.max(1, space);
        }
    }
    private ResizeStart corner;

    private void startGrip(MouseButtonEvent e, Rect r, String role, InventoryPart part) {
        resizing = onGrip(r, e.x(), e.y());
        corner = null;
        if (!resizing) return;
        if (role != null) {
            var p = ContainerBrowserOptions.layout(browserValues(), role);
            corner = new ResizeStart(e.x(),e.y(),r,p.width(),p.height(),p.x(),p.y(),p.scale());
        } else {
            var p = options().panel(part);
            corner = new ResizeStart(e.x(),e.y(),r,p.width(),p.height(),p.x(),p.y(),p.scale());
        }
    }

    private void resizePanel(MouseButtonEvent event, InventoryStudioOptions o) {
        var p = o.panel(dragging);
        var base = p.relative() == null ? InventoryStudioLayout.safe(width, height, o.safeArea()) : layout().get(p.relative());
        if (base == null || base.width() <= 0 || base.height() <= 0) return;
        int w = corner.widthAt(event.x(), dragging.minWidth);
        int h = corner.heightAt(event.y(), dragging.minHeight);
        int right = (int)Math.round(w * p.scale()), bottom = (int)Math.round(h * p.scale());
        var next = p.sized(w,h).moved(corner.offsetX(right, p.anchor().x, base.width()),
            corner.offsetY(bottom, p.anchor().y, base.height()));
        if (!p.equals(next)) update(o.changed(dragging, next));
    }

    private void resizeBrowser(MouseButtonEvent event, ContainerBrowserOptions.Geometry p) {
        int w = corner.widthAt(event.x(), 100);
        int h = corner.heightAt(event.y(), 120);
        if (w == p.width() && h == p.height()) return;
        if (w != p.width()) browserSet("width", w);
        if (h != p.height()) browserSet("height", h);
        var box = browserBounds(widgetSelected);
        int safe = options().safeArea();
        double x = corner.offsetX(box.width(), p.anchor().x, width - 2 * safe);
        double y = corner.offsetY(box.height(), p.anchor().y, height - 2 * safe);
        if (x != p.x()) browserSet("x", x);
        if (y != p.y()) browserSet("y", y);
    }

    String blockedDropReason() {
        if (!trueSurvival()) {
            var plan = layout();
            if (!plan.valid()) {
                var key = "hudinfo.studio.error." + plan.error();
                if (net.minecraft.locale.Language.getInstance().has(key)) return key;
            }
            if (!browserValid()) return "hudinfo.studio.error.native_overlap";
        }
        return "hudinfo.studio.invalid";
    }

    private boolean clickSurvivalCanvas(MouseButtonEvent event) {
        if (readOnlyPreview || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        var view = survivalPreviewLayout();
        var group = view.hit(event.x(), event.y());
        if (group == null) return false;
        survivalSelected = group;
        if (embedded && linkedSelection()) return true;
        var bounds = survivalLayout().bounds();
        survivalDrag = new SurvivalDrag(event.x(), event.y(), view.scale(), bounds.x(), bounds.y());
        return true;
    }

    private boolean dragSurvivalCanvas(MouseButtonEvent event) {
        if (survivalDrag == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        var p = NativeWidgetOptions.read(ContainerBrowserOptions.object(settings(), ContainerPresentationOptions.KEY), "surface");
        var r = survivalLayout().bounds();
        int width = survivalWidth(), height = survivalHeight();
        double x = survivalDrag.originX() + (event.x() - survivalDrag.mouseX()) / survivalDrag.scale();
        double y = survivalDrag.originY() + (event.y() - survivalDrag.mouseY()) / survivalDrag.scale();
        x = Math.clamp(x, 4, Math.max(4, width - 4 - r.width()));
        y = Math.clamp(y, 4, Math.max(4, height - 4 - r.height()));
        var surface = survivalSurface();
        surface.addProperty("x", (x - 4 - (width - 8 - r.width()) * p.anchor().x) / Math.max(1, width - 8));
        surface.addProperty("y", (y - 4 - (height - 8 - r.height()) * p.anchor().y) / Math.max(1, height - 8));
        return true;
    }


    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){
        boolean wasSurvival = trueSurvival();
        if (embedded && !embeddedControls) clearWidgets();
        if (wasSurvival && !embedded) updateSurvivalFooter(survivalLayout());
        if (super.mouseClicked(e,doubleClick)) {
            // Native dispatch can focus the old button after a callback rebuilds this screen.
            if (wasSurvival && minecraft.gui.screen() == this) {
                if (!trueSurvival()) focusCurrentControl();
                else if (getFocused() instanceof AbstractWidget widget && !children().contains(widget))
                    restoreSurvivalFocus(widget, -1);
            }
            return true;
        }
        if(creativeCamera())return !controlsAt(e.x(),e.y())&&e.y()>=52&&e.y()<height-138&&creativeCameraClick(creativeCameraEvent(e));if(trueSurvival())return clickSurvivalCanvas(e);if(e.button()==InputConstants.MOUSE_BUTTON_LEFT&&!controlsAt(e.x(),e.y())&&!preview){for(String role:List.of(ContainerBrowserOptions.PINNED,ContainerBrowserOptions.HOVER))if(visibleBrowser(role,ContainerBrowserOptions.layout(browserValues(),role))&&browserBounds(role).contains(e.x(),e.y())){widgetSelected=role;nativeSelected=null;var r=browserBounds(role);startGrip(e,r,role,null);grabX=e.x()-r.x();grabY=e.y()-r.y();rebuildWidgets();widgetDragging=role;return true;}}if(e.button()!=InputConstants.MOUSE_BUTTON_LEFT||controlsAt(e.x(),e.y())||preview)return false;if(recipeContext()&&recipeLayout(true)!=null&&recipeLayout(true).bounds().contains(e.x(),e.y())){widgetSelected=RecipeBookLayout.ROLE;nativeSelected=null;rebuildWidgets();widgetDragging=widgetSelected;var r=recipeLayout(true).bounds();grabX=e.x()-r.x();grabY=e.y()-r.y();return true;}if(creativeContext&&containerContext==null&&creativeNativeLayout(true)!=null){var nativePlan=creativeNativeLayout(true);String hit=null;for(var entry:nativePlan.panes().entrySet())if(entry.getValue().bounds().contains(e.x(),e.y()))hit=entry.getKey();if(hit==null&&nativePlan.bounds().contains(e.x(),e.y()))hit="surface";if(hit!=null){widgetSelected=hit;nativeSelected=null;rebuildWidgets();widgetDragging=hit;var r=creativeNativeLayout(true).group(hit);grabX=e.x()-r.x();grabY=e.y()-r.y();return true;}}if(containerContext!=null&&widgetLayout()!=null){var wl=widgetLayout();var roles=widgetRoles();for(int i=roles.size()-1;i>=0;i--){var role=roles.get(i);var r=wl.groups().get(role);if(r!=null&&r.contains(e.x(),e.y())){widgetSelected=role;nativeSelected=null;rebuildWidgets();widgetDragging=role;grabX=e.x()-r.x();grabY=e.y()-r.y();return true;}}}widgetSelected=null;if(!creativeContext)for(var part:NativeSlotOptions.Part.values())if(nativePartBounds(part).contains(e.x(),e.y())){nativeSelected=part;if(embedded&&linkedSelection())return true;var r=nativePartBounds(part);rebuildWidgets();nativeDragging=part;grabX=e.x()-r.x();grabY=e.y()-r.y();return true;}nativeSelected=null;var o=options();var id=layout().hit(o,e.x(),e.y());if(id==null)return false;selected=id;var r=layout().get(id);rebuildWidgets();dragging=id;startGrip(e,r,null,id);grabX=e.x()-r.x();grabY=e.y()-r.y();return true;}
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return editCanvas(() -> dragCanvas(creativeCamera()&&widgetDragging!=null?creativeCameraEvent(e):e, dx, dy));
    }
    private boolean dragCanvas(MouseButtonEvent e, double dx, double dy){if(trueSurvival())return dragSurvivalCanvas(e)||super.mouseDragged(e,dx,dy);if(ContainerBrowserOptions.role(widgetDragging)&&e.button()==InputConstants.MOUSE_BUTTON_LEFT){widgetSelected=widgetDragging;var p=ContainerBrowserOptions.layout(browserValues(),widgetSelected);var r=browserBounds(widgetSelected);browserSet("enabled",true);if(resizing){resizeBrowser(e,p);}else{var moved=p.move(e.x()-grabX,e.y()-grabY,width,height,options().safeArea());browserSet("x",moved[0]);browserSet("y",moved[1]);}return true;}if(widgetDragging!=null&&e.button()==InputConstants.MOUSE_BUTTON_LEFT){var moved=RecipeBookLayout.ROLE.equals(widgetDragging)?recipeLayout(true).move(NativeWidgetOptions.read(settings(),widgetDragging),e.x()-grabX,e.y()-grabY,width,height,options(),layout()):creativeContext&&containerContext==null?creativeNativeLayout(true).move(widgetDragging,NativeWidgetOptions.read(settings(),widgetDragging),e.x()-grabX,e.y()-grabY,width,height,options(),layout()):widgetLayout().move(widgetDragging,NativeWidgetOptions.read(settings(),widgetDragging),e.x()-grabX,e.y()-grabY,width,height,options(),layout());widgetSelected=widgetDragging;if(creativeContext&&containerContext==null&&CreativeOptions.presentation(settings())&&widgetDragging.equals("surface")&&(NativeWidgetOptions.section(settings())==null||!NativeWidgetOptions.section(settings()).has("surface")))widgetSet("scale",creativeNativeLayout(true).scale());widgetSet("enabled",true);widgetSet("x",moved[0]);widgetSet("y",moved[1]);return true;}if(nativeDragging!=null&&e.button()==InputConstants.MOUSE_BUTTON_LEFT){var n=nativeOptions();var p=n.part(nativeDragging);if(!n.effective(nativeDragging)){setNative("enabled",true);n=nativeOptions();}updateNative(n.changed(nativeDragging,nativeLayout().move(nativeDragging,n,e.x()-grabX,e.y()-grabY,width,height,options(),layout().ordered(options()).stream().map(layout()::get).toList())));return true;}if(dragging==null||e.button()!=InputConstants.MOUSE_BUTTON_LEFT)return super.mouseDragged(e,dx,dy);var o=options();var r=layout().get(dragging);if(r==null)return true;if(resizing){resizePanel(e,o);}else update(o.changed(dragging,layout().move(dragging,o,e.x()-grabX,e.y()-grabY,width,height,true)));return true;}
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (!embeddedDragging()) return super.mouseReleased(e);
        if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        survivalDrag = null;
        widgetDragging = null;
        nativeDragging = null;
        dragging = null;
        corner = null;
        resizing = false;
        rebuildWidgets();
        return true;
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if(creativeCamera()&&!controlsAt(x,y)&&y>=52&&y<height-138){creativeViewZoom=Math.clamp(creativeViewZoom*Math.pow(1.12,vertical),.5,4);return true;}
        return editCanvas(() -> scrollCanvas(x, y, horizontal, vertical));
    }
    private boolean scrollCanvas(double x, double y, double horizontal, double vertical){if(trueSurvival())return super.mouseScrolled(x,y,horizontal,vertical);if(ContainerBrowserOptions.role(widgetSelected)){if(!preview&&!controlsAt(x,y)&&browserBounds(widgetSelected).contains(x,y)){browserSet("enabled",true);browserSet("scale",Math.clamp(ContainerBrowserOptions.layout(browserValues(),widgetSelected).scale()+vertical*.05,.5,2));rebuildWidgets();return true;}return super.mouseScrolled(x,y,horizontal,vertical);}if(RecipeBookLayout.ROLE.equals(widgetSelected)&&!preview&&!controlsAt(x,y)&&recipeLayout(true)!=null&&recipeLayout(true).bounds().contains(x,y)){widgetSet("enabled",true);widgetSet("scale",Math.clamp(NativeWidgetOptions.read(settings(),widgetSelected).scale()+vertical*.05,.5,2));rebuildWidgets();return true;}if(widgetSelected!=null&&!RecipeBookLayout.ROLE.equals(widgetSelected)&&!preview&&!controlsAt(x,y)&&(containerContext==null?creativeNativeLayout(true)!=null&&creativeNativeLayout(true).group(widgetSelected)!=null&&creativeNativeLayout(true).group(widgetSelected).contains(x,y):widgetLayout()!=null&&widgetLayout().groups().get(widgetSelected).contains(x,y))){widgetSet("enabled",true);widgetSet("scale",Math.clamp(NativeWidgetOptions.read(settings(),widgetSelected).scale()+vertical*.05,.5,2));rebuildWidgets();return true;}if(nativeSelected!=null&&!nativeOptions().linked(nativeSelected)&&!preview&&!controlsAt(x,y)&&nativePartBounds(nativeSelected).contains(x,y)){setNative("enabled",true);setNative("scale",Math.clamp(nativeOptions().part(nativeSelected).scale()+vertical*.05,.5,2));rebuildWidgets();return true;}if(nativeSelected==null&&widgetSelected==null&&!preview&&!controlsAt(x,y)&&layout().get(selected)!=null&&layout().get(selected).contains(x,y)){var o=options();update(o.changed(selected,o.panel(selected).scaled(Math.clamp(o.panel(selected).scale()+vertical*.05,.5,2))));rebuildWidgets();return true;}return super.mouseScrolled(x,y,horizontal,vertical);}
    private void outline(GuiGraphicsExtractor g,Rect r,int color){g.fill(r.x(),r.y(),r.x()+r.width(),r.y()+1,color);g.fill(r.x(),r.y()+r.height()-1,r.x()+r.width(),r.y()+r.height(),color);g.fill(r.x(),r.y(),r.x()+1,r.y()+r.height(),color);g.fill(r.x()+r.width()-1,r.y(),r.x()+r.width(),r.y()+r.height(),color);}
    private void drawNativeExtras(GuiGraphicsExtractor g,NativeSlotLayout l,boolean use,int mx,int my){
        var n=nativeOptions();var model=l.groups().get(NativeSlotOptions.Part.MODEL);var button=l.groups().get(NativeSlotOptions.Part.RECIPE_BUTTON);
        if(use&&l.valid()){
            if(model!=null&&n.model().visible()&&minecraft.player!=null)drawModel(g,model,n.model().scale(),mx,my);
            if(button!=null)g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.resources.Identifier.withDefaultNamespace("recipe_book/button"),button.x(),button.y(),button.width(),button.height());
        }
        if(!preview){var grid=l.groups().get(NativeSlotOptions.Part.CRAFTING);if(grid!=null)for(var p:NativeSlotOptions.Part.values())if(n.linked(p)){var child=l.groups().get(p);if(child==null)continue;int x=grid.x()+grid.width()/2,y=grid.y()+grid.height()/2,cx=child.x()+child.width()/2,cy=child.y()+child.height()/2;g.fill(Math.min(x,cx),y,Math.max(x,cx)+1,y+1,0x99FFD166);g.fill(cx,Math.min(y,cy),cx+1,Math.max(y,cy)+1,0x99FFD166);}}
    }
    private ThemeStyle style(InventoryPart p){if(composedContainer()&&composedStyles.containsKey(p))return composedStyles.get(p);var m=creativeContext?new HudConfig.Module():draft.module("inventory_ui");if(creativeContext)try{m.themeOverride=ThemeId.valueOf(settings().get("themeOverride").getAsString());}catch(RuntimeException ignored){}try{var id=ThemeId.valueOf(settings().getAsJsonObject("panelThemes").get(p.key()).getAsString());m=new HudConfig.Module();m.themeOverride=id;}catch(RuntimeException ignored){}var style=app.themes().resolve(draft,m);if(composedContainer()){var result=ContainerPresentationOptions.style(settings(),style);composedStyles.put(p,result);return result;}return style;}
    private double previewOpacity(){if(!creativeContext)return draft.module("inventory_ui").layout.opacity;try{return Math.clamp(settings().get("opacity").getAsDouble(),.15,1);}catch(RuntimeException ex){return 1;}}
    private net.minecraft.world.item.ItemStack stack(int slot){
        if((embedded && !demoItems)||(!embedded&&!readOnlyPreview&&!creativeContext))return minecraft.player==null?net.minecraft.world.item.ItemStack.EMPTY:minecraft.player.inventoryMenu.getSlot(slot).getItem();
        if(minecraft.level==null)return net.minecraft.world.item.ItemStack.EMPTY;
        return samples.computeIfAbsent(slot,id->{var item=switch(id){case 5->net.minecraft.world.item.Items.DIAMOND_HELMET;case 6->net.minecraft.world.item.Items.DIAMOND_CHESTPLATE;case 9->net.minecraft.world.item.Items.DIAMOND_SWORD;case 10->net.minecraft.world.item.Items.APPLE;case 11->net.minecraft.world.item.Items.TORCH;case 12->net.minecraft.world.item.Items.BUNDLE;case 13->net.minecraft.world.item.Items.SHULKER_BOX;default->null;};return item==null?net.minecraft.world.item.ItemStack.EMPTY:new net.minecraft.world.item.ItemStack(item);});
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){if(creativeContext&&containerContext==null&&CreativeOptions.presentation(settings())){if(creativeCamera()){g.fill(0,0,width,height,0xFA10151E);g.enableScissor(0,52,width,Math.max(53,height-138));g.pose().pushMatrix();try{g.pose().translate((float)creativeCameraX(),54).scale((float)creativeCameraScale());drawCreativePresentation(g,mx,my);}finally{g.pose().popMatrix();g.disableScissor();}}else drawCreativePresentation(g,mx,my);if(embedded)drawBrowser(g);if(!embedded)super.extractRenderState(g,mx,my,delta);return;}if(composedContainer()){readingContainerFrame=true;try{drawContainerComposition(g);if(!embedded)super.extractRenderState(g,mx,my,delta);}finally{readingContainerFrame=false;}return;}if(trueSurvival()){survivalPreview(g,mx,my,delta);return;}
        g.fill(0,0,width,height,0xFA10151E);var o=options();var geometry=layout();var nativeRect=nativeBounds();var ns=nativeLayout();if(creativeContext){boolean projected=containerContext==null&&creativeNativeLayout(true)!=null;if(projected)outline(g,nativeRect,0xFF455264);else g.fill(nativeRect.x(),nativeRect.y(),nativeRect.x()+nativeRect.width(),nativeRect.y()+nativeRect.height(),0xFF293545);g.text(font,Component.translatable(projected?"hudinfo.creative.native_source":containerContext!=null?"hudinfo.containers.type."+containerContext:"hudinfo.creative.native_fixed"),nativeRect.x()+6,nativeRect.y()+6,0xFFFFFFFF,false);}else {g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/container/inventory.png"),nativeRect.x(),nativeRect.y(),0,0,176,166,256,256);g.text(font,Component.translatable("hudinfo.native_slots.fixed"),nativeRect.x(),nativeRect.y()-12,0xFFFFFFFF,false);
        boolean useNative=InventoryOptions.read(settings()).mode()!=InventoryOptions.Mode.VANILLA&&(!readOnlyPreview||draft.enabled&&draft.module("inventory_ui").enabled);if(useNative)NativeSlotAdapter.eraseDecorations(g,ns,nativeRect.x(),nativeRect.y());if(minecraft.player!=null)for(var slot:minecraft.player.inventoryMenu.slots){int x=nativeRect.x()+slot.x,y=nativeRect.y()+slot.y;var b=useNative?ns.slot(slot.index):null;if(b!=null){NativeSlotAdapter.erase(g,x-1,y-1);NativeSlotAdapter.preview(g,slot,b,stack(slot.index),font);}else if(!stack(slot.index).isEmpty()){g.item(stack(slot.index),x,y);g.itemDecorations(font,stack(slot.index),x,y);}}
        drawNativeExtras(g,ns,useNative,mx,my);}var mode=InventoryOptions.read(settings()).mode();if(readOnlyPreview){if(!draft.enabled||!draft.module("inventory_ui").enabled)mode=InventoryOptions.Mode.VANILLA;else if(mode==InventoryOptions.Mode.CUSTOM_GRID&&!geometry.valid()){mode=InventoryOptions.Mode.VANILLA_EXTENDED;g.centeredText(font,Component.translatable("hudinfo.inventory.safe_fallback"),width/2,6,0xFFFFD166);}g.centeredText(font,Component.translatable("hudinfo.preset.sample"),width/2,height-36,0xFFCAD5E2);}
        if(preview&&mode==InventoryOptions.Mode.VANILLA_EXTENDED){var r=dev.hudinfo.inventory.InventoryLayout.fit(width,height,nativeRect.x(),nativeRect.width(),true,false,draft.module("inventory_ui").layout.scale);if(r.visible()){g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y());new HudPainter(g,font,style(InventoryPart.GRID),previewOpacity()).panel(r.width(),r.height());}finally{g.pose().popMatrix();}g.text(font,Component.translatable("hudinfo.inventory.readonly"),r.x()+4,r.y()+4,0xFFFFFFFF,false);g.text(font,Component.translatable("hudinfo.inventory.search"),r.x()+4,r.y()+20,0xFFFFFFFF,false);if(minecraft.player!=null){int row=0;for(var slot:minecraft.player.inventoryMenu.slots){if(stack(slot.index).isEmpty())continue;int x=r.x()+4+(row%Math.max(1,(r.width()-8)/20))*20,y=r.y()+42+(row/Math.max(1,(r.width()-8)/20))*20;if(y+18>r.y()+r.height()-4)break;g.item(stack(slot.index),x,y);g.itemDecorations(font,stack(slot.index),x,y);row++;}}}}
        if(nativeBrowserPreview()){
            drawBrowser(g);
            outline(g,InventoryStudioLayout.safe(width,height,o.safeArea()),0xFF54725C);
            return;
        }
        if(!preview||mode==InventoryOptions.Mode.CUSTOM_GRID)for(var part:geometry.ordered(o)){var r=geometry.get(part);var p=o.panel(part);var theme=style(part);g.pose().pushMatrix();try{g.pose().translate(r.x(),r.y());new HudPainter(g,font,theme,previewOpacity()).panel(r.width(),r.height());}finally{g.pose().popMatrix();}
            g.pose().pushMatrix();try{g.pose().translate(r.x()+4,r.y()+4).scale((float)p.scale());new HudPainter(g,font,theme,previewOpacity()).text(net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(Component.translatable(containerContext!=null?ContainerScreenOptions.label(part):creativeContext&&part==InventoryPart.COUNTER?"hudinfo.creative.tabs":part.translationKey()),Math.max(0,(int)((r.width()-8)/(p.scale()*theme.textScale))))),0,0,false);}finally{g.pose().popMatrix();}
            if(part==InventoryPart.GRID){int cell=Math.max(18,(int)Math.round(InventoryOptions.read(settings()).grid().cellSize()*p.scale()));int gap=(int)Math.round(InventoryOptions.read(settings()).grid().spacing()*p.scale());int columns=Math.max(1,Math.min(InventoryOptions.read(settings()).grid().columns(),(r.width()-2*p.padding()+gap)/(cell+gap)));for(int i=0;i<36;i++){int x=r.x()+p.padding()+(i%columns)*(cell+gap),y=r.y()+p.padding()+14+(i/columns)*(cell+gap);if(y+cell>r.y()+r.height()-p.padding())break;g.fill(x,y,x+cell-1,y+cell-1,ThemeStyle.argb(theme.border,.5));if(minecraft.player!=null){var stack=stack(9+i);if(!stack.isEmpty()){g.pose().pushMatrix();try{g.pose().translate(x+2,y+2).scale((cell-4)/16f);new HudPainter(g,font,theme,previewOpacity()).presentedItem(stack,0,0,false,false);g.itemDecorations(font,stack,0,0);}finally{g.pose().popMatrix();}}}}
            }
            if(!preview){outline(g,r,part==selected&&nativeSelected==null&&widgetSelected==null?0xFFFFD166:0xFF7986A0);grip(g,r);}
        }
        if(recipeContext()&&(!preview||mode==InventoryOptions.Mode.CUSTOM_GRID))drawRecipeBook(g);if(containerContext!=null&&(!preview||mode==InventoryOptions.Mode.CUSTOM_GRID))drawWidgetGroups(g);if(creativeContext&&containerContext==null&&(!preview||mode==InventoryOptions.Mode.CUSTOM_GRID))drawCreativeNative(g);
        drawBrowser(g);if(!preview&&!browserValid())g.text(font,text("error.native_overlap"),4,90,0xFFFF8A80,false);if(!preview){outline(g,InventoryStudioLayout.safe(width,height,o.safeArea()),0xFF54725C);if(!geometry.valid())g.text(font,text("error."+geometry.error()),4,54,0xFFFF8A80,false);}
        if(!preview&&!creativeContext){for(var part:NativeSlotOptions.Part.values())outline(g,nativePartBounds(part),nativeSelected==part?0xFFFFD166:0xFF7986A0);if(!ns.valid())g.text(font,text("error."+ns.error()),4,66,0xFFFF8A80,false);}if(controls&&!embedded){g.fill(0,0,width,52,0xF018202C);g.fill(width/2-151,height-132,width/2+151,height,0xF018202C);}
        if(embedded)return;
        super.extractRenderState(g,mx,my,delta);if(controls&&errorKey!=null)g.centeredText(font,Component.translatable(errorKey),width/2,height-39,0xFFFF9070);
    }
}

