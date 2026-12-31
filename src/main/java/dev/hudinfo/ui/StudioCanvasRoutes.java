package dev.hudinfo.ui;

import dev.hudinfo.config.*;
import dev.hudinfo.inventory.studio.InventoryPart;
import dev.hudinfo.inventory.container.*;
import dev.hudinfo.inventory.creative.CreativeNativeLayout;
import dev.hudinfo.inventory.recipe.*;
import java.util.*;
import net.minecraft.network.chat.Component;

/** Explicit canvas selections and storage addresses. View/navigation controls are not persisted properties. */
final class StudioCanvasRoutes {
    record Field(String path,StudioSettings.Target target,String writer) {}
    static List<Field> fields(HudConfig draft) {
        var out=new ArrayList<Field>();
        var module=draft.modules.get("inventory_ui");var base=module==null?null:module.settings;
        add(out,draft,"survival",false,base);
        add(out,draft,"creative",false,CreativeOptions.section(base));
        var groups=new HashSet<String>();
        for(var adapter:ContainerScreenAdapterRegistry.all()) {
            add(out,draft,adapter.id(),false,ContainerScreenOptions.effective(base,adapter.id()));
            if(groups.add(adapter.group()))add(out,draft,adapter.id(),true,ContainerScreenOptions.group(base,adapter.id()));
        }
        return List.copyOf(out);
    }
    private static void add(List<Field> out,HudConfig draft,String context,boolean group,com.google.gson.JsonObject values) {
        boolean survival=context.equals("survival"),creative=context.equals("creative"),container=!survival&&!creative;
        String base="modules.inventory_ui.settings"+(creative?".creative":container?".containers."+(group?"groups."+StudioContainerBindings.group(context):context):"");
        String ctx=(group?"group:":"")+context;
        if(survival&&ContainerPresentationOptions.read(values).enabled()) {
            for(String key:List.of("scale","x","y"))field(out,ctx,"surface",base+".presentation.nativeWidgets.surface."+key,0,
                key.equals("scale")?"hudinfo.studio.composition_scale":"hudinfo.studio."+key,"survivalSurface");
            return;
        }
        field(out,ctx,"panel:GRID",base+".inventoryMode",0,"@inventory_mode","mode");
        String geometry=base+(container&&ContainerScreenOptions.presentationActive(values,context)?".presentation":"")+".inventoryStudio";
        for(var panel:InventoryPart.values()) {
            if(creative&&panel==InventoryPart.PINNED)continue;
            String selector="panel:"+panel.name(),path=geometry+".panels."+panel.key();
            for(String key:List.of("scale","padding","width","height"))field(out,ctx,selector,path+"."+key,0,"hudinfo.studio."+key,"setPanel");
            field(out,ctx,selector,path+".anchor",1,"@anchor","setPanel");
            field(out,ctx,selector,path+".relative",1,"hudinfo.studio.relative","setPanel");
            if(panel!=InventoryPart.GRID)field(out,ctx,selector,path+".visible",2,"hudinfo.studio.visible","setPanel");
            field(out,ctx,selector,base+".panelThemes."+panel.key(),2,"hudinfo.studio.theme","panelThemes");
            field(out,ctx,selector,path+".z",2,"hudinfo.studio.z","setPanel");
            for(String key:List.of("x","y"))field(out,ctx,selector,path+"."+key,3,"hudinfo.studio."+key,"setPanel");
        }
        for(String key:List.of("snapGrid","snapComponents","step","safeArea")) {
            String control=switch(key){case "snapGrid"->"snap_grid";case "snapComponents"->"snap_panels";case "safeArea"->"safe";default->key;};
            field(out,ctx,"panel:GRID",geometry+"."+key,key.equals("step")||key.equals("safeArea")?1:0,"hudinfo.studio."+control,"setOption");
        }
        var roles=new ArrayList<String>();
        if(creative)roles.addAll(CreativeNativeLayout.ROLES);
        else if(container)roles.addAll(NativeWidgetRegistry.roles(ContainerScreenAdapterRegistry.byId(context).orElseThrow()));
        if(survival||container&&RecipeBookAdapter.supportedContext(context))roles.add(RecipeBookLayout.ROLE);
        for(String role:roles) {
            String selector="widget:"+role,path=base+".nativeWidgets."+role;
            field(out,ctx,selector,path+".enabled",0,"hudinfo.native_slots.enabled","widgetSet");
            field(out,ctx,selector,path+".scale",0,"hudinfo.studio.scale","widgetSet");
            field(out,ctx,selector,path+".anchor",1,"@anchor","widgetSet");
            if(!role.equals("surface")&&!role.equals(RecipeBookLayout.ROLE))field(out,ctx,selector,path+".relative",1,"hudinfo.studio.relative","widgetSet");
            for(String key:List.of("x","y"))field(out,ctx,selector,path+"."+key,2,"hudinfo.studio."+key,"widgetSet");
        }
        for(String role:List.of(ContainerBrowserOptions.HOVER,ContainerBrowserOptions.PINNED)) {
            String selector="widget:"+role,path=base+".containerPreview.browserLayout."+role;
            field(out,ctx,selector,path+".enabled",0,"hudinfo.native_slots.enabled","browserSet");
            for(String key:List.of("scale","width","height"))field(out,ctx,selector,path+"."+key,0,"hudinfo.studio."+key,"browserSet");
            field(out,ctx,selector,path+".anchor",1,"@anchor","browserSet");
            field(out,ctx,selector,base+".panelThemes."+role,1,"hudinfo.studio.theme","panelThemes");
            for(String key:List.of("columns","spacing"))field(out,ctx,selector,path+"."+key,1,"hudinfo.studio."+key,"browserSet");
            for(String key:List.of("x","y","cellSize"))field(out,ctx,selector,path+"."+key,2,"hudinfo.studio."+key,"browserSet");
            // Shared preview opacity and navigation have one canonical route per storage owner.
            if(role.equals(ContainerBrowserOptions.HOVER)) {
                field(out,ctx,selector,base+".containerPreview.opacity",2,"hudinfo.preview.option.opacity","ContainerBrowserOptions.preview");
                if(!survival)field(out,ctx,selector,base+".containerPreview.browser.navigation",3,"hudinfo.browser.navigation","ContainerBrowserOptions.edit");
            }
            field(out,ctx,selector,base+".containerPreview.browser."+(role.equals(ContainerBrowserOptions.PINNED)?"pinned":"hover"),3,"hudinfo.studio.visible","ContainerBrowserOptions.edit");
        }
        if(survival)for(var part:NativeSlotOptions.Part.values()) {
            String selector="native:"+part.name(),path=base+".nativeSlots."+part.key();
            var options=NativeSlotOptions.read(NativeSlotOptions.section(values));
            if(!options.linked(part)) {
                field(out,ctx,selector,path+".enabled",0,"hudinfo.native_slots.enabled","setNative");
                field(out,ctx,selector,path+".scale",0,"hudinfo.studio.scale","setNative");
                field(out,ctx,selector,path+".anchor",1,"@anchor","setNative");
            }
            if(part==NativeSlotOptions.Part.ARMOR)field(out,ctx,selector,path+".horizontal",0,"@native_orientation","setNative");
            if(part==NativeSlotOptions.Part.ARMOR||part==NativeSlotOptions.Part.CRAFTING)field(out,ctx,selector,path+".gap",0,"hudinfo.native_slots.gap","setNative");
            if(part==NativeSlotOptions.Part.OFFHAND)field(out,ctx,selector,path+".hideEmpty",0,"hudinfo.native_slots.hide_empty","setNative");
            if(part==NativeSlotOptions.Part.MODEL){
                field(out,ctx,selector,path+".visible",0,"hudinfo.studio.visible","setNative");
                for(String key:List.of("width","height"))field(out,ctx,selector,path+"."+key,2,"hudinfo.studio."+key,"setNative");
            }
            if(part.linkable())field(out,ctx,selector,path+".followCrafting",1,"hudinfo.native_slots.follow","linkNative");
            for(String key:List.of("x","y"))field(out,ctx,selector,path+"."+key,3,"hudinfo.studio."+key,"setNative");
        }
    }
    private static void field(List<Field> out,String ctx,String selector,String path,int page,String control,String writer) {
        String context=ctx+"|"+selector;
        String title=ctx.endsWith("survival")?"hudinfo.creative.survival":ctx.endsWith("creative")?"hudinfo.creative.context":"hudinfo.containers.type."+ctx.replace("group:","");
        String key=path.substring(path.lastIndexOf('.')+1);
        String alias=ctx+" "+selector+" "+key+" canvas layout полотно "+(ctx.contains("storage_27")?"chest chest27 скриня ":"")+(ctx.startsWith("group:")?"group група":"");
        out.add(new Field(path,new StudioSettings.Target("canvas."+ctx+"."+selector+".field."+key,ctx.equals("survival") || ctx.equals("creative") ? StudioSettings.Section.INVENTORY : StudioSettings.Section.CONTAINERS,title,
            StudioSettings.Route.INVENTORY_LAYOUT,context,page,control,alias),writer));
    }
    static Component selectionLabel(String context) {
        String[] parts=context.split("[|]");if(parts.length<2)return Component.empty();String selector=parts[1];
        if(selector.equals("surface"))return Component.translatable("hudinfo.studio.group.surface");
        if(selector.startsWith("panel:"))return Component.translatable(InventoryPart.valueOf(selector.substring(6)).translationKey());
        if(selector.startsWith("native:"))return Component.translatable(NativeSlotOptions.Part.valueOf(selector.substring(7)).translationKey());
        return Component.translatable("hudinfo.utility.component."+selector.substring(7));
    }
    private StudioCanvasRoutes(){}
}
