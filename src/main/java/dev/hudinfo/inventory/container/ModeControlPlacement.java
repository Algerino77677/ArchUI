package dev.hudinfo.inventory.container;

import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.Screen;

/** Places a mode control on the edge of the surface the player is looking at. */
public final class ModeControlPlacement {
    private static final int GAP = 8;
    private static final int MARGIN = 4;

    private ModeControlPlacement() {}

    /** Same resolved gameplay bounds used by HUD draw/hit testing, in native GUI coordinates. */
    public static java.util.List<Rect> hudRegions(Screen screen) {
        var client=dev.hudinfo.HudInfoClient.instance();
        if(client==null||net.minecraft.client.Minecraft.getInstance().level==null)return java.util.List.of();
        var result=new java.util.ArrayList<Rect>(dev.hudinfo.menu.MenuOwners.foreignAreas(screen));
        appendGameplayHud(result,screen,client);
        return java.util.List.copyOf(result);
    }

    /** Append only render reservations. Foreign input owners stay outside this range. */
    static void appendGameplayHud(java.util.List<Rect> result,Screen screen,dev.hudinfo.HudInfoClient client) {
        var plan=client.hud().lastPlan();
        for(var id:plan.visible()){var b=plan.bounds(id);if(b!=null)addHud(result,b);}
        for(var part:dev.hudinfo.vanilla.VanillaPart.values()){
            var b=client.vanillaHud().reservedBounds(part,screen.width,screen.height);if(b!=null)addHud(result,b);
        }
        var chat=dev.hudinfo.chat.ChatPresentation.reservedBounds();if(chat!=null)addHud(result,chat);
        for(var b:dev.hudinfo.notification.NativeNotifications.fixedMenuReservations(screen.width))addHud(result,new dev.hudinfo.hud.HudGeometry.Bounds(b.x(),b.y(),b.width(),b.height(),1));
    }
    private static void addHud(java.util.List<Rect> result,dev.hudinfo.hud.HudGeometry.Bounds b){
        if(b.width()>0&&b.height()>0)result.add(new Rect((int)Math.floor(b.x())-4,(int)Math.floor(b.y())-4,
            (int)Math.ceil(b.x()+b.width())-(int)Math.floor(b.x())+8,(int)Math.ceil(b.y()+b.height())-(int)Math.floor(b.y())+8));
    }
    public static boolean clearHud(Screen screen,Rect box){if(dev.hudinfo.menu.MenuOwners.foreignUnknown(screen))return false;for(var r:hudRegions(screen))if(r.intersects(box))return false;return true;}


    /** Keep a full current-mode label accessible when the requested decorative scale cannot fit. */
    public static Rect findMode(Screen screen,Rect surface,ContainerPresentationController.Mode mode,double scale,double x,double y,Predicate<Rect> safe){
        int maximum=PresentationSwitchButton.labelWidth();
        var full=find(screen,surface,Math.max(maximum,(int)Math.round(maximum*scale)),Math.max(16,(int)Math.round(20*scale)),x,y,safe);
        if(full!=null)return full;
        int width=PresentationSwitchButton.labelWidth(mode);
        return find(screen,surface,width,Math.max(20,dev.hudinfo.theme.NativeTypography.lineHeight(dev.hudinfo.theme.NativeTypography.font())+6),x,y,safe);
    }

    public static Rect find(Screen screen, Rect surface, int width, int height, double offsetX, double offsetY,
                            Predicate<Rect> safe) {
        if(dev.hudinfo.menu.MenuOwners.foreignUnknown(screen))return null;
        var hud=hudRegions(screen);
        var recipe=dev.hudinfo.recipe.RecipeViewer.reservedAreas();
        Predicate<Rect> available=box->hud.stream().noneMatch(box::intersects)&&recipe.stream().noneMatch(box::intersects)&&safe.test(box);
        int right = surface.x() + surface.width();
        int bottom = surface.y() + surface.height();
        int dx = (int)Math.round(offsetX * (screen.width - 8));
        int dy = (int)Math.round(offsetY * (screen.height - 8));
        int[] xs = {right + GAP, surface.x() - width - GAP, right - width, right - width};
        int[] ys = {surface.y(), surface.y(), surface.y() - height - GAP, bottom + GAP};
        for (int attempt = 0; attempt < (dx == 0 && dy == 0 ? 1 : 2); attempt++) {
            for (int edge = 0; edge < xs.length; edge++) {
                var box = new Rect(xs[edge] + (attempt == 0 ? dx : 0), ys[edge] + (attempt == 0 ? dy : 0), width, height);
                if (box.x() >= MARGIN && box.y() >= MARGIN && box.x() + width <= screen.width - MARGIN
                    && box.y() + height <= screen.height - MARGIN
                    && !box.intersects(surface) && near(box, surface) && available.test(box)) return box;
            }
        }
        for(int y=surface.y();y+height<=surface.y()+surface.height();y+=Math.max(4,height+4)){
            for(int x:new int[]{right+GAP,surface.x()-width-GAP}){
                var box=new Rect(x,y,width,height);
                if(box.x()>=MARGIN&&box.y()>=MARGIN&&box.x()+width<=screen.width-MARGIN&&box.y()+height<=screen.height-MARGIN&&available.test(box))return box;
            }
        }
        for(int x=right-width;x>=surface.x();x-=Math.max(4,width+4)){
            for(int y:new int[]{surface.y()-height-GAP,bottom+GAP}){
                var box=new Rect(x,y,width,height);
                if(box.x()>=MARGIN&&box.y()>=MARGIN&&box.x()+width<=screen.width-MARGIN&&box.y()+height<=screen.height-MARGIN&&available.test(box))return box;
            }
        }
        // Exact obstacle edges recover narrow free lanes that a coarse viewport lattice can miss.
        var obstacles=new java.util.ArrayList<Rect>(hud);obstacles.addAll(recipe);obstacles.add(surface);
        for(var child:screen.children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget widget&&widget.visible&&!(child instanceof PresentationSwitchButton))obstacles.add(new Rect(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight()));
        var edgeX=new java.util.LinkedHashSet<Integer>();var edgeY=new java.util.LinkedHashSet<Integer>();
        edgeX.add(MARGIN);edgeX.add(screen.width-width-MARGIN);edgeY.add(MARGIN);edgeY.add(screen.height-height-MARGIN);
        for(var obstacle:obstacles){edgeX.add(obstacle.x()+obstacle.width()+MARGIN);edgeX.add(obstacle.x()-width-MARGIN);edgeY.add(obstacle.y()+obstacle.height()+MARGIN);edgeY.add(obstacle.y()-height-MARGIN);}
        for(int y:edgeY)for(int x:edgeX){var box=new Rect(x,y,width,height);if(x>=MARGIN&&y>=MARGIN&&x+width<=screen.width-MARGIN&&y+height<=screen.height-MARGIN&&!box.intersects(surface)&&available.test(box))return box;}
        // Last resort uses the same obstacles across the whole viewport, not one GUI-specific offset.
        // If no rectangle fits, existing native mode key/Studio routes remain available.
        for(int y=MARGIN;y+height<=screen.height-MARGIN;y+=Math.max(4,height+4))
            for(int x=MARGIN;x+width<=screen.width-MARGIN;x+=Math.max(4,width/3)){
                var box=new Rect(x,y,width,height);
                if(!box.intersects(surface)&&available.test(box))return box;
            }
        return null;
    }

    private static boolean near(Rect box, Rect surface) {
        int horizontal = Math.max(surface.x() - box.x() - box.width(), box.x() - surface.x() - surface.width());
        int vertical = Math.max(surface.y() - box.y() - box.height(), box.y() - surface.y() - surface.height());
        return horizontal <= GAP * 2 && vertical <= GAP * 2;
    }
}
