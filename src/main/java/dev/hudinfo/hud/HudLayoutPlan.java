package dev.hudinfo.hud;

import dev.hudinfo.module.HudElement;
import dev.hudinfo.studio.PanelPolicy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Resolved HUD geometry. Canvas draw, hit testing and outlines use the same bounds. */
public record HudLayoutPlan(List<HudElement> order, Map<String, HudGeometry.Bounds> positions,
                            List<HudGeometry.Bounds> nativeRegions, Set<String> visible,
                            Map<String, Reason> diagnostics) {
    public enum Reason { NATIVE_COLLISION, PRIORITY_COLLISION, OUTSIDE_VIEWPORT, TARGET_OWNED }

    public HudLayoutPlan {
        order = List.copyOf(order);
        positions = Map.copyOf(positions);
        nativeRegions = List.copyOf(nativeRegions);
        visible = Set.copyOf(visible);
        diagnostics = Map.copyOf(diagnostics);
    }

    public HudGeometry.Bounds bounds(String id) { return positions.get(id); }

    static HudLayoutPlan editor(List<HudElement> order, Map<String, HudGeometry.Bounds> positions) {
        return new HudLayoutPlan(order, positions, List.of(), positions.keySet(), Map.of());
    }

    private record Cached(List<PanelPolicy.Panel> panels,List<HudGeometry.Bounds> nativeRegions,int width,int height,boolean opposingHands,HudLayoutPlan plan){}
    private static final java.util.ArrayDeque<Cached> CACHE=new java.util.ArrayDeque<>(8);
    static void clearCache(){CACHE.clear();}
    public static HudLayoutPlan gameplay(List<PanelPolicy.Panel> panels,List<HudGeometry.Bounds> nativeRegions,int width,int height){
        return gameplay(panels,nativeRegions,width,height,false);
    }
    static HudLayoutPlan gameplay(List<PanelPolicy.Panel> panels,List<HudGeometry.Bounds> nativeRegions,int width,int height,boolean opposingHands){
        for(var c:CACHE)if(c.width==width&&c.height==height&&c.opposingHands==opposingHands&&c.panels.equals(panels)&&c.nativeRegions.equals(nativeRegions))return c.plan;
        var plan=compute(panels,nativeRegions,width,height,opposingHands);
        if(CACHE.size()==8)CACHE.removeLast();CACHE.addFirst(new Cached(List.copyOf(panels),List.copyOf(nativeRegions),width,height,opposingHands,plan));return plan;
    }
    private static HudLayoutPlan compute(List<PanelPolicy.Panel> panels, List<HudGeometry.Bounds> nativeRegions,
                                         int width, int height, boolean opposingHands) {
        var positions = new LinkedHashMap<String, HudGeometry.Bounds>();
        var diagnostics = new LinkedHashMap<String, Reason>();
        var candidates = new ArrayList<PanelPolicy.Panel>();
        for (var panel : panels) positions.put(panel.id(), panel.bounds());
        for (var panel : panels) {
            var desired = panel.bounds();
            positions.put(panel.id(), desired);
            if (!inside(desired, width, height)) {
                diagnostics.put(panel.id(), Reason.OUTSIDE_VIEWPORT);
                continue;
            }
            var bounds = desired;
            var safetyRegions=new ArrayList<>(nativeRegions);
            if(dev.hudinfo.widget.WidgetOptions.custom(panel.id()))for(var peer:panels)if(!peer.id().equals(panel.id())){
                var peerBounds=positions.get(peer.id());if(inside(peerBounds,width,height))safetyRegions.add(peerBounds);
            }
            if (touchesNative(bounds, safetyRegions)) {
                diagnostics.put(panel.id(), touchesNative(bounds,nativeRegions)?Reason.NATIVE_COLLISION:Reason.PRIORITY_COLLISION);
                // Native protection must not move a card onto another card. Keep user-authored
                // overlaps unchanged; only this safety projection reserves peer positions.
                var obstacles = new ArrayList<>(nativeRegions);
                for (var peer : panels) {
                    var peerBounds = positions.get(peer.id());
                    if (!peer.id().equals(panel.id()) && inside(peerBounds, width, height))
                        obstacles.add(peerBounds);
                }
                bounds = nearestClear(desired, obstacles, width, height);
                if (bounds == null) continue;
                positions.put(panel.id(), bounds);
            }
            candidates.add(bounds == desired ? panel : new PanelPolicy.Panel(panel.id(), bounds, panel.context()));
        }
        if(opposingHands)separateHands(candidates,positions,nativeRegions,diagnostics,width,height);
        var visible = PanelPolicy.visible(candidates);
        for (var panel : candidates) if (!visible.contains(panel.id())) diagnostics.put(panel.id(), Reason.PRIORITY_COLLISION);
        return new HudLayoutPlan(List.of(), positions, nativeRegions, visible, diagnostics);
    }

    private static boolean clearCandidate(double x,double y,HudGeometry.Bounds d,List<HudGeometry.Bounds> regions,int width,int height){
        if(!(x>=0&&y>=0&&d.width()>0&&d.height()>0&&x+d.width()<=width&&y+d.height()<=height))return false;
        for(var r:regions)if(x<r.x()+r.width()+NATIVE_MARGIN&&r.x()-NATIVE_MARGIN<x+d.width()&&y<r.y()+r.height()+NATIVE_MARGIN&&r.y()-NATIVE_MARGIN<y+d.height())return false;
        return true;
    }
    // Project only after native and chat protection. Do not displace an unrelated
    // card or suppress either hand when no safe space remains.
    private static void separateHands(List<PanelPolicy.Panel> cards,Map<String,HudGeometry.Bounds> positions,
            List<HudGeometry.Bounds> reserved,Map<String,Reason> diagnostics,int width,int height){
        int main=-1,off=-1;
        for(int i=0;i<cards.size();i++){
            var card=cards.get(i);
            if(card.context().optional())continue;
            if(card.id().equals("equipment_main_hand"))main=i;
            if(card.id().equals("equipment_off_hand"))off=i;
        }
        if(main<0||off<0||!PanelPolicy.overlaps(cards.get(main).bounds(),cards.get(off).bounds()))return;
        for(int index:new int[]{off,main}){
            var card=cards.get(index);
            var obstacles=new ArrayList<>(reserved);
            for(var peer:cards)if(peer!=card)obstacles.add(peer.bounds());
            var clear=nearestClear(card.bounds(),obstacles,width,height);
            if(clear==null)continue;
            positions.put(card.id(),clear);
            cards.set(index,new PanelPolicy.Panel(card.id(),clear,card.context()));
            diagnostics.put(card.id(),Reason.PRIORITY_COLLISION);
            return;
        }
    }
    private static final int NATIVE_MARGIN = 4;

    static boolean inside(HudGeometry.Bounds b, int width, int height) {
        return b.x() >= 0 && b.y() >= 0 && b.width() > 0 && b.height() > 0
            && b.x() + b.width() <= width && b.y() + b.height() <= height;
    }

    public static boolean touchesNative(HudGeometry.Bounds panel, List<HudGeometry.Bounds> regions) {
        for (var region : regions) if (touchesNative(panel, region)) return true;
        return false;
    }

    static boolean touchesNative(HudGeometry.Bounds panel, HudGeometry.Bounds region) {
        return panel.x() < region.x() + region.width() + NATIVE_MARGIN
            && region.x() - NATIVE_MARGIN < panel.x() + panel.width()
            && panel.y() < region.y() + region.height() + NATIVE_MARGIN
            && region.y() - NATIVE_MARGIN < panel.y() + panel.height();
    }

    public static HudGeometry.Bounds nearestClear(HudGeometry.Bounds desired, List<HudGeometry.Bounds> regions,
                                                    int width, int height) {
        HudGeometry.Bounds best = null;
        double distance = Double.POSITIVE_INFINITY;
        // Try bounded edge projections. A panel that cannot fit safely yields for this frame.
        for (var region : regions) {
            for (int edge = 0; edge < 4; edge++) {
                double x = switch (edge) {
                    case 2 -> Math.floor(region.x() - NATIVE_MARGIN - desired.width());
                    case 3 -> Math.ceil(region.x() + region.width() + NATIVE_MARGIN);
                    default -> desired.x();
                };
                double y = switch (edge) {
                    case 0 -> Math.floor(region.y() - NATIVE_MARGIN - desired.height());
                    case 1 -> Math.ceil(region.y() + region.height() + NATIVE_MARGIN);
                    default -> desired.y();
                };
                double dx = x - desired.x(), dy = y - desired.y();
                double moved = dx * dx + dy * dy;
                if (moved >= distance) continue;
                if (clearCandidate(x,y,desired,regions,width,height)) {
                    best = new HudGeometry.Bounds(x,y,desired.width(),desired.height(),desired.scale());
                    distance = moved;
                }
            }
        }
        if (best != null || regions.size() > 128) return best;
        // A compact column may need both axes to clear a composite and its adjacent cards.
        // Run this bounded fallback only when every single-edge projection failed.
        var xs = new java.util.TreeSet<Double>();
        var ys = new java.util.TreeSet<Double>();
        xs.add(desired.x()); ys.add(desired.y());
        for (var region : regions) {
            xs.add(Math.floor(region.x() - NATIVE_MARGIN - desired.width()));
            xs.add(Math.ceil(region.x() + region.width() + NATIVE_MARGIN));
            ys.add(Math.floor(region.y() - NATIVE_MARGIN - desired.height()));
            ys.add(Math.ceil(region.y() + region.height() + NATIVE_MARGIN));
        }
        for (double x : xs) for (double y : ys) {
            double dx = x - desired.x(), dy = y - desired.y(), moved = dx * dx + dy * dy;
            if (moved >= distance) continue;
            if (clearCandidate(x,y,desired,regions,width,height)) {
                best = new HudGeometry.Bounds(x,y,desired.width(),desired.height(),desired.scale()); distance = moved;
            }
        }
        return best;
    }
}
