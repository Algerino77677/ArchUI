package dev.hudinfo.inventory.container;

import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import java.util.*;

/** Audited native groups, never recipes, callbacks or interactive copies. */
public final class NativeWidgetRegistry {
    private NativeWidgetRegistry(){}
    public enum Type { SURFACE, SLOTS, SELECTOR, TEXT_INPUT, COST, PREVIEW, PROGRESS, RECIPE_BUTTON }
    public record Widget(String id,Type type,Rect source,String nativeAction,boolean conditional,boolean independent,Set<String> parameters){
        public Widget{parameters=Set.copyOf(parameters);}
    }
    /** Crafting Tweaks 26.3.0.2 original grid controls inside the audited work surface. */
    public static boolean craftingWidget(Object child,net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen,int left,int top){
        if(screen.getClass()!=net.minecraft.client.gui.screens.inventory.CraftingScreen.class||!(child instanceof net.minecraft.client.gui.components.AbstractWidget w))return false;
        var mod=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("craftingtweaks");
        if(mod.isEmpty()||!mod.get().getMetadata().getVersion().getFriendlyString().equals("26.3.0.2"))return false;
        boolean known=false;for(var type=child.getClass();type!=null;type=type.getSuperclass())if(type.getName().equals("net.blay09.mods.craftingtweaks.client.GuiTweakButton"))known=true;
        int x=w.getX()-left,y=w.getY()-top;
        return known&&w.getWidth()==16&&w.getHeight()==16&&x>=5&&x<=12&&y>=14&&y<=60;
    }

    public static boolean supported(ContainerScreenAdapterRegistry.Adapter d){return !d.storage();}
    public static String role(ContainerScreenAdapterRegistry.Adapter d,int id){if(d.id().equals("brewing"))return id<3?"bottles":id==3?"ingredient":"fuel";return switch(d.role(id)){case OUTPUT->"output";case FUEL->"fuel";default->"inputs";};}
    public static List<String> roles(ContainerScreenAdapterRegistry.Adapter d){if(!supported(d))return List.of();var roles=new ArrayList<String>();roles.add("surface");for(int id=0;id<d.workSlots();id++){var role=role(d,id);if(!roles.contains(role))roles.add(role);}return List.copyOf(roles);}
    public static int[] geometry(ContainerScreenAdapterRegistry.Adapter d){var g=new int[d.workSlots()*4];for(int id=0;id<d.workSlots();id++){int p=d.position(id);g[id*4]=id;g[id*4+1]=p>>>16;g[id*4+2]=p&65535;}return g;}
    private static Widget w(String id,Type type,int x,int y,int width,int height,String action,boolean conditional){return new Widget(id,type,new Rect(x,y,width,height),action,conditional,false,Set.of("group_position","group_scale","native_visibility"));}
    public static List<Widget> widgets(ContainerScreenAdapterRegistry.Adapter d){if(!supported(d))return List.of();var list=new ArrayList<Widget>();list.add(w("surface",Type.SURFACE,0,0,208,166,"original Screen extraction/input",false));
        switch(d.id()){
            case "stonecutter"->{list.add(w("recipes",Type.SELECTOR,52,14,64,54,"native clickMenuButton/handleInventoryButtonClick + native scroll",true));list.add(w("recipe_scroll",Type.SELECTOR,119,9,12,60,"native scrollOffs/startIndex",true));}
            case "loom"->{list.add(w("patterns",Type.SELECTOR,60,13,56,56,"native clickMenuButton + native scroll",true));list.add(w("pattern_scroll",Type.SELECTOR,119,9,12,60,"native scrollOffs/startRow",true));list.add(w("banner",Type.PREVIEW,141,8,20,40,"original bannerPattern PIP",true));}
            case "enchanting"->{list.add(w("offers",Type.SELECTOR,60,14,108,57,"native clickMenuButton/handleInventoryButtonClick",true));list.add(w("book",Type.PREVIEW,14,14,38,31,"original book PIP",false));}
            case "anvil"->{list.add(w("name",Type.TEXT_INPUT,62,24,103,12,"original EditBox responder / rename packet",true));list.add(w("cost",Type.COST,8,67,160,12,"original synchronized AnvilMenu cost",true));}
            case "smithing"->list.add(w("armor",Type.PREVIEW,121,20,40,60,"original entity PIP / cycling slots",true));
            case "cartography"->list.add(w("map",Type.PREVIEW,64,8,104,72,"original MapRenderState",true));
            case "furnace","blast_furnace","smoker"->{list.add(w("progress",Type.PROGRESS,56,34,48,36,"original synchronized flame/arrow",true));list.add(w("recipe_button",Type.RECIPE_BUTTON,20,34,20,18,"original ImageButton callback",false));}
            case "brewing"->list.add(w("progress",Type.PROGRESS,60,13,68,55,"original synchronized fuel/bubbles/brew progress",true));
            case "crafting"->list.add(w("recipe_button",Type.RECIPE_BUTTON,5,34,20,18,"original ImageButton callback",false));
            default->{}
        }
        for(String role:roles(d))if(!role.equals("surface")){int minX=1000,minY=1000,maxX=0,maxY=0;for(int id=0;id<d.workSlots();id++)if(role(d,id).equals(role)){int position=d.position(id),x=position>>>16,y=position&65535;minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x+18);maxY=Math.max(maxY,y+18);}list.add(new Widget(role,Type.SLOTS,new Rect(minX,minY,maxX-minX,maxY-minY),"original Slot / handleContainerInput",false,true,Set.of("position","scale","anchor","relative","native_visibility")));}
        return List.copyOf(list);
    }
}
