package dev.hudinfo.ui;

import com.google.gson.JsonObject;
import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import dev.hudinfo.inventory.container.ContainerScreenAdapterRegistry;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Preferences and context selector; all layout editing uses the existing InventoryLayoutEditor. */
public final class ContainerScreenSettings extends ConfigScreen {
    private int selected,page; private boolean groupMode;
    public ContainerScreenSettings(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> saved){super("hudinfo.containers.settings",app,parent,initial,saved);}
    ContainerScreenSettings openPage(String id, int page) {
        var adapters = ContainerScreenAdapterRegistry.all();
        for (int index = 0; index < adapters.size(); index++) {
            if (adapters.get(index).id().equals(id)) {
                selected = index;
                this.page = page;
                return this;
            }
        }
        throw new IllegalArgumentException("Unknown container " + id);
    }

    ContainerScreenSettings group(boolean value) { groupMode=value;return this; }
    private void change(String key,Object value) { StudioContainerBindings.binding(draft,adapter().id(),groupMode,key).set(draft,value);refreshSources(); }
    private ContainerScreenAdapterRegistry.Adapter adapter(){return ContainerScreenAdapterRegistry.all().get(selected);}
    private JsonObject settings(){return groupMode?ContainerScreenOptions.group(draft.module("inventory_ui").settings,adapter().id()):ContainerScreenOptions.effective(draft.module("inventory_ui").settings,adapter().id());}
    private JsonObject edit(){return groupMode?ContainerScreenOptions.editGroup(draft.module("inventory_ui").settings,adapter().id()):ContainerScreenOptions.edit(draft.module("inventory_ui").settings,adapter().id());}
    private void toggle(String key,boolean value,int y){button(width/2-145,y,290,Component.translatable("hudinfo.inventory.option."+key,Component.translatable(value?"options.on":"options.off")),()->{change(key,!value);rebuildWidgets();});}
    private JsonObject grid(){var j=ContainerScreenOptions.presentationActive(settings(),adapter().id())?ContainerPresentationOptions.edit(edit()):edit();if(!j.has("grid"))j.add("grid",new JsonObject());return j.getAsJsonObject("grid");}
    private double opacity(){try{return settings().get("opacity").getAsDouble();}catch(RuntimeException e){return 1;}}
    private String themeKey(){try{return dev.hudinfo.theme.ThemeId.valueOf(settings().get("themeOverride").getAsString()).translationKey();}catch(RuntimeException e){return "hudinfo.inventory.inherit";}}
    @Override protected void init(){int x=width/2-145;var d=adapter();var o=ContainerScreenOptions.read(settings());boolean chest=dev.hudinfo.inventory.container.ContainerPresentationDescriptor.find(d.id()).isPresent()&&!groupMode;int pages=chest?4:3;page%=pages;
        button(x,32,195,Component.translatable("hudinfo.containers.type."+d.id()),()->{selected=(selected+1)%ContainerScreenAdapterRegistry.all().size();rebuildWidgets();});
        button(x+200,32,90,Component.translatable("hudinfo.page",page+1,pages),()->{page=(page+1)%pages;rebuildWidgets();});
        String modeKey=chest&&o.mode()==InventoryOptions.Mode.CUSTOM_GRID?ContainerPresentationOptions.read(settings()).enabled()?"hudinfo.presentation.mode.true_custom":"hudinfo.presentation.mode.legacy":"hudinfo.inventory.value."+o.mode().name().toLowerCase(Locale.ROOT);
        if(groupMode)button(x,56,290,Component.translatable(modeKey),()->{change("inventoryMode",InventoryOptions.Mode.values()[(o.mode().ordinal()+1)%3].name());rebuildWidgets();});
        else button(x,56,290,Component.translatable(modeKey).append(" ›"),()->minecraft.gui.setScreen(new StudioScreen(app,this,draft,next->draft=ConfigStore.copy(next)).openContainerProperty(d.id(),"@inventory_mode")));
        if(page==0){toggle("enableSearch",o.search(),80);toggle("showCategories",o.categories(),104);toggle("enableSorting",o.sorting(),128);button(x,152,290,Component.translatable("hudinfo.studio.editor"),()->StudioScreen.legacyInventoryCanvas(this,d.id(),groupMode,null));}
        else if(page==1){addRenderableWidget(valueSlider(x,80,290,"hudinfo.inventory.grid.cellSize",18,40,1,o.grid().cellSize(),v->change("grid.cellSize",v)));addRenderableWidget(valueSlider(x,104,290,"hudinfo.inventory.grid.columns",2,12,1,o.grid().columns(),v->change("grid.columns",v)));addRenderableWidget(valueSlider(x,128,290,"hudinfo.inventory.grid.spacing",0,12,1,o.grid().spacing(),v->change("grid.spacing",v)));button(x,152,290,Component.translatable("hudinfo.inventory.theme",Component.translatable(themeKey())),()->{var themes=dev.hudinfo.theme.ThemeId.values();int index=-1;try{index=dev.hudinfo.theme.ThemeId.valueOf(settings().get("themeOverride").getAsString()).ordinal();}catch(RuntimeException ignored){}change("themeOverride",index==themes.length-1?"INHERIT":themes[index+1].name());rebuildWidgets();});}
        else if(page==2){if(d.id().equals("furnace")||d.id().equals("blast_furnace")||d.id().equals("smoker")||d.id().equals("brewing"))toggle("showProgress",ContainerScreenOptions.showProgress(settings()),176);button(x,80,290,Component.translatable(groupMode?"hudinfo.unified.edit_local":"hudinfo.unified.edit_group",Component.translatable("hudinfo.studio.container_group."+d.group())),()->{groupMode=!groupMode;rebuildWidgets();});button(x,104,290,Component.translatable("hudinfo.studio.reset_all"),()->{var j=edit();j.entrySet().clear();j.addProperty("inventoryMode","VANILLA");rebuildWidgets();});button(x,128,290,Component.translatable("hudinfo.unified.inherit"),()->{if(groupMode)edit().entrySet().clear();else ContainerScreenOptions.resetLocal(draft.module("inventory_ui").settings,d.id());rebuildWidgets();});if(groupMode)addRenderableWidget(valueSlider(x,152,290,"hudinfo.inventory.opacity",.15,1,.05,opacity(),v->change("opacity",v)));
            else button(x,152,290,Component.translatable("hudinfo.inventory.opacity",String.format(Locale.ROOT,"%.2f",opacity())).append(" ›"),() ->
                minecraft.gui.setScreen(new StudioScreen(app,this,draft,next->draft=ConfigStore.copy(next))
                    .openContainerProperty(d.id(),"hudinfo.inventory.opacity"))); }
        else{var p=ContainerPresentationOptions.read(settings());button(x,80,290,Component.translatable("hudinfo.presentation.switch.visible",Component.translatable(p.switchVisible()?"options.on":"options.off")),()->{change("presentation.switchVisible",!p.switchVisible());rebuildWidgets();});addRenderableWidget(valueSlider(x,104,290,"hudinfo.presentation.switch.scale",.5,2,.05,p.scale(),v->change("presentation.switchScale",v)));addRenderableWidget(valueSlider(x,128,290,"hudinfo.presentation.switch.x",-1,1,.005,p.x(),v->change("presentation.switchX",v)));addRenderableWidget(valueSlider(x,152,290,"hudinfo.presentation.switch.y",-1,1,.005,p.y(),v->change("presentation.switchY",v)));}
        footer();
        refreshSources();
    }
    private void refreshSources(){var d=adapter();
        for(var field:StudioContainerBindings.fields(d.id(),groupMode)) {
            var binding=StudioContainerBindings.binding(draft,d.id(),groupMode,field);
            for(var child:children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget widget
                && widget.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents label
                && (label.getKey().equals(field.control())||field.control().equals("@inventory_mode")&&label.getKey().startsWith("hudinfo.inventory.value."))) {
                String source=binding.source().apply(draft).name().toLowerCase(Locale.ROOT);
                widget.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.studio.scope."+(source.equals("default")?"inherited":source))));
            }
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){g.fill(0,0,width,height,0xF0101723);super.extractRenderState(g,mx,my,dt);heading(g);}
}
