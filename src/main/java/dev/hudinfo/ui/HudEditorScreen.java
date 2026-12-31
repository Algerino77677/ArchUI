package dev.hudinfo.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.ConfigStore;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.theme.ThemeId;
import dev.hudinfo.studio.DemoContext;
import dev.hudinfo.studio.PanelPolicy;
import dev.hudinfo.vanilla.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class HudEditorScreen extends ConfigScreen {
    private String selected;
    private String dragging;
    private double grabX;
    private double grabY;
    private int page;
    private boolean controls = true;
    private boolean nativeMode;
    private boolean nativePreviewFailed;
    private VanillaPart nativeSelected=VanillaPart.HOTBAR;
    private boolean nativeDragging;
    private DemoContext demoContext=DemoContext.NORMAL;
    public DemoContext demoContext(){return demoContext;}
    public void demoContext(DemoContext context){demoContext=context;if(selected!=null&&!context.includes(selected))selected=app.hud().editorElements(draft).stream().filter(e->context.includes(e.id())).map(HudElement::id).findFirst().orElse(null);rebuildWidgets();}
    public boolean nativePreview(){return nativeMode&&!nativePreviewFailed;}

    public HudEditorScreen(HudInfoClient app, Screen parent, HudConfig initial, Consumer<HudConfig> onSave) {
        super("hudinfo.editor", app, parent, initial, onSave);
        selected = app.hud().editorElements(draft).isEmpty() ? null : app.hud().editorElements(draft).getFirst().id();
    }
    public HudEditorScreen nativeContext(){nativeMode=true;return this;}
    HudEditorScreen openComponent(String id) {
        if (id != null) {
            selected = id;
            demoContext = DemoContext.forId(id);
        }
        return this;
    }

    HudEditorScreen openNativePart(VanillaPart part) {
        nativeMode = true;
        nativeSelected = part;
        return this;
    }

    String studioSelection() {
        return nativeMode ? "native." + nativeSelected.id : selected == null ? null : "component." + selected;
    }
    private HudElement selectedElement() {
        return app.hud().editorElements(draft).stream().filter(e -> e.id().equals(selected)).findFirst().orElse(null);
    }
    @Override protected void init() {
        dragging = null;
        nativeDragging=false;
        if (selectedElement() == null) selected = app.hud().editorElements(draft).isEmpty() ? null : app.hud().editorElements(draft).getFirst().id();
        button(width - 27, 4, 23, Component.translatable(controls ? "hudinfo.collapse" : "hudinfo.expand"), () -> { controls = !controls; rebuildWidgets(); });
        if(!nativeMode)button(4,54,Math.min(152,width/2-8),Component.translatable("hudinfo.indicator.demo",Component.translatable("hudinfo.indicator.demo."+demoContext.name().toLowerCase(java.util.Locale.ROOT))),()->demoContext(demoContext.next()));
        if (!controls) return;
        button(4, 4, Math.min(130, width / 3), Component.translatable("hudinfo.equipment.settings"), () ->
            minecraft.gui.setScreen(new EquipmentScreen(app, this, draft, value -> draft = value)));
        button(138, 4, Math.min(130, width - 170), Component.translatable("hudinfo.unified.studio"),
            parent instanceof StudioScreen ? this::onClose
                : () -> minecraft.gui.setScreen(new StudioScreen(app, this, draft, value -> draft = value).selectCanvasComponent(studioSelection())));
        footer();
        tooltip(button(4, 30, Math.min(130,width/3), Component.translatable(nativeMode?"hudinfo.vanilla.group_native":"hudinfo.vanilla.group_info"),()->{nativeMode=!nativeMode;page=0;rebuildWidgets();}),"hudinfo.vanilla.adapter_help");
        if(nativeMode){initNative();return;}
        if (selected == null) return;
        button(width/2+4,54,Math.min(152,width/2-8),Component.translatable("hudinfo.indicator.title"),()->minecraft.gui.setScreen(new IndicatorScreen(app,this,draft,selected,value->draft=value)));
        int w = Math.min(150, (width - 24) / 2);
        int x = width / 2 - w - 3;
        int y = height - 125;
        HudConfig.Module module = draft.module(selected);
        int fitX=Math.min(130,width/3)+8;
        tooltip(button(fitX,30,Math.max(70,width-fitX-35),Component.translatable("hudinfo.fit_small",Component.translatable(module.layout.fitSmallScreens?"options.on":"options.off")),()->{module.layout.fitSmallScreens=!module.layout.fitSmallScreens;rebuildWidgets();}),"hudinfo.fit_small.description");
        button(x, y, w, Component.translatable("hudinfo.selection", Component.translatable("hudinfo.module." + selected)), () -> {
            List<HudElement> elements = app.hud().editorElements(draft);
            selected = elements.get((elements.indexOf(selectedElement()) + 1) % elements.size()).id();
            if(!demoContext.includes(selected))demoContext=DemoContext.forId(selected);
            rebuildWidgets();
        });
        button(x + w + 6, y, w, Component.translatable("hudinfo.editor.page", page + 1), () -> { page = 1 - page; rebuildWidgets(); });
        y += 24;
        if (page == 0) {
            addRenderableWidget(valueSlider(x, y, w, "hudinfo.scale", .5, 3, .05, module.layout.scale, value -> module.layout.scale = value));
            addRenderableWidget(valueSlider(x + w + 6, y, w, "hudinfo.opacity", 0, 1, .05, module.layout.opacity, value -> module.layout.opacity = value));
            moduleEnabledLink(x, y + 24, w, selected);
            button(x + w + 6, y + 24, w, Component.translatable("hudinfo.anchor", Component.translatable(module.layout.anchor.translationKey())), () -> {
                HudGeometry.Bounds bounds = app.hud().bounds(selectedElement(), draft, width, height, true);
                module.layout.anchor = module.layout.anchor.next();
                HudGeometry.move(module.layout, bounds, bounds.x(), bounds.y(), width, height);
                rebuildWidgets();
            });
        } else {
            addRenderableWidget(valueSlider(x, y, w, "hudinfo.z_order", -100, 100, 1, module.layout.zIndex, value -> module.layout.zIndex = (int) value));
            button(x + w + 6, y, w, Component.translatable("hudinfo.studio.target.global_theme"), () -> {
                var theme = new ThemeScreen(app, this, draft, value -> draft = value);
                minecraft.gui.setScreen(theme);
                theme.focusSetting("hudinfo.theme.select");
            });
            var localTheme=button(x, y + 24, w, Component.translatable("hudinfo.local_theme", Component.translatable(module.themeOverride == null ? "hudinfo.inherit" : module.themeOverride.translationKey())), () -> {
                module.themeOverride = module.themeOverride == null ? ThemeId.VANILLA : module.themeOverride == ThemeId.CUSTOM ? null : module.themeOverride.next();
                rebuildWidgets();
            });
            localTheme.active=module.styleOverride==null;tooltip(localTheme,module.styleOverride==null?"hudinfo.stability.local_theme_help":"hudinfo.stability.custom_colors_help");
            tooltip(button(x + w + 6, y + 24, w, Component.translatable("hudinfo.reset_layout"), () -> {
                HudConfig defaults = new HudConfig();
                for (HudElement e : app.hud().elements()) draft.module(e.id()).layout = ConfigStore.copy(defaults).module(e.id()).layout;
                rebuildWidgets();
            }), "hudinfo.reset_layout.description");
        }
    }
    private HudGeometry.Bounds nativeBounds(VanillaPart p){return VanillaPreview.bounds(app.vanillaHud(),p,draft,width,height);}
    private void nativeOption(VanillaOptions o){o.write(draft,nativeSelected);}
    private boolean nativeLocked(){return nativeSelected==VanillaPart.LEVEL&&!StatusOptions.read(draft,nativeSelected).custom()&&minecraft.player!=null&&!app.vanillaHud().independentLevel();}
    private void initNative(){
        if(StatusOptions.supported(nativeSelected))button(width/2+4,54,Math.min(152,width/2-8),Component.translatable("hudinfo.status.title"),()->minecraft.gui.setScreen(new StatusScreen(app,this,draft,nativeSelected,value->draft=value)));
        int w=Math.min(150,(width-24)/2),x=width/2-w-3,y=height-125;
        var o=VanillaOptions.read(draft,nativeSelected);
        button(x,y,w,Component.translatable(nativeSelected.key()),()->{nativeSelected=VanillaPart.values()[(nativeSelected.ordinal()+1)%VanillaPart.values().length];rebuildWidgets();});
        button(x+w+6,y,w,Component.translatable("hudinfo.editor.page",page+1),()->{page=1-page;rebuildWidgets();});y+=24;
        if(page==0){
            tooltip(button(x,y,w,Component.translatable("hudinfo.vanilla.adapter",Component.translatable(o.enabled()?"options.on":"options.off")),()->{var now=VanillaOptions.read(draft,nativeSelected);nativeOption(new VanillaOptions(!now.enabled(),now.visible(),now.positioned(),now.anchor(),now.x(),now.y(),now.scale()));rebuildWidgets();}),"hudinfo.vanilla.adapter_help");
            button(x+w+6,y,w,Component.translatable("hudinfo.vanilla.visible",Component.translatable(o.visible()?"options.on":"options.off")),()->{var now=VanillaOptions.read(draft,nativeSelected);nativeOption(new VanillaOptions(true,!now.visible(),now.positioned(),now.anchor(),now.x(),now.y(),now.scale()));rebuildWidgets();});
            addRenderableWidget(valueSlider(x,y+24,w,"hudinfo.scale",.5,3,.05,o.scale(),v->{var now=VanillaOptions.read(draft,nativeSelected);nativeOption(new VanillaOptions(true,now.visible(),now.positioned(),now.anchor(),now.x(),now.y(),v));}));
            button(x+w+6,y+24,w,Component.translatable("hudinfo.anchor",Component.translatable(o.anchor().translationKey())),()->{var now=VanillaOptions.read(draft,nativeSelected);var b=nativeBounds(nativeSelected);var l=now.layout();l.anchor=l.anchor.next();HudGeometry.move(l,b,b.x(),b.y(),width,height);nativeOption(now.positioned(l));rebuildWidgets();});
        }else{
            addRenderableWidget(valueSlider(x,y,w,"hudinfo.vanilla.x",-1,1,.01,o.x(),v->{var now=VanillaOptions.read(draft,nativeSelected);nativeOption(new VanillaOptions(true,now.visible(),true,now.anchor(),v,now.y(),now.scale()));}));
            addRenderableWidget(valueSlider(x+w+6,y,w,"hudinfo.vanilla.y",-1,1,.01,o.y(),v->{var now=VanillaOptions.read(draft,nativeSelected);nativeOption(new VanillaOptions(true,now.visible(),true,now.anchor(),now.x(),v,now.scale()));}));
            button(x,y+24,w,Component.translatable("hudinfo.vanilla.reset_position"),()->{nativeOption(VanillaOptions.read(draft,nativeSelected).resetPosition());rebuildWidgets();});
            button(x+w+6,y+24,w,Component.translatable("hudinfo.vanilla.reset_all"),()->{for(var p:VanillaPart.values()){StatusOptions.reset(draft,p);VanillaOptions.DEFAULT.write(draft,p);}rebuildWidgets();});
        }
        if(nativeLocked())for(var child:children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget widget&&widget.getY()>=y&&widget.getY()<height-53){widget.active=false;widget.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.vanilla.level_context")));}
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, minecraft.level == null ? 0xFF101723 : 0x55101723);
        if(nativeMode){try{VanillaPreview.draw(app.vanillaHud(),g,draft,nativeSelected);}catch(RuntimeException|LinkageError ex){if(!nativePreviewFailed)HudInfoClient.LOG.error("Native editor preview failed; restoring gameplay layers",ex);nativePreviewFailed=true;}}
        else app.hud().preview(g, draft, selected, true,demoContext);
        if (controls) g.fill(0, 0, width, 28, 0xFF101723);
        if (controls) g.fill(width / 2 - Math.min(158, width / 2), height - 131, width / 2 + Math.min(158, width / 2), height, 0xE8101723);
        super.extractRenderState(g, mx, my, delta);
        if (controls) heading(g);
        if (controls) g.centeredText(font, Component.translatable(nativeMode?"hudinfo.vanilla.preview":"hudinfo.editor.help"), width / 2, height - 53, 0xFFCAD5E2);
        if (selected != null && app.registry().failed(selected)) g.centeredText(font, Component.translatable("hudinfo.error.module"), width / 2, 37, 0xFFFFA070);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (controls && event.y() >= height - 131 && Math.abs(event.x() - width / 2.0) <= Math.min(158, width / 2)) return true;
        if (controls && event.y() < 28) return true;
        if(nativeMode){
            var all=VanillaPart.values();
            for(int i=all.length-1;i>=0;i--){var b=nativeBounds(all[i]);if(b.contains(event.x(),event.y())){nativeSelected=all[i];rebuildWidgets();nativeDragging=!nativeLocked();grabX=event.x()-b.x();grabY=event.y()-b.y();return true;}}
            return false;
        }
        var plan = app.hud().editorPlan(draft, width, height, demoContext);
        for (HudElement element : plan.order().reversed()) {
            HudGeometry.Bounds box = plan.bounds(element.id());
            if (box.contains(event.x(), event.y())) {
                selected = element.id();
                rebuildWidgets();
                dragging = selected;
                grabX = event.x() - box.x();
                grabY = event.y() - box.y();
                return true;
            }
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return editCanvas(() -> dragCanvas(event, dx, dy));
    }
    private boolean dragCanvas(MouseButtonEvent event, double dx, double dy) {
        if(nativeDragging&&event.button()==InputConstants.MOUSE_BUTTON_LEFT){
            var selectedBounds=nativeBounds(nativeSelected);double moveX=event.x()-grabX-selectedBounds.x(),moveY=event.y()-grabY-selectedBounds.y();
            int group=StatusOptions.read(draft,nativeSelected).custom()?StatusOptions.read(draft,nativeSelected).group():0;
            var boxes=new java.util.LinkedHashMap<VanillaPart,HudGeometry.Bounds>();for(var p:VanillaPart.values())if(p==nativeSelected||group>0&&StatusOptions.read(draft,p).custom()&&StatusOptions.read(draft,p).group()==group)boxes.put(p,nativeBounds(p));
            for(var b:boxes.values()){moveX=Math.clamp(moveX,-b.x(),width-b.x()-b.width());moveY=Math.clamp(moveY,-b.y(),height-b.y()-b.height());}
            for(var entry:boxes.entrySet()){var o=VanillaOptions.read(draft,entry.getKey());var l=o.layout();var b=entry.getValue();HudGeometry.move(l,b,b.x()+moveX,b.y()+moveY,width,height);o.positioned(l).write(draft,entry.getKey());}return true;
        }
        if (dragging != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            HudGeometry.Bounds box = app.hud().bounds(selectedElement(), draft, width, height, true);
            var boxes=new java.util.LinkedHashMap<String,HudGeometry.Bounds>();
            for(var e:app.hud().editorElements(draft))boxes.put(e.id(),app.hud().bounds(e,draft,width,height,true));
            PanelPolicy.moveGroup(draft,dragging,boxes,event.x()-grabX-box.x(),event.y()-grabY-box.y(),width,height);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(nativeDragging){nativeDragging=false;rebuildWidgets();return true;}
        if (dragging != null) { dragging = null; return true; }
        return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return editCanvas(() -> scrollCanvas(x, y, horizontal, vertical));
    }
    private boolean scrollCanvas(double x, double y, double horizontal, double vertical) {
        if(nativeMode){if(!nativeLocked()&&!(controls&&y>=height-131)&&nativeBounds(nativeSelected).contains(x,y)){var o=VanillaOptions.read(draft,nativeSelected);nativeOption(new VanillaOptions(true,o.visible(),o.positioned(),o.anchor(),o.x(),o.y(),Math.clamp(o.scale()+vertical*.05,.5,3)));rebuildWidgets();return true;}return super.mouseScrolled(x,y,horizontal,vertical);}
        if (selected != null && !(controls && y >= height - 131)) {
            var box = app.hud().bounds(selectedElement(), draft, width, height, true);
            if (box.contains(x, y)) {
                var layout = draft.module(selected).layout;
                layout.scale = Math.clamp(layout.scale + vertical * .05, .5, 3);
                rebuildWidgets();
                return true;
            }
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }
}
