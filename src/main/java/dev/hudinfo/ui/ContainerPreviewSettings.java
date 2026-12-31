package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ContainerPreviewSettings extends ConfigScreen {
    private int page;
    public ContainerPreviewSettings(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave){super("hudinfo.preview.settings",app,parent,initial,onSave);}
    ContainerPreviewSettings openPage(int page) { this.page = page; return this; }

    private com.google.gson.JsonObject settings(){var m=draft.module("inventory_ui");if(ContainerPreviewOptions.section(m.settings)==null)m.settings.add("containerPreview",new com.google.gson.JsonObject());return m.settings.getAsJsonObject("containerPreview");}
    private Component onOff(boolean value){return Component.translatable(value?"options.on":"options.off");}
    @Override protected void init(){
        int x=width/2-145;var o=ContainerPreviewOptions.read(ContainerPreviewOptions.section(draft.module("inventory_ui").settings));
        button(x,32,142,Component.translatable("hudinfo.enabled",onOff(o.enabled())),()->{settings().addProperty("enabled",!o.enabled());rebuildWidgets();});
        button(x+148,32,142,Component.translatable("hudinfo.page",page+1,5),()->{page=(page+1)%5;rebuildWidgets();});
        if(page==0){toggle(x,60,"shulker",o.shulker());toggle(x,84,"bundle",o.bundle());toggle(x,108,"other",o.other());choice(x,132,"mode",o.mode());toggle(x,156,"tooltip",o.tooltip());}
        else if(page==1){toggle(x,60,"counts",o.counts());toggle(x,84,"capacity",o.capacity());toggle(x,108,"emptySlots",o.emptySlots());toggle(x,132,"totalCount",o.totalCount());button(x,156,290,Component.translatable("hudinfo.container.settings"),()->minecraft.gui.setScreen(new ContainerInteractionSettings(app,this,draft,next->draft=ConfigStore.copy(next))));}
        else if(page==2){slider(x,60,"maximumItems",1,128,1,o.maximumItems());slider(x,84,"nestedDepth",0,3,1,o.nestedDepth());slider(x,108,"scale",.5,2,.05,o.scale());slider(x,132,"opacity",0,1,.05,o.opacity());choice(x,156,"trigger",o.trigger());}
        else if(page==3){var b=ContainerBrowserOptions.read(draft.module("inventory_ui").settings);browserLink(x,60,"hudinfo.browser.enabled",b.enabled());browserLink(x,84,"hudinfo.browser.navigation",b.navigation());button(x,108,290,Component.translatable("hudinfo.utility.component.container_browser"),()->browserStudio(ContainerBrowserOptions.HOVER));button(x,132,290,Component.translatable("hudinfo.utility.component.pinned_browser"),()->browserStudio(ContainerBrowserOptions.PINNED));button(x,156,290,Component.translatable("hudinfo.browser.readonly"),()->{}).active=false;}
        if(page==4){var b=ContainerBrowserOptions.read(draft.module("inventory_ui").settings);button(x,60,290,Component.translatable("hudinfo.browser.default_order",Component.translatable("hudinfo.browser.order."+b.order().name().toLowerCase(Locale.ROOT))),()->{ContainerBrowserOptions.edit(draft.module("inventory_ui").settings).addProperty("order",ContainerBrowserOptions.Order.values()[(b.order().ordinal()+1)%ContainerBrowserOptions.Order.values().length].name());rebuildWidgets();});browserLink(x,84,"hudinfo.browser.visibility.hover",b.hover());browserLink(x,108,"hudinfo.browser.visibility.pinned",b.pinned());button(x,132,290,Component.translatable("hudinfo.container.settings"),()->minecraft.gui.setScreen(new ContainerInteractionSettings(app,this,draft,next->draft=ConfigStore.copy(next))));button(x,156,290,Component.translatable("hudinfo.browser.policy_help"),()->{}).active=false;}
        footer();
    }
    private void browserLink(int x,int y,String key,boolean value) {
        button(x,y,290,Component.translatable(key,onOff(value)).append(" ›"),() ->
            minecraft.gui.setScreen(new StudioScreen(app,this,draft,next->draft=ConfigStore.copy(next)).openBrowserProperty(key)));
    }
    private void toggle(int x,int y,String key,boolean value){var control=button(x,y,290,Component.translatable("hudinfo.preview.option."+key,onOff(value)),()->{settings().addProperty(key,!value);rebuildWidgets();});if(key.equals("tooltip")&&ContainerBrowserOptions.read(draft.module("inventory_ui").settings).enabled()){control.active=false;control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.browser.legacy_controls")));}}
    private void browserStudio(String role){StudioScreen.legacyInventoryCanvas(this, "survival", false, "widget:" + role);}
    private void slider(int x,int y,String key,double min,double max,double step,double value){var control=addRenderableWidget(valueSlider(x,y,290,"hudinfo.preview.option."+key,min,max,step,value,v->settings().addProperty(key,v)));if(key.equals("scale")&&ContainerBrowserOptions.read(draft.module("inventory_ui").settings).enabled()){control.active=false;control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.browser.legacy_controls")));}}
    private <T extends Enum<T>> void choice(int x,int y,String key,T value){var control=button(x,y,290,Component.translatable("hudinfo.preview.option."+key,Component.translatable("hudinfo.preview.value."+value.name().toLowerCase(Locale.ROOT))),()->{var values=value.getDeclaringClass().getEnumConstants();settings().addProperty(key,values[(value.ordinal()+1)%values.length].name());rebuildWidgets();});if(key.equals("mode")&&ContainerBrowserOptions.read(draft.module("inventory_ui").settings).enabled()){control.active=false;control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.browser.legacy_controls")));}}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){g.fill(0,0,width,height,0xF0101723);super.extractRenderState(g,mx,my,delta);heading(g);}
}
