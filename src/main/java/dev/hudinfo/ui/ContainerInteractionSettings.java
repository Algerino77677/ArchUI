package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import dev.hudinfo.config.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

public final class ContainerInteractionSettings extends ConfigScreen {
    private int page;
    public ContainerInteractionSettings(HudInfoClient app,Screen parent,HudConfig initial,Consumer<HudConfig> onSave){super("hudinfo.container.settings",app,parent,initial,onSave);}
    private com.google.gson.JsonObject settings(){var m=draft.module("inventory_ui");if(ContainerInteractionOptions.section(m.settings)==null)m.settings.add("containerInteraction",ContainerInteractionOptions.read(null).write(null));return ContainerInteractionOptions.section(m.settings);}
    private void toggle(int x,int y,String key,boolean value){button(x,y,290,Component.translatable("hudinfo.container.option."+key,Component.translatable(value?"options.on":"options.off")),()->{settings().addProperty(key,!value);rebuildWidgets();});}
    private void slider(int x,int y,String key,double min,double max,double step,double value){var control=addRenderableWidget(valueSlider(x,y,290,"hudinfo.container.option."+key,min,max,step,value,v->settings().addProperty(key,v)));if(ContainerBrowserOptions.read(draft.module("inventory_ui").settings).enabled()){control.active=false;control.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("hudinfo.browser.legacy_controls")));}}
    ContainerInteractionSettings openPage(int page) { this.page = page; return this; }
    @Override protected void init(){int x=width/2-145;var o=ContainerInteractionOptions.read(ContainerInteractionOptions.section(draft.module("inventory_ui").settings));
        button(x,32,142,Component.translatable("hudinfo.page",page+1,2),()->{page=(page+1)%2;rebuildWidgets();});
        button(x+148,32,142,Component.translatable("hudinfo.container.reset"),()->{
            var reset = ContainerInteractionOptions.read(null).write(settings());
            var binding = settings().get("pinKey");
            if (binding == null) reset.remove("pinKey"); else reset.add("pinKey", binding.deepCopy());
            draft.module("inventory_ui").settings.add("containerInteraction", reset);
            rebuildWidgets();
        });
        if(page==0){toggle(x,60,"pinned",o.pinned());button(x,84,290,Component.translatable("hudinfo.container.option.pinKey",app.inventoryInfo().preview().pinLabel()).append(" ›"),
            ()->minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options)));toggle(x,108,"actions",o.actions());toggle(x,132,"preferVanilla",o.preferVanilla());toggle(x,156,"closeOnChange",o.closeOnChange());}
        else{toggle(x,60,"showActions",o.showActions());slider(x,84,"scale",.5,2,.05,o.scale());slider(x,108,"x",0,1,.01,o.x());slider(x,132,"y",0,1,.01,o.y());if(ContainerBrowserOptions.read(draft.module("inventory_ui").settings).enabled())button(x,156,290,Component.translatable("hudinfo.utility.component.pinned_browser"),() -> StudioScreen.legacyInventoryCanvas(this, "survival", false, "widget:" + ContainerBrowserOptions.PINNED));else button(x,156,290,Component.translatable("hudinfo.container.native"),()->{}).active=false;}footer();
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){g.fill(0,0,width,height,0xF0101723);super.extractRenderState(g,mx,my,delta);heading(g);}
}
