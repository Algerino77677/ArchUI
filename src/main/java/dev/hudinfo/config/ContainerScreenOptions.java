package dev.hudinfo.config;

import com.google.gson.*;
import dev.hudinfo.hud.Anchor;
import dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry;
import dev.hudinfo.inventory.studio.*;
import java.util.*;

/** Optional bounded per-protocol preferences. Missing data always means Vanilla. */
public final class ContainerScreenOptions {
    private ContainerScreenOptions(){}
    public static JsonObject section(JsonObject settings){return obj(settings,"containers");}
    private static JsonObject obj(JsonObject j,String key){return j!=null&&j.has(key)&&j.get(key).isJsonObject()?j.getAsJsonObject(key):null;}
    public static JsonObject effective(JsonObject settings,String id){
        var root=section(settings);
        var local=obj(root,id);
        var value=overlay(group(settings,id),local);
        // A pre-existing fixed local layout keeps its own coordinate system.
        var own=geometry(local);
        if(own!=null&&!own.isEmpty()&&!responsive(own)&&responsive(geometry(value)))
            geometry(value).remove("responsive");
        return value;
    }
    public static JsonObject group(JsonObject settings,String id){var root=section(settings);var base=obj(obj(root,"groups"),ContainerScreenAdapterRegistry.byId(id).orElseThrow().group());return base==null?new JsonObject():base.deepCopy();}
    /** Detached deep overlay. Objects inherit leaf by leaf; arrays and scalars replace. */
    public static JsonObject overlay(JsonObject base,JsonObject local){var result=base==null?new JsonObject():base.deepCopy();if(local!=null)for(var e:local.entrySet()){var old=obj(result,e.getKey());result.add(e.getKey(),old!=null&&e.getValue().isJsonObject()?overlay(old,e.getValue().getAsJsonObject()):e.getValue().deepCopy());}return result;}
    public static JsonObject edit(JsonObject settings,String id){var root=section(settings);if(root==null){root=new JsonObject();settings.add("containers",root);}var local=obj(root,id);if(local==null){local=new JsonObject();root.add(id,local);}return local;}
    public static void resetLocal(JsonObject settings,String id){var root=section(settings);if(root!=null)root.remove(id);}
    public static JsonObject editGroup(JsonObject settings,String id){if(section(settings)==null)settings.add("containers",new JsonObject());var root=section(settings);if(obj(root,"groups")==null)root.add("groups",new JsonObject());var groups=root.getAsJsonObject("groups");String name=ContainerScreenAdapterRegistry.byId(id).orElseThrow().group();if(obj(groups,name)==null)groups.add(name,new JsonObject());return groups.getAsJsonObject(name);}
    private static JsonObject trueGrid(JsonObject presentation){var grid=new JsonObject();grid.addProperty("cellSize",20);grid.addProperty("columns",9);grid.addProperty("spacing",0);return overlay(grid,obj(presentation,"grid"));}
    private static JsonObject normalized(JsonObject value,String id){var j=CreativeOptions.read(contextDefaults(value,id)).write(value);j.add("inventoryStudio",InventoryStudioOptions.read(overlay(defaults(id).write(null),obj(value,"inventoryStudio"))).write(obj(value,"inventoryStudio")));var p=obj(value,ContainerPresentationOptions.KEY);if(dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(id).isPresent()&&p!=null){p=p.deepCopy();p.add("grid",InventoryGridOptions.read(trueGrid(p)).write(obj(p,"grid")));p.add("inventoryStudio",InventoryStudioOptions.read(overlay(ContainerPresentationOptions.defaults(id).write(null),obj(p,"inventoryStudio"))).write(obj(p,"inventoryStudio")));j.add(ContainerPresentationOptions.KEY,p);}return j;}
    private static JsonObject difference(JsonObject base,JsonObject value){var diff=new JsonObject();for(var e:value.entrySet()){var previous=base.get(e.getKey());if(e.getValue().equals(previous))continue;if(previous!=null&&previous.isJsonObject()&&e.getValue().isJsonObject()){var nested=difference(previous.getAsJsonObject(),e.getValue().getAsJsonObject());if(!nested.isEmpty())diff.add(e.getKey(),nested);}else diff.add(e.getKey(),e.getValue().deepCopy());}return diff;}
    public static JsonObject geometry(JsonObject value){
        return obj(obj(value, ContainerPresentationOptions.KEY),"inventoryStudio");
    }
    public static boolean responsive(JsonObject value){
        return value!=null && value.get("responsive") instanceof JsonPrimitive flag && flag.isBoolean() && flag.getAsBoolean();
    }
    /** Compare against the same measured presentation the player edited. A storage
     * group spans different work grids. Persisting the sampled grid as part of a
     * header drag would truncate larger containers and overwrite their layout. */
    public static void saveCanvasEdits(JsonObject settings,String id,boolean group,JsonObject original,
                                       JsonObject working,int width,int height){
        var before=geometry(original);
        var after=geometry(working);
        boolean adaptive=responsive(before) || group && (before==null||before.isEmpty());
        if(adaptive && after!=null && after.has("panels") && !after.equals(before)
                && presentationActive(original,id) && presentationActive(working,id)){
            var previous=dev.hudinfo.inventory.container.ContainerLayout.recommended(
                    studio(original,id),width,height,original,id).write(before);
            previous.remove("responsive");
            original=original.deepCopy();
            working=working.deepCopy();
            ContainerPresentationOptions.edit(original).add("inventoryStudio",previous);
            geometry(working).addProperty("responsive",true);
        }
        if(group)saveGroupEdits(settings,id,original,working);
        else saveEdits(settings,id,original,working);
    }
    /** Editors work on effective values, persisting only changes from their original draft. */
    public static void saveEdits(JsonObject settings,String id,JsonObject original,JsonObject working){var local=edit(settings,id);removeMissing(local,original,working);var changes=difference(normalized(original,id),normalized(working,id));var merged=overlay(local,changes);section(settings).add(id,merged);}
    public static void saveGroupEdits(JsonObject settings,String id,JsonObject original,JsonObject working){var group=editGroup(settings,id);removeMissing(group,original,working);var merged=overlay(group,difference(normalized(original,id),normalized(working,id)));group.entrySet().clear();merged.entrySet().forEach(e->group.add(e.getKey(),e.getValue()));}
    private static void removeMissing(JsonObject local,JsonObject original,JsonObject working){for(var e:original.entrySet())if(!working.has(e.getKey()))local.remove(e.getKey());else if(e.getValue().isJsonObject()&&working.get(e.getKey()).isJsonObject()&&obj(local,e.getKey())!=null)removeMissing(local.getAsJsonObject(e.getKey()),e.getValue().getAsJsonObject(),working.getAsJsonObject(e.getKey()));}
    /** Context default only; reading never injects fields into an effective/profile JSON tree. */
    /** Optional station filters default off; explicit local/group choices remain authoritative. */
    private static JsonObject contextDefaults(JsonObject value,String id){
        if(ContainerScreenAdapterRegistry.byId(id).orElseThrow().storage())return value;
        var result=value==null?new JsonObject():value.deepCopy();
        for(String key:List.of("enableSearch","showCategories"))if(!result.has(key))result.addProperty(key,false);
        return result;
    }
    public static InventoryOptions read(JsonObject j,String id){
        var value=read(contextDefaults(j,id));var p=obj(j,"presentation");var grid=obj(p,"grid");
        if(!"dispenser".equals(id)||!presentationActive(j,id)||grid!=null&&grid.has("columns"))return value;
        var g=value.grid();return new InventoryOptions(value.categories(),value.direction(),value.iconScale(),value.search(),value.sorting(),value.sort(),value.count(),value.disabledCategories(),value.mode(),value.interactive(),new InventoryGridOptions(g.cellSize(),3,g.spacing(),g.paddingX(),g.paddingY(),g.side(),g.offsetX(),g.offsetY(),g.maximumHeight()));
    }
    public static InventoryOptions read(JsonObject j){if(j!=null&&ContainerPresentationOptions.read(j).enabled()&&InventoryOptions.read(j).mode()==InventoryOptions.Mode.CUSTOM_GRID){var value=j.deepCopy();value.add("grid",trueGrid(obj(j,ContainerPresentationOptions.KEY)));return CreativeOptions.read(value);}return CreativeOptions.read(j);}
    public static boolean active(JsonObject settings){var root=section(settings);if(root==null)return false;return ContainerScreenAdapterRegistry.all().stream().anyMatch(a->read(effective(settings,a.id())).mode()!=InventoryOptions.Mode.VANILLA||dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(a.id()).isPresent()&&ContainerPresentationOptions.read(effective(settings,a.id())).enabled());}
    public static boolean presentationActive(JsonObject j,String id){return dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(id).isPresent()&&ContainerPresentationOptions.read(j).enabled()&&InventoryOptions.read(j).mode()==InventoryOptions.Mode.CUSTOM_GRID;}
    /** Existing editor data, scoped by presentation. Legacy/Extended geometry is retained untouched. */
    public static JsonObject studioContainer(JsonObject j,String id){return presentationActive(j,id)?ContainerPresentationOptions.edit(j):j;}
    public static InventoryStudioOptions studio(JsonObject j,String id){boolean own=presentationActive(j,id);var base=own?ContainerPresentationOptions.defaults(id):defaults(id);return InventoryStudioOptions.read(overlay(base.write(null),obj(own?obj(j,ContainerPresentationOptions.KEY):j,"inventoryStudio")));}
    public static InventoryStudioOptions defaults(String id){
        var d=ContainerScreenAdapterRegistry.byId(id).orElseThrow();var map=new EnumMap<InventoryPart,InventoryStudioOptions.Panel>(InventoryPart.class);
        // Two narrow external rails, native artwork remains in the middle. GUI2 requires >=640x480 GUI area.
        for(var p:InventoryPart.values()){var b=InventoryStudioOptions.defaults(p);map.put(p,new InventoryStudioOptions.Panel(Anchor.TOP_LEFT,null,.008,.06,b.width(),b.height(),1,4,true,b.z()));}
        map.put(InventoryPart.SEARCH,p(.008,.06,184,24));map.put(InventoryPart.SORT,p(.008,.12,184,20));map.put(InventoryPart.CATEGORIES,p(.008,.17,184,28));
        map.put(InventoryPart.GRID,p(.008,.24,184,d.storage()?188:112));
        map.put(InventoryPart.COUNTER,p(.008,d.storage()?.65:.49,184,36));
        map.put(InventoryPart.ITEM_INFO,p(.008,.76,184,60));
        map.put(InventoryPart.PREVIEW,new InventoryStudioOptions.Panel(Anchor.TOP_RIGHT,null,-.008,.08,184,104,1,4,true,10));
        map.put(InventoryPart.PINNED,new InventoryStudioOptions.Panel(Anchor.TOP_RIGHT,null,-.008,.36,184,100,1,4,true,10));
        return new InventoryStudioOptions(true,true,true,4,4,map);
    }
    private static InventoryStudioOptions.Panel p(double x,double y,int w,int h){return new InventoryStudioOptions.Panel(Anchor.TOP_LEFT,null,x,y,w,h,1,4,true,10);}
    public static boolean valid(JsonElement value){if(value==null)return true;if(!value.isJsonObject())return false;var root=value.getAsJsonObject();for(var d:ContainerScreenAdapterRegistry.all()){if(root.has(d.id())&&!CreativeOptions.valid(root.get(d.id())))return false;var effective=new JsonObject();effective.add("containers",root);if(!CreativeOptions.valid(effective(effective,d.id()))||dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(d.id()).isPresent()&&!ContainerPresentationOptions.valid(effective(effective,d.id())))return false;}if(root.has("groups")){if(!root.get("groups").isJsonObject())return false;for(var g:root.getAsJsonObject("groups").entrySet())if(!CreativeOptions.valid(g.getValue()))return false;}return true;}
    public static boolean showProgress(JsonObject settings){
        var value=settings==null?null:settings.get("showProgress");
        return value instanceof JsonPrimitive primitive && primitive.isBoolean() && primitive.getAsBoolean();
    }
    public static String label(InventoryPart p){return "hudinfo.containers.part."+p.key();}
}
