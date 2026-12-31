package dev.hudinfo.studio;

import dev.hudinfo.config.HudConfig;
import dev.hudinfo.hud.HudGeometry;
import java.util.*;

/** Only explicitly optional own panels yield space. Native renderers never enter this policy. */
public final class PanelPolicy {
    private PanelPolicy(){}
    public record Panel(String id,HudGeometry.Bounds bounds,ContextRule context){}
    public static boolean overlaps(HudGeometry.Bounds a,HudGeometry.Bounds b){return a.x()<b.x()+b.width()&&b.x()<a.x()+a.width()&&a.y()<b.y()+b.height()&&b.y()<a.y()+a.height();}
    public static Set<String> visible(List<Panel> panels){
  // Required cards retain their authored overlap. Optional cards yield to all
  // required occupants, then compete by priority and stable component ID.
  // Drawing order (including zIndex) must not choose a different winner.
  var ordered=new ArrayList<>(panels);
  ordered.sort(Comparator.comparing((Panel p) -> p.context.optional())
          .thenComparing(p -> p.context.priority(), Comparator.reverseOrder())
          .thenComparing(Panel::id));
        var kept=new ArrayList<Panel>();var result=new LinkedHashSet<String>();
        for(var p:ordered){boolean blocked=p.context.optional()&&kept.stream().anyMatch(k->overlaps(p.bounds,k.bounds));if(!blocked){kept.add(p);result.add(p.id);}}
        return result;
    }
    /** One bounded group drag; clamp a shared delta so relative placement is preserved at screen edges. */
    public static void moveGroup(HudConfig config,String selected,Map<String,HudGeometry.Bounds> boxes,double dx,double dy,int width,int height){
        moveGroup(config,selected,boxes,dx,dy,width,height,Set.of());
    }
    /** Editor locks exclude companions;the original runtime/group contract remains the default. */
    public static double[] moveGroup(HudConfig config,String selected,Map<String,HudGeometry.Bounds> boxes,double dx,double dy,int width,int height,Set<String> locked){
        if (locked.contains(selected) || !boxes.containsKey(selected)) return new double[]{0,0};
        return moveGroup(config, selected, boxes, dx, dy, width, height, locked,
                config.module(selected).layout.group, List.of());
    }

    /** An independently positioned status. The editor supplies its measured bounds and adapter writer. */
    public record Companion(HudGeometry.Bounds bounds, HudConfig.Layout layout, Runnable commit) {}

    /** A null primary panel means the pointer grabbed a status in companions. Both kinds
     * must agree on a single admissible displacement before any position is written. */
    public static double[] moveGroup(HudConfig config, String selected, Map<String,HudGeometry.Bounds> boxes,
            double dx, double dy, int width, int height, Set<String> locked, Integer group, List<Companion> companions) {
        if (selected == null ? companions.isEmpty() : locked.contains(selected) || !boxes.containsKey(selected))
            return new double[]{0,0};
        var members = new ArrayList<String>();
        if (selected != null) members.add(selected);
        // Coalesce the common target position. Never overwrite its dormant per-card offsets.
        boolean shared = selected != null && dev.hudinfo.config.SharedTargetPlacement.active(config, selected);
        if (group != null && group > 0) {
            for (String id : new TreeSet<>(boxes.keySet())) {
                if (id.equals(selected) || locked.contains(id) || !group.equals(config.module(id).layout.group)) continue;
                if (dev.hudinfo.config.SharedTargetPlacement.active(config,id)) {
                    if (shared) continue;
                    shared=true;
                }
                members.add(id);
            }
        }
        double minX=Double.NEGATIVE_INFINITY,maxX=Double.POSITIVE_INFINITY,minY=minX,maxY=maxX;
        var limits = new ArrayList<HudGeometry.Bounds>(members.size()+companions.size());
        for (var id : members) limits.add(boxes.get(id));
        for (var other : companions) limits.add(other.bounds());
        for (var b : limits) {
            minX=Math.max(minX,-b.x());
            maxX=Math.min(maxX,width-b.x()-b.width());
            minY=Math.max(minY,-b.y());
            maxY=Math.min(maxY,height-b.y()-b.height());
        }
        dx=minX<=maxX?Math.clamp(dx,minX,maxX):0;
        dy=minY<=maxY?Math.clamp(dy,minY,maxY):0;
        if (Math.abs(dx)<1e-8 && Math.abs(dy)<1e-8) return new double[]{0,0};
        for (String id:members) {
            var b=boxes.get(id);
            var layout=dev.hudinfo.config.SharedTargetPlacement.position(config,id);
            HudGeometry.move(layout,b,b.x()+dx,b.y()+dy,width,height);
            if (dev.hudinfo.config.SharedTargetPlacement.active(config,id))
                dev.hudinfo.config.SharedTargetPlacement.write(config,layout);
        }
        for (var other : companions) {
            var b = other.bounds();
            HudGeometry.move(other.layout(), b, b.x()+dx, b.y()+dy, width, height);
            other.commit().run();
        }
        return new double[]{dx,dy};
    }
}
