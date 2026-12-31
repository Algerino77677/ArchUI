package dev.hudinfo.ui;

import dev.hudinfo.HudInfoClient;
import java.lang.reflect.Proxy;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

/** FancyMenu's public per-screen opt-out, only for ArchUI-owned editor surfaces. */
public final class FancyMenuCompatibility {
    private FancyMenuCompatibility() {}
    public static boolean ownsEditor(String name) {
        if(name==null||!name.startsWith("dev.hudinfo.ui."))return false;
        try {
            var type=Class.forName(name,false,FancyMenuCompatibility.class.getClassLoader());
            return ConfigScreen.class.isAssignableFrom(type)||StudioScaleOwner.class.isAssignableFrom(type);
        } catch(ClassNotFoundException|LinkageError error){return false;}
    }
    public static boolean ownsScreen(String name) {
        if(ownsEditor(name))return true;
        String id="net.minecraft.client.gui.screens.TitleScreen".equals(name)?"main_menu":"net.minecraft.client.gui.screens.PauseScreen".equals(name)?"pause_menu":null;
        var app=HudInfoClient.instance();if(id==null||app==null)return false;
        var cfg=app.hudPreview().effective(app.configs()).config();var module=cfg.modules.get(id);
        return cfg.enabled&&module!=null&&module.enabled&&app.themes().menu(cfg,id).text("layoutOwner").equals("ARCHUI");
    }
    public static void init() {
        if(!FabricLoader.getInstance().isModLoaded("fancymenu"))return;
        ClientLifecycleEvents.CLIENT_STARTED.register(client->{
            try {
                var owner=Class.forName("de.keksuccino.fancymenu.customization.ScreenCustomization");
                var contract=Class.forName("de.keksuccino.fancymenu.customization.ScreenCustomization$ScreenBlacklistRule");
                var rule=Proxy.newProxyInstance(contract.getClassLoader(),new Class<?>[]{contract},(proxy,method,args)->switch(method.getName()){
                    case "isScreenBlacklisted"->ownsScreen((String)args[0]);
                    case "toString"->"ArchUI owned editor surfaces";
                    case "hashCode"->System.identityHashCode(proxy);
                    case "equals"->proxy==args[0];
                    default->throw new UnsupportedOperationException(method.getName());
                });
                owner.getMethod("addScreenBlacklistRule",contract).invoke(null,rule);
            } catch(ReflectiveOperationException|LinkageError error){
                HudInfoClient.LOG.warn("FancyMenu editor opt-out unavailable; external owner retained",error);
            }
        });
    }
}
