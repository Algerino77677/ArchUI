package dev.hudinfo.ui;

import com.google.gson.JsonObject;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.widget.WidgetDefinition;
import dev.hudinfo.widget.WidgetOptions;
import dev.hudinfo.config.FoodOptions;
import dev.hudinfo.config.ContainerBrowserOptions;
import dev.hudinfo.config.ContainerPresentationOptions;
import dev.hudinfo.config.ContainerScreenOptions;
import dev.hudinfo.config.CreativeOptions;
import dev.hudinfo.config.InventoryOptions;
import dev.hudinfo.studio.ContextRule;
import dev.hudinfo.studio.IndicatorStyle;
import dev.hudinfo.theme.ThemeId;
import dev.hudinfo.vanilla.StatusOptions;
import dev.hudinfo.vanilla.VanillaOptions;
import dev.hudinfo.vanilla.VanillaPart;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

final class StudioInspector {
    @FunctionalInterface interface Placement { AbstractWidget place(int x,int y,int width); }
    enum Role { PROPERTY, ACTION, NAVIGATION, CONTEXT, STATUS }
    record Field(String key, Placement add, Role role, boolean available, String category, int widgetPage) {
        Field(String key,Placement add,Role role,boolean available,String category){this(key,add,role,available,category,0);}
        Field(String key,Placement add,Role role,boolean available){this(key,add,role,available,null);}
        Field(String key,Placement add){this(key,add,Role.PROPERTY,true);}
        Field(String key,Placement add,boolean action){this(key,add,action?Role.ACTION:Role.PROPERTY,true);}
        Field(String key,Placement add,boolean action,boolean available){this(key,add,action?Role.ACTION:Role.PROPERTY,available);}
        boolean action(){return role!=Role.PROPERTY;}
    }
    private static final List<String> COLORS = List.of("FFFFFF", "7EE787", "80BBFF", "FFD166", "FF6868", "C0A0FF");
    private final StudioScreen screen;
    private final HudConfig draft;
    private boolean catalog;
    private final List<Field> fields = new ArrayList<>();

    private StudioInspector(StudioScreen screen) {
        this.screen = screen;
        draft = screen.draft;
    }

    static List<Field> fields(StudioScreen screen, StudioSettings.Target target) {
        return fields(screen,target,false);
    }
    static List<Field> fields(StudioScreen screen, StudioSettings.Target target, boolean search) {
        var inspector = new StudioInspector(screen);
        inspector.catalog = search;
        if(net.minecraft.client.Minecraft.getInstance().level==null&&java.util.Set.of(StudioSettings.Route.INVENTORY_COMPONENT,StudioSettings.Route.CONTAINER_COMPONENT,StudioSettings.Route.INVENTORY,StudioSettings.Route.INVENTORY_LAYOUT,StudioSettings.Route.CONTAINER).contains(target.route())){inspector.status("hudinfo.menu.world_required",Component.translatable("hudinfo.menu.world_required"),null);return inspector.fields;}
        if("position_reset".equals(target.context())){inspector.status("hudinfo.studio.reset_positions_help",Component.translatable("hudinfo.studio.reset_positions_help"),null);inspector.contextButton("hudinfo.studio.reset_positions_preview",Component.translatable("hudinfo.studio.reset_positions_preview"),screen::previewPositionReset,null);inspector.contextButton("hudinfo.studio.reset_positions_apply",Component.translatable("hudinfo.studio.reset_positions_apply"),screen::confirmPositionReset,null);inspector.contextButton("gui.cancel",Component.translatable("gui.cancel"),screen::cancelPositionReset,null);return inspector.fields;}
        if("custom_widgets".equals(target.context()))inspector.widgetManage();
        else if(dev.hudinfo.widget.WidgetOptions.custom(target.context()))inspector.widget(target.context(),search);
        else if (target.route() == StudioSettings.Route.MODULES) inspector.modules();
        else if (target.route() == StudioSettings.Route.THEME) {if("studio".equals(target.context()))inspector.menuAppearance();else inspector.theme();}
        else if (target.route() == StudioSettings.Route.INTERACTION) inspector.containerInteraction();
        else if (target.route() == StudioSettings.Route.NATIVE_COMPONENT) inspector.nativePart(VanillaPart.valueOf(target.context()));
        else if ("global".equals(target.context())) {inspector.boundStyles("global");inspector.styleActions("global");}
        else if (target.route() == StudioSettings.Route.INVENTORY_COMPONENT) inspector.inventory(target.context());
        else if (target.route() == StudioSettings.Route.CONTAINER_COMPONENT) inspector.container(target.context());
        else if (target.route() == StudioSettings.Route.BROWSER_COMPONENT) inspector.browser();
        else if (target.route() == StudioSettings.Route.PREVIEW) inspector.containerPreview();
        else if (target.context() != null && dev.hudinfo.config.PointerOptions.IDS.contains(target.context())) inspector.pointer(target.context());
        else if (dev.hudinfo.menu.MenuOptions.isMenu(target.context())) inspector.menu(target.context());
        else if ("item_tooltip".equals(target.context())) inspector.tooltip();
        else if ("food_info".equals(target.context())) inspector.food(screen.draft.modules.getOrDefault("food_info", new HudConfig.Module()));
        else inspector.module(target.context());
        if("entity_info".equals(target.context())||"block_info".equals(target.context()))inspector.contextSections(target.context());
        inspector.canvasActions(target);
        return inspector.fields;
    }

    private void canvasActions(StudioSettings.Target target) {
        boolean nativePart = target.route() == StudioSettings.Route.NATIVE_COMPONENT;
        if (!nativePart && (target.route() != StudioSettings.Route.COMPONENT ||
                !draft.modules.containsKey(target.context()))) return;
        var part = nativePart ? VanillaPart.valueOf(target.context()) : null;
        String id = nativePart ? part.id : target.context();
        toggle("hudinfo.studio.lock_position", screen.canvasLocked(id), () -> screen.toggleCanvasLock(id));
        action("hudinfo.studio.return_viewport", Component.translatable("hudinfo.studio.return_viewport"), () -> {
            if (nativePart) {
                var options = VanillaOptions.read(draft, part);
                new VanillaOptions(options.enabled(), options.visible(), false, dev.hudinfo.hud.Anchor.CENTER, 0, 0,
                    options.scale()).write(draft, part);
            } else {
                var layout = dev.hudinfo.config.SharedTargetPlacement.position(draft,id);
                layout.x = 0;
                layout.y = 0;
                if (dev.hudinfo.config.SharedTargetPlacement.active(draft,id))
                    dev.hudinfo.config.SharedTargetPlacement.write(draft,layout);
            }
        }, null);
    }

    private void guard(){status("hudinfo.guard.help",Component.translatable("hudinfo.guard.help"),Component.translatable("hudinfo.guard.demo_help"));int group=draft.module("inventory_guard").layout.group==null?0:draft.module("inventory_guard").layout.group;button("hudinfo.indicator.group",Component.translatable("hudinfo.indicator.group",group),()->draft.module("inventory_guard").layout.group=(group+1)%4,null);for(var b:MenuBindings.fields("inventory_guard","LOCAL"))bound(b);if(group>0)for(var b:MenuBindings.fields("inventory_guard","GROUP"))bound(b);for(boolean show:new boolean[]{true,false})action(show?"hudinfo.guard.show_all":"hudinfo.guard.hide_all",Component.translatable(show?"hudinfo.guard.show_all":"hudinfo.guard.hide_all"),()->{for(String key:List.of("showHelmet","showChestplate","showLeggings","showBoots"))draft.module("inventory_guard").settings.addProperty(key,show);},null);action("hudinfo.guard.vanilla",Component.translatable("hudinfo.guard.vanilla"),()->{for(String key:List.of("showHelmet","showChestplate","showLeggings","showBoots"))draft.module("inventory_guard").settings.remove(key);},null);}
    private void widgetManage(){
        status("hudinfo.widget.help",Component.translatable("hudinfo.widget.help"),null);
        contextButton("hudinfo.widget.library",Component.translatable("hudinfo.widget.library"),
            ()->screen.openContentLibrary("widget"),Component.translatable("hudinfo.widget.library_help"));
        if(screen.app.library()!=null)for(var entry:screen.app.library().choices(draft,"widget")){
            String id=dev.hudinfo.widget.WidgetOptions.moduleId(entry.id());
            boolean present=dev.hudinfo.widget.WidgetOptions.valid(id,draft.modules.get(id));
            var source=screen.catalog().origin(entry);
            var label=Component.translatable("hudinfo.widget.badge",entry.name(),source);
            contextButton(present?"hudinfo.widget.open."+id:"hudinfo.widget.import."+entry.id(),label,
                ()->screen.widgetFromFile(entry),label.copy().append("\n"+entry.description()));
        }
        for(var e:draft.modules.entrySet())if(dev.hudinfo.widget.WidgetOptions.valid(e.getKey(),e.getValue())){
            String identity=dev.hudinfo.widget.WidgetOptions.reference(e.getValue());
            if(screen.app.library()==null||screen.app.library().widgetEntry(draft,identity)==null)
                contextButton("hudinfo.widget.open."+e.getKey(),Component.translatable("hudinfo.widget.file_missing"),
                    ()->screen.widgetOpen(e.getKey()),Component.literal(identity));
        }
        for(int i=0;i<3;i++){
            final int variant=i;
            contextButton("hudinfo.widget.create."+i,Component.translatable("hudinfo.widget.create",
                Component.translatable("hudinfo.widget.template."+i)),()->screen.widgetCreate(variant),null);
        }
    }
    // Inspector indices are depth-first. Adjacent siblings may span different numbers
    // of descendants, and two identical JSON components are still distinct selections.
    private static int positionOf(JsonObject data,JsonObject selected){
        var nodes=WidgetOptions.nodes(data);
        for(int i=0;i<nodes.size();i++)if(nodes.get(i).node()==selected)return i;
        throw new IllegalStateException("Missing widget component");
    }
    private void widgetAction(String name,Component label,boolean enabled,Runnable run,Component hint){
        action("hudinfo.widget."+name,label,run,hint);
        if(enabled)return;
        var field=fields.removeLast();
        fields.add(new Field(field.key(),(x,y,w)->{
            var control=field.add().place(x,y,w);
            control.active=false;
            return control;
        },field.role(),false,field.category()));
    }
    private void widgetText(String key,String value,int max,java.util.function.Consumer<String> write){
        fields.add(new Field(key,(x,y,w)->{var input=screen.studioInput(x,y,w,Component.translatable(key));input.setMaxLength(max);input.setValue(value);screen.editText(input,write);screen.labelInspector(input,Component.translatable(key));return screen.inspectorWidget(input);}));
    }
    /** Keep partial typing local. An invalid fragment must never become the
     * initial color of a modal or create a new local override on focus loss. */
    private final class ColorInput {
        final EditBox box;
        String accepted;
        boolean restoring;
        final boolean allowAuto, allowEmpty;
        ColorInput(int x,int y,int width,Component label,String value,boolean allowAuto,boolean allowEmpty) {
            this.allowAuto = allowAuto;
            this.allowEmpty = allowEmpty;
            accepted = value;
            box = screen.studioInput(x+27, y, width-27, label, this::finish);
            box.setMaxLength(6);
            box.setValue(value);
        }
        private void finish(EditBox field) {
            if (field.getValue().equals(accepted)) return;
            restoring = true;
            try { field.setValue(accepted); }
            finally { restoring = false; }
            StudioChrome.feedback(field, null);
        }
        void bind(Consumer<String> change) {
            screen.editText(box, raw -> {
                if (restoring) return;
                String value = raw.toUpperCase(Locale.ROOT);
                boolean valid = allowEmpty && value.isEmpty() || allowAuto && value.equals("AUTO")
                    || value.matches("[0-9A-F]{6}");
                StudioChrome.feedback(box, valid ? null : Component.translatable(allowAuto ? "hudinfo.studio.input_auto" : "hudinfo.studio.input_hex"));
                if (!valid) return;
                accepted = value;
                change.accept(value);
            });
        }
    }

    private void widgetColor(String id,int index,String local,String inherited){
        String key="hudinfo.widget.color";
        fields.add(new Field(key,(x,y,w)->{
            var label=Component.translatable(key);
            var color = new ColorInput(x,y,w,label,local,false,true);
            var box = color.box;
            box.setHint(Component.translatable("hudinfo.widget.inherited"));
            screen.labelInspector(box,label);
            String shown=local.isEmpty()?inherited:local;
            var palette=screen.button(x,y,24,Component.literal("■").withColor(Integer.parseInt(shown,16)),()->{
                screen.chooseColor(color.accepted.isEmpty() ? inherited : color.accepted, box::setValue,
                    false, inherited, ()->box.setValue(""));
            });
            palette.setTooltip(Tooltip.create(Component.translatable("hudinfo.widget.color_help")));
            color.bind(text -> {
                palette.setMessage(Component.literal("■").withColor(Integer.parseInt(text.isEmpty()?inherited:text,16)));
                screen.widgetMutate(id,data->{
                    var n=dev.hudinfo.widget.WidgetOptions.node(data,index);
                    if(text.isEmpty())n.remove("color");else n.addProperty("color",text.toUpperCase(Locale.ROOT));
                });
            });
            return screen.inspectorWidget(box);
        }));
    }
    private void widget(String id,boolean search){
        var library=screen.app.library();String identity=dev.hudinfo.widget.WidgetOptions.reference(draft.modules.get(id));var entry=library.widgetEntry(draft,identity);
        var badge = entry == null ? Component.translatable("hudinfo.widget.file_missing")
                : Component.translatable("hudinfo.widget.badge",entry.name(),screen.catalog().origin(entry));
        status("hudinfo.widget.identity",badge,Component.literal(identity));
        contextButton("hudinfo.widget.copy_id",Component.translatable("hudinfo.widget.copy_id"),()->net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(identity),Component.literal(identity));
        var detailField=fields.removeLast();fields.add(new Field(detailField.key(),detailField.add(),detailField.role(),true,"ADVANCED"));
        var plan=screen.hudPlan(screen.demoCanvas());String reason=plan.visible().contains(id)?"visible":plan.diagnostics().containsKey(id)?"no_room":"inactive";
        var measured=screen.app.customWidgets().instance(id);
        if(reason.equals("visible")&&measured!=null&&measured.reflowed())
            status("hudinfo.widget.reflow",Component.translatable("hudinfo.widget.reflow"),Component.translatable("hudinfo.widget.reflow_help"));
        status("hudinfo.widget.layout_state",Component.translatable("hudinfo.widget.layout_"+reason),Component.translatable("hudinfo.widget.layout_help"));
        contextButton("hudinfo.widget.library",Component.translatable("hudinfo.widget.library"),()->screen.openContentLibrary("widget"),Component.translatable("hudinfo.widget.library_help"));
        if(entry==null){
            var recovery=Component.translatable("hudinfo.widget.recover", Component.translatable("hudinfo.widget.library"),
                Component.translatable("hudinfo.content.refresh"));
            status("hudinfo.widget.missing",recovery,null);
            module(id);
            return;
        }
        var j=entry.data();widgetText("hudinfo.widget.name",entry.name(),80,v->screen.widgetMutate(id,data->data.addProperty("displayName",v)));
        contextButton("hudinfo.widget.duplicate",Component.translatable("hudinfo.widget.duplicate"),()->screen.widgetDuplicate(id),null);
        contextButton("hudinfo.widget.remove",Component.translatable("hudinfo.widget.remove"),()->screen.widgetRemove(id),Component.translatable("hudinfo.widget.remove_help"));
        var layout=j.getAsJsonObject("layout");if(layout==null)layout=new com.google.gson.JsonObject();final var rootLayout=layout;
        var direction=layout.has("direction")?layout.get("direction").getAsString():"VERTICAL";
        button("hudinfo.widget.direction",Component.translatable("hudinfo.widget.direction",Component.translatable("hudinfo.widget."+direction)),()->screen.widgetMutate(id,data->{var l=data.getAsJsonObject("layout");if(l==null){l=new com.google.gson.JsonObject();data.add("layout",l);}l.addProperty("direction",direction.equals("VERTICAL")?"HORIZONTAL":"VERTICAL");}),null);
        numberRow("hudinfo.widget.width","hudinfo.widget.width.exact",layout.has("width")?layout.get("width").getAsInt():180,64,320,4,v->screen.widgetMutate(id,data->{var l=data.getAsJsonObject("layout");if(l==null){l=new com.google.gson.JsonObject();data.add("layout",l);}l.addProperty("width",(int)v);}),null);
        widgetText("hudinfo.widget.description",entry.description(),512,v->screen.widgetMutate(id,data->data.addProperty("description",v)));
        for(String field:List.of("gap","padding"))numberRow("hudinfo.widget."+field,"hudinfo.widget."+field+".exact",layout.has(field)?layout.get(field).getAsInt():field.equals("gap")?4:6,field.equals("gap")?0:2,field.equals("gap")?12:16,1,v->screen.widgetMutate(id,data->{var l=data.getAsJsonObject("layout");if(l==null){l=new com.google.gson.JsonObject();data.add("layout",l);}l.addProperty(field,(int)v);}),null);
        boolean card=!layout.has("card")||layout.get("card").getAsBoolean();toggle("hudinfo.widget.card",card,()->screen.widgetMutate(id,data->{var l=data.getAsJsonObject("layout");if(l==null){l=new com.google.gson.JsonObject();data.add("layout",l);}l.addProperty("card",!card);}));
        var nodes=dev.hudinfo.widget.WidgetOptions.nodes(j);int index=Math.clamp(screen.widgetNode(),0,nodes.size()-1);var node=nodes.get(index).node();
        contextButton("hudinfo.widget.node",Component.translatable("hudinfo.widget.node",index+1,nodes.size(),Component.translatable("hudinfo.widget.type."+node.get("type").getAsString())),()->screen.widgetNode((index+1)%nodes.size()),null);
        contextButton("hudinfo.widget.add_type",Component.translatable("hudinfo.widget.add_type",Component.translatable("hudinfo.widget.type."+screen.widgetAddKind())),screen::nextWidgetAddKind,null);
        var ref=nodes.get(index);
        var addKind=screen.widgetAddKind();
        boolean intoGroup="GROUP".equals(node.get("type").getAsString());
        int depth=intoGroup?ref.depth()+1:0;
        boolean newGroup=addKind==WidgetDefinition.Kind.GROUP;
        boolean fits=nodes.size()+(newGroup?2:1)<=WidgetDefinition.MAX_NODES
            &&depth+(newGroup?1:0)<=WidgetDefinition.MAX_DEPTH;
        widgetAction("add",Component.translatable("hudinfo.widget.add",Component.translatable("hudinfo.widget.type."+addKind)),
            fits,()->screen.widgetEdit(id,data->{
                var parent=intoGroup?WidgetOptions.node(data,index):data;
                String source=switch(addKind){
                    case BAR,ROW->"player.health";case NUMBER->"player.level";case ITEM->"held.item";default->"";
                };
                var added=WidgetDefinition.component(addKind,source);
                if(addKind==WidgetDefinition.Kind.TEXT)added.addProperty("text","Text");
                if(newGroup){
                    var children=new com.google.gson.JsonArray();
                    var title=WidgetDefinition.component(WidgetDefinition.Kind.TEXT,"");
                    title.addProperty("text","Group");children.add(title);added.add("components",children);
                }
                parent.getAsJsonArray("components").add(added);
                return positionOf(data,added);
            }),Component.translatable("hudinfo.widget.add_help"));
        if(nodes.size()>1)widgetAction("node_remove",Component.translatable("hudinfo.widget.node_remove"),
            ref.depth()>0||ref.parent().size()>1,()->screen.widgetEdit(id,data->{
                WidgetOptions.removeNode(data,index);
                return Math.min(index,WidgetOptions.nodes(data).size()-1);
            }),null);
        for(int delta:new int[]{-1,1}){
            String key=delta<0?"node_up":"node_down";
            int sibling=ref.index()+delta;
            widgetAction(key,Component.translatable("hudinfo.widget."+key),sibling>=0&&sibling<ref.parent().size(),
                ()->screen.widgetEdit(id,data->{
                    var moved=WidgetOptions.node(data,index);
                    WidgetOptions.moveNode(data,index,delta);
                    return positionOf(data,moved);
                }),null);
        }
        widgetProperties(id,index,node);
        // Use the very same field definitions for linked results. Keep the current node
        // first, then the first applicable alternative in depth-first order.
        if(search){
            var seen=new java.util.HashSet<String>();
            for(int i=0;i<nodes.size();i++){
                if(i==index)continue;
                var other=nodes.get(i).node();
                String binding=other.has("binding")?other.get("binding").getAsString():"";
                if(!seen.add(other.get("type").getAsString()+"|"+binding))continue;
                int first=fields.size();
                widgetProperties(id,i,other);
                for(int n=first;n<fields.size();n++){
                    var f=fields.get(n);
                    fields.set(n,new Field(f.key(),f.add(),f.role(),f.available(),f.category(),i+1));
                }
            }
        }
        status("hudinfo.widget.coexistence",Component.translatable("hudinfo.widget.coexistence"),Component.translatable("hudinfo.widget.coexistence_help"));
        boolean explicit=j.has("coexistence")&&j.get("coexistence").getAsString().equals("EXPLICIT");toggle("hudinfo.widget.explicit",explicit,()->screen.widgetMutate(id,data->data.addProperty("coexistence",explicit?"AVOID_BUILTIN":"EXPLICIT")));
        module(id);
    }
    private void widgetProperties(String id,int index,JsonObject node){
        if(node.get("type").getAsString().equals("GROUP")){String flow=node.has("direction")?node.get("direction").getAsString():"VERTICAL";button("hudinfo.widget.group_direction",Component.translatable("hudinfo.widget.direction",Component.translatable("hudinfo.widget."+flow)),()->screen.widgetMutate(id,data->dev.hudinfo.widget.WidgetOptions.node(data,index).addProperty("direction",flow.equals("VERTICAL")?"HORIZONTAL":"VERTICAL")),null);}
        var kind=dev.hudinfo.widget.WidgetDefinition.Kind.valueOf(node.get("type").getAsString());String binding=node.has("binding")?node.get("binding").getAsString():"";
        var bindings=new ArrayList<>(dev.hudinfo.widget.WidgetBindings.catalog().values().stream().filter(m->m.components().contains(kind)).map(dev.hudinfo.widget.WidgetBindings.Meta::id).toList());
        if(kind==WidgetDefinition.Kind.TEXT)bindings.addFirst("");
        if(!bindings.isEmpty()){
            java.util.function.Function<String,Component> caption=value->Component.translatable(value.isEmpty()
                ?"hudinfo.widget.text":"hudinfo.widget.binding_name."+value);
            String key="hudinfo.widget.binding";
            button(key,Component.translatable(key,caption.apply(binding)),
                ()->screen.choose(key,bindings,binding,caption,next->{
                    if(next.equals(binding))return;
                    screen.widgetMutate(id,data->{
                        var n=WidgetOptions.node(data,index);
                        if(next.isEmpty())n.remove("binding");else n.addProperty("binding",next);
                        n.remove("format");
                        n.remove("item");
                        if(next.equals("inventory.count"))n.addProperty("item","minecraft:diamond");
                    });
                }),Component.translatable("hudinfo.widget.binding_help"));
        }
        if(!binding.isEmpty()){var meta=dev.hudinfo.widget.WidgetBindings.catalog().get(binding);var stale=binding.equals("player.saturation");
status("hudinfo.widget.source",Component.translatable("hudinfo.widget.source",stale?Component.translatable("hudinfo.widget.local_food"):Component.literal(meta.provider())),
    stale?Component.translatable("hudinfo.widget.local_food"):Component.literal(meta.type()+" · "+meta.context()));}
        boolean textKind=switch(kind){case TEXT,NUMBER,ROW->true;default->false;};
        if(textKind)widgetText("hudinfo.widget.label",node.has("label")?node.get("label").getAsString():"",80,
            v->screen.widgetMutate(id,data->dev.hudinfo.widget.WidgetOptions.node(data,index).addProperty("label",v)));
        if(kind==dev.hudinfo.widget.WidgetDefinition.Kind.TEXT&&binding.isEmpty())
            widgetText("hudinfo.widget.text",node.has("text")?node.get("text").getAsString():"",160,
                v->screen.widgetMutate(id,data->dev.hudinfo.widget.WidgetOptions.node(data,index).addProperty("text",v)));
        if(textKind||kind==dev.hudinfo.widget.WidgetDefinition.Kind.BAR){
            var style=screen.app.themes().resolve(draft,draft.modules.get(id));
            widgetColor(id,index,node.has("color")?node.get("color").getAsString():"",textKind?style.text:style.accent);
        }
        if(binding.equals("inventory.count")){
            var item=node.get("item").getAsString();
            boolean known=dev.hudinfo.widget.WidgetBindings.registered(item);
            status("hudinfo.widget.count_scope",Component.translatable(known?"hudinfo.widget.count_scope":"hudinfo.widget.count_unknown"),Component.literal(item));
        }
        if(binding.equals("inventory.count"))widgetText("hudinfo.widget.item",node.get("item").getAsString(),128,v->screen.widgetMutate(id,data->dev.hudinfo.widget.WidgetOptions.node(data,index).addProperty("item",v)));
        if(textKind&&!binding.isEmpty()&&dev.hudinfo.widget.WidgetBindings.catalog().get(binding).type()==dev.hudinfo.widget.WidgetBindings.Type.RATIO){var format=node.has("format")?node.get("format").getAsString():"VALUE";button("hudinfo.widget.format",Component.translatable("hudinfo.widget.format",Component.translatable("hudinfo.widget.format_name."+format)),()->screen.widgetMutate(id,data->{var a=List.of("VALUE","CURRENT_MAX","PERCENT");dev.hudinfo.widget.WidgetOptions.node(data,index).addProperty("format",a.get((a.indexOf(format)+1)%a.size()));}),null);}
        if(kind==dev.hudinfo.widget.WidgetDefinition.Kind.ICON){var icons=new ArrayList<>(dev.hudinfo.widget.WidgetBindings.ICONS.keySet());java.util.Collections.sort(icons);String current=node.has("icon")?node.get("icon").getAsString():"health";button("hudinfo.widget.icon",Component.translatable("hudinfo.widget.icon",current),()->screen.widgetMutate(id,data->dev.hudinfo.widget.WidgetOptions.node(data,index).addProperty("icon",icons.get((icons.indexOf(current)+1)%icons.size()))),null);}
        if(java.util.Set.of(dev.hudinfo.widget.WidgetDefinition.Kind.ITEM,dev.hudinfo.widget.WidgetDefinition.Kind.ICON,dev.hudinfo.widget.WidgetDefinition.Kind.SPACE).contains(kind))numberRow("hudinfo.widget.size","hudinfo.widget.size.exact",node.has("size")?node.get("size").getAsInt():WidgetDefinition.defaultSize(kind),1,32,1,v->screen.widgetMutate(id,data->dev.hudinfo.widget.WidgetOptions.node(data,index).addProperty("size",(int)v)),null);
        if (!binding.isEmpty()) {
            boolean hide = !node.has("hideMissing") || node.get("hideMissing").getAsBoolean();
            toggle("hudinfo.widget.hide_missing", hide, () -> screen.widgetMutate(id,
                data -> dev.hudinfo.widget.WidgetOptions.node(data, index).addProperty("hideMissing", !hide)));
        }
    }
    private void modules() {
        for (var entry : draft.modules.entrySet()) {
            String id = entry.getKey();
            var module = entry.getValue();
            toggle("hudinfo.module." + id, module.enabled, () -> module.enabled = !module.enabled,
                    screen.app.registry().failed(id) ? Component.translatable("hudinfo.studio.visibility.isolated") : null);
        }
    }

    private void menuAppearance(){
        if(!StudioAppearance.editable(draft)){status("hudinfo.studio.menu.opaque",Component.translatable("hudinfo.studio.menu.opaque"),null);return;}
        contextButton("hudinfo.studio.menu.palette",Component.translatable("hudinfo.content.back_colors"),
            ()->screen.openContentLibrary("theme"),Component.translatable("hudinfo.content.draft_help"));

        status("hudinfo.studio.menu.scope",Component.translatable("hudinfo.studio.menu.scope"),Component.translatable("hudinfo.studio.menu.scope_help"));
        var names=StudioAppearance.saved(draft);if(!names.isEmpty())action("hudinfo.studio.menu.select",Component.translatable("hudinfo.studio.menu.select",StudioAppearance.name(draft,screen.catalog())),()->{int index=names.indexOf(StudioAppearance.name(draft,screen.catalog()));StudioAppearance.select(draft,names.get((index+1)%names.size()));screen.refreshInspector();},null);
        String[] name={StudioAppearance.name(draft,screen.catalog())};
        fields.add(new Field("hudinfo.studio.menu.name",(x,y,w)->{var edit=screen.studioInput(x,y,w,Component.translatable("hudinfo.studio.menu.name"));edit.setMaxLength(48);edit.setValue(name[0]);screen.editText(edit,v->{name[0]=v;StudioAppearance.rename(draft,v);});screen.labelInspector(edit,Component.translatable("hudinfo.studio.menu.name"));return screen.inspectorWidget(edit);}));
        action("hudinfo.studio.menu.save",Component.translatable("hudinfo.studio.menu.save"),()->{if(!name[0].isBlank()){StudioAppearance.save(draft,name[0]);screen.refreshInspector();}},null);
        action("hudinfo.studio.menu.duplicate",Component.translatable("hudinfo.studio.menu.duplicate"),()->{String base=StudioAppearance.prefix(StudioAppearance.name(draft,screen.catalog()),40);String copy=base+" (2)";int n=2;while(StudioAppearance.saved(draft).contains(copy))copy=base+" ("+(++n)+")";StudioAppearance.save(draft,copy);screen.refreshInspector();},Component.translatable("hudinfo.studio.menu.duplicate_help"));
        for (String key : StudioAppearance.FIELDS) {
            String label = "hudinfo.studio.menu." + key;
            fields.add(new Field(label, (x,y,w) -> {
                String current = StudioAppearance.get(StudioAppearance.read(draft), key);
                var color = new ColorInput(x,y,w,Component.translatable(label),current,false,false);
                screen.labelInspector(color.box,Component.translatable(label));
                var chip = screen.button(x,y,24,colorSwatch(current),
                    () -> screen.chooseColor(color.accepted,color.box::setValue,false,current,null));
                StudioChrome.mark(chip,StudioChrome.Role.SWATCH,false);
                color.bind(value -> {
                    StudioAppearance.color(draft,key,value);
                    chip.setMessage(colorSwatch(value));
                });
                return screen.inspectorWidget(color.box);
            }));
        }
    }

    private void theme() {
        var style = draft.customStyle;
        contextButton("hudinfo.theme.select",Component.translatable("hudinfo.content.back_colors"),
            ()->screen.openContentLibrary("theme"),Component.translatable("hudinfo.content.draft_help"));
        themeColor("background", style.background, value -> style.background = value);
        themeColor("text", style.text, value -> style.text = value);
        themeColor("accent", style.accent, value -> style.accent = value);
        themeColor("border", style.border, value -> style.border = value);
        themeNumber("background_opacity", style.backgroundOpacity, 0, 1, .05, value -> style.backgroundOpacity = value);
        themeNumber("text_opacity", style.textOpacity, 0, 1, .05, value -> style.textOpacity = value);
        themeNumber("padding", style.padding, 2, 16, 1, value -> style.padding = (int) value);
        themeNumber("text_scale", style.textScale, .5, 2, .05, value -> style.textScale = value);
        themeNumber("border_width", style.borderWidth, 0, 3, 1, value -> style.borderWidth = (int) value);
        themeNumber("indicator_opacity", style.indicatorOpacity, 0, 1, .05, value -> style.indicatorOpacity = value);
        toggle("hudinfo.shadow", style.textShadow, () -> {
            style.textShadow = !style.textShadow;
            draft.theme = ThemeId.CUSTOM;
        });
        action("hudinfo.reset_style", Component.translatable("hudinfo.reset_style"), () -> {
            var before = dev.hudinfo.config.ConfigDocument.write(draft).get("customStyle");
            draft.customStyle = dev.hudinfo.theme.ThemeStyle.modern();
            if (!before.equals(dev.hudinfo.config.ConfigDocument.write(draft).get("customStyle"))) draft.theme = ThemeId.CUSTOM;
        }, null);
    }

    private void themeColor(String name, String value, Consumer<String> writer) {
        String key = "hudinfo.color." + name;
        fields.add(new Field(key, (x, y, w) -> {
            var label = Component.translatable(key);
            var color = new ColorInput(x,y,w,label,value,false,false);
            var box = color.box;
            screen.labelInspector(box, label);
            var palette = screen.button(x, y, 24, Component.literal("■").withColor(Integer.parseInt(value, 16)), () -> {
                var defaults=dev.hudinfo.theme.ThemeStyle.modern();
                String reset=switch(name){case "background"->defaults.background;case "text"->defaults.text;case "accent"->defaults.accent;case "border"->defaults.border;default->value;};
                screen.chooseColor(color.accepted, box::setValue, false, reset, null);
            });
            palette.setTooltip(Tooltip.create(Component.translatable("hudinfo.studio.palette")));
            color.bind(text -> {
                if (draft.theme == ThemeId.CUSTOM || !text.equalsIgnoreCase(value)) {
                    writer.accept(text.toUpperCase(Locale.ROOT));
                    draft.theme = ThemeId.CUSTOM;
                    palette.setMessage(Component.literal("■").withColor(Integer.parseInt(text, 16)));
                }
            });
            return screen.inspectorWidget(box);
        }));
    }

    private void themeNumber(String name, double current, double min, double max, double step, DoubleConsumer setter) {
        String key = "hudinfo." + name;
        double[] last = {current};
        DoubleConsumer change = next -> {
            if (last[0] == next) return;
            last[0] = next;
            setter.accept(next);
            draft.theme = ThemeId.CUSTOM;
        };
        numberRow(key, key + ".exact", current, min, max, step, change, null);
    }

    private void containerInteraction() {
        var inventory = draft.modules.get("inventory_ui");
        var settings = inventory == null ? null : inventory.settings;
        var options = dev.hudinfo.config.ContainerInteractionOptions.read(dev.hudinfo.config.ContainerInteractionOptions.section(settings));
        String prefix = "hudinfo.container.option.";
        interactionToggle("pinned", options.pinned());
        interactionToggle("actions", options.actions());
        interactionToggle("preferVanilla", options.preferVanilla());
        interactionToggle("closeOnChange", options.closeOnChange());
        interactionToggle("showActions", options.showActions());
        fields.add(new Field(prefix + "pinKey", (x, y, w) -> screen.button(x, y, w,
            Component.translatable(prefix + "pinKey", screen.app.inventoryInfo().preview().pinLabel()).append(" ›"), screen::openMinecraftControls)));
        if (!ContainerBrowserOptions.read(settings).enabled()) {
            interactionNumber("scale", options.scale(), .5, 2, .05);
            interactionNumber("x", options.x(), 0, 1, .01);
            interactionNumber("y", options.y(), 0, 1, .01);
        }
        action("hudinfo.container.reset", Component.translatable("hudinfo.container.reset"), () -> {
            var values = interactionValues();
            var reset = dev.hudinfo.config.ContainerInteractionOptions.read(null).write(values);
            var binding = values.get("pinKey");
            if (binding == null) reset.remove("pinKey"); else reset.add("pinKey", binding.deepCopy());
            draft.module("inventory_ui").settings.add("containerInteraction", reset);
        }, null);
    }

    private void interactionToggle(String field, boolean value) {
        toggle("hudinfo.container.option." + field, value, () -> interactionValues().addProperty(field, !value));
    }

    private void interactionNumber(String field, double value, double min, double max, double step) {
        String key = "hudinfo.container.option." + field;
        DoubleConsumer writer = next -> interactionValues().addProperty(field, next);
        numberRow(key, key + ".exact", value, min, max, step, writer, null);
    }

    private JsonObject interactionValues() {
        return ContainerBrowserOptions.editObject(draft.module("inventory_ui").settings, "containerInteraction");
    }

    private void browser() {
        var inventory = draft.modules.get("inventory_ui");
        var settings = inventory == null ? null : inventory.settings;
        var options = ContainerBrowserOptions.read(settings);
        var preview = dev.hudinfo.config.ContainerPreviewOptions.read(dev.hudinfo.config.ContainerPreviewOptions.section(settings));
        if (!preview.enabled() && !options.enabled()) {
            fields.add(new Field("hudinfo.browser.enabled", (x,y,w) ->
                screen.button(x, y, w, Component.translatable("hudinfo.browser.start"), () -> {
                    previewValues().addProperty("enabled", true);
                    editBrowser().addProperty("enabled", true);
                    screen.refreshInspector();
                })));
        } else {
            toggle("hudinfo.browser.enabled",options.enabled(), () -> editBrowser().addProperty("enabled",!options.enabled()));
            if (!preview.enabled()) {
                fields.add(new Field("hudinfo.browser.resume", (x,y,w) ->
                    screen.button(x, y, w, Component.translatable("hudinfo.browser.resume"), () -> {
                        previewValues().addProperty("enabled", true);
                        screen.refreshInspector();
                    })));
            }
        }
        toggle("hudinfo.browser.navigation",options.navigation(), () -> editBrowser().addProperty("navigation",!options.navigation()));
        toggle("hudinfo.browser.visibility.hover",options.hover(), () -> editBrowser().addProperty("hover",!options.hover()));
        toggle("hudinfo.browser.visibility.pinned",options.pinned(), () -> editBrowser().addProperty("pinned",!options.pinned()));
        navigation("hudinfo.preview.settings", screen::previewAdvanced);
        knownStorages();
    }

    private JsonObject storageValues(String section){return ContainerBrowserOptions.editObject(previewValues(),section);}
    private void knownStorages(){
        var m=draft.modules.get("inventory_ui");var o=dev.hudinfo.config.KnownStorageOptions.read(m==null?null:m.settings,screen.app.themes().resolve(draft,m==null?new HudConfig.Module():m));
        contextButton("hudinfo.storage.open",Component.translatable("hudinfo.storage.open"),()->screen.app.inventoryInfo().preview().browser().openKnown(screen,draft,false),Component.translatable("hudinfo.storage.read_only"));
        contextButton("hudinfo.storage.canvas_all",Component.translatable("hudinfo.storage.canvas_all"),()->screen.storageCanvasView(false),null);
        contextButton("hudinfo.storage.canvas_focus",Component.translatable("hudinfo.storage.canvas_focus"),()->screen.storageCanvasView(true),null);
        contextButton("hudinfo.storage.demo",Component.translatable("hudinfo.storage.demo"),()->screen.app.inventoryInfo().preview().browser().openKnown(screen,draft,true),Component.translatable("hudinfo.storage.demo_title"));
        boolean[] flags={o.enabled(),o.detailed(),o.icons(),o.age()};for(int n=0;n<flags.length;n++){String key=dev.hudinfo.config.KnownStorageOptions.FLAGS.get(n);if(key.equals("knownAge"))continue;boolean v=flags[n];toggle("hudinfo.storage."+key,v,()->editBrowser().addProperty(key,!v));}
        numberRow("hudinfo.storage.knownIconSize","hudinfo.storage.knownIconSize.exact",
                dev.hudinfo.config.KnownStorageOptions.iconSize(m==null?null:m.settings),12,24,1,
                v->storageValues("storageLayout").addProperty("knownIconSize",v),null);
        numberRow("hudinfo.storage.knownRows","hudinfo.storage.knownRows.exact",o.rows(),2,12,1,
                v->storageValues("storageLayout").addProperty("knownRows",v),null);
        for(String key:List.of("knownLayout","knownOrder","knownSearchStyle","knownEntryStyle")){String section=key.equals("knownLayout")?"storageLayout":key.equals("knownEntryStyle")?"storageTheme":"browser";JsonObject object=section.equals("browser")?dev.hudinfo.config.KnownStorageOptions.values(m==null?null:m.settings):ContainerBrowserOptions.object(dev.hudinfo.config.ContainerPreviewOptions.section(m==null?null:m.settings),section);String current=dev.hudinfo.config.KnownStorageOptions.choice(object,key);button("hudinfo.storage."+key,Component.translatable("hudinfo.storage."+key).append(": ").append(Component.translatable("hudinfo.storage.value."+current.toLowerCase(Locale.ROOT))),()->storageValues(section).addProperty(key,next(dev.hudinfo.config.KnownStorageOptions.CHOICES.get(key),current)),null);}
        var colors = ContainerBrowserOptions.object(dev.hudinfo.config.ContainerPreviewOptions.section(
            m == null ? null : m.settings), "storageTheme");
        storageColor("liveColor", o.liveColor(), colors);
        storageColor("historyColor", o.historyColor(), colors);
        storageColor("unavailableColor", o.unavailableColor(), colors);
        action("hudinfo.storage.inherit",Component.translatable("hudinfo.storage.inherit"),()->{var settings=draft.module("inventory_ui").settings;var p=dev.hudinfo.config.ContainerPreviewOptions.section(settings);if(p==null)return;var browser=ContainerBrowserOptions.object(p,"browser");if(browser!=null){for(String key:dev.hudinfo.config.KnownStorageOptions.FLAGS)browser.remove(key);for(String key:List.of("knownOrder","knownSearchStyle"))browser.remove(key);if(browser.isEmpty())p.remove("browser");}for(String section:List.of("storageTheme","storageLayout")){var resetSection=ContainerBrowserOptions.object(p,section);if(resetSection==null)continue;for(String key:section.equals("storageTheme")?List.of("knownEntryStyle","liveColor","historyColor","unavailableColor"):List.of("knownRows","knownLayout","knownIconSize"))resetSection.remove(key);if(resetSection.isEmpty())p.remove(section);}if(p.isEmpty())settings.remove("containerPreview");},null);
    }

    private void storageColor(String key, String value, JsonObject colors) {
        String id = "hudinfo.storage." + key;
        fields.add(new Field(id, (x, y, w) -> {
            var label = Component.translatable(id);
            var color = new ColorInput(x, y, w, label, value, false, false);
            var box = color.box;
            boolean local = colors != null && colors.has(key) && colors.get(key).isJsonPrimitive()
                && colors.get(key).getAsString().matches("[a-fA-F0-9]{6}");
            var own = Component.translatable("hudinfo.studio.scope.local");
            screen.labelInspector(box, label, local ? own : Component.translatable("hudinfo.studio.scope.inherited"), x, w);
            var swatch = screen.button(x, y, 24, colorSwatch(value), () -> {
                int index = COLORS.indexOf(color.accepted.toUpperCase(Locale.ROOT));
                box.setValue(COLORS.get((index + 1) % COLORS.size()));
            });
            swatch.setTooltip(Tooltip.create(label.copy().append(" · #" + value)));
            // Compare with the last accepted input, not the value when the page opened.
            String[] last = {value};
            color.bind(next -> {
                if (next.equalsIgnoreCase(last[0])) return;
                storageValues("storageTheme").addProperty(key, next);
                last[0] = next;
                swatch.setMessage(colorSwatch(next));
                swatch.setTooltip(Tooltip.create(label.copy().append(" · #" + next)));
                screen.updateInspectorSource(box, label, own);
            });
            return screen.inspectorWidget(box);
        }));
    }

    private void containerPreview() {
        var inventory = draft.modules.get("inventory_ui");
        var settings = inventory == null ? null : inventory.settings;
        var options = dev.hudinfo.config.ContainerPreviewOptions.read(dev.hudinfo.config.ContainerPreviewOptions.section(settings));
        var browser = ContainerBrowserOptions.read(settings);
        toggle("hudinfo.enabled", options.enabled(), () -> previewValues().addProperty("enabled", !options.enabled()));
        if (!browser.enabled()) {
            Component[] labels = {Component.translatable("hudinfo.preview.value.compact"), Component.translatable("hudinfo.preview.value.detailed")};
            fields.add(new Field("hudinfo.preview.option.mode", (x, y, w) ->
                screen.studioSegments(x, y, w, labels, options.mode().ordinal(), index -> {
                    previewValues().addProperty("mode", dev.hudinfo.config.ContainerPreviewOptions.Mode.values()[index].name());
                    screen.refreshInspector();
                })));
        }
        var themeKeys = new String[]{"inherit", "vanilla", "modern", "custom"};
        var themes = ContainerBrowserOptions.object(settings, "panelThemes");
        var override = themes == null ? null : themes.get("preview");
        int activeTheme = override instanceof com.google.gson.JsonPrimitive value && value.isString()
            ? Math.max(0, List.of(themeKeys).indexOf(value.getAsString().toLowerCase(Locale.ROOT))) : 0;
        fields.add(new Field("hudinfo.studio.preview_theme", (x, y, w) -> {
            Component[] labels = java.util.Arrays.stream(themeKeys).map(key -> Component.translatable("hudinfo.studio.preview_theme." + key)).toArray(Component[]::new);
            var control = screen.studioSegments(x, y, w, labels, activeTheme, index -> {
                var values = ContainerBrowserOptions.editObject(draft.module("inventory_ui").settings, "panelThemes");
                if (index == 0) values.remove("preview");
                else values.addProperty("preview", themeKeys[index].toUpperCase(Locale.ROOT));
                screen.refreshInspector();
            });
            screen.labelInspector(control, Component.translatable("hudinfo.studio.preview_theme"));
            return control;
        }));
        numberRow("hudinfo.preview.option.opacity", "hudinfo.studio.numeric_opacity", options.opacity(), 0, 1, .05,
            value -> previewValues().addProperty("opacity", value), null);
        if (screen.width < 720) navigation("hudinfo.studio.pane.canvas", screen::showPreviewCanvas);
        navigation(screen.advancedProperties() ? "hudinfo.studio.inspector.basic" : "hudinfo.studio.inspector.advanced", screen::toggleAdvancedProperties);
        if (screen.advancedProperties()) {
            button("hudinfo.browser.default_order", Component.translatable("hudinfo.browser.default_order",
                Component.translatable("hudinfo.browser.order." + browser.order().name().toLowerCase(Locale.ROOT))),
                () -> editBrowser().addProperty("order", next(List.of(ContainerBrowserOptions.Order.values()), browser.order()).name()), null);
            var trigger = options.trigger();
            Component[] labels = {Component.translatable("hudinfo.preview.value.hover"), Component.translatable("hudinfo.preview.value.shift_hover")};
            fields.add(new Field("hudinfo.preview.option.trigger", (x, y, w) ->
                screen.studioSegments(x, y, w, labels, trigger.ordinal(), index -> {
                    previewValues().addProperty("trigger", dev.hudinfo.config.ContainerPreviewOptions.Trigger.values()[index].name());
                    screen.refreshInspector();
                })));
            toggle("hudinfo.preview.option.shulker", options.shulker(), () -> previewValues().addProperty("shulker", !options.shulker()));
            toggle("hudinfo.preview.option.bundle", options.bundle(), () -> previewValues().addProperty("bundle", !options.bundle()));
            toggle("hudinfo.preview.option.other", options.other(), () -> previewValues().addProperty("other", !options.other()));
            toggle("hudinfo.preview.option.counts", options.counts(), () -> previewValues().addProperty("counts", !options.counts()));
            toggle("hudinfo.preview.option.capacity", options.capacity(), () -> previewValues().addProperty("capacity", !options.capacity()));
            toggle("hudinfo.preview.option.emptySlots", options.emptySlots(), () -> previewValues().addProperty("emptySlots", !options.emptySlots()));
            toggle("hudinfo.preview.option.totalCount", options.totalCount(), () -> previewValues().addProperty("totalCount", !options.totalCount()));
            slider("hudinfo.preview.option.maximumItems", options.maximumItems(), 1, 128, 1, value -> previewValues().addProperty("maximumItems", value));
            slider("hudinfo.preview.option.nestedDepth", options.nestedDepth(), 0, 3, 1, value -> previewValues().addProperty("nestedDepth", value));
            if (!browser.enabled()) {
                toggle("hudinfo.preview.option.tooltip", options.tooltip(), () -> previewValues().addProperty("tooltip", !options.tooltip()));
                slider("hudinfo.preview.option.scale", options.scale(), .5, 2, .05, value -> previewValues().addProperty("scale", value));
            }
        }
    }

    private JsonObject previewValues() {
        return ContainerBrowserOptions.editObject(draft.module("inventory_ui").settings, "containerPreview");
    }

    private JsonObject editBrowser() {
        return ContainerBrowserOptions.edit(draft.module("inventory_ui").settings);
    }
    /** Use the same label, source and write path on the canvas property page. */
    static Field modeField(StudioScreen screen,String context,boolean group) {
        var inspector=new StudioInspector(screen);
        if ("creative".equals(context)||"survival".equals(context)) inspector.inventory(context,true);
        else inspector.container((group?"group:":"")+context,true);
        return inspector.fields.getFirst();
    }
    private void inventory(String id) { inventory(id,false); }
    private void inventory(String id,boolean modeOnly) {
        boolean creative = "creative".equals(id);
        var existing = draft.modules.get("inventory_ui");
        var settings = existing == null ? null : existing.settings;
        var options = creative ? CreativeOptions.read(CreativeOptions.section(settings)) : InventoryOptions.read(settings);
        boolean trueCustom = creative ? CreativeOptions.presentation(CreativeOptions.section(settings))
            : options.mode() == InventoryOptions.Mode.CUSTOM_GRID
            && ContainerPresentationOptions.read(settings).enabled();
        button("@inventory_mode", modeLabel(options.mode(), trueCustom), () -> {
            var base = draft.module("inventory_ui").settings;
            var local = creative ? CreativeOptions.edit(base) : base;
            if (!creative && options.mode() == InventoryOptions.Mode.CUSTOM_GRID && !trueCustom) {
                ContainerPresentationOptions.edit(local).addProperty("enabled", true);
            } else {
                StudioInventoryBindings.binding(creative,"inventoryMode").set(draft,next(List.of(InventoryOptions.Mode.values()),options.mode()).name());
                if (!creative) ContainerPresentationOptions.edit(local).addProperty("enabled", false);
            }
        }, null);
        if(modeOnly)return;
        if (trueCustom && !creative) {
            var group = screen.survivalSelection();
            contextButton("hudinfo.studio.selected_group",Component.translatable("hudinfo.studio.selected_group",
                Component.translatable("hudinfo.studio.group." + lower(group))), () ->
                screen.selectSurvivalGroup(next(List.of(SurvivalEditorPreview.Group.values()),group)),
                Component.translatable("hudinfo.studio.survival_group_help"));
        }
        navigation("hudinfo.studio.editor", () -> screen.inventoryCanvas(creative, null));
        for (var field : StudioInventoryBindings.FIELDS) {
            if (!field.key().equals("inventoryMode") && StudioInventoryBindings.available(draft, creative, field))
                inventoryBinding(StudioInventoryBindings.binding(creative, field));
        }
        for (var category : screen.app.inventoryInfo().categories().all()) {
            if (category.id().equals("all")) continue;
            boolean enabled = !options.disabledCategories().contains(category.id());
            fields.add(new Field("@category:" + category.id(), (x, y, w) -> {
                var control = screen.button(x, y, w, category.name(), () -> {
                    var disabled = new java.util.TreeSet<>(options.disabledCategories());
                    if (enabled) disabled.add(category.id()); else disabled.remove(category.id());
                    var entries = new com.google.gson.JsonArray();
                    disabled.forEach(entries::add);
                    var root = draft.module("inventory_ui").settings;
                    (creative ? CreativeOptions.edit(root) : root).add("disabledCategories", entries);
                    screen.refreshInspector();
                });
                StudioChrome.mark(control, StudioChrome.Role.TOGGLE, enabled);
                return control;
            }));
        }
    }

    private void container(String context) { container(context,false); }
    private void container(String context,boolean modeOnly) {
        String id=context.replaceFirst("^group:","");
        var existing = draft.modules.get("inventory_ui");
        var settings = existing == null ? null : existing.settings;
        boolean groupEditing = context.startsWith("group:")||screen.editingContainerGroup();
        var effective = StudioContainerBindings.effective(draft, id, groupEditing);
        var options = ContainerScreenOptions.read(effective);
        var local = StatusOptions.child(ContainerScreenOptions.section(settings), id);
        var group = ContainerScreenOptions.group(settings, id);

        button("@inventory_mode", modeLabel(options.mode(), ContainerScreenOptions.presentationActive(effective, id)), () -> {
            StudioContainerBindings.binding(draft,id,groupEditing,"inventoryMode").set(draft,next(List.of(InventoryOptions.Mode.values()),options.mode()).name());
        }, groupEditing ? Component.translatable(group.has("inventoryMode")?"hudinfo.studio.scope.group":"hudinfo.studio.scope.default")
            : containerSource(local,group,"inventoryMode"));
        if(modeOnly)return;
        inventoryBinding(StudioContainerBindings.binding(draft, id, groupEditing, "opacity"));
        if (!groupEditing && local != null && !local.isEmpty())
            action("hudinfo.unified.inherit", Component.translatable("hudinfo.unified.inherit"),
                () -> ContainerScreenOptions.resetLocal(draft.module("inventory_ui").settings, id),
                Component.translatable("hudinfo.studio.scope.local"));
        navigation("hudinfo.studio.editor", () -> screen.inventoryCanvas(false, id));
        for (var field : StudioContainerBindings.availableFields(draft,id, groupEditing)) {
            if (!field.key().equals("inventoryMode") && !field.key().equals("opacity"))
                inventoryBinding(StudioContainerBindings.binding(draft, id, groupEditing, field));
        }
    }

    // The inspector already places the name and source above a bound switch.
    private void boundToggle(StudioBindings.Binding binding, boolean enabled) {
        String key=binding.control();
        fields.add(new Field(key,(x,y,w)->{
            var value=Component.translatable(enabled?"options.on":"options.off");
            var label=Component.translatable(key,"").getString().strip().replaceFirst("[:·]$","").strip();
            var caption=Component.translatable("hudinfo.studio.setting_state",Component.literal(label),value);
            var control=screen.button(x,y,w,caption,()->{
                binding.set(draft,!enabled);
                screen.refreshInspector();
            });
            StudioChrome.mark(control,StudioChrome.Role.TOGGLE,enabled);
            StudioChrome.value(control,value.getString(),caption);
            return control;
        }));
    }

    private void inventoryBinding(StudioBindings.Binding binding) {
        String key = binding.control();int firstField=fields.size();
        var current = binding.read().apply(draft);
        switch (binding.kind()) {
            case BOOLEAN -> boundToggle(binding,current.getAsBoolean());
            case NUMBER -> {
                boundNumber(binding, current.getAsDouble());
            }
            case CHOICE -> {
                var choices = binding.choices();
                var labels = choices.stream().map(value -> Component.translatable(
                    key.equals("hudinfo.inventory.theme") ? value.equals("INHERIT") ? "hudinfo.studio.scope.inherited"
                        : "hudinfo.theme." + value.toLowerCase(Locale.ROOT)
                        : binding.control().startsWith("hudinfo.gui2.") ? "hudinfo.gui2.value."+value.toLowerCase(Locale.ROOT)
                        : binding.control().startsWith("hudinfo.tooltip.") ? "hudinfo.tooltip.value."+value.toLowerCase(Locale.ROOT)
                        : (binding.path().startsWith("modules.equipment_") ? "hudinfo.equipment.mode." : "hudinfo.inventory.value.")
                            + value.toLowerCase(Locale.ROOT))).toArray(Component[]::new);
                fields.add(new Field(key, (x, y, w) -> {
                    var control = screen.studioSegments(x, y, w, labels, Math.max(0, choices.indexOf(current.getAsString())), index -> {
                        binding.set(draft, choices.get(index));
                        screen.refreshInspector();
                    });
                    screen.labelInspector(control, Component.translatable(key, ""));
                    return control;
                }));
            }
            case COLOR -> pointerColor(key,current.getAsString(),value->binding.set(draft,value));
            case TEXT -> boundText(binding,current.getAsString());
        }
        attachLeafActions(binding);
    }

    private static Component containerSource(JsonObject local,JsonObject group,String key) {
        if (local != null && local.has(key)) return Component.translatable("hudinfo.studio.scope.local");
        if (group.has(key)) return Component.translatable("hudinfo.studio.scope.group");
        return Component.translatable("hudinfo.studio.scope.inherited");
    }
    private static Component modeLabel(InventoryOptions.Mode mode, boolean trueCustom) {
        return Component.translatable(trueCustom ? "hudinfo.presentation.mode.true_custom"
            : mode == InventoryOptions.Mode.CUSTOM_GRID ? "hudinfo.presentation.mode.legacy"
            : "hudinfo.inventory.value." + lower(mode));
    }

    private void navigation(String key, Runnable action) {
        fields.add(new Field(key, (x, y, w) -> screen.viewButton(x, y, w, Component.translatable(key), action), Role.NAVIGATION,true));
    }
    private void placementActions(){
        if (screen.placementPreviewActive()){
            status("hudinfo.studio.safe_location",screen.proposalLabel(),screen.proposalLabel());
            navigation("hudinfo.studio.safe_apply",screen::safePlacement);
            navigation("hudinfo.studio.safe_cancel",screen::cancelSafePlacement);
        }else navigation("hudinfo.studio.safe_preview",screen::safePlacement);
    }
    private void visibilityActions(){
        if(dev.hudinfo.vanilla.PresentationVisibility.recovery())action("hudinfo.visibility.resume",Component.translatable("hudinfo.visibility.resume"),()->dev.hudinfo.vanilla.PresentationVisibility.resume(),Component.translatable("hudinfo.visibility.recovery_help"));
    }
    private void nativePart(VanillaPart part) {
        visibilityActions();
        status("hudinfo.a2.group_scope",Component.translatable("hudinfo.a2.group_scope"),Component.translatable("hudinfo.visibility.group_help"));
        for(boolean show:new boolean[]{false,true})action(show?"hudinfo.visibility.vitals_show":"hudinfo.visibility.vitals_hide",Component.translatable(show?"hudinfo.visibility.vitals_show":"hudinfo.visibility.vitals_hide"),()->{for(var p:List.of(VanillaPart.HEALTH,VanillaPart.HUNGER,VanillaPart.ARMOR,VanillaPart.EXPERIENCE,VanillaPart.LEVEL))dev.hudinfo.vanilla.PresentationVisibility.set(draft,p,show);},Component.translatable("hudinfo.visibility.group_help"));
        action("hudinfo.visibility.inherit",Component.translatable("hudinfo.visibility.inherit"),()->{if(draft.vanillaHud!=null&&draft.vanillaHud.isJsonObject()){var root=draft.vanillaHud.getAsJsonObject();var entry=StatusOptions.child(root,part.id);if(entry!=null)entry.remove("visible");var b=StatusOptions.child(StatusOptions.section(draft,part),"behavior");if(b!=null){b.remove("rule");b.remove("threshold");}}},null);
        var context=ContextRule.read(StatusOptions.child(StatusOptions.section(draft,part),"behavior"),"native."+part.id);
        button("hudinfo.visibility.rule",Component.translatable("hudinfo.visibility.rule",value(context.rule())),()->{var choices=ContextRule.compatible("native."+part.id);StatusOptions.edit(draft,part,"behavior").addProperty("rule",choices.get((choices.indexOf(context.rule())+1)%choices.size()).name());var current=VanillaOptions.read(draft,part);new VanillaOptions(true,current.visible(),current.positioned(),current.anchor(),current.x(),current.y(),current.scale()).write(draft,part);},Component.translatable("hudinfo.visibility.rule_help"));
        if(context.rule()==ContextRule.Rule.HEALTH_BELOW||context.rule()==ContextRule.Rule.DURABILITY_BELOW)numberRow("hudinfo.visibility.threshold","hudinfo.visibility.threshold",context.threshold(),0,100,1,v->StatusOptions.edit(draft,part,"behavior").addProperty("threshold",v),null);

        var options = VanillaOptions.read(draft,part);
        toggle("hudinfo.studio.field.adapter",options.enabled(),() -> new VanillaOptions(!options.enabled(),options.visible(),
            options.positioned(),options.anchor(),options.x(),options.y(),options.scale()).write(draft,part));
        if(part.panel()){
            var toggle=fields.removeLast();
            fields.add(new Field(toggle.key(),toggle.add(),toggle.role(),toggle.available(),"BASIC"));
        }
        toggle("hudinfo.vanilla.visible",options.visible(),() -> new VanillaOptions(true,!options.visible(),
            options.positioned(),options.anchor(),options.x(),options.y(),options.scale()).write(draft,part));
        numberRow("hudinfo.scale", "hudinfo.scale.exact", options.scale(), .5, 3, .05, v -> {
            var current = VanillaOptions.read(draft,part);
            new VanillaOptions(true,current.visible(),current.positioned(),current.anchor(),current.x(),current.y(),v).write(draft,part);
        }, null);
        var layout = nativePositionLayout(part,options);
        position(layout, () -> {
            var current = VanillaOptions.read(draft,part);
            var edited = current.layout();
            edited.anchor = layout.anchor;
            edited.x = layout.x;
            edited.y = layout.y;
            current.positioned(edited).write(draft,part);
        });
        action("hudinfo.vanilla.reset_position", Component.translatable("hudinfo.vanilla.reset_position"),
            () -> options.resetPosition().write(draft,part),null);
        if(!screen.canvasLocked(part.id))placementActions();
        navigation("hudinfo.editor", () -> screen.hudCanvas(part, null));
        if(part.panel()){for(var binding:StudioPanelBindings.fields(part)){bound(binding);if(!binding.control().equals("hudinfo.panel.panelStyle")&&!binding.control().equals("hudinfo.panel.demoBosses")&&dev.hudinfo.vanilla.NativePanelOptions.read(draft,part).text("panelStyle").equals("VANILLA")){var field=fields.removeLast();fields.add(new Field(field.key(),field.add(),field.role(),false));}}
            int group=dev.hudinfo.vanilla.NativePanelOptions.read(draft,part).integer("group");
            if(group>0)for(var binding:StudioPanelBindings.groupFields(part,group))bound(binding);return;}
        if (!StatusOptions.supported(part)) return;

        var status = StatusOptions.read(draft,part);
        if(part==VanillaPart.HEALTH||part==VanillaPart.ARMOR)adaptive(part.name());
        var local = StatusOptions.child(StatusOptions.section(draft,part),"theme");
        toggle("hudinfo.status.custom",status.custom(),
            () -> StatusOptions.chooseCustom(draft,part,!status.custom()));
        if(!status.custom())status("hudinfo.studio.style_inactive",Component.translatable("hudinfo.studio.style_inactive"),Component.translatable("hudinfo.studio.style_inactive_help"));
        if (part == VanillaPart.HUNGER && status.custom() && dev.hudinfo.food.FoodInfo.appleSkinForecastEnabled()) {
            pointerNotice("hudinfo.food.native_fallback", "hudinfo.food.native_fallback_help");
            button("hudinfo.status.visibility", Component.translatable("hudinfo.status.visibility",
                Component.translatable("hudinfo.status.visibility."+lower(status.visibility()))), () ->
                StatusOptions.edit(draft,part,"behavior").addProperty("visibility",
                    next(List.of(StatusOptions.Visibility.values()),status.visibility()).name()), null);
            return;
        }
        numberRow("hudinfo.opacity", "hudinfo.studio.numeric_opacity", status.opacity(), 0, 1, .05,
            v -> StatusOptions.edit(draft, part, "theme").addProperty("opacity", v), null);
        resetIndicator("opacity",local,key -> StatusOptions.edit(draft,part,"theme"));
        var overflow=dev.hudinfo.vanilla.VitalOptions.read(draft,part).mode();
        boolean iconRows=(part==VanillaPart.HEALTH||part==VanillaPart.ARMOR)
            &&overflow!=dev.hudinfo.vanilla.VitalOptions.Mode.STANDARD&&overflow!=dev.hudinfo.vanilla.VitalOptions.Mode.BAR&&overflow!=dev.hudinfo.vanilla.VitalOptions.Mode.NUMERIC
            &&!dev.hudinfo.vanilla.CharacterPanel.selected(draft);
        if(iconRows)for(var binding:StudioBindings.styles("native."+part.id)){
            if(java.util.Set.of("hudinfo.indicator.color","hudinfo.indicator.warning","hudinfo.indicator.critical").contains(binding.control()))bound(binding);
        }else boundStyles("native."+part.id);
        var visibility=Arrays.stream(StatusOptions.Visibility.values()).filter(v -> part!=VanillaPart.LEVEL || v!=StatusOptions.Visibility.BELOW_WARNING).toList();
        button("hudinfo.status.visibility",Component.translatable("hudinfo.status.visibility",
            Component.translatable("hudinfo.status.visibility."+lower(status.visibility()))),() ->
            StatusOptions.edit(draft,part,"behavior").addProperty("visibility",next(visibility,status.visibility()).name()),null);
        button("hudinfo.indicator.group",Component.translatable("hudinfo.indicator.group",status.group()),() ->
            StatusOptions.edit(draft,part,"layout").addProperty("group",(status.group()+1)%4),
                    Component.translatable("hudinfo.indicator.group_help"));
        if (part != VanillaPart.LEVEL) {
            slider("hudinfo.status.warning", status.warning(), 0, 100, 1, v -> {
                var behavior = StatusOptions.edit(draft,part,"behavior");
                behavior.addProperty("warning",v);
                var critical = behavior.get("critical");
                double oldCritical = critical == null ? status.critical() : critical.getAsDouble();
                if (oldCritical > v) behavior.addProperty("critical",v);
                var threshold = screen.inspectorControl("hudinfo.status.critical");
                if (threshold instanceof ValueSlider slider) slider.setMaximum(v,Math.min(oldCritical,v));
            });
            slider("hudinfo.status.critical", status.critical(), 0, status.warning(), 1, v ->
                StatusOptions.edit(draft,part,"behavior").addProperty("critical",
                    Math.min(v,StatusOptions.read(draft,part).warning())));
        }
        if (part == VanillaPart.HEALTH) toggle("hudinfo.status.damageBlink",status.damageBlink(),() ->
            StatusOptions.edit(draft,part,"behavior").addProperty("damageBlink",!status.damageBlink()));
        if(part==VanillaPart.ARMOR){
            if(!iconRows)slider("hudinfo.status.armorScale",status.armorScale(),1,100,1,v -> StatusOptions.edit(draft,part,"behavior").addProperty("armorScale",v));
            toggle("hudinfo.status.toughness_option",status.toughness(),() -> StatusOptions.edit(draft,part,"behavior").addProperty("toughness",!status.toughness()));
        }
        styleActions("native."+part.id);
        action("hudinfo.status.reset",Component.translatable("hudinfo.status.reset"),()->{StatusOptions.reset(draft,part);VanillaOptions.DEFAULT.write(draft,part);},null);
        if(part==VanillaPart.HUNGER)toggle("hudinfo.status.saturation",status.saturationUnavailable(),() ->
            StatusOptions.edit(draft,part,"behavior").addProperty("saturationUnavailable",!status.saturationUnavailable()));
    }

    private void menuPreset(String id,boolean modern){screen.edit(dev.hudinfo.config.PreviewSession.Intent.EDIT,()->{
        var module=draft.module(id);module.enabled=true;var j=module.settings;
        j.addProperty("layoutOwner","ARCHUI");j.addProperty("menuStyle",modern?"MODERN":"MINIMAL");j.addProperty("arrangement",modern?"TWO_COLUMN":"NATIVE");j.addProperty("buttonTextureSource",modern?"ARCHUI":"NATIVE");
        j.addProperty("panel",modern);j.addProperty("buttonWidth",120);j.addProperty("buttonHeight",24);j.addProperty("gap",6);j.addProperty("padding",12); // A layout preset never changes the Studio launcher preference.
        module.layout.anchor=dev.hudinfo.hud.Anchor.CENTER;module.layout.x=0;module.layout.y=.06;module.layout.scale=1;
    });}
    private void menu(String id){if(id.equals("main_menu")||id.equals("pause_menu")){button("hudinfo.menu.preset_standard",Component.translatable("hudinfo.menu.preset_standard"),()->menuPreset(id,false),Component.translatable("hudinfo.menu.preset_help"));button("hudinfo.menu.preset_modern",Component.translatable("hudinfo.menu.preset_modern"),()->menuPreset(id,true),Component.translatable("hudinfo.menu.preset_help"));}if(dev.hudinfo.menu.MenuVisibility.supports(id))visibilityActions();if(id.equals("external_providers")){for(int i=0;i<2;i++)status("hudinfo.external.status"+i,dev.hudinfo.external.ContextProviders.text("provider_status",i==0?"Jade":"WTHIT",dev.hudinfo.external.ContextProviders.text(dev.hudinfo.external.ContextProviders.status(i))),dev.hudinfo.external.ContextProviders.text("contract"));for(String target:List.of("block_info","entity_info","crop_info"))contextButton("hudinfo.external.style."+target,Component.translatable("hudinfo.module."+target),()->{screen.selectHudCanvas("component."+target);screen.init(screen.width,screen.height);},dev.hudinfo.external.ContextProviders.text("fallback_style"));status("hudinfo.external.contract",dev.hudinfo.external.ContextProviders.text("contract"),null);var module=draft.modules.getOrDefault(id,new HudConfig.Module());toggle("hudinfo.enabled",module.enabled,()->draft.module(id).enabled=!module.enabled);for(var binding:MenuBindings.fields(id,"LOCAL"))bound(binding);return;}if(id.equals("recipe_integration"))status("hudinfo.recipes.status",dev.hudinfo.recipe.RecipeViewer.text("status",dev.hudinfo.recipe.RecipeViewer.text(dev.hudinfo.recipe.RecipeViewer.status())),null);if(id.equals("pinned_advancement"))contextButton("hudinfo.adv.unpin",Component.translatable("hudinfo.adv.unpin"),()->dev.hudinfo.advancement.AdvancementData.unpin(),null);if(id.equals("inventory_guard")){guard();return;}if(id.equals("notifications"))status("hudinfo.notice.contract",Component.translatable("hudinfo.notice.contract"),Component.translatable("hudinfo.notice.contract_help"));else if(id.equals("chat"))status("hudinfo.chat.contract",Component.translatable("hudinfo.chat.contract"),Component.translatable("hudinfo.chat.contract_help"));else if(id.equals("external_providers")||id.equals("recipe_integration")){}else if(dev.hudinfo.menu.MenuOptions.previewOnly(id))status("hudinfo.menu.preview_action",Component.translatable("hudinfo.menu.preview_action"),Component.translatable("hudinfo.menu.preview_only"));else status("hudinfo.menu.native_status",Component.translatable("hudinfo.menu.native_status",Component.translatable("hudinfo.menu.fallback."+(dev.hudinfo.menu.MenuOptions.lists(id)?dev.hudinfo.menu.ListScreens.status(id):dev.hudinfo.menu.NativeMenus.status(id)).toLowerCase(java.util.Locale.ROOT))),Component.translatable("hudinfo.menu.fallback_help"));var m=draft.modules.getOrDefault(id,new HudConfig.Module());toggle("hudinfo.enabled",m.enabled,()->draft.module(id).enabled=!m.enabled);geometry(m.layout,()->draft.module(id).layout=m.layout);numberRow("hudinfo.opacity","hudinfo.studio.numeric_opacity",m.layout.opacity,0,1,.05,v->draft.module(id).layout.opacity=v,null);int group=m.layout.group==null?0:m.layout.group;button("hudinfo.indicator.group",Component.translatable("hudinfo.indicator.group",group),()->draft.module(id).layout.group=(group+1)%4,null);for(var binding:MenuBindings.fields(id,"LOCAL"))bound(binding);if(group>0)for(var binding:MenuBindings.fields(id,"GROUP"))bound(binding);var buttons=dev.hudinfo.menu.MenuOptions.buttons(id);var role=screen.selectedMenuRole(id);if(role!=null){button("hudinfo.menu.selected_button",Component.translatable("hudinfo.menu.selected_button",buttons.stream().filter(i->i.role().equals(role)).findFirst().orElseThrow().label()),()->{int index=java.util.stream.IntStream.range(0,buttons.size()).filter(i->buttons.get(i).role().equals(role)).findFirst().orElse(0);screen.selectMenuRole(id,buttons.get((index+1)%buttons.size()).role());},null);for(var binding:MenuBindings.buttons(id,role))bound(binding);}}
    private void tooltip(){status("hudinfo.recipes.hint",dev.hudinfo.recipe.RecipeViewer.text("hint"),null);var module=draft.modules.getOrDefault("item_tooltip",new HudConfig.Module());toggle("hudinfo.enabled",module.enabled,()->draft.module("item_tooltip").enabled=!module.enabled);for(String scope:List.of("LOCAL","GROUP","GLOBAL"))action("hudinfo.tooltip.scope_"+scope.toLowerCase(Locale.ROOT),Component.translatable("hudinfo.tooltip.scope_"+scope.toLowerCase(Locale.ROOT)),()->screen.tooltipScope(scope),null);
 for(var b:TooltipBindings.fields(screen.tooltipScope))if(screen.advancedProperties()||java.util.Set.of("tooltipStyle","informationMode","detail","opacity","rarityBorder","scroll","demo").contains(b.path().substring(b.path().lastIndexOf('.')+1)))bound(b);for(var b:StudioBindings.equipment("equipment_info"))if(b.path().endsWith("enableItemComparison")||b.path().endsWith("comparisonDetailLevel")||b.path().endsWith("lowDurabilityThreshold"))bound(b);navigation(screen.advancedProperties()?"hudinfo.studio.inspector.basic":"hudinfo.studio.inspector.advanced",screen::toggleAdvancedProperties);}

    private void module(String id) {
        if(id.startsWith("equipment_"))recipeContext(id);
        var module=draft.modules.getOrDefault(id,new HudConfig.Module());
        boolean equipmentPanel=id.equals("equipment_armor")&&dev.hudinfo.equipment.EquipmentPanelOptions.read(module.settings).layout()!=dev.hudinfo.equipment.EquipmentPanelOptions.Layout.LEGACY;
        toggle("hudinfo.enabled",module.enabled,() -> draft.module(id).enabled=!module.enabled);
        numberRow("hudinfo.opacity", "hudinfo.studio.numeric_opacity", module.layout.opacity, 0, 1, .05,
            v -> draft.module(id).layout.opacity = v, null);
        if(dev.hudinfo.config.SharedTargetPlacement.IDS.contains(id)&&dev.hudinfo.config.SharedTargetPlacement.editable(draft))toggle("hudinfo.target.shared",dev.hudinfo.config.SharedTargetPlacement.enabled(draft),()->{dev.hudinfo.config.SharedTargetPlacement.enabled(draft,!dev.hudinfo.config.SharedTargetPlacement.enabled(draft));screen.refreshInspector();});
        if(dev.hudinfo.config.SharedTargetPlacement.active(draft,id)){slider("hudinfo.scale",module.layout.scale,.5,3,.05,v->draft.module(id).layout.scale=v);var shared=dev.hudinfo.config.SharedTargetPlacement.shared(draft);position(shared,()->dev.hudinfo.config.SharedTargetPlacement.write(draft,shared));}else geometry(module.layout,() -> draft.module(id).layout=module.layout);
        if(!screen.canvasLocked(id)&&screen.supportsPlacement(id))placementActions();
        toggle("hudinfo.fit_small",module.layout.fitSmallScreens,()->draft.module(id).layout.fitSmallScreens=!module.layout.fitSmallScreens);
        slider("hudinfo.z_order",module.layout.zIndex,-100,100,1,v->draft.module(id).layout.zIndex=(int)v);
        button("hudinfo.local_theme",Component.translatable("hudinfo.studio.component_theme",Component.translatable(
            module.themeOverride==null?"hudinfo.studio.follow_global_theme":module.themeOverride.translationKey())),() -> {
            if(module.styleOverride==null)draft.module(id).themeOverride=module.themeOverride==null?ThemeId.VANILLA
                :module.themeOverride==ThemeId.CUSTOM?null:module.themeOverride.next();
        },null);
        var themeField=fields.removeLast();
        fields.add(new Field(themeField.key(),(x,y,w)->{var widget=themeField.add().place(x,y,w);widget.active=module.styleOverride==null;if(!widget.active)widget.setTooltip(Tooltip.create(Component.translatable("hudinfo.stability.custom_colors_help")));return widget;},Role.PROPERTY,module.styleOverride==null));
        if (id.equals("block_info")) {
            var property = StudioProperties.BLOCK_MODE;
            var mode = property.read().apply(draft);
            button(property.target().focus(), Component.translatable(property.target().focus(),
                Component.translatable("hudinfo.block_info.mode." + lower(mode))),
                () -> property.write().accept(draft, next(List.of(dev.hudinfo.config.BlockInfoOptions.values()), mode)),
                StudioSources.label(property.source().apply(draft) == StudioProperties.Source.LOCAL
                    ? StudioBindings.Source.LOCAL : StudioBindings.Source.DEFAULT));
            if (property.source().apply(draft) == StudioProperties.Source.LOCAL) {
                action("hudinfo.block_info.inherit_mode", Component.translatable("hudinfo.block_info.inherit_mode"),
                    () -> property.inherit().accept(draft), StudioSources.label(StudioBindings.Source.LOCAL));
            }
        }
        if (id.equals("environment_info")) {
            var mode = StudioProperties.ENVIRONMENT_MODE.read().apply(draft);
            environmentOption(StudioProperties.ENVIRONMENT_MODE, Component.translatable("hudinfo.environment.mode." + lower(mode)),
                next(List.of(dev.hudinfo.config.EnvironmentOptions.Mode.values()), mode));
            for (var property : List.of(StudioProperties.ENVIRONMENT_BLOCK, StudioProperties.ENVIRONMENT_SKY)) {
                boolean value = property.read().apply(draft);
                environmentOption(property, Component.translatable(value ? "options.on" : "options.off"), !value);
            }
        }
        switch (id) {
            case "entity_info" -> entityOptions(module);
            case "effect_info" -> effectOptions(module);
            case "crop_info" -> cropOptions(module);
            case "interaction_info" -> {
                boolean shown = StudioProperties.WORLD_OFFERS.read().apply(draft);
                environmentOption(StudioProperties.WORLD_OFFERS, Component.translatable(shown ? "options.on" : "options.off"), !shown);
                action("hudinfo.interaction.world_offers.reset", Component.translatable("hudinfo.interaction.world_offers.reset"),
                    () -> StudioProperties.WORLD_OFFERS.write().accept(draft, true), null);
            }
        }
        if(id.equals("equipment_info"))navigation("hudinfo.tooltip.open",()->screen.hudCanvas(null,"item_tooltip"));
        if(id.equals("equipment_armor"))adaptive(id);
        if(id.equals("equipment_armor")&&dev.hudinfo.equipment.EquipmentPanelOptions.read(module.settings).layout()!=dev.hudinfo.equipment.EquipmentPanelOptions.Layout.LEGACY)equipmentOrder();
        if (id.startsWith("equipment_")) {
            for (var binding : StudioBindings.equipment(id))if(!(id.equals("equipment_info")&&java.util.Set.of("enableItemComparison","comparisonDetailLevel","lowDurabilityThreshold").contains(binding.path().substring(binding.path().lastIndexOf('.')+1)))&&(!equipmentPanel||!java.util.Set.of("showNumbers","showPercentage","showDurabilityBar").contains(binding.path().substring(binding.path().lastIndexOf('.')+1))))inventoryBinding(binding);
        }
        if(IndicatorStyle.supported(id)) {if(equipmentPanel){for(var binding:StudioBindings.styles(id))if(java.util.Set.of("hudinfo.indicator.color","hudinfo.indicator.warning","hudinfo.indicator.critical","hudinfo.indicator.textColor").contains(binding.control()))bound(binding);}else boundStyles(id);styleActions(id);}
        navigation("hudinfo.editor", () -> screen.hudCanvas(null, id));
        var context=dev.hudinfo.widget.WidgetOptions.custom(id)?dev.hudinfo.widget.WidgetOptions.rule(draft,id):ContextRule.read(module.context,id);
        var rules=ContextRule.compatible(id);
        if(rules.size()>1)button("hudinfo.indicator.rule",Component.translatable("hudinfo.indicator.rule",value(context.rule())),
            () -> context(draft.module(id)).addProperty("rule",next(rules,context.rule()).name()),null);
        if(context.rule()==ContextRule.Rule.HEALTH_BELOW || context.rule()==ContextRule.Rule.DURABILITY_BELOW)
            slider("hudinfo.indicator.threshold",context.threshold(),0,100,1,v -> context(draft.module(id)).addProperty("threshold",v));
        button("hudinfo.indicator.priority",Component.translatable("hudinfo.indicator.priority",value(context.priority())),
            () -> context(draft.module(id)).addProperty("priority",next(List.of(ContextRule.Priority.values()),context.priority()).name()),null);
        toggle("hudinfo.indicator.optional",context.optional(),() -> context(draft.module(id)).addProperty("optional",!context.optional()));
        action("hudinfo.indicator.reset_behavior",Component.translatable("hudinfo.indicator.reset_behavior",""),()->{draft.module(id).context=null;draft.module(id).layout.group=null;},null);
        int group=module.layout.group==null?0:module.layout.group;
        button("hudinfo.indicator.group",Component.translatable("hudinfo.indicator.group",group),
                () -> draft.module(id).layout.group=(group+1)%4, Component.translatable("hudinfo.indicator.group_help"));
    }

    private void contextSections(String owner){for(var b:InformationBindings.fields(owner))bound(b);if(owner.equals("block_info")){for(var b:InfoCardBindings.fields("LOCAL"))bound(b);var m=draft.modules.get(owner);if(m!=null&&m.layout.group!=null&&m.layout.group>0)for(var b:InfoCardBindings.fields("GROUP"))bound(b);}}
    private void entityOptions(HudConfig.Module module) {
        var options = dev.hudinfo.config.EntityOptions.read(module.settings);
        String owner = "entity_info", prefix = "hudinfo.entity.";
        moduleChoice(owner, "displayMode", prefix + "mode", options.mode(), "hudinfo.equipment.mode.",
                new dev.hudinfo.config.EntityOptions.Mode[] {
                    dev.hudinfo.config.EntityOptions.Mode.COMPACT, dev.hudinfo.config.EntityOptions.Mode.DETAILED
                });
        moduleNumber(owner, "maximumDistance", prefix + "maximum_distance", options.maximumDistance(), 1, 64, 1);
        moduleNumber(owner, "hideDelay", prefix + "hide_delay", options.hideDelay(), 0, 3, .1);
        var values = options.write(null);
        for (String key : dev.hudinfo.config.EntityOptions.TOGGLES) moduleToggle(owner, key, prefix + "option." + key, values);
        for (String key : dev.hudinfo.config.EntityOptions.OPTIONAL_TOGGLES) moduleToggle(owner, key, prefix + "option." + key, values);
        resetModuleOptions(owner, dev.hudinfo.config.EntityOptions.defaults()::write);
    }

    private void effectOptions(HudConfig.Module module) {
        var options = dev.hudinfo.config.EffectOptions.read(module.settings);
        String owner = "effect_info", prefix = "hudinfo.effect.";
        moduleChoice(owner, "displayMode", prefix + "displayMode", options.mode(), prefix + "value.");
        moduleChoice(owner, "direction", prefix + "direction", options.direction(), prefix + "value.");
        moduleChoice(owner, "sorting", prefix + "sorting", options.sorting(), prefix + "value.");
        moduleNumber(owner, "columns", prefix + "columns", options.columns(), 1, 8, 1);
        moduleNumber(owner, "spacing", prefix + "spacing", options.spacing(), 0, 16, 1);
        moduleNumber(owner, "maximumVisible", prefix + "maximum", options.maximumVisible(), 1, 32, 1);
        moduleNumber(owner, "warningThreshold", prefix + "threshold", options.warningThreshold(), 1, 120, 1);
        var values = options.write(null);
        for (String key : dev.hudinfo.config.EffectOptions.TOGGLES) {
            if ((key.equals("showNames") || key.equals("showDurationBars"))
                    && options.mode() != dev.hudinfo.config.EffectOptions.Mode.DETAILED) continue;
            if (key.equals("showLevels") && options.mode() == dev.hudinfo.config.EffectOptions.Mode.MINIMAL) continue;
            moduleToggle(owner, key, prefix + "option." + key, values);
        }
        var filterValues=module.settings.deepCopy();if(!filterValues.has("harmfulOnly"))filterValues.addProperty("harmfulOnly",false);moduleToggle(owner,"harmfulOnly","hudinfo.effect.option.harmfulOnly",filterValues);
        resetModuleOptions(owner, dev.hudinfo.config.EffectOptions.defaults()::write);
    }

    private void cropOptions(HudConfig.Module module) {
        var options = dev.hudinfo.config.CropOptions.read(module.settings);
        String owner = "crop_info", prefix = "hudinfo.crop.";
        moduleChoice(owner, "displayMode", prefix + "mode", options.mode(), "hudinfo.effect.value.");
        moduleChoice(owner, "estimateMode", prefix + "estimate_mode", options.estimateMode(), prefix + "estimate_mode.");
        moduleNumber(owner, "maximumDistance", prefix + "maximum_distance", options.maximumDistance(), 1, 64, 1);
        moduleNumber(owner, "hideDelay", prefix + "hide_delay", options.hideDelay(), 0, 3, .1);
        var values = options.write(null);
        for (String key : dev.hudinfo.config.CropOptions.TOGGLES) moduleToggle(owner, key, prefix + "option." + key, values);
        moduleToggle(owner, "showAssumptions", prefix + "assumptions_option", values);
        if (options.estimateMode() == dev.hudinfo.config.CropOptions.EstimateMode.CUSTOM) {
            fields.add(new Field(prefix + "assumed_speed", (x, y, w) -> {
                var label = Component.translatable(prefix + "assumed_speed");
                var input = screen.studioInput(x, y, w, label);
                input.setMaxLength(4);
                input.setTooltip(Tooltip.create(Component.translatable(prefix + "assumed_help")));
                input.setValue(options.assumedRandomTickSpeed() == null ? "" : options.assumedRandomTickSpeed().toString());
                screen.labelInspector(input, label);
                screen.editText(input, value -> {
                    boolean valid = value.matches("[0-9]{1,4}") && Integer.parseInt(value) <= 4096;
                    StudioChrome.feedback(input, valid || value.isEmpty() ? null : Component.translatable("hudinfo.studio.input_range", "0", "4096"));
                    if (valid) writeModuleOption(owner, "assumedRandomTickSpeed", Integer.parseInt(value));
                    else if (value.isEmpty()) draft.module(owner).settings.remove("assumedRandomTickSpeed");
                });
                return screen.inspectorWidget(input);
            }));
        }
        resetModuleOptions(owner, dev.hudinfo.config.CropOptions.defaults()::write);
    }

    private void moduleToggle(String owner, String key, String label, JsonObject values) {
        boolean enabled = values.get(key).getAsBoolean();
        toggle(label, enabled, () -> writeModuleOption(owner, key, !enabled));
    }

    private void moduleNumber(String owner, String key, String label, double value, double min, double max, double step) {
        DoubleConsumer write = next -> writeModuleOption(owner, key, step >= 1 ? Math.rint(next) : next);
        numberRow(label, label + ".exact", value, min, max, step, write, null);
    }

    private void moduleChoice(String owner, String key, String label, Enum<?> current, String choicesPrefix) {
        moduleChoice(owner, key, label, current, choicesPrefix, current.getDeclaringClass().getEnumConstants());
    }

    private void moduleChoice(String owner, String key, String label, Enum<?> current, String choicesPrefix, Enum<?>[] choices) {
        var labels = Arrays.stream(choices).map(value -> Component.translatable(choicesPrefix + lower(value))).toArray(Component[]::new);
        fields.add(new Field(label, (x, y, w) -> {
            var control = screen.studioSegments(x, y, w, labels, current.ordinal(), index -> {
                writeModuleOption(owner, key, choices[index].name());
                screen.refreshInspector();
            });
            screen.labelInspector(control, Component.translatable(label, ""));
            return control;
        }));
    }

    private void writeModuleOption(String owner, String key, Object value) {
        var module = draft.module(owner);
        var settings = module.settings.deepCopy();
        if (value instanceof Number number) settings.addProperty(key, number);
        else if (value instanceof Boolean flag) settings.addProperty(key, flag);
        else settings.addProperty(key, value.toString());
        module.settings = settings;
    }

    private void resetModuleOptions(String owner, java.util.function.UnaryOperator<JsonObject> defaults) {
        action("hudinfo.equipment.reset_options", Component.translatable("hudinfo.equipment.reset_options"), () -> {
            var module = draft.module(owner);
            module.settings = defaults.apply(module.settings);
        }, null);
    }

    private <T> void environmentOption(StudioProperties.Property<T> property, Component value, T nextValue) {
        String key = property.target().focus();
        boolean local = property.source().apply(draft) == StudioProperties.Source.LOCAL;
        var scope = StudioSources.label(local ? StudioBindings.Source.LOCAL : StudioBindings.Source.DEFAULT);
        button(key, Component.translatable(key, value), () -> property.write().accept(draft, nextValue), scope);
        if (local) action(key + ".inherit", Component.translatable(key + ".inherit"),
            () -> property.inherit().accept(draft), scope);
    }

    private void pointer(String owner) {
        boolean cross = owner.equals(dev.hudinfo.config.PointerOptions.CROSSHAIR);
        boolean foreign = cross ? dev.hudinfo.hud.CrosshairStyle.FOREIGN : dev.hudinfo.hud.MenuCursor.FOREIGN;
        for (var raw : StudioProperties.POINTERS) {
            if (!owner.equals(raw.target().context())) continue;
            @SuppressWarnings("unchecked")
            var property = (StudioProperties.Property<com.google.gson.JsonElement>) raw;
            var value = property.read().apply(draft).getAsJsonPrimitive();
            String key = property.target().focus();
            String leaf = key.substring(key.lastIndexOf('.') + 1);
            if (foreign || !property.available().test(draft)) {
                button(key, Component.translatable(key, ""), () -> {},
                    Component.translatable(foreign ? "hudinfo.pointer.foreign" : java.util.Set.of("friendly","hostile","neutral","player","block","contextMarks").contains(leaf) ? "hudinfo.pointer.requires_context" : "hudinfo.pointer.requires_shape"));
                var inactive = fields.removeLast();
                fields.add(new Field(inactive.key(), inactive.add(), Role.PROPERTY, false));
                continue;
            }
            if (leaf.equals("shape")) {
                var choices = dev.hudinfo.config.PointerOptions.shapes(owner);
                var shape = dev.hudinfo.config.PointerOptions.Shape.valueOf(value.getAsString());
                button(key, Component.translatable(key, Component.translatable("hudinfo.pointer.shape." + lower(shape))), () -> {
                    property.write().accept(draft, new com.google.gson.JsonPrimitive(next(choices, shape).name()));
                    screen.refreshInspector();
                }, null);
            } else if (value.isBoolean()) {
                toggle(key, value.getAsBoolean(), () ->
                    property.write().accept(draft, new com.google.gson.JsonPrimitive(!value.getAsBoolean())));
            } else if (value.isNumber()) {
                double lo = leaf.equals("size") ? .5 : leaf.equals("opacity") ? 0 : leaf.equals("gap") ? 0 : 1;
                double hi = leaf.equals("size") ? 2 : leaf.equals("opacity") ? 1 : leaf.equals("gap") ? 4 : 3;
                double step = leaf.equals("size") || leaf.equals("opacity") ? .05 : 1;
                numberRow(key, key + ".exact", value.getAsDouble(), lo, hi, step,
                    number -> property.write().accept(draft, new com.google.gson.JsonPrimitive(number)), null);
            } else {
                pointerColor(key, value.getAsString(), text -> property.write().accept(draft, new com.google.gson.JsonPrimitive(text)));
            }
            var source = property.source().apply(draft);
            attachLeafActions(key, key + ".inherit", key + ".reset",
                StudioSources.label(source == StudioProperties.Source.LOCAL ? StudioBindings.Source.LOCAL : StudioBindings.Source.DEFAULT),
                leaf.equals("contextMarks")?Tooltip.create(Component.translatable("hudinfo.pointer.contextMarks.help")):null, () -> source == StudioProperties.Source.LOCAL, true,
                () -> property.write().accept(draft, StudioProperties.pointerValue(
                    dev.hudinfo.config.PointerOptions.read(new HudConfig(), owner), leaf)),
                () -> property.inherit().accept(draft));
        }
    }

    private void pointerColor(String key, String value, Consumer<String> write) {
        fields.add(new Field(key, (x,y,w) -> {
            var color = new ColorInput(x,y,w,Component.translatable(key),value,false,false);
            var edit = color.box;
            var palette = screen.button(x,y,24,colorSwatch(value), () ->
                screen.chooseColor(color.accepted, edit::setValue, false));
            palette.setTooltip(Tooltip.create(Component.translatable("hudinfo.studio.palette")));
            color.bind(next -> {
                write.accept(next);
                palette.setMessage(colorSwatch(next));
            });
            screen.labelInspector(edit, Component.translatable(key));
            return screen.inspectorWidget(edit);
        }));
    }

    private void pointerNotice(String key, String help) {
        action(key, Component.translatable(key), () -> {}, Component.translatable(help));
        var note = fields.removeLast();
        fields.add(new Field(note.key(), note.add(), Role.CONTEXT, false));
    }

    private void food(HudConfig.Module module) {
        toggle("hudinfo.enabled", module.enabled, () -> draft.module("food_info").enabled = !module.enabled);
        var current = FoodOptions.read(module.settings);
        var defaults = FoodOptions.defaults();
        foodMode("hudinfo.food.mode", "displayMode", current.mode(), defaults.mode());
        if (dev.hudinfo.food.FoodMeter.APPLE_SKIN) {
            String label = !dev.hudinfo.food.FoodMeter.VERIFIED_APPLE_SKIN
                ? "hudinfo.food.provider_apple_unknown"
                : dev.hudinfo.food.FoodInfo.appleSkinForecastEnabled()
                    ? "hudinfo.food.provider_apple" : "hudinfo.food.provider_apple_off";
            status("hudinfo.food.barForecast", Component.translatable(label),
                Component.translatable(label + "_help"));
        } else if (StatusOptions.read(draft,VanillaPart.HUNGER).custom()
                && !StatusOptions.read(draft,VanillaPart.HUNGER).style().bar()) {
            pointerNotice("hudinfo.food.numeric_unavailable", "hudinfo.food.numeric_unavailable_help");
        } else {
            boolean forecast = dev.hudinfo.food.FoodMeter.enabled(draft);
            toggle("hudinfo.food.barForecast", forecast,
                () -> module.settings.addProperty(dev.hudinfo.food.FoodMeter.SETTING, !forecast));
            if (module.settings.has(dev.hudinfo.food.FoodMeter.SETTING)) {
                action("hudinfo.food.barForecast.inherit", Component.translatable("hudinfo.pointer.inherit",
                    Component.translatable("hudinfo.food.barForecast","")), () -> module.settings.remove(dev.hudinfo.food.FoodMeter.SETTING), null);
                action("hudinfo.food.barForecast.reset", Component.translatable("hudinfo.pointer.reset",
                    Component.translatable("hudinfo.food.barForecast","")), () -> module.settings.addProperty(dev.hudinfo.food.FoodMeter.SETTING,true), null);
            }
        }
        var values = current.write(null);
        for (String key : List.of("showTooltip","showHunger","showSaturation","showPredicted","showEffects","showProbability")) {
            boolean enabled = values.get(key).getAsBoolean();
            Component help = switch (key) {
                case "showPredicted", "showEffects", "showProbability" -> Component.translatable("hudinfo.food.help." + key);
                default -> null;
            };
            toggle("hudinfo.food.option." + key, enabled, () ->
                draft.module("food_info").settings.addProperty(key, !enabled), help);
        }
        action("hudinfo.equipment.reset_options", Component.translatable("hudinfo.equipment.reset_options"),
            () -> draft.module("food_info").settings = defaults.write(module.settings), null);
    }

    private <T extends Enum<T>> void foodMode(String title, String key, T value, T defaultValue) {
        button(title, Component.translatable(title, Component.translatable("hudinfo.food.value." + lower(value))), () -> {
            var choices = List.of(value.getDeclaringClass().getEnumConstants());
            var next = next(choices, value);
            var settings = draft.module("food_info").settings;
            if (next == defaultValue && !"displayMode".equals(key)) settings.remove(key);
            else settings.addProperty(key, next.name());
        }, switch (key) {
            case "forecastHand" -> Component.translatable("hudinfo.food.forecast_hand_help");
            case "displayMode" -> Component.translatable("hudinfo.food.help.mode." + lower(value));
            default -> null;
        });
    }
    private static JsonObject context(HudConfig.Module module){
        if(module.context==null)module.context=new JsonObject();
        return module.context;
    }

    private void geometry(HudConfig.Layout layout, Runnable changed){
        slider("hudinfo.scale",layout.scale,.5,3,.05,v -> {layout.scale=v;changed.run();});
        position(layout,changed);
    }

    /** The first manual edit starts at the measured preview, not an inactive default BOTTOM/0. */
    private HudConfig.Layout nativePositionLayout(VanillaPart part,VanillaOptions options){
        var layout=options.layout();
        if(!options.positioned()){
            var bounds=dev.hudinfo.vanilla.VanillaPreview.bounds(screen.app.vanillaHud(),part,screen.canvasDraft(),screen.gameWidth(),screen.gameHeight(),screen.demoCanvas());
            if(bounds!=null){layout.anchor=dev.hudinfo.hud.Anchor.TOP_LEFT;layout.x=bounds.x()/Math.max(1,screen.gameWidth());layout.y=bounds.y()/Math.max(1,screen.gameHeight());}
        }
        return layout;
    }
    private void position(HudConfig.Layout layout,Runnable changed){
        String menu = screen.menuSelection();
        boolean keepPosition = "main_menu".equals(menu) || "pause_menu".equals(menu);
        contextButton("hudinfo.anchor",Component.translatable("hudinfo.anchor",Component.translatable(layout.anchor.translationKey())),
            () -> screen.choose("hudinfo.anchor",Arrays.stream(dev.hudinfo.hud.Anchor.values()).map(Enum::name).toList(),
                layout.anchor.name(),v->Component.translatable(dev.hudinfo.hud.Anchor.valueOf(v).translationKey()),
                v -> {
                    var anchor = dev.hudinfo.hud.Anchor.valueOf(v);
                    if (layout.anchor == anchor) return;
                    // Rebase the measured menu inside this one draft edit, including the logo-safe fit.
                    int width = screen.gameWidth(), height = screen.gameHeight();
                    var before = keepPosition ? screen.app.hud().elements().stream()
                        .filter(element -> element.id().equals(menu))
                        .map(element -> screen.app.hud().bounds(element,draft,width,height,true))
                        .findFirst().orElse(null) : null;
                    layout.anchor = anchor;
                    if (before != null) dev.hudinfo.hud.HudGeometry.move(layout,before,before.x(),before.y(),width,height);
                    changed.run();
                }),Component.translatable(keepPosition ? "hudinfo.anchor.menu_help" : "hudinfo.anchor.help"));
        numberRow("hudinfo.vanilla.x","hudinfo.vanilla.x.exact",layout.x,-1,1,.01,v -> {layout.x=v;changed.run();},null);
        numberRow("hudinfo.vanilla.y","hudinfo.vanilla.y.exact",layout.y,-1,1,.01,v -> {layout.y=v;changed.run();},null);
    }

    private void styleActions(String owner) {
        action("hudinfo.studio.inherit_all",Component.translatable("hudinfo.studio.inherit_all"),()->{
            for(var binding:StudioBindings.styles(owner))binding.inherit().accept(draft);
            if(owner.startsWith("native.")){var theme=StatusOptions.child(StatusOptions.section(draft,StudioBindings.part(owner)),"theme");if(theme!=null)theme.remove("opacity");}
        },Component.translatable("hudinfo.indicator.inherit_help"));
        if(!owner.startsWith("native."))action("hudinfo.indicator.reset_preset",Component.translatable("hudinfo.indicator.reset_preset"),()->{
            try{var session=screen.app.profiles().edit(draft);var base=session.activeId()==null?new HudConfig():session.preview(session.activeId());
                if(owner.equals("global")){draft.indicatorTheme=base.indicatorTheme;draft.indicatorLayout=base.indicatorLayout;}
                else{var m=draft.module(owner);var b=base.module(owner);m.indicatorTheme=b.indicatorTheme;m.indicatorLayout=b.indicatorLayout;}
            }catch(java.io.IOException ex){screen.errorKey="hudinfo.error.save";}
        },Component.translatable("hudinfo.indicator.reset_help"));
    }
    private void action(String key,Component label,Runnable run,Component hint){
        String owner=StudioScreen.companionOwner(key);
        button(key,label,owner==null?run:()->{run.run();screen.afterLeafAction(owner);},hint);
        var field=fields.removeLast();
        fields.add(new Field(key,field.add(),Role.ACTION,true));
    }
    private void recipeContext(String id){for(var action:dev.hudinfo.recipe.RecipeViewer.Action.values()){String key="hudinfo.recipes."+action.name().toLowerCase(java.util.Locale.ROOT);contextButton(key,dev.hudinfo.recipe.RecipeViewer.text(action.name().toLowerCase(java.util.Locale.ROOT)),()->{if(!screen.demoCanvas()&&dev.hudinfo.recipe.RecipeViewer.context("recipesInfo"))dev.hudinfo.recipe.RecipeViewer.open(recipeInfoStack(id),action);},dev.hudinfo.recipe.RecipeViewer.text("info_help"));var f=fields.removeLast();fields.add(new Field(f.key(),f.add(),Role.ACTION,!screen.demoCanvas()&&dev.hudinfo.recipe.RecipeViewer.context("recipesInfo")&&!recipeInfoStack(id).isEmpty()));}}
    private net.minecraft.world.item.ItemStack recipeInfoStack(String id){var p=net.minecraft.client.Minecraft.getInstance().player;if(p==null)return net.minecraft.world.item.ItemStack.EMPTY;return id.equals("equipment_off_hand")?p.getOffhandItem():id.equals("equipment_armor")?p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST):p.getMainHandItem();}
    private void status(String key,Component label,Component hint){
        fields.add(new Field(key,(x,y,w)->{
            var widget=screen.viewButton(x,y,w,label,()->{});
            widget.setHeight(Math.max(24,screen.inspectorFont().split(label,Math.max(20,w-20)).size()*dev.hudinfo.theme.NativeTypography.lineHeight(screen.inspectorFont())+8));
            widget.active=false;StudioChrome.mark(widget,StudioChrome.Role.STATUS,false);
            StudioChrome.value(widget,label.getString(),hint==null?label:label.copy().append(" · ").append(hint));
            if(hint!=null)widget.setTooltip(Tooltip.create(hint));
            return widget;
        },Role.STATUS,true,"BASIC"));
    }
    // Minecraft separates a focused button's hint and activation instructions with its own period.
    private static Tooltip actionHint(Component hint) {
        String spoken = hint.getString().stripTrailing();
        if (spoken.endsWith(".") && !spoken.endsWith(".."))
            return Tooltip.create(hint, Component.literal(spoken.substring(0, spoken.length() - 1)));
        return Tooltip.create(hint);
    }

    private void contextButton(String key,Component label,Runnable run,Component hint){
        fields.add(new Field(key,(x,y,w)->{var widget=screen.button(x,y,w,label,()->{run.run();if(net.minecraft.client.Minecraft.getInstance().gui.screen()==screen)screen.refreshInspector();});widget.setHeight(Math.max(20,screen.inspectorFont().split(label,Math.max(20,w-20)).size()*dev.hudinfo.theme.NativeTypography.lineHeight(screen.inspectorFont())+8));if(hint!=null)widget.setTooltip(actionHint(hint));return widget;},Role.CONTEXT,true));
    }

    private void adaptive(String owner) {
        var properties=AdaptiveProperties.properties().stream().filter(p->owner.equals(p.target().context())).toList();
        for(int index=0;index<properties.size();index++) {
            var raw=properties.get(index);
            var spec=AdaptiveProperties.specs(owner).get(index);
            if(!AdaptiveProperties.applicable(draft,owner,spec))continue;
            var data=AdaptiveProperties.section(draft,owner,false);
            var current=data!=null&&data.has(spec.field())?data.get(spec.field()):spec.fallback();
            String key=raw.target().focus();
            if(current.isJsonPrimitive()&&current.getAsJsonPrimitive().isBoolean())
                toggle(key,current.getAsBoolean(),()->AdaptiveProperties.write(draft,owner,spec,new com.google.gson.JsonPrimitive(!current.getAsBoolean())));
            else if(current.isJsonPrimitive()&&current.getAsJsonPrimitive().isString()&&spec.choices().isEmpty())
                pointerColor(key,current.getAsString(),value->AdaptiveProperties.write(draft,owner,spec,new com.google.gson.JsonPrimitive(value)));
            else if(!spec.choices().isEmpty())
                button(key,Component.translatable(key,Component.translatable("hudinfo.adaptive.value."+current.getAsString().toLowerCase(Locale.ROOT))),
                    ()->AdaptiveProperties.write(draft,owner,spec,new com.google.gson.JsonPrimitive(
                        spec.choices().get((spec.choices().indexOf(current.getAsString())+1)%spec.choices().size()))),null);
            else numberRow(key,key+".exact",current.getAsDouble(),spec.min(),spec.max(),spec.field().equals("iconScale")?.05:1,
                value->AdaptiveProperties.section(draft,owner,true).addProperty(spec.field(),value),null);
            attachLeafActions(key,key+".inherit",key+".reset",StudioSources.label(data!=null&&data.has(spec.field())?StudioBindings.Source.LOCAL:StudioBindings.Source.DEFAULT),
                null,()->{var section=AdaptiveProperties.section(draft,owner,false);return section!=null&&section.has(spec.field());},
                true,()->AdaptiveProperties.section(draft,owner,true).add(spec.field(),spec.fallback()),
                ()->{var section=AdaptiveProperties.section(draft,owner,false);if(section!=null)section.remove(spec.field());});
        }
    }

    private void equipmentOrder() {
        String key="hudinfo.equipment.panel.order";
        button(key,Component.translatable(key,Component.translatable("hudinfo.slot."+screen.equipmentOrderSlot.getName())),
            ()->{var slots=dev.hudinfo.equipment.EquipmentInfo.SLOTS;screen.equipmentOrderSlot=slots[(java.util.Arrays.asList(slots).indexOf(screen.equipmentOrderSlot)+1)%slots.length];},null);
        action("hudinfo.equipment.panel.move_up",Component.translatable("hudinfo.equipment.panel.move_up"),()->{
            var data=AdaptiveProperties.section(draft,"equipment_armor",true);
            var order=new java.util.ArrayList<>(dev.hudinfo.equipment.EquipmentPanelOptions.read(draft.module("equipment_armor").settings).order());
            int index=order.indexOf(screen.equipmentOrderSlot),previous=(index+order.size()-1)%order.size();
            java.util.Collections.swap(order,index,previous);
            var values=new com.google.gson.JsonArray();order.forEach(slot->values.add(slot.name()));data.add("order",values);
        },null);
        action("hudinfo.equipment.panel.order_reset",Component.translatable("hudinfo.equipment.panel.order_reset"),()->{
            var data=AdaptiveProperties.section(draft,"equipment_armor",false);if(data!=null)data.remove("order");
        },null);
    }
    private void boundStyles(String owner) {
        for (var binding:StudioBindings.styles(owner)) bound(binding);
    }
    private Component bindingSource(StudioBindings.Binding binding) {
        String source=lower(binding.source().apply(draft));
        var label=Component.translatable("hudinfo.studio.scope."+source);
        int split=binding.id().indexOf(".indicator.");
        if(split>=0&&!StudioBindings.applicable(draft,binding.id().substring(0,split),binding.id().substring(split+11)))label.append(" · ").append(Component.translatable("hudinfo.studio.other_mode"));
        if(split>=0&&binding.id().endsWith(".indicator.mode")) {
            String owner=binding.id().substring(0,split);
            var raw=StudioBindings.styleSection(draft,owner,"mode",false);
            if(raw==null||!raw.has("mode"))raw=StudioBindings.styleSection(draft,"global","mode",false);
            if(raw!=null&&raw.has("mode")&&!raw.get("mode").equals(binding.read().apply(draft)))
                label.append(" · ").append(Component.translatable("hudinfo.studio.adapted_mode"));
        }
        return label;
    }
    private Component sourceBadge(StudioBindings.Binding binding) {
        var label=Component.translatable("hudinfo.studio.scope." + lower(binding.source().apply(draft)));
        int split=binding.id().indexOf(".indicator.");
        if(split>=0&&!StudioBindings.applicable(draft,binding.id().substring(0,split),binding.id().substring(split+11)))
            label.append(" · ").append(Component.translatable("hudinfo.studio.other_mode"));
        return label;
    }

    private Tooltip propertyTooltip(StudioBindings.Binding binding) {
        var label = Component.translatable(binding.control(), "").append(" · ").append(bindingSource(binding));
        String key = binding.control();
        String help = key.equals("hudinfo.equipment.critical") ? "durability_limit_help"
            : key.endsWith(".textColor") ? "indicator_text_help"
            : key.equals("hudinfo.indicator.width") || key.equals("hudinfo.indicator.height") ? "indicator_size_help" : null;
        if (help != null) label.append("\n").append(Component.translatable("hudinfo.studio." + help));
        // The button already narrates its name and state. Keep the full visual hover text.
        return binding.kind()==StudioBindings.Kind.BOOLEAN && help==null
            ? Tooltip.create(label,bindingSource(binding)) : Tooltip.create(label);
    }

    private static Component readableChoice(String key,String raw){if(net.minecraft.locale.Language.getInstance().has(key))return Component.translatable(key);String entity="entity.minecraft."+raw.toLowerCase(Locale.ROOT);if(net.minecraft.locale.Language.getInstance().has(entity))return Component.translatable(entity);return Component.literal(java.util.Arrays.stream(raw.toLowerCase(Locale.ROOT).split("_")).filter(s->!s.isBlank()).map(s->Character.toUpperCase(s.charAt(0))+s.substring(1)).collect(java.util.stream.Collectors.joining(" ")));}
    private static Component choiceCaption(String key,String value){
        return key.startsWith("hudinfo.menu.")&&key.contains("_context")?Component.translatable("hudinfo.menu.choice."+key.substring(key.lastIndexOf('_')+1)+"."+value):
            readableChoice((key.startsWith("hudinfo.tooltip.")?"hudinfo.tooltip.value.":key.startsWith("hudinfo.menu.")&&dev.hudinfo.menu.MenuOptions.RESOURCE_FIELDS.stream().anyMatch(k->key.endsWith("_"+k))?"hudinfo.menu.resource_value.":"hudinfo.indicator.value.")+value.toLowerCase(Locale.ROOT),value);
    }
    private boolean bindingAvailable(StudioBindings.Binding binding) {
        int split = binding.id().indexOf(".indicator.");
        return split < 0 || StudioBindings.applicable(draft,
            binding.id().substring(0, split), binding.id().substring(split + 11));
    }

    private void bound(StudioBindings.Binding binding) {
        String key = binding.control();
        if (catalog) {
            // All five binding kinds describe a single property row. Enumerating it needs
            // the same applicability check, but no computed value, tooltip or source badge.
            var meta = binding.metadata();
            fields.add(new Field(key, (x, y, width) -> {
                var live = new StudioInspector(screen);
                live.bound(binding);
                return live.fields.getFirst().add().place(x, y, width);
            }, Role.PROPERTY, bindingAvailable(binding), meta == null ? null : meta.category()));
            return;
        }
        int firstField = fields.size();
        var current = binding.read().apply(draft);
        switch (binding.kind()) {
            case COLOR -> boundColor(binding, current.getAsString());
            case TEXT -> boundText(binding,current.getAsString());
            case NUMBER -> boundNumber(binding, current.getAsDouble());
            case BOOLEAN -> boundToggle(binding,current.getAsBoolean());
            case CHOICE -> fields.add(new Field(key, (x, y, w) -> {
                var caption = choiceCaption(key,current.getAsString());
                var control = screen.viewButton(x,y,w,Component.translatable(key,caption),()->
                    screen.choose(key,binding.choices(),current.getAsString(),value->choiceCaption(key,value),value->binding.set(draft,value)));
                screen.labelInspector(control,Component.translatable(key,""),bindingSource(binding),x,w);
                StudioChrome.value(control,caption.getString(),Component.translatable(key,caption));
                StudioChrome.mark(control, StudioChrome.Role.SELECT, false);
                return control;
            }));
        }
        if (!bindingAvailable(binding)) for(int i=firstField;i<fields.size();i++){var field=fields.get(i);fields.set(i,new Field(field.key(),field.add(),field.role(),false));}
        var metadata=binding.metadata();
        if(metadata!=null&&metadata.category()!=null)for(int i=firstField;i<fields.size();i++){
            var field=fields.get(i);fields.set(i,new Field(field.key(),field.add(),field.role(),field.available(),metadata.category()));
        }
        attachLeafActions(binding);
    }

    private void boundText(StudioBindings.Binding binding,String current){fields.add(new Field(binding.control(),(x,y,w)->{var edit=screen.studioInput(x,y,w,Component.translatable(binding.control()));edit.setMaxLength(256);edit.setValue(current);var label=Component.translatable(binding.control(),"").append(" · ").append(bindingSource(binding));screen.labelInspector(edit,label);edit.setTooltip(Tooltip.create(Component.translatable("hudinfo.menu.resource_help")));screen.editText(edit,value->{binding.set(draft,value);refreshProvenance(binding,edit);});return screen.inspectorWidget(edit);}));}
    private void boundColor(StudioBindings.Binding binding, String current) {
        String key = binding.control();
        fields.add(new Field(key, (x, y, w) -> {
            var color = new ColorInput(x,y,w,Component.translatable(key),current,key.endsWith(".textColor"),false);
            var edit = color.box;
            var label = Component.translatable(key, "").append(" · ").append(bindingSource(binding));
            edit.setTooltip(Tooltip.create(label));
            screen.labelInspector(edit, label);
            var palette = screen.button(x, y, 24, colorSwatch(current), () -> {
                screen.chooseColor(color.accepted, edit::setValue, key.endsWith(".textColor"), StudioBindings.defaultValue(draft,binding).getAsString(), hasParent(binding) ? () -> { screen.edit(dev.hudinfo.config.PreviewSession.Intent.INHERIT, () -> binding.inherit().accept(draft)); } : null);
            });
            palette.setTooltip(Tooltip.create(Component.translatable("hudinfo.studio.palette")));
            color.bind(value -> {
                binding.set(draft, value);
                palette.setMessage(colorSwatch(value));
                StudioChrome.mark(palette, value.equals("AUTO") ? StudioChrome.Role.ACTION : StudioChrome.Role.SWATCH, false);
                refreshProvenance(binding, edit);
            });
            return screen.inspectorWidget(edit);
        }));
    }

    private static Component colorSwatch(String color) {
        return color.equals("AUTO") ? Component.literal("A") : Component.literal("■").withColor(Integer.parseInt(color, 16));
    }

    // These two fields belong to one inspector. Either may be off-page or mounted first.
    private java.util.function.Consumer<dev.hudinfo.config.EquipmentOptions> refreshCritical;

    private dev.hudinfo.config.EquipmentOptions durability(StudioBindings.Binding field) {
        var owner = draft.modules.get(field.metadata().owner());
        return dev.hudinfo.config.EquipmentOptions.read(owner == null ? null : owner.settings);
    }

    private void boundNumber(StudioBindings.Binding binding, double current) {
        String key = binding.control();
        String exactKey = switch (key) {
            case "hudinfo.indicator.width" -> "hudinfo.studio.numeric_width";
            case "hudinfo.inventory.opacity" -> "hudinfo.studio.numeric_opacity";
            default -> key + ".exact";
        };
        double maximum = key.equals("hudinfo.equipment.critical")
            ? durability(binding).lowDurabilityThreshold() : binding.max();
        numberRow(key, exactKey, current, binding.min(), maximum, binding.step(), value -> {
            binding.set(draft, value);
            if (refreshCritical != null && key.equals("hudinfo.equipment.threshold"))
                refreshCritical.accept(durability(binding));
        }, input -> refreshProvenance(binding, input));
    }

    private void numberRow(String key, String exactKey, double current, double min, double max, double step,
            DoubleConsumer set, java.util.function.Consumer<AbstractWidget> updateSource) {
        fields.add(new Field(key, (x, y, w) -> {
            int exactWidth = 42;
            var syncing = new java.util.concurrent.atomic.AtomicBoolean();
            double[] applied = {current};
            String title = Component.translatable(key, "").getString().strip();
            if (title.endsWith(":")) title = title.substring(0, title.length() - 1).stripTrailing();
            var input = screen.studioInput(x + w - exactWidth, y, exactWidth, Component.literal(title), box -> {
                syncing.set(true);
                try {
                    box.setValue(numberLabel(applied[0]));
                    StudioChrome.feedback(box, null);
                } finally { syncing.set(false); }
            });
            input.setMaxLength(9);
            input.setValue(numberLabel(current));
            var slider = screen.inspectorWidget(screen.styledSlider(screen.valueSlider(x, y, w-exactWidth-3,
                key, min, max, step, current, value -> {
                    set.accept(value);
                    applied[0] = value;
                    syncing.set(true);
                    try {
                        input.setValue(numberLabel(value));
                        StudioChrome.feedback(input, null);
                    } finally { syncing.set(false); }
                    if (updateSource != null) updateSource.accept(input);
                })).compact());
            screen.inspectorWidget(input);
            screen.profileControl(exactKey, input);
            if (key.equals("hudinfo.equipment.critical")) {
                input.active = slider.active = max > min;
                refreshCritical = options -> {
                    int value = options.criticalDurabilityThreshold();
                    applied[0] = value;
                    slider.setMaximum(options.lowDurabilityThreshold(), value);
                    input.active = slider.active;
                    syncing.set(true);
                    try {
                        input.setValue(numberLabel(value));
                        StudioChrome.feedback(input, null);
                    } finally { syncing.set(false); }
                    if (updateSource != null) updateSource.accept(input);
                };
            }
            screen.editText(input, text -> {
                if (syncing.get()) return;
                double value;
                try { value = Double.parseDouble(text.replace(',', '.')); }
                catch (NumberFormatException invalid) { value = Double.NaN; }
                double limit = slider.maximum();
                if (!Double.isFinite(value) || value < min || value > limit) {
                    StudioChrome.feedback(input, Component.translatable("hudinfo.studio.input_number",
                        numberLabel(min), numberLabel(limit), numberLabel(applied[0])));
                    return;
                }
                StudioChrome.feedback(input, null);
                double snapped = ValueSlider.quantize(value, min, limit, step);
                set.accept(snapped);
                applied[0] = snapped;
                slider.setMaximum(limit, snapped);
                if (updateSource != null) updateSource.accept(input);
            });
            var name = Component.translatable(key.equals("hudinfo.opacity")&&"chat".equals(screen.menuSelection())?"hudinfo.chat.message_opacity":key, "");
            screen.labelInspector(slider, name);
            // The native slider already reads its full name and current value.
            slider.setTooltip(key.equals("hudinfo.opacity") && "chat".equals(screen.menuSelection())
                    ? actionHint(Component.translatable("hudinfo.chat.message_opacity_help"))
                    : Tooltip.create(Component.literal(title), null));
            input.setTooltip(key.equals("hudinfo.equipment.critical")
                ? Tooltip.create(Component.translatable("hudinfo.studio.durability_limit_help"))
                : Tooltip.create(Component.translatable("hudinfo.studio.input_range", numberLabel(min), numberLabel(max))));
            return slider;
        }));
    }

    private static String numberLabel(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private void refreshProvenance(StudioBindings.Binding binding, AbstractWidget widget) {
        var label = Component.translatable(binding.control(), "");
        widget.setTooltip(propertyTooltip(binding));
        var primary = screen.inspectorControl(binding.control());
        if (primary != null) {
            screen.updateInspectorSource(primary, label, sourceBadge(binding));
            primary.setTooltip(propertyTooltip(binding));
        }
        var inherit = screen.inspectorControl(resetKey(binding));
        if (inherit != null) inherit.active = ownsOverride(binding) && hasParent(binding);
    }

    private boolean ownsOverride(StudioBindings.Binding binding) {
        var source = binding.source().apply(draft);
        return source == StudioBindings.Source.LOCAL || source == StudioBindings.Source.GROUP
            && (binding.path().contains(".containers.groups.")||binding.path().contains(".nativePanelGroups.")||binding.path().contains(".infoCardStyle.GROUP.")||binding.path().contains(".menuGroups."));
    }

    private static boolean hasParent(StudioBindings.Binding binding) {
        return !binding.id().startsWith("global.")
            && !binding.path().contains(".containers.groups.")
            && !binding.id().contains(".equipment.");
    }

    private void attachLeafActions(StudioBindings.Binding binding) {
        if (!bindingAvailable(binding)) {
            var inactive=fields.removeLast();
            fields.add(new Field(inactive.key(),(x,y,w)->{
                int start=screen.children().size();
                var primary=inactive.add().place(x,y,w);
                for(var child:screen.children().subList(start,screen.children().size()))
                    if(child instanceof AbstractWidget widget)widget.active=false;
                return primary;
            },inactive.role(),false));
        }

        attachLeafActions(binding.control(), resetKey(binding), binding.control()+".default", sourceBadge(binding),
            propertyTooltip(binding), () -> ownsOverride(binding), hasParent(binding),
            () -> binding.set(draft, StudioBindings.defaultValue(draft, binding)),
            () -> binding.inherit().accept(draft));
    }

    private void attachLeafActions(String control, String inheritKey, String resetKey, Component scope, Tooltip propertyHelp,
            java.util.function.BooleanSupplier local, boolean hasParent, Runnable resetAction, Runnable inheritAction) {
        var field = fields.removeLast();
        fields.add(new Field(field.key(), (x, y, w) -> {
            int actionWidth = 22;
            int controls = w - actionWidth * 2 - 6;
            var widget = field.add().place(x, y, controls);
            screen.labelInspector(widget, Component.translatable(control, ""), scope, x, w);
            if (propertyHelp != null) widget.setTooltip(propertyHelp);
            var reset = screen.button(x+controls+3, y, actionWidth, Component.translatable("hudinfo.studio.leaf_reset"), () -> {
                screen.edit(dev.hudinfo.config.PreviewSession.Intent.RESET,
                    resetAction);
                screen.refreshInspector();
            });
            StudioChrome.icon(reset, StudioChrome.Icon.RESET);
            reset.setTooltip(Tooltip.create(Component.translatable("hudinfo.studio.leaf_reset_help")));

            var inherit = screen.button(x+controls+actionWidth+6, y, actionWidth, Component.translatable("hudinfo.studio.leaf_inherit"), () -> {
                screen.edit(dev.hudinfo.config.PreviewSession.Intent.INHERIT, inheritAction);
                screen.afterLeafAction(control);
                screen.refreshInspector();
            });
            StudioChrome.icon(inherit, StudioChrome.Icon.INHERIT);
            inherit.active = hasParent && local.getAsBoolean();
            inherit.setTooltip(Tooltip.create(Component.translatable(hasParent
                ? "hudinfo.studio.leaf_inherit_help" : "hudinfo.studio.leaf_no_parent")));

            screen.profileControl(resetKey, reset);
            screen.profileControl(inheritKey, inherit);
            return widget;
        }, field.role(), field.available(), field.category()));
    }


    private static String resetKey(StudioBindings.Binding binding) {
        String key=binding.path().substring(binding.path().lastIndexOf('.')+1);
        return key.equals("color")?"hudinfo.indicator.inherit":"hudinfo.studio.inherit_"+key;
    }
    private void resetIndicator(String property,JsonObject local,java.util.function.Function<String,JsonObject> store) {
        if(local==null||!local.has(property))return;
        action("hudinfo.studio.inherit_"+property,Component.translatable("hudinfo.indicator.inherit"),()->store.apply(property).remove(property),scope(local,null,property));
    }

    private void toggle(String key,boolean enabled,Runnable action){
        toggle(key,enabled,action,null);
    }

    private void toggle(String key,boolean enabled,Runnable action,Component help){
        fields.add(new Field(key, (x, y, w) -> {
            var state=Component.translatable(enabled?"options.on":"options.off");
            var label=key.startsWith("hudinfo.storage.")?
                    Component.translatable("hudinfo.studio.setting_state",Component.translatable(key),state):
                    Component.translatable(key,state);
            var widget = screen.button(x, y, w, label,
                () -> { action.run(); screen.refreshInspector(); });
            StudioChrome.mark(widget, StudioChrome.Role.TOGGLE, enabled);
            if(screen.inspectorFont().width(widget.getMessage())>w-36){var fullLabel=widget.getMessage();screen.labelInspector(widget,Component.translatable(key,""));StudioChrome.value(widget,Component.translatable(enabled?"options.on":"options.off").getString(),fullLabel);}
            if(help!=null)widget.setTooltip(Tooltip.create(help));
            return widget;
        }));
    }

    private void slider(String key,double current,double min,double max,double step,DoubleConsumer setter){
        slider(key,current,min,max,step,setter,null);
    }

    private void slider(String key,double current,double min,double max,double step,DoubleConsumer setter,Component scope){
        fields.add(new Field(key,(x,y,w) -> {
            var slider = screen.inspectorWidget(screen.styledSlider(screen.valueSlider(x, y, w, key, min, max, step, current, setter)));
            if (scope != null) slider.setTooltip(Tooltip.create(scope));
            return slider;
        }));
    }
    private void button(String key,Component label,Runnable action,Component hint){
        fields.add(new Field(key,(x,y,w) -> {
            var widget=screen.button(x,y,w,label,() -> {action.run();screen.refreshInspector();});
            if(screen.inspectorFont().width(label)>w-14){screen.labelInspector(widget,Component.translatable(key,""));String prefix=Component.translatable(key,"").getString().strip();String value=label.getString();if(value.startsWith(prefix)&&value.length()>prefix.length())StudioChrome.value(widget,value.substring(prefix.length()).replaceFirst("^[\\s:·]+",""),label);else {StudioChrome.value(widget,label.getString(),label);widget.setHeight(Math.max(20,screen.inspectorFont().split(label,Math.max(20,w-20)).size()*dev.hudinfo.theme.NativeTypography.lineHeight(screen.inspectorFont())+8));}}
            if(hint!=null)widget.setTooltip(Tooltip.create(hint));
            return widget;
        }));
    }

    private static Component scope(JsonObject local,JsonObject global,String key){
        String source=local!=null && local.has(key)?"local":global!=null && global.has(key)?"global":"inherited";
        return Component.translatable("hudinfo.studio.scope."+source);
    }

    private static Component value(Enum<?> value){return readableChoice("hudinfo.indicator.value."+lower(value),value.name());}
    private static String lower(Enum<?> value){return value.name().toLowerCase(Locale.ROOT);}
    private static <T> T next(List<T> values,T current){return values.get((values.indexOf(current)+1)%values.size());}
}
