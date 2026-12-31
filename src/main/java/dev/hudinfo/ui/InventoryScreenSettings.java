package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import dev.hudinfo.theme.ThemeId;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class InventoryScreenSettings extends ConfigScreen {
    private int page; private boolean creativeContext;
    private final Map<String,net.minecraft.client.gui.components.AbstractWidget> categoryControls=new HashMap<>();
    net.minecraft.client.gui.components.AbstractWidget categoryControl(String id){return categoryControls.get(id);}
    private void modeLink(int x,int y,int width){button(x,y,width,Component.translatable("hudinfo.inventory.inventoryMode",Component.translatable("hudinfo.inventory.value."+StudioInventoryBindings.options(draft,creativeContext).mode().name().toLowerCase(Locale.ROOT))).append(" ›"),()->minecraft.gui.setScreen(new StudioScreen(app,this,draft,next->draft=ConfigStore.copy(next)).openInventoryProperty(creativeContext,"@inventory_mode")));}
    public InventoryScreenSettings(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave){super("hudinfo.inventory.settings",app,parent,initial,onSave);}
    public InventoryScreenSettings(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave,boolean creative){this(app,parent,initial,onSave);creativeContext=creative;}
    InventoryScreenSettings openPage(int value) { page=value;return this; }
    private HudConfig.Module module(){return draft.module("inventory_ui");}
    private com.google.gson.JsonObject settings(){return creativeContext?CreativeOptions.edit(module().settings):module().settings;}
    @Override protected void init(){
        categoryControls.clear();
        button(width/2-145,4,94,Component.translatable(creativeContext?"hudinfo.creative.context":"hudinfo.creative.survival"),()->{creativeContext=!creativeContext;rebuildWidgets();});
        int x=width/2-145;
        if(!creativeContext)modeLink(x+100,4,190);
        var o=creativeContext?CreativeOptions.read(settings()):InventoryOptions.read(settings());
        if(creativeContext)modeLink(x,32,142);else moduleEnabledLink(x, 32, 142, "inventory_ui");
        button(x+148,32,142,Component.translatable("hudinfo.page",page+1,8),()->{page=(page+1)%8;rebuildWidgets();});
        if(page==7&&!creativeContext){
            var p=ContainerPresentationOptions.read(settings());
            button(x,60,290,Component.translatable("hudinfo.presentation.switch.visible",onOff(p.switchVisible())),()->{set("presentation.switchVisible",!p.switchVisible());rebuildWidgets();});
            addRenderableWidget(valueSlider(x,84,290,"hudinfo.presentation.switch.scale",.5,2,.05,p.scale(),v->set("presentation.switchScale",v)));
            addRenderableWidget(valueSlider(x,108,290,"hudinfo.presentation.switch.x",-1,1,.005,p.x(),v->set("presentation.switchX",v)));
            addRenderableWidget(valueSlider(x,132,290,"hudinfo.presentation.switch.y",-1,1,.005,p.y(),v->set("presentation.switchY",v)));
            button(x,156,290,Component.translatable("hudinfo.survival.layout"),()->StudioScreen.legacyInventoryCanvas(this,"survival",false,null));
        }else if(page==0){
            if(!creativeContext)button(x,60,290,Component.translatable("hudinfo.survival.layout"),()->StudioScreen.legacyInventoryCanvas(this,"survival",false,null));
            int infoOffset=creativeContext?0:24;
            toggle(x,60+infoOffset,"showCategories",o.categories());toggle(x,84+infoOffset,"enableSearch",o.search());toggle(x,108+infoOffset,"enableSorting",o.sorting());toggle(x,132+infoOffset,"showItemCount",o.count());
            choice(x,156+infoOffset,"sortingMode",o.sort());
        }else if(page==1){
            choice(x,60,"direction",o.direction());
            addRenderableWidget(valueSlider(x,84,290,"hudinfo.inventory.icon_scale",.75,1.5,.05,o.iconScale(),v->set("iconScale",v)));
            if(creativeContext)button(x,108,290,Component.translatable("hudinfo.studio.editor"),()->StudioScreen.legacyInventoryCanvas(this,"creative",false,null));
            if(!creativeContext)addRenderableWidget(valueSlider(x,108,290,"hudinfo.inventory.panel_scale",.5,2,.05,module().layout.scale,v->set("panelScale",v)));
            addRenderableWidget(valueSlider(x,132,290,"hudinfo.inventory.opacity",.15,1,.05,creativeContext?creativeOpacity():module().layout.opacity,v->set("opacity",v)));
            button(x,156,290,Component.translatable("hudinfo.inventory.theme",Component.translatable(currentTheme()==null?"hudinfo.inventory.inherit":currentTheme().translationKey())),()->{var next=currentTheme()==null?ThemeId.VANILLA:currentTheme()==ThemeId.CUSTOM?null:currentTheme().next();set("themeOverride",next==null?"INHERIT":next.name());rebuildWidgets();});
        }else if(page==4){
            if(creativeContext)modeLink(x,60,290);else button(x,60,290,Component.translatable("hudinfo.survival.layout"),()->StudioScreen.legacyInventoryCanvas(this,"survival",false,null));toggle(x,84,"interactiveSlots",o.interactive());
            gridSlider(x,108,"cellSize",18,40,1,o.grid().cellSize());gridSlider(x,132,"columns",2,12,1,o.grid().columns());gridSlider(x,156,"spacing",0,12,1,o.grid().spacing());
        }else if(page==5){
            gridSlider(x,60,"paddingX",4,24,1,o.grid().paddingX());gridSlider(x,84,"paddingY",4,24,1,o.grid().paddingY());
            button(x,108,290,Component.translatable("hudinfo.inventory.side",Component.translatable("hudinfo.inventory.value."+o.grid().side().name().toLowerCase(Locale.ROOT))),()->{set("grid.side",InventoryGridOptions.Side.values()[(o.grid().side().ordinal()+1)%3].name());rebuildWidgets();});
            gridSlider(x,132,"offsetX",0,1,.05,o.grid().offsetX());gridSlider(x,156,"offsetY",0,1,.05,o.grid().offsetY());
        }else if(page==6){
            gridSlider(x,60,"maximumHeight",120,600,10,o.grid().maximumHeight());
            button(x,84,290,Component.translatable("hudinfo.inventory.reset_grid"),()->{settings().add("grid",InventoryGridOptions.read(null).write(grid()));rebuildWidgets();});
            button(x,108,290,Component.translatable("hudinfo.containers.settings"),()->minecraft.gui.setScreen(new ContainerScreenSettings(app,this,draft,next->draft=ConfigStore.copy(next))));
            button(x,132,290,Component.translatable("hudinfo.studio.editor"),()->StudioScreen.legacyInventoryCanvas(this,creativeContext?"creative":"survival",false,null));
            if(creativeContext){var p=ContainerPreviewOptions.section(settings());boolean enabled=ContainerPreviewOptions.read(p).enabled();button(x,156,290,Component.translatable("hudinfo.preview.enabled",onOff(enabled)),()->{set("containerPreview.enabled",!enabled);rebuildWidgets();});}else button(x,156,290,Component.translatable("hudinfo.preview.settings"),()->minecraft.gui.setScreen(new ContainerPreviewSettings(app,this,draft,next->draft=ConfigStore.copy(next))));
        }else{
            var list=app.inventoryInfo().categories().all().stream().filter(c->!c.id().equals("all")).toList();int start=(page-2)*5;
            for(int i=start;i<Math.min(start+5,list.size());i++){
                var c=list.get(i);boolean enabled=!o.disabledCategories().contains(c.id());
                var categoryButton=button(x,60+(i-start)*24,290,Component.translatable("hudinfo.inventory.category_toggle",c.name(),onOff(enabled)),()->{
                    var disabled=new TreeSet<>(o.disabledCategories());if(enabled)disabled.add(c.id());else disabled.remove(c.id());
                    var values=new com.google.gson.JsonArray();disabled.forEach(values::add);settings().add("disabledCategories",values);rebuildWidgets();
                });
                categoryControls.put(c.id(),categoryButton);
            }
        }

        refreshSources();
        footer();
        boolean studio=o.mode()==InventoryOptions.Mode.CUSTOM_GRID&&InventoryStudioOptions.read(InventoryStudioOptions.section(settings())).enabled();
        for(var child:children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget widget&&widget.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text){
            String key=text.getKey();boolean trueSurvival=!creativeContext&&ContainerPresentationOptions.read(settings()).enabled()&&o.mode()==InventoryOptions.Mode.CUSTOM_GRID;
            if(trueSurvival&&(key.startsWith("hudinfo.inventory.grid.")||java.util.Set.of("hudinfo.inventory.option.interactiveSlots","hudinfo.inventory.direction","hudinfo.inventory.icon_scale","hudinfo.inventory.panel_scale").contains(key))){widget.active=false;widget.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.survival.legacy_only")));}
            boolean legacy=java.util.Set.of("hudinfo.inventory.panel_scale","hudinfo.inventory.side","hudinfo.inventory.grid.paddingX","hudinfo.inventory.grid.paddingY","hudinfo.inventory.grid.offsetX","hudinfo.inventory.grid.offsetY","hudinfo.inventory.grid.maximumHeight").contains(key);
            if((studio||creativeContext)&&legacy){widget.active=false;widget.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.stability.studio_geometry_help")));}
            if(key.equals("hudinfo.inventory.theme")&&!creativeContext&&module().styleOverride!=null){widget.active=false;widget.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.stability.custom_colors_help")));}
        }
    }
    private double creativeOpacity(){try{return settings().get("opacity").getAsDouble();}catch(RuntimeException ex){return 1;}}
    private ThemeId currentTheme(){if(!creativeContext)return module().themeOverride;try{return ThemeId.valueOf(settings().get("themeOverride").getAsString());}catch(RuntimeException ex){return null;}}
    private Component onOff(boolean value){return Component.translatable(value?"options.on":"options.off");}
    private com.google.gson.JsonObject grid(){if(!settings().has("grid") || !settings().get("grid").isJsonObject())settings().add("grid",new com.google.gson.JsonObject());return settings().getAsJsonObject("grid");}
    private void gridSlider(int x,int y,String key,double min,double max,double step,double value){addRenderableWidget(valueSlider(x,y,290,"hudinfo.inventory.grid."+key,min,max,step,value,v->set("grid."+key,v)));}
    private void toggle(int x,int y,String key,boolean value){button(x,y,290,Component.translatable("hudinfo.inventory.option."+key,onOff(value)),()->{set(key,!value);rebuildWidgets();});}
    private <T extends Enum<T>> void choice(int x,int y,String key,T value){button(x,y,290,Component.translatable("hudinfo.inventory."+key,Component.translatable("hudinfo.inventory.value."+value.name().toLowerCase(Locale.ROOT))),()->{var values=value.getDeclaringClass().getEnumConstants();set(key,values[(value.ordinal()+1)%values.length].name());rebuildWidgets();});}
    private void set(String key,Object value){StudioInventoryBindings.binding(creativeContext,key).set(draft,value);refreshSources();}
    private void refreshSources(){for(var field:StudioInventoryBindings.FIELDS){var binding=StudioInventoryBindings.binding(creativeContext,field);for(var child:children())if(child instanceof net.minecraft.client.gui.components.AbstractWidget widget&&widget.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents label&&label.getKey().equals(field.control()))widget.setTooltip(net.minecraft.client.gui.components.Tooltip.create(StudioSources.label(binding.source().apply(draft))));}}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){g.fill(0,0,width,height,0xF0101723);super.extractRenderState(g,mx,my,delta);g.centeredText(font,title,width/2+50,9,0xFFFFFFFF);if(errorKey!=null)g.centeredText(font,Component.translatable(errorKey),width/2,height-39,0xFFFFA070);}
}
