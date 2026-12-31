package dev.hudinfo.theme;

import dev.hudinfo.config.HudConfig;

/** One styling pipeline for every theme. Module logic never selects colors or textures. */
public final class ThemeManager {
    private final ThemeStyle vanilla = ThemeStyle.vanilla();
    private final ThemeStyle modern = ThemeStyle.modern();
    private long resourceRevision;

    private ThemeStyle cardBase,cardStyle;private int cardHash;
    public ThemeStyle resolve(HudConfig config, HudConfig.Module module) {
        var resolved=base(config,module);
        if(config.modules.get("block_info")!=module)return resolved;
        var local=InfoCardStyle.section(config,"LOCAL",false);var group=InfoCardStyle.section(config,"GROUP",false);int hash=java.util.Objects.hash(local,group,resolved.background,resolved.text,resolved.accent,resolved.border,resolved.backgroundOpacity,resolved.textScale,resolved.padding,resolved.borderWidth,resolved.textShadow);
        if(cardStyle==null||cardBase!=resolved||hash!=cardHash){cardBase=resolved;cardHash=hash;cardStyle=InfoCardStyle.resolve(config,module,resolved);}
        return cardStyle;
    }
    private ThemeStyle base(HudConfig config,HudConfig.Module module){
        if (module!=null && module.styleOverride != null) return module.styleOverride;
        ThemeId id = module==null || module.themeOverride == null ? config.theme : module.themeOverride;
        return switch (id) {
            case VANILLA -> vanilla;
            case MODERN -> modern;
            case CUSTOM -> config.customStyle;
        };
    }
    // A sparse document deliberately omits nearby_access until the first edit.
    // Use null as its stable key. The returned default layout stays local to that entry.
    private record MenuCache(HudConfig config,HudConfig.Layout layout,int hash,dev.hudinfo.menu.MenuOptions value){}
    private final java.util.Map<String,java.util.List<MenuCache>> menus=new java.util.HashMap<>();
    public dev.hudinfo.menu.MenuOptions menu(HudConfig config,String id){
        var module=config.modules.get(id);
        var layout=module==null?null:module.layout;
        var style=base(config,module);
        int hash=java.util.Objects.hashCode(module==null?null:module.settings);
        var group=dev.hudinfo.menu.MenuOptions.section(config,id,"GROUP",false);
        var palette=config.uiStudio instanceof com.google.gson.JsonObject lib?lib.get("menuAppearance"):null;
        hash=31*hash+java.util.Objects.hashCode(group);
        hash=31*hash+java.util.Objects.hashCode(palette);
        hash=31*hash+java.util.Objects.hashCode(layout==null?null:layout.group);
        hash=31*hash+Double.hashCode(layout==null?1:layout.opacity);
        hash=31*hash+java.util.Objects.hashCode(style.background);
        hash=31*hash+java.util.Objects.hashCode(style.text);
        hash=31*hash+java.util.Objects.hashCode(style.accent);
        hash=31*hash+java.util.Objects.hashCode(style.border);
        hash=31*hash+Long.hashCode(resourceRevision);
        var bucket=menus.computeIfAbsent(id,k->new java.util.ArrayList<>(2));
        for(int i=0;i<bucket.size();i++){
            var cached=bucket.get(i);
            if(cached.config()!=config)continue;
            if(cached.layout()==layout&&cached.hash()==hash)return cached.value();
            bucket.remove(i);
            break;
        }
        if(bucket.size()==2)bucket.removeFirst();
        var value=new dev.hudinfo.menu.MenuOptions(config,id,style);
        bucket.add(new MenuCache(config,layout,hash,value));
        return value;
    }
    public void resourcesReloaded() { resourceRevision++; NativeTypography.resourcesReloaded(); }
    public long resourceRevision() { return resourceRevision; }
}
