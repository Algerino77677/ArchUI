package dev.hudinfo.hud;

import dev.hudinfo.config.PointerOptions;
import dev.hudinfo.theme.ThemeStyle;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Set;

public final class CrosshairStyle {
    private static final Set<EntityType<?>> LIVESTOCK = Set.of(EntityTypes.COW, EntityTypes.PIG, EntityTypes.SHEEP,
        EntityTypes.CHICKEN, EntityTypes.MOOSHROOM, EntityTypes.RABBIT);
    public static final boolean FOREIGN = java.util.stream.Stream.of("dynamiccrosshair", "easycrosshair")
        .anyMatch(FabricLoader.getInstance()::isModLoaded);

    private CrosshairStyle() {}

    public enum TargetKind { NONE, PEACEFUL, HOSTILE, NEUTRAL, PLAYER, BLOCK }
    public static TargetKind kind(Entity target) {
        if(target==null||!target.isAlive())return TargetKind.NONE;
        if(target instanceof net.minecraft.world.entity.player.Player)return TargetKind.PLAYER;
        if(LIVESTOCK.contains(target.getType()))return TargetKind.PEACEFUL;
        if(target instanceof Enemy&&!(target instanceof net.minecraft.world.entity.NeutralMob)
            &&net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace().equals("minecraft"))return TargetKind.HOSTILE;
        return TargetKind.NEUTRAL;
    }
    public static TargetKind liveKind() {
        var client=Minecraft.getInstance();if(client.level==null||client.player==null)return TargetKind.NONE;var hit=client.hitResult;
        if(hit instanceof EntityHitResult e)return kind(e.getEntity());
        if(hit instanceof net.minecraft.world.phys.BlockHitResult b&&hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK&&client.level!=null&&client.level.hasChunkAt(b.getBlockPos())){
            var block=client.level.getBlockState(b.getBlockPos()).getBlock();
            if(block instanceof net.minecraft.world.level.block.AbstractChestBlock<?>||block instanceof net.minecraft.world.level.block.AbstractFurnaceBlock||block instanceof net.minecraft.world.level.block.CraftingTableBlock||block instanceof net.minecraft.world.level.block.BrewingStandBlock)return TargetKind.BLOCK;
        }
        return TargetKind.NONE;
    }
    public static String color(PointerOptions o,Entity target){return tint(o,kind(target));}
    private static String tint(PointerOptions o,TargetKind kind){
        if(!o.contextual())return o.color();
        return switch(kind){case PEACEFUL->o.friendly();case HOSTILE->o.hostile();case NEUTRAL->o.neutral();case PLAYER->o.player();case BLOCK->o.block();default->o.color();};
    }
    public static boolean drawLive(GuiGraphicsExtractor g,int x,int y,PointerOptions o){
        if(FOREIGN)return false;if(!o.visible())return true;if(o.shape()==PointerOptions.Shape.VANILLA)return false;
        var window=Minecraft.getInstance().getWindow();
        float scale=window.getGuiScale();
        // The native odd-sized sprite origin is integer-rounded and is not the framebuffer aim point.
        float cx=window.getWidth()/(2f*scale),cy=window.getHeight()/(2f*scale);
        var kind=liveKind();drawCentered(g,cx,cy,o,tint(o,kind));
        if(o.contextual()&&o.contextMarks()){
            g.pose().pushMatrix();try{g.pose().translate(cx-.5f,cy-.5f);mark(g,0,0,o,kind);}finally{g.pose().popMatrix();}
        }
        return true;
    }
    /** Shared exact aim point for live HUD and Studio projection; existing shape geometry is unchanged. */
    public static void drawCentered(GuiGraphicsExtractor g,float cx,float cy,PointerOptions o,String color){
        g.pose().pushMatrix();try{g.pose().translate(cx-.5f,cy-.5f);draw(g,0,0,o,color);}finally{g.pose().popMatrix();}
    }
    public static void drawActual(GuiGraphicsExtractor g,int x,int y,PointerOptions o){
        var kind=liveKind();draw(g,x,y,o,tint(o,kind));
        if(o.contextual()&&o.contextMarks())mark(g,x,y,o,kind);
    }
    private static final int[][][] MARKS={new int[0][],{{0,-2},{0,2}},{{0,-2},{-1,0},{0,0},{1,0},{-2,2},{-1,2},{0,2},{1,2},{2,2}},{{-1,0},{0,0},{1,0}},{{0,-2},{-1,-1},{1,-1},{-2,0},{2,0},{-1,1},{1,1},{0,2}},{{-1,-1},{-1,0},{-1,1},{0,1},{1,1}}};
    /** Non-color target cue stays beside the crosshair, away from the native attack indicator below. */
    public static void mark(GuiGraphicsExtractor g,int x,int y,PointerOptions o,TargetKind kind){
        if(kind==TargetKind.NONE)return;int cx=x-(int)Math.round(6*o.size())-6,cy=y;
        int[][] cells=MARKS[kind.ordinal()];
        int edge=ThemeStyle.argb("000000",o.opacity()),fill=ThemeStyle.argb("FFFFFF",o.opacity());
        if(o.outline())for(var c:cells)g.fill(cx+c[0]-1,cy+c[1]-1,cx+c[0]+2,cy+c[1]+2,edge);
        for(var c:cells)g.fill(cx+c[0],cy+c[1],cx+c[0]+1,cy+c[1]+1,fill);
    }

    public static void draw(GuiGraphicsExtractor g, int x, int y, PointerOptions o, String color) {
        if(o.shape()==PointerOptions.Shape.CROSS||o.shape()==PointerOptions.Shape.T){
            var plan=CrosshairGeometry.resolve(o.shape(),o.size(),o.thickness(),o.gap(),o.outline());
            g.pose().pushMatrix();try{g.pose().translate(x+.5f,y+.5f);
                if(o.outline())for(var box:plan.boxes())drawBox(g,box,1,ThemeStyle.argb("000000",o.opacity()));
                for(var box:plan.boxes())drawBox(g,box,0,ThemeStyle.argb(color,o.opacity()));
            }finally{g.pose().popMatrix();}return;
        }
        if(o.shape()==PointerOptions.Shape.DOT){int diameter=Math.max(1,(int)Math.round(o.thickness()*o.size()));g.pose().pushMatrix();try{g.pose().translate(x+.5f-diameter/2f,y+.5f-diameter/2f);if(o.outline())g.fill(-1,-1,diameter+1,diameter+1,ThemeStyle.argb("000000",o.opacity()));g.fill(0,0,diameter,diameter,ThemeStyle.argb(color,o.opacity()));}finally{g.pose().popMatrix();}return;}
        int extent = (int)Math.round(6 * o.size());
        int thickness = Math.max(1, (int)Math.round(o.thickness() * o.size()));
        int gap = Math.min(extent - 1, (int)Math.round(o.gap() * o.size()));
        int fill = ThemeStyle.argb(color, o.opacity());
        if (o.outline()) stroke(g, x, y, o.shape(), extent, thickness, gap, 1, ThemeStyle.argb("000000", o.opacity()));
        stroke(g, x, y, o.shape(), extent, thickness, gap, 0, fill);
    }

    private static void drawBox(GuiGraphicsExtractor g,CrosshairGeometry.Box b,int edge,int color){
        g.pose().pushMatrix();try{g.pose().translate(b.x()-edge,b.y()-edge);g.fill(0,0,b.width()+edge*2,b.height()+edge*2,color);}finally{g.pose().popMatrix();}
    }
    private static void stroke(GuiGraphicsExtractor g, int x, int y, PointerOptions.Shape shape,
            int extent, int thickness, int gap, int outline, int color) {
        int a = thickness / 2, b = thickness - a;
        if(shape==PointerOptions.Shape.RING){
            int outer=extent+outline,inner=Math.max(0,extent-thickness-outline);
            for(int dy=-outer;dy<=outer;dy++)for(int dx=-outer;dx<=outer;dx++){int d=dx*dx+dy*dy;if(d<=outer*outer&&d>=inner*inner)g.fill(x+dx,y+dy,x+dx+1,y+dy+1,color);}
            return;
        }
        if (shape == PointerOptions.Shape.DOT) {
            int r = Math.max(1, extent / 4);
            rect(g, x-r,y-r,x+r+1,y+r+1,outline,color);
            return;
        }
        rect(g,x-extent,y-a,x-gap,y+b,outline,color);
        rect(g,x+gap+1,y-a,x+extent+1,y+b,outline,color);
        rect(g,x-a,y+gap+1,x+b,y+extent+1,outline,color);
        if (shape == PointerOptions.Shape.CROSS) rect(g,x-a,y-extent,x+b,y-gap,outline,color);
    }

    private static void rect(GuiGraphicsExtractor g,int x,int y,int right,int bottom,int outline,int color) {
        if (right > x && bottom > y) g.fill(x-outline,y-outline,right+outline,bottom+outline,color);
    }
}
