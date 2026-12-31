package dev.hudinfo.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hudinfo.hud.HudLayoutPlan;
import dev.hudinfo.vanilla.VanillaPart;
import dev.hudinfo.vanilla.VanillaPreview;
import dev.hudinfo.studio.PanelPolicy;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

/** Projects the HUD plan into one clipped viewport for drawing and pointer input. */
final class StudioCanvas {
    private final StudioScreen studio;
    private final int left, top, totalWidth, height, captionHeight;
    private int width, viewHeight;
    private HudLayoutPlan plan;
    private boolean examples;
    private int exampleIndex = -1, exampleCount;
    private String exampleNumber = "";
    private boolean exampleControls;
    private boolean panning;
    private double panX, panY, panCenterX, panCenterY;
    private boolean resizing;
    private boolean nativeResizing;
    private double resizeX, resizeY, resizeWidth, resizeHeight, baseScale;
    private String drag;
    private Double guideX,guideY;
    private String childFocus;
    private String menuButton;private double menuButtonX,menuButtonY,menuStartX,menuStartY;
    private dev.hudinfo.vanilla.VanillaPart nativeDrag;
    private final java.util.Map<dev.hudinfo.vanilla.VanillaPart, dev.hudinfo.hud.HudGeometry.Bounds> nativeBounds = new java.util.EnumMap<>(dev.hudinfo.vanilla.VanillaPart.class);
    private double grabX, grabY;
    private StudioViewport gestureView;

    StudioCanvas(StudioScreen studio, int left, int top, int width, int height) {
        this.studio = studio;
        this.left = left;
        captionHeight=studio.demoCanvas() && !studio.focusSelected() && !studio.readOnlyCanvas()
            && net.minecraft.client.Minecraft.getInstance().level!=null ? 22 : 18;
        this.top = top + captionHeight;
        this.totalWidth = this.width = width;
        this.height = this.viewHeight = Math.max(1,height - captionHeight);
        updateView();
    }

    StudioViewport viewport(){return new StudioViewport(x(),y(),zoom(),left,top,width,viewHeight());}
    private int viewHeight() { return viewHeight; }
    /** Layout, clipping and pointer events share the same free rectangle until the next frame. */
    private boolean updateView() {
        int h = dev.hudinfo.notification.NativeNotifications.studioToastHeight();
        int w = h == 0 ? 0 : dev.hudinfo.notification.NativeNotifications.studioToastWidth();
        boolean beside = w>0 && totalWidth-w>=288 && height>=h+8
            && "inventory_guard".equals(studio.canvasSelection());
        int nextWidth=beside?totalWidth-w-8:totalWidth;
        int nextHeight=beside || h==0?height:Math.min(height,Math.max(20,height-h-8));
        if (nextWidth==width && nextHeight==viewHeight) return false;
        width=nextWidth;
        viewHeight=nextHeight;
        return true;
    }
    private double fit() { return Math.min((double) width / studio.gameWidth(), (double) viewHeight() / studio.gameHeight()); }
    private double zoom() { return fit() * studio.canvasMagnification(); }
    private double x() { return left + width * .5 - studio.canvasCenterX() * zoom(); }
    private double y() { return top + viewHeight() * .5 - studio.canvasCenterY() * zoom(); }

    void fitContent() {
        if (plan == null || dragging()) return;
        double minX=Double.POSITIVE_INFINITY,minY=minX,maxX=Double.NEGATIVE_INFINITY,maxY=maxX;
        var boxes=new java.util.ArrayList<dev.hudinfo.hud.HudGeometry.Bounds>(nativeBounds.values());
        for(String id:plan.visible()){var bounds=plan.bounds(id);if(bounds!=null)boxes.add(bounds);}
        for(var b:boxes){minX=Math.min(minX,b.x());minY=Math.min(minY,b.y());maxX=Math.max(maxX,b.x()+b.width());maxY=Math.max(maxY,b.y()+b.height());}
        if(boxes.isEmpty()){studio.setCanvasView(1,Double.NaN,Double.NaN);return;}
        studio.setCanvasView(Math.min((width-16.)/Math.max(1,maxX-minX),(viewHeight()-16.)/Math.max(1,maxY-minY))/fit(),
            (minX+maxX)*.5,(minY+maxY)*.5);
    }

    void focusSelection() {
        if (plan == null || dragging()) return;
        var part = studio.nativePreviewOwner();
        String id = studio.canvasSelection();
        var bounds = part == null ? id == null || !plan.visible().contains(id) ? null : plan.bounds(id) : nativeBounds.get(part);
        if(bounds==null&&part!=null&&studio.demoCanvas())bounds=dev.hudinfo.vanilla.VanillaPreview.bounds(studio.app.vanillaHud(),part,studio.canvasDraft(),studio.gameWidth(),studio.gameHeight(),studio.demoCanvas());
        if (bounds == null) return;
        boolean guard="inventory_guard".equals(id);
        double freeWidth=guard?Math.max(1,width-16):width*.68;
        double freeHeight=guard?Math.max(1,viewHeight()-16):viewHeight()*.60;
        double scale = Math.min(1.6,Math.min(freeWidth / bounds.width(), freeHeight / bounds.height())) / fit();
        studio.setCanvasView(scale, bounds.x() + bounds.width() * .5, bounds.y() + bounds.height() * .5);
    }

    void adjustZoom(double factor) {
        if (!dragging()) studio.setManualCanvasView(studio.canvasMagnification() * factor, studio.canvasCenterX(), studio.canvasCenterY());
    }
    private double logicalX(double screen) { return (gestureView==null?viewport():gestureView).logicalX(screen); }
    private double logicalY(double screen) { return (gestureView==null?viewport():gestureView).logicalY(screen); }

    void turnExamples(int delta) {
        if (!examples || dragging() || exampleCount < 2) return;
        studio.examples.turn(delta);
        studio.setCanvasView(1,Double.NaN,Double.NaN);
    }

    private void preparePlan() {
        boolean demo = studio.demoCanvas();
        plan = studio.hudPlan(demo);
        nativeBounds.clear();
        var config = studio.canvasDraft();
        var hud = studio.app.vanillaHud();
        for (var part : VanillaPart.values()) {
            if (!studio.showNativeInCanvas(part) || VanillaPreview.replacedByComposition(config, part)) continue;
            if (!demo && (part.message() || part.tab() || part.contextual()) && !hud.panels().present(part)) continue;
            if (!demo && part==VanillaPart.EFFECTS) {
                var icons=hud.effectBounds(studio.gameWidth());
                if (icons!=null && studio.projectsEffects()) nativeBounds.put(part,icons);
            } else nativeBounds.put(part, VanillaPreview.bounds(hud, part, config, studio.gameWidth(), studio.gameHeight(), demo));
        }
        String id = studio.canvasSelection();
        examples = demo && !studio.readOnlyCanvas() && !studio.focusSelected()
            && net.minecraft.client.Minecraft.getInstance().level != null
            && (id == null || !dev.hudinfo.config.PointerOptions.IDS.contains(id));
        if (examples) plan = studio.examples.project(plan, nativeBounds, id, studio.nativePreviewOwner());
        int count = examples ? studio.examples.count() : 0;
        int page = examples ? studio.examples.index() : 0;
        if (count != exampleCount || page != exampleIndex || exampleControls == dragging()) {
            exampleIndex = page;
            exampleCount = count;
            exampleNumber = (page+1) + "/" + count;
            exampleControls = !dragging();
            studio.updateExamples(page, count, exampleControls);
        }
    }

    void workspace(GuiGraphicsExtractor g){studio.chrome().workspace(g,studio.width,studio.height,left,top,width,height);}
    void draw(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {
        StudioCoordinates.beginGame();try{drawGame(graphics,mouseX,mouseY);}finally{StudioCoordinates.endGame();}
    }
    private void drawGame(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {
        boolean changed = !dragging() && updateView();
        preparePlan();
        if(studio.consumeCanvasFocus() || changed&&studio.autoFocusCanvas())focusSelection();
        if(!studio.worldBackdrop()){studio.chrome().panel(graphics,left-2,top-2,width+4,height+4);graphics.fill(left,top,left+width,top+height,studio.chrome().canvas);}
        else graphics.outline(left-1,top-1,width+2,height+2,studio.chrome().line);
        int x = (int) Math.round(x()), y = (int) Math.round(y());
        int w = (int) Math.round(studio.gameWidth() * zoom()), h = (int) Math.round(studio.gameHeight() * zoom());
        graphics.enableScissor(left, top, left + width, top + viewHeight());
        graphics.fill(x, y, x + w, y + h, studio.worldBackdrop()?0x280B0C19:studio.chrome().surface);
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate((float) x(), (float) y()).scale((float) zoom());
            if (studio.canvasGrid()) {
                for (int line = 8; line < studio.gameWidth(); line += 8) graphics.fill(line, 0, line + 1, studio.gameHeight(), 0x187FAEFF);
                for (int line = 8; line < studio.gameHeight(); line += 8) graphics.fill(0, line, studio.gameWidth(), line + 1, 0x187FAEFF);
                graphics.outline(4, 4, studio.gameWidth() - 8, studio.gameHeight() - 8, 0x907FAEFF);
            }
            if(plan.order().isEmpty()&&studio.nativeCanvasSelection()==null&&net.minecraft.client.Minecraft.getInstance().level==null)graphics.text(dev.hudinfo.theme.NativeTypography.font(),net.minecraft.network.chat.Component.translatable("hudinfo.menu.world_required"),8,20,0xffeeeeee);
            for (var region : studio.canvasGrid()?plan.nativeRegions():java.util.List.<dev.hudinfo.hud.HudGeometry.Bounds>of())
                graphics.outline((int) region.x(), (int) region.y(), (int) region.width(), (int) region.height(), 0x8066819B);
            var picked=studio.nativePreviewOwner();
            if (examples && !nativeBounds.containsKey(picked)) picked = null;
            var focusedPanel=!studio.demoCanvas()||studio.readOnlyCanvas()||picked==null||!picked.panel()?null:StudioExamples.owner(picked);
            {
                if (studio.demoCanvas()) {
                    dev.hudinfo.vanilla.VanillaPreview.draw(studio.app.vanillaHud(), graphics, studio.canvasDraft(),
                        picked, !studio.readOnlyCanvas(),part->part!=focusedPanel&&nativeBounds.containsKey(part));
                    if (studio.readOnlyCanvas() && studio.canvasDraft().enabled) {
                        var cross = dev.hudinfo.config.PointerOptions.read(studio.canvasDraft(), dev.hudinfo.config.PointerOptions.CROSSHAIR);
                        if (cross.shape() != dev.hudinfo.config.PointerOptions.Shape.VANILLA)
                            dev.hudinfo.hud.CrosshairStyle.drawCentered(graphics, studio.gameWidth()/2f, studio.gameHeight()/2f, cross, cross.color());
                    }
                } else {
                    dev.hudinfo.vanilla.StudioNativeProjection.append(studio,graphics);
                    for (var panel : nativeBounds.keySet()) {
                        if(panel.panel())studio.app.vanillaHud().panels().draw(graphics,panel,studio.canvasDraft(),false);
                        else if(dev.hudinfo.vanilla.StatusOptions.supported(panel)&&dev.hudinfo.vanilla.StatusOptions.read(studio.canvasDraft(),panel).custom())
                            studio.app.vanillaHud().status().editorActualPreview(graphics,studio.canvasDraft(),panel,studio.focusSelected());
                    }
                    var selected = nativeBounds.get(picked);
                    if (selected != null) graphics.outline((int) selected.x(), (int) selected.y(),
                        (int) selected.width(), (int) selected.height(), 0xFF67E8C1);
                }
            }
            var selected = studio.canvasSelection();
            if (examples && selected != null && !plan.visible().contains(selected)) selected = null;
            studio.app.hud().drawEditorPlan(graphics,studio.canvasDraft(),selected,focusedPanel==null,plan,studio.demoCanvas(),
                    (selected!=null||focusedPanel!=null)&&!studio.focusSelected()&&!examples?.3:1);
            if(focusedPanel!=null&&nativeBounds.containsKey(focusedPanel))
                studio.app.vanillaHud().panels().draw(graphics,focusedPanel,studio.canvasDraft(),true);
            if(!studio.demoCanvas())dev.hudinfo.vanilla.StudioNativeProjection.appendEffects(studio,graphics);
            if (selected != null && plan.visible().contains(selected)) {
                var box = plan.bounds(selected);
                int size = Math.max(2, (int) Math.ceil(3 / zoom()));
                int edgeX = (int) (box.x() + box.width()), edgeY = (int) (box.y() + box.height());
                graphics.fill(edgeX - size, edgeY - size, edgeX, edgeY, studio.chrome().accentLight);
            }
            if(drag!=null&&studio.canvasGrid()){
                if(guideX!=null)graphics.fill((int)Math.round(guideX),0,(int)Math.round(guideX)+1,studio.gameHeight(),studio.chrome().accentLight);
                if(guideY!=null)graphics.fill(0,(int)Math.round(guideY),studio.gameWidth(),(int)Math.round(guideY)+1,studio.chrome().accentLight);
            }
            // Selected-context guides explain the real game viewport without changing the authored composition.
            if(studio.focusSelected()||studio.canvasGrid()){
                graphics.outline(0,0,studio.gameWidth(),studio.gameHeight(),0x70000000|(studio.chrome().line&0xFFFFFF));
                var selectedBox=selectedGeometry();var hotbar=hotbarGeometry();
                if(overlaps(selectedBox,hotbar))graphics.outline((int)hotbar.x(),(int)hotbar.y(),(int)Math.ceil(hotbar.width()),(int)Math.ceil(hotbar.height()),0xA0000000|(studio.chrome().accent&0xFFFFFF));
            }
            for (var diagnostic : plan.diagnostics().entrySet()) {
                if (studio.focusSelected() && !plan.visible().contains(diagnostic.getKey())) continue;
            var bounds = plan.bounds(diagnostic.getKey());
                if (bounds != null) graphics.fill((int) bounds.x(), (int) bounds.y(), (int) bounds.x() + 5, (int) bounds.y() + 5, 0xFFFFAC61);
            }
        } finally {
            graphics.pose().popMatrix();
            graphics.disableScissor();
        }
        var pointerId=studio.canvasSelection();
        if(pointerId!=null&&dev.hudinfo.config.PointerOptions.IDS.contains(pointerId)){
            var o=dev.hudinfo.config.PointerOptions.read(studio.canvasDraft(),pointerId);
            boolean cursor=pointerId.equals(dev.hudinfo.config.PointerOptions.CURSOR);
            var font=dev.hudinfo.theme.NativeTypography.font();
            int lh=dev.hudinfo.theme.NativeTypography.lineHeight(font);
            int cw=Math.max(1,Math.min(width-12,cursor?340:280)),ch=Math.max(1,Math.min(108,viewHeight()-6));
            int cx=left+(width-cw)/2,cy=top+(viewHeight()-ch)/2;
            int header=ch>=2*lh+44?lh+9:3;
            int footer=cursor&&ch>=2*lh+44?lh+9:3;
            int bandY=cy+header,bandBottom=cy+ch-footer,centerY=(bandY+bandBottom)/2;
            graphics.enableScissor(left,top,left+width,top+viewHeight());
            studio.chrome().panel(graphics,cx,cy,cw,ch);
            if(header>3){
                var title=net.minecraft.network.chat.Component.translatable("hudinfo.pointer.preview");
                graphics.text(font,dev.hudinfo.hud.HudText.fit(font,title,Math.max(1,cw-16)),cx+8,cy+4,studio.chrome().muted,false);
            }
            if(!cursor){
                graphics.fill(cx+8,bandY,cx+cw/2,bandBottom,0xFF222735);
                graphics.fill(cx+cw/2,bandY,cx+cw-8,bandBottom,0xFFB8BAC8);
                if(o.shape()==dev.hudinfo.config.PointerOptions.Shape.VANILLA){
                    for(int pos:new int[]{cx+cw/4,cx+cw*3/4})
                        graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.resources.Identifier.withDefaultNamespace("hud/crosshair"),pos-7,centerY-7,15,15);
                }else{
                    for(int pos:new int[]{cx+cw/4,cx+cw*3/4}){
                        if(studio.demoCanvas())dev.hudinfo.hud.CrosshairStyle.draw(graphics,pos,centerY,o,o.color());
                        else dev.hudinfo.hud.CrosshairStyle.drawActual(graphics,pos,centerY,o);
                    }
                }
            }else if(o.shape()==dev.hudinfo.config.PointerOptions.Shape.VANILLA){
                var label=net.minecraft.network.chat.Component.translatable("hudinfo.pointer.system");
                var caption=dev.hudinfo.hud.HudText.fit(font,label,Math.max(1,cw-16));
                graphics.text(font,caption,cx+(cw-font.width(caption))/2,centerY-lh/2,studio.chrome().text,false);
            }else{
                String[] colors={o.color(),o.hover(),o.pressed()};
                String[] names={"normal","hover_state","pressed_state"};
                int size=(int)Math.round(16*o.size());
                int dx=o.shape()==dev.hudinfo.config.PointerOptions.Shape.ARROW?-size/4:0;
                int dy=dev.hudinfo.hud.MenuCursor.hotspot(o.shape(),size)-size/2;
                for(int i=0;i<3;i++){
                    int x0=cx+7+(cw-14)*i/3+1,x1=cx+7+(cw-14)*(i+1)/3-1,mid=(x0+x1)/2;
                    graphics.fill(x0,bandY,mid,bandBottom,0xFF222735);
                    graphics.fill(mid,bandY,x1,bandBottom,0xFFB8BAC8);
                    graphics.enableScissor(x0,bandY,x1,bandBottom);
                    try{
                        if(x1-x0>=2*size+6){
                            dev.hudinfo.hud.MenuCursor.sample(graphics,(x0+mid)/2+dx,centerY+dy,o,colors[i]);
                            dev.hudinfo.hud.MenuCursor.sample(graphics,(x1+mid)/2+dx,centerY+dy,o,colors[i]);
                        }else dev.hudinfo.hud.MenuCursor.sample(graphics,mid+dx,centerY+dy,o,colors[i]);
                    }finally{graphics.disableScissor();}
                    if(footer>3){
                        var text=net.minecraft.network.chat.Component.translatable("hudinfo.pointer."+names[i]);
                        var label=dev.hudinfo.hud.HudText.fit(font,text,Math.max(1,x1-x0-4));
                        graphics.text(font,label,mid-font.width(label)/2,bandBottom+4,studio.chrome().text,false);
                    }
                }
            }
            graphics.disableScissor();
        }
        if(!studio.demoCanvas() && (studio.nativeCanvasSelection()!=null ||
            studio.canvasSelection()!=null&&!dev.hudinfo.config.PointerOptions.IDS.contains(studio.canvasSelection()))){
            String state=studio.nativeCanvasSelection()!=null?studio.nativeVisibility(studio.nativeCanvasSelection()):
                studio.app.hud().studioVisibility(studio.canvasDraft(),studio.canvasSelection(),studio.gameWidth(),studio.gameHeight(),plan);
            if ((studio.focusSelected() || (plan.visible().isEmpty() && nativeBounds.isEmpty())) &&
    switch (state) {
        case "no_target","no_data","disabled","hidden","rule","target_owned","priority_collision",
             "native_reserved","off_screen","error","transparent","equipment_disabled",
                 "equipment_owned","offhand_owned" -> true;
        default -> false;
    }) {
                var font=dev.hudinfo.theme.NativeTypography.font();
                var unavailable=net.minecraft.network.chat.Component.translatable("hudinfo.studio.visibility."+state);
                graphics.enableScissor(left,top,left+width,top+viewHeight());
    int lineHeight=dev.hudinfo.theme.NativeTypography.lineHeight(font);
    var lines=font.split(unavailable, Math.max(1,width-16));
    int lineCount=Math.min(lines.size(),Math.max(1,(viewHeight()-8)/lineHeight));
    int textY=top+(viewHeight()-lineCount*lineHeight)/2;
    int textWidth=0;
            for(int i=0;i<lineCount;i++)textWidth=Math.max(textWidth,font.width(lines.get(i)));
            int inset=left+(width-textWidth)/2;
            graphics.fill(inset-5,textY-4,inset+textWidth+5,textY+lineCount*lineHeight+3,0xff000000|studio.chrome().surface);
            for(int i=0;i<lineCount;i++){
        var line=lines.get(i);
        graphics.text(font,line,left+Math.max(8,(width-font.width(line))/2),textY+i*lineHeight,studio.chrome().text,false);
    }
                graphics.disableScissor();
            }
        }
        var selection = selectedGeometry();
        if (selection != null) {
            var box = StudioCanvasTools.project(viewport(), selection);
            int ink = studio.chrome().accentLight;
            graphics.enableScissor(left, top, left + width, top + viewHeight());
            graphics.outline(box.x(), box.y(), box.width(), box.height(), ink);
            if (resizableSelection()) {
                int r = StudioCanvasTools.Outline.RADIUS;
                graphics.fill(box.right() - r, box.bottom() - r, box.right() + r, box.bottom() + r, ink);
            }
            graphics.disableScissor();
        }
        if(!dragging()&&!studio.readOnlyCanvas()&&mouseX>=left&&mouseX<left+width&&mouseY>=top&&mouseY<top+viewHeight()){
            dev.hudinfo.hud.HudGeometry.Bounds hovered=null;double hx=viewport().logicalX(mouseX),hy=viewport().logicalY(mouseY);
            for(var part:dev.hudinfo.vanilla.VanillaPart.values()){var box=nativeBounds.get(part);if(box!=null&&viewport().selectable(hx,hy,box.x(),box.y(),box.width(),box.height()))hovered=box;}
            for(var element:plan.order()){var box=plan.bounds(element.id());if(plan.visible().contains(element.id())&&box!=null&&viewport().selectable(hx,hy,box.x(),box.y(),box.width(),box.height()))hovered=box;}
            if (hovered != null) {
                var box = StudioCanvasTools.project(viewport(), hovered);
                graphics.enableScissor(left, top, left + width, top + viewHeight());
                graphics.outline(box.x() - 1, box.y() - 1, Math.max(4, box.width() + 2),
                        Math.max(4, box.height() + 2), studio.chrome().muted);
                graphics.disableScissor();
            }
        }
        var proposal=studio.placementPreviewBounds();if(proposal!=null){
            var box = StudioCanvasTools.project(viewport(), proposal);
            graphics.enableScissor(left, top, left + width, top + viewHeight());
            graphics.outline(box.x(), box.y(), box.width(), box.height(), 0xFF65D894);
            graphics.disableScissor();
        }
        var chrome=studio.chrome();
        graphics.fill(left,top-captionHeight,left+width,top-1,chrome.surface);
        graphics.fill(left,top-captionHeight,left+2,top-1,chrome.accent);
        var font=dev.hudinfo.theme.NativeTypography.font();
        boolean paged=exampleCount>1;
        int nav=paged?studio.examplesWidth():0;
        boolean browsing=paged && mouseY>=top-captionHeight && mouseY<top-1 && mouseX>=left+totalWidth-nav && mouseX<left+totalWidth;
        var caption = browsing ? net.minecraft.network.chat.Component.translatable("hudinfo.studio.examples.hint")
            : paged && selection==null ? net.minecraft.network.chat.Component.translatable("hudinfo.studio.examples.page") : contextCaption();
        int textY=dev.hudinfo.theme.NativeTypography.centeredY(font,top-captionHeight,captionHeight-1);
        graphics.text(font,font.plainSubstrByWidth(caption.getString(),Math.max(1,Math.min(width,totalWidth-nav)-14)),left+7,textY,chrome.text,false);
        if(paged)graphics.text(font,exampleNumber,left+totalWidth-(nav+font.width(exampleNumber))/2,textY,chrome.text,false);

    }

    dev.hudinfo.hud.HudGeometry.Bounds selectedGeometry(){
        var nativePart=studio.nativePreviewOwner();
        if(nativePart!=null)return nativeBounds.get(nativePart);
        String id=studio.canvasSelection();return id==null||plan==null||!plan.visible().contains(id)?null:plan.bounds(id);
    }
    private dev.hudinfo.hud.HudGeometry.Bounds hotbarGeometry(){
        if(studio.nativeCanvasSelection()==dev.hudinfo.vanilla.VanillaPart.HOTBAR)return null;
        var config=studio.canvasDraft();var part=dev.hudinfo.vanilla.VanillaPart.HOTBAR;var options=dev.hudinfo.vanilla.VanillaOptions.read(config,part);
        if(dev.hudinfo.vanilla.PresentationVisibility.hidden(config,part)||options.enabled()&&!options.visible())return null;
        return dev.hudinfo.vanilla.VanillaPreview.bounds(studio.app.vanillaHud(),part,config,studio.gameWidth(),studio.gameHeight(),studio.demoCanvas());
    }
    record Placement(String id,dev.hudinfo.vanilla.VanillaPart part,int width,int height,boolean demo,
            dev.hudinfo.hud.HudGeometry.Bounds before,dev.hudinfo.hud.HudGeometry.Bounds after) {
        boolean matches(StudioScreen studio){
            return width==studio.gameWidth() && height==studio.gameHeight() && demo==studio.demoCanvas()
                && part==studio.nativeCanvasSelection() && java.util.Objects.equals(id,studio.canvasSelection());
        }
    }

    /** Measure against all eligible peers even when the focused canvas hides them, or when the
     * inspector occupies the entire viewport. This operation does not change any layout. */
    static Placement propose(StudioScreen studio){
        int width=studio.gameWidth(),height=studio.gameHeight();
        String id=studio.canvasSelection();
        var part=studio.nativeCanvasSelection();
        if(part==null && (id==null || !studio.supportsPlacement(id)))return null;
        if(studio.canvasLocked(part==null?id:part.id))return null;
        var config=studio.canvasDraft();
        boolean demo=studio.demoCanvas();
        var current=studio.app.hud().studioPlan(config,width,height,dev.hudinfo.studio.DemoContext.ALL,demo,demo,true);
        var desired=part==null ? current.bounds(id) :
            dev.hudinfo.vanilla.VanillaPreview.bounds(studio.app.vanillaHud(),part,config,width,height,demo);
        if(desired==null||part==null&&!current.visible().contains(id))return null;
        var blocked=new java.util.ArrayList<dev.hudinfo.hud.HudGeometry.Bounds>();
        for(var region:current.nativeRegions())if(part==null||!region.equals(desired))blocked.add(region);
        for(var other:dev.hudinfo.vanilla.VanillaPart.values())if(other!=part){
            var region=studio.app.vanillaHud().reservedBounds(other,width,height);
            if(region!=null)blocked.add(region);
        }
        for(String peer:current.visible())if(!peer.equals(id)){
            var region=current.bounds(peer);
            if(region!=null)blocked.add(region);
        }
        var proposed=dev.hudinfo.hud.HudLayoutPlan.touchesNative(desired,blocked)
            ? dev.hudinfo.hud.HudLayoutPlan.nearestClear(desired,blocked,width,height) : desired;
        return proposed==null?null:new Placement(id,part,width,height,demo,desired,proposed);
    }
    private static boolean overlaps(dev.hudinfo.hud.HudGeometry.Bounds a,dev.hudinfo.hud.HudGeometry.Bounds b){return a!=null&&b!=null&&dev.hudinfo.studio.PanelPolicy.overlaps(a,b);}
    String spatialKey(){
        var b=selectedGeometry();if(b==null)return "";int w=studio.gameWidth(),h=studio.gameHeight();
        if(b.x()<0||b.y()<0||b.x()+b.width()>w+.01||b.y()+b.height()>h+.01)return "hudinfo.studio.spatial.outside";
        var part=studio.nativePreviewOwner();var nativeOptions=part==null?null:dev.hudinfo.vanilla.VanillaOptions.read(studio.canvasDraft(),part);
        var layout=part==null?studio.canvasDraft().module(studio.canvasSelection()).layout:nativeOptions.positioned()?nativeOptions.layout():null;
        var position=part==null?dev.hudinfo.config.SharedTargetPlacement.position(studio.canvasDraft(),studio.canvasSelection()):layout;
        if(layout!=null&&dev.hudinfo.hud.HudGeometry.constrained(layout,position,b,w,h))return "hudinfo.studio.spatial.fitted";
        if(overlaps(b,hotbarGeometry()))return part!=null&&nativeOptions.positioned()?"hudinfo.studio.spatial.manual_hotbar":"hudinfo.studio.spatial.hotbar";
        if(plan!=null){
            var selected=studio.canvasSelection();
            for(String id:plan.visible())if(!id.equals(selected)&&overlaps(b,plan.bounds(id)))return "hudinfo.studio.spatial.overlap";
        }
        return "";
    }
    private String lastSpatialKey="";private net.minecraft.locale.Language spatialLanguage;private net.minecraft.network.chat.Component spatialCaption;
    /** Limitation stays first. Spatial facts are informational; no automatic movement or config writes. */
    net.minecraft.network.chat.Component contextCaption(){
        var caption=studio.canvasCaption();String key=spatialKey();var language=net.minecraft.locale.Language.getInstance();
        if(!key.isEmpty()){
            if(spatialCaption==null||!key.equals(lastSpatialKey)||spatialLanguage!=language){lastSpatialKey=key;spatialLanguage=language;spatialCaption=net.minecraft.network.chat.Component.translatable(key);}
            caption=spatialCaption.copy().append(" · ").append(caption);
        }
        return !studio.demoCanvas()&&dev.hudinfo.vanilla.StudioNativeProjection.limited()
            ?net.minecraft.network.chat.Component.translatable("hudinfo.studio.projection_limit").append(" · ").append(caption):caption;
    }

    dev.hudinfo.notification.NativeNotifications.Box toastArea(double w,double h) {
        if (width<totalWidth && totalWidth-width>=w+8 && height>=h+8)
            return new dev.hudinfo.notification.NativeNotifications.Box(left+width+4,top+4,w,h);
        return width>=w+8 && height>=h+8
            ?new dev.hudinfo.notification.NativeNotifications.Box(left+4,top+height-h-4,w,h):null;
    }
    double projectedFraction(String id){var b=plan==null?null:plan.bounds(id);return b==null?0:Math.max(b.width()*zoom()/width,b.height()*zoom()/viewHeight());}
    double[] componentCenter(String id) {
        if (plan == null || plan.bounds(id) == null) return null;
        var bounds = plan.bounds(id);
        return new double[]{x() + (bounds.x() + bounds.width() * .5) * zoom(),
            y() + (bounds.y() + bounds.height() * .5) * zoom()};
    }

    private boolean resizableSelection() {
        if (studio.readOnlyCanvas()) return false;
        var part = studio.nativeCanvasSelection();
        if (part != null)
            return part == studio.nativePreviewOwner() && !nativeLinked(part) && !studio.canvasLocked(part.id);
        var id = studio.canvasSelection();
        return id != null && !studio.canvasLocked(id);
    }

    boolean click(MouseButtonEvent event) {
        if(event.button()==InputConstants.MOUSE_BUTTON_MIDDLE&&contains(event.x(),event.y())){
            panning=true;panX=event.x();panY=event.y();panCenterX=studio.canvasCenterX();panCenterY=studio.canvasCenterY();return true;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !contains(event.x(), event.y()) || plan == null) return false;
        gestureView=viewport();double x = logicalX(event.x()), y = logicalY(event.y());
        var selection = selectedGeometry();
        if (selection != null && resizableSelection()
                && StudioCanvasTools.project(gestureView, selection).onHandle(event.x(), event.y())) {
            resizeX = x;
            resizeY = y;
            resizeWidth = selection.width();
            resizeHeight = selection.height();
            var part = studio.nativeCanvasSelection();
            if (part == null) {
                drag = studio.canvasSelection();
                resizing = true;
                baseScale = studio.draft.module(drag).layout.scale;
            } else {
                nativeDrag = part;
                nativeResizing = true;
                baseScale = dev.hudinfo.vanilla.VanillaOptions.read(studio.draft, part).scale();
            }
            studio.beginCanvasGesture();
            return true;
        }
        for (var element : plan.order().reversed()) {
            if (selectPanel(element.id(), x, y)) return true;
        }
        var parts = dev.hudinfo.vanilla.VanillaPart.values();
        for (int index = parts.length - 1; index >= 0; index--) {
            var part = parts[index];
            var bounds = nativeBounds.get(part);
            if (bounds == null || !viewport().selectable(x,y,bounds.x(),bounds.y(),bounds.width(),bounds.height())) continue;
            studio.selectHudCanvas("native." + part.id);
            if(part==dev.hudinfo.vanilla.VanillaPart.HEALTH)
                childFocus=studio.app.vanillaHud().status().characterChild(studio.canvasDraft(),x,y,studio.gameWidth(),studio.gameHeight(),studio.demoCanvas());
            if (studio.canvasLocked(part.id) || nativeLinked(part)) return true;
            nativeDrag = part;
            grabX = x - bounds.x();
            grabY = y - bounds.y();
            studio.beginCanvasGesture();
            return true;
        }
        return false;
    }

    private boolean selectPanel(String id, double x, double y) {
        var bounds = plan.bounds(id);
        if (bounds == null || !plan.visible().contains(id) || !viewport().selectable(x,y,bounds.x(),bounds.y(),bounds.width(),bounds.height())) return false;
        boolean selected = id.equals(studio.canvasSelection());
        if(selected&&dev.hudinfo.menu.MenuOptions.isMenu(id)){var element=studio.app.hud().elements().stream().filter(e->e.id().equals(id)).map(e->(dev.hudinfo.menu.MenuPreview)e).findFirst().orElseThrow();if(element.plan()!=null)for(var box:element.plan().boxes())if(x>=bounds.x()+box.x()*bounds.scale()&&x<bounds.x()+(box.x()+box.width())*bounds.scale()&&y>=bounds.y()+box.y()*bounds.scale()&&y<bounds.y()+(box.y()+box.height())*bounds.scale()){studio.selectMenuRole(id,box.role());if(dev.hudinfo.HudInfoClient.instance().themes().menu(studio.draft,id).text("arrangement").equals("CUSTOM")){menuButton=box.role();menuButtonX=box.x();menuButtonY=box.y();menuStartX=x;menuStartY=y;}break;}}
        studio.selectHudCanvas("component." + id);
        if (!studio.canvasLocked(id)) {
            drag = id;
            grabX = x - bounds.x();
            grabY = y - bounds.y();
            studio.beginCanvasGesture();
        }
        return true;
    }

    private boolean nativeLinked(dev.hudinfo.vanilla.VanillaPart part) {
        return part == dev.hudinfo.vanilla.VanillaPart.LEVEL
            && !dev.hudinfo.vanilla.StatusOptions.read(studio.draft, part).custom()
            && studio.app.vanillaHud() != null && !studio.app.vanillaHud().independentLevel();
    }

    boolean drag(MouseButtonEvent event) {
        if(panning&&event.button()==InputConstants.MOUSE_BUTTON_MIDDLE){
            studio.setManualCanvasView(studio.canvasMagnification(),panCenterX-(event.x()-panX)/zoom(),panCenterY-(event.y()-panY)/zoom());return true;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || plan == null) return false;
        if (nativeDrag != null) {
            if(nativeResizing){double dx=(logicalX(event.x())-resizeX)/Math.max(1,resizeWidth),dy=(logicalY(event.y())-resizeY)/Math.max(1,resizeHeight);double delta=Math.abs(dx)>=Math.abs(dy)?dx:dy;
                return studio.editCanvas(()->{var o=dev.hudinfo.vanilla.VanillaOptions.read(studio.draft,nativeDrag);new dev.hudinfo.vanilla.VanillaOptions(true,o.visible(),o.positioned(),o.anchor(),o.x(),o.y(),Math.clamp(baseScale*(1+delta),.5,3)).write(studio.draft,nativeDrag);studio.invalidateHudPlan();return true;});}
            return moveNative(event);
        }
        if (drag == null) return false;
        var bounds = plan.bounds(drag);
        if (bounds == null) return true;
        if(menuButton!=null){return studio.editCanvas(()->{var local=dev.hudinfo.menu.MenuOptions.button(studio.draft,drag,menuButton,true);local.addProperty("x",menuButtonX+(logicalX(event.x())-menuStartX)/bounds.scale());local.addProperty("y",menuButtonY+(logicalY(event.y())-menuStartY)/bounds.scale());studio.invalidateHudPlan();return true;});}
        if (resizing) {
            double dx = (logicalX(event.x()) - resizeX) / Math.max(1, resizeWidth);
            double dy = (logicalY(event.y()) - resizeY) / Math.max(1, resizeHeight);
            double delta = Math.abs(dx) >= Math.abs(dy) ? dx : dy;
            return studio.editCanvas(() -> {
                studio.draft.module(drag).layout.scale = Math.clamp(baseScale * (1 + delta), .5, 3);
                studio.invalidateHudPlan();
                return true;
            });
        }
        var locked = lockedCards();
        Integer group=studio.draft.module(drag).layout.group;
        var ignored=new java.util.HashSet<String>();for(String id:plan.positions().keySet())if(!plan.visible().contains(id)||id.equals(drag)||group!=null&&group>0&&group.equals(studio.draft.module(id).layout.group)&&!locked.contains(id))ignored.add(id);
        var snapped=StudioCanvasTools.snap(logicalX(event.x())-grabX,logicalY(event.y())-grabY,bounds,plan.positions(),ignored,studio.gameWidth(),studio.gameHeight(),studio.canvasGrid());
        double x=snapped.x(),y=snapped.y();guideX=snapped.guideX();guideY=snapped.guideY();
        studio.editCanvas(() -> {
            var actual = PanelPolicy.moveGroup(studio.draft, drag, plan.positions(), x-bounds.x(), y-bounds.y(),
                    studio.gameWidth(), studio.gameHeight(), locked, group, statusGroup(group, null));
            if(Math.abs(actual[0]-(x-bounds.x()))>.01)guideX=null;
            if(Math.abs(actual[1]-(y-bounds.y()))>.01)guideY=null;
            studio.invalidateHudPlan();
            return true;
        });
        return true;
    }

    private java.util.Set<String> lockedCards() {
        var locked = new java.util.HashSet<String>();
        for (String id : plan.positions().keySet()) if (studio.canvasLocked(id)) locked.add(id);
        return locked;
    }

    private java.util.List<PanelPolicy.Companion> statusGroup(Integer group, VanillaPart grabbed) {
        if (group == null || group <= 0) return java.util.List.of();
        var members = new java.util.ArrayList<PanelPolicy.Companion>();
        var config = studio.draft;
        for (var part : VanillaPart.values()) {
            // A boss bar, chat or TAB group shares colors only. A composed status has no separate position.
            if (!dev.hudinfo.vanilla.StatusOptions.supported(part) || studio.canvasLocked(part.id)) continue;
            var section = dev.hudinfo.vanilla.StatusOptions.section(config, part);
            if (section == null || !section.has("layout")
                    || dev.hudinfo.vanilla.StatusOptions.read(config, part).group() != group
                    || nativeLinked(part) || VanillaPreview.replacedByComposition(config, part)) continue;
            var bounds = nativeBounds.get(part);
            // Focus and Demo pages only restrict drawing. A partner can live on another page.
            if (bounds == null && part != grabbed)
                bounds = VanillaPreview.bounds(studio.app.vanillaHud(), part, config,
                        studio.gameWidth(), studio.gameHeight(), studio.demoCanvas());
            if (bounds == null) continue;
            var options = dev.hudinfo.vanilla.VanillaOptions.read(config, part);
            var layout = options.layout();
            members.add(new PanelPolicy.Companion(bounds, layout, () -> options.positioned(layout).write(config, part)));
        }
        return members;
    }

    private boolean moveNative(MouseButtonEvent event) {
        var bounds = nativeBounds.get(nativeDrag);
        if (bounds == null) return true;
        return studio.editCanvas(() -> {
            double x = snap(logicalX(event.x()) - grabX);
            double y = snap(logicalY(event.y()) - grabY);
            int group = dev.hudinfo.vanilla.StatusOptions.supported(nativeDrag)
                    ? dev.hudinfo.vanilla.StatusOptions.read(studio.draft, nativeDrag).group() : 0;
            if (group > 0) {
                PanelPolicy.moveGroup(studio.draft, null, plan.positions(), x-bounds.x(), y-bounds.y(),
                        studio.gameWidth(), studio.gameHeight(), lockedCards(), group, statusGroup(group, nativeDrag));
            } else {
                var options = dev.hudinfo.vanilla.VanillaOptions.read(studio.draft, nativeDrag);
                var layout = options.layout();
                dev.hudinfo.hud.HudGeometry.move(layout, bounds, x, y, studio.gameWidth(), studio.gameHeight());
                options.positioned(layout).write(studio.draft, nativeDrag);
            }
            studio.invalidateHudPlan();
            return true;
        });
    }

    boolean dragging() { return panning || drag != null || nativeDrag != null; }

    boolean release(MouseButtonEvent event) {
        if(panning&&event.button()==InputConstants.MOUSE_BUTTON_MIDDLE){panning=false;return true;}
        if (drag == null && nativeDrag == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        drag = null;
        guideX=guideY=null;
        menuButton = null;
        nativeDrag = null;
        nativeResizing = false;
        resizing = false;
        studio.finishCanvasGesture();gestureView=null;
        if(childFocus!=null){studio.focusNativeChild(childFocus);childFocus=null;}
        return true;
    }

    boolean scroll(double x, double y, double amount) {
        if (amount == 0 || !contains(x, y)) return false;
        adjustZoom(Math.pow(1.12, amount));
        return true;
    }

    private double snap(double value) { return studio.canvasGrid() ? Math.round(value / 8) * 8 : value; }
    private boolean contains(double x, double y) {
        return x >= left && x < left + width && y >= top && y < top + viewHeight();
    }
}
