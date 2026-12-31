package dev.hudinfo.studio;

import com.google.gson.JsonObject;
import dev.hudinfo.config.*;
import dev.hudinfo.hud.Anchor;
import dev.hudinfo.inventory.studio.InventoryPart;
import dev.hudinfo.theme.*;
import dev.hudinfo.vanilla.*;
import java.io.IOException;
import java.util.*;

/** Immutable data recipes over supported runtime settings; no style-specific renderer or event registration. */
public final class BuiltinPresets {
    public record Preset(String id,String name,int version,String category,ProfileState state) {
        public String nameKey(){return "hudinfo.preset."+id+".name";}
        public String descriptionKey(){return "hudinfo.preset."+id+".description";}
        public boolean builtin(){return true;}
    }
    // The Studio lists the current recipes. Decode legacy recipes only for an explicit version lookup.
    private static final java.util.Map<Integer,List<Preset>> EARLIER = new java.util.HashMap<>();
    private static final List<Preset> ALL = create(15);
    private BuiltinPresets(){}
    public static List<Preset> all(){return ALL;}
    private static synchronized List<Preset> earlier(int version) {
        if (version < 1 || version >= 15) return List.of();
        return EARLIER.computeIfAbsent(version, BuiltinPresets::create);
    }
    public static Optional<Preset> find(String id) {
        return find(id, "immersive".equals(id) ? 14 : 15);
    }
    public static Optional<Preset> find(String id, int version) {
        return (version == 15 ? ALL : earlier(version)).stream().filter(p -> p.id().equals(id)).findFirst();
    }
    public static boolean contains(String id){return find(id).isPresent();}
    private static List<Preset> create(int version){try{
        var vanilla=new HudConfig();vanilla.enabled=false;vanilla.validate();
        var result=new ArrayList<>(List.of(preset("vanilla","Vanilla","classic",vanilla,version),preset("dark","Dark","minimal",styled(false),version),preset("rpg","RPG","roleplay",styled(true),version),
            preset("horror","Horror","survival",horror(),version),preset("pvp","PvP","combat",pvp(),version),preset("builder","Builder","building",builder(),version),
            preset("exploration","Exploration","travel",exploration(),version),preset("technical","Technical","information",technical(),version)));
        if(version>=14){result.add(preset("story","Story","presentation",new HudConfig(),version));result.add(preset(version>=15?"immersion":"immersive","Immersive","presentation",new HudConfig(),version));}if(version>=15)result.add(preset("custom_all_basic","Custom","all_basic",new HudConfig(),version));return List.copyOf(result);
    }catch(IOException ex){throw new ExceptionInInitializerError(ex);}}
    private static Preset preset(String id,String name,String category,HudConfig config,int version)throws IOException{
        config.modules.remove("external_providers");config.modules.remove("recipe_integration");config.modules.remove("inventory_guard");config.modules.remove("advancements_screen");config.modules.remove("pinned_advancement");
        // The same bounded parser and semantic validation used by imported profiles.
        if (version >= 2) {
            composePointers(id, config);
            config.module("food_info").enabled = !id.equals("vanilla");
            config.module("food_info").settings.addProperty(dev.hudinfo.food.FoodMeter.SETTING, !id.equals("vanilla"));
        }
        if (version >= 3) composeProduct(id, config);
        if (version >= 4) composePanels(id, config);
        if (version >= 5) composeMessages(id, config);
        if(version>=6)composeTab(id,config);
        if(version>=7)composeContext(id,config);
        if(version>=8)for(String menu:version>=9?List.of("main_menu","pause_menu","death_screen","loading_screen"):List.of("main_menu","pause_menu")){config.module(menu).settings.addProperty("menuStyle",id.equals("vanilla")?"VANILLA":id.equals("rpg")||id.equals("exploration")?"RPG":id.equals("horror")||id.equals("dark")?"DARK":id.equals("technical")||id.equals("pvp")?"MINIMAL":"MODERN");config.module(menu).settings.addProperty("arrangement","TWO_COLUMN");}
        if(version<8)for(String menu:List.of("main_menu","pause_menu"))config.modules.remove(menu);
        if(version<9){config.modules.remove("death_screen");config.modules.remove("loading_screen");}
        if(version>=10)for(String menu:List.of("multiplayer_screen","statistics_screen"))config.module(menu).settings.addProperty("menuStyle",id.equals("vanilla")?"VANILLA":id.equals("dark")||id.equals("horror")?"DARK":id.equals("technical")||id.equals("pvp")?"COMPACT":id.equals("builder")?"MODERN":"CUSTOM");else{config.modules.remove("multiplayer_screen");config.modules.remove("statistics_screen");}
        if(version>=11){config.module("chat").settings.addProperty("menuStyle",id.equals("vanilla")?"VANILLA":id.equals("dark")||id.equals("horror")?"DARK":id.equals("pvp")?"COMPACT":id.equals("technical")?"MINIMAL":"MODERN");if(id.equals("technical"))config.module("chat").settings.addProperty("chatTimestamp","HMS");}else config.modules.remove("chat");
        if(version>=12){config.module("notifications").settings.addProperty("menuStyle",id.equals("vanilla")?"VANILLA":id.equals("rpg")?"RPG":id.equals("pvp")||id.equals("technical")?"COMPACT":id.equals("dark")||id.equals("horror")?"DARK":"MODERN");config.module("chat").settings.addProperty("toolbarMode","ICONS");}else config.modules.remove("notifications");
        config.modules.remove("external_providers");config.modules.remove("recipe_integration");config.modules.remove("inventory_guard");config.modules.remove("advancements_screen");config.modules.remove("pinned_advancement");
        if(version>=13){for(String menu:List.of("advancements_screen","pinned_advancement")){var m=config.module(menu);m.enabled=true;m.settings.addProperty("menuStyle",id.equals("vanilla")?"VANILLA":id.equals("rpg")||id.equals("exploration")?"RPG":id.equals("horror")||id.equals("dark")?"DARK":id.equals("technical")||id.equals("pvp")?"COMPACT":"MODERN");}config.module("pinned_advancement").settings.addProperty("trackerMode",id.equals("technical")||id.equals("exploration")?"DETAILED":"COMPACT");}
        if(version>=14)composeVisibility(id,config);
        if(version>=15)ProfileCompositions.compose(id,config);
        return new Preset(id,name,version,category,ProfileState.read(ProfileState.capture(config).json()));
    }
    private static void composeVisibility(String id,HudConfig c){
        if(id.equals("horror")||id.equals("immersive"))for(var p:List.of(VanillaPart.HEALTH,VanillaPart.HUNGER,VanillaPart.ARMOR,VanillaPart.EXPERIENCE,VanillaPart.LEVEL))PresentationVisibility.set(c,p,false);
        if(id.equals("immersive")){PresentationVisibility.set(c,VanillaPart.HEALTH,true);StatusOptions.edit(c,VanillaPart.HEALTH,"behavior").addProperty("rule","HEALTH_BELOW");StatusOptions.edit(c,VanillaPart.HEALTH,"behavior").addProperty("threshold",35);}
        if(id.equals("story")){for(String role:List.of("menu.singleplayer","menu.multiplayer","menu.online"))dev.hudinfo.menu.MenuOptions.button(c,"main_menu",role,true).addProperty("visibility","HIDE");}
    }
    private static void composeContext(String id,HudConfig c){for(var p:List.of(VanillaPart.ATTACK,VanillaPart.OFFHAND,VanillaPart.MOUNT_HEALTH,VanillaPart.MOUNT_JUMP)){new VanillaOptions(!id.equals("vanilla"),true,false,Anchor.BOTTOM,0,0,1).write(c,p);String mode=id.equals("vanilla")?"VANILLA":p==VanillaPart.OFFHAND?(id.equals("rpg")?"FRAMED":"COMPACT"):p==VanillaPart.MOUNT_HEALTH?(id.equals("rpg")||id.equals("exploration")?"ADAPTIVE_ROWS":id.equals("technical")?"NUMERIC":"HORIZONTAL"):id.equals("technical")&&p==VanillaPart.ATTACK?"NUMERIC":id.equals("pvp")&&p==VanillaPart.ATTACK?"CIRCULAR":"HORIZONTAL";StatusOptions.edit(c,p,"theme").addProperty("panelStyle",mode);}}
    private static void composeTab(String id,HudConfig c){new VanillaOptions(!id.equals("vanilla"),true,false,Anchor.TOP,0,0,1).write(c,VanillaPart.PLAYER_LIST);var t=StatusOptions.edit(c,VanillaPart.PLAYER_LIST,"theme");t.addProperty("panelStyle",id.equals("vanilla")?"VANILLA":id.equals("rpg")?"MODERN":id.equals("horror")?"MINIMAL":id.equals("pvp")||id.equals("technical")||id.equals("dark")?"COMPACT":"STANDARD");StatusOptions.edit(c,VanillaPart.TAB_PING,"behavior").addProperty("pingMode",id.equals("technical")||id.equals("pvp")?"NUMERIC":"ICONS");}
    private static void composeMessages(String id,HudConfig c){
        for(var p:List.of(VanillaPart.ACTION_BAR,VanillaPart.TITLES)){
            new VanillaOptions(!id.equals("vanilla"),true,false,p==VanillaPart.ACTION_BAR?Anchor.BOTTOM:Anchor.CENTER,0,0,1).write(c,p);
            var t=StatusOptions.edit(c,p,"theme");t.addProperty("panelStyle",id.equals("vanilla")?"VANILLA":p==VanillaPart.ACTION_BAR?(id.equals("rpg")?"STYLED":id.equals("builder")?"STANDARD":"COMPACT"):id.equals("rpg")||id.equals("horror")?"CINEMATIC":id.equals("pvp")||id.equals("technical")?"COMPACT":"MINIMAL");
            t.addProperty("transition",id.equals("rpg")?"FADE":"NATIVE");t.addProperty("backgroundOpacity",id.equals("horror")?.45:.65);
            StatusOptions.edit(c,p,"layout").addProperty("maxWidth",p==VanillaPart.ACTION_BAR?(id.equals("technical")?280:300):id.equals("rpg")?520:400);
        }
    }
    private static void composePanels(String id,HudConfig c){
        for(var part:List.of(VanillaPart.BOSS_BAR,VanillaPart.SCOREBOARD)){
            new VanillaOptions(!id.equals("vanilla"),true,false,Anchor.TOP,0,0,1).write(c,part);
            var t=StatusOptions.edit(c,part,"theme");var l=StatusOptions.edit(c,part,"layout");
            t.addProperty("panelStyle",id.equals("vanilla")?"VANILLA":part==VanillaPart.SCOREBOARD?(id.equals("technical")?"HYBRID":"COMPACT"):id.equals("rpg")?"HYBRID":id.equals("horror")?"SEGMENTED":id.equals("technical")?"NUMERIC":id.equals("dark")||id.equals("pvp")?"COMPACT":"HORIZONTAL");
            t.addProperty("backgroundOpacity",id.equals("horror")?.35:.65);l.addProperty("panelWidth",part==VanillaPart.BOSS_BAR?(id.equals("rpg")?240:182):id.equals("technical")?180:145);
            l.addProperty("gap",id.equals("pvp")?2:5);l.addProperty("priority",part==VanillaPart.BOSS_BAR?90:70);
        }
    }
    /** Versioned product compositions; v1/v2 remain unchanged for saved profile references. */
    private static void composeProduct(String id, HudConfig c) {
        if (id.equals("vanilla")) return;
        boolean character=id.equals("rpg")||id.equals("exploration");
        boolean technical=id.equals("technical"), compact=id.equals("dark")||id.equals("pvp")||id.equals("builder");
        for(var part:List.of(VanillaPart.HEALTH,VanillaPart.HUNGER,VanillaPart.ARMOR,VanillaPart.EXPERIENCE,VanillaPart.LEVEL)){
            StatusOptions.edit(c,part,"behavior").addProperty("custom",true);
            var theme=StatusOptions.edit(c,part,"theme");
            theme.addProperty("mode",part==VanillaPart.LEVEL?"NUMERIC":technical?"NUMERIC":id.equals("horror")?"SEGMENTED":"HORIZONTAL");
            theme.addProperty("color",part==VanillaPart.HEALTH?"E57983":part==VanillaPart.HUNGER?"E4B86C":part==VanillaPart.ARMOR?"90BDD1":c.customStyle.accent);
            var layout=StatusOptions.edit(c,part,"layout");
            layout.addProperty("width",character?120:compact?100:140);
            var vital=VitalOptions.edit(c,part);
            vital.addProperty("mode",technical?"NUMERIC":id.equals("pvp")?"COMPRESSED":id.equals("horror")?"FULL_ROWS":"BAR");
        }
        var vital=VitalOptions.edit(c,VanillaPart.HEALTH);
        vital.addProperty("portraitPanel",character);
        vital.addProperty("absorptionMode",id.equals("pvp")?"ROWS":"NUMERIC");
        vital.addProperty("portrait",character);
        vital.addProperty("secondary",character);
        vital.addProperty("groupFrame",character);
        // Native custom presenters already own compact, viewport-independent safe regions.
        for(var part:List.of(VanillaPart.HEALTH,VanillaPart.HUNGER,VanillaPart.ARMOR,VanillaPart.AIR,VanillaPart.EXPERIENCE,VanillaPart.LEVEL,VanillaPart.HOTBAR))
            new VanillaOptions(true,true,false,Anchor.BOTTOM,0,0,part==VanillaPart.HOTBAR?1:.85).write(c,part);
        VitalOptions.edit(c,VanillaPart.ARMOR).addProperty("mode","NUMERIC");
        if(id.equals("horror"))StatusOptions.edit(c,VanillaPart.ARMOR,"layout").addProperty("width",60);
        options(c,"equipment_armor","displayMode",technical?"DETAILED":"COMPACT","showNumbers",technical);
        var equipment=new JsonObject();
        equipment.addProperty("layout",technical||id.equals("builder")?"GRID":id.equals("rpg")?"COLUMN":id.equals("pvp")||id.equals("exploration")?"ROW":"LEGACY");
        equipment.addProperty("columns",technical?4:2);
        equipment.addProperty("format",technical?"CURRENT_MAX":id.equals("pvp")?"PERCENT":"COMBINED");
        equipment.addProperty("allSlots",technical);
        equipment.addProperty("showEmpty",false);
        equipment.addProperty("duplicates",false);
        c.module("equipment_armor").settings.add("panelLayout",equipment);
        // Existing native protocols; recipes change presentation, never enable transfer actions.
        var inventory=c.module("inventory_ui").settings;
        inventory.addProperty("inventoryMode","CUSTOM_GRID");
        inventory.addProperty("interactiveSlots",true);
        ContainerPresentationOptions.edit(inventory).addProperty("enabled",true);
        var creative=CreativeOptions.edit(inventory);creative.addProperty("inventoryMode","CUSTOM_GRID");
        var creativeVisual=ContainerPresentationOptions.edit(creative);creativeVisual.addProperty("enabled",true);
        creativeVisual.addProperty("tabPadding",compact?1:2);
        for(var descriptor:dev.hudinfo.inventory.container.ContainerPresentationDescriptor.all()){
            var area=ContainerScreenOptions.edit(inventory,descriptor.id());
            area.addProperty("inventoryMode","CUSTOM_GRID");area.addProperty("interactiveSlots",true);
            var visual=ContainerPresentationOptions.edit(area);visual.addProperty("enabled",true);
            visual.addProperty("progressStyle",technical?"NUMERIC":id.equals("horror")?"SEGMENTED":id.equals("builder")?"VERTICAL":"HORIZONTAL");
            visual.addProperty("titleAlign",character?"CENTER":"START");
        }
        for(String module:List.of("block_info","environment_info","interaction_info"))c.module(module).enabled=true;
        options(c,"block_info","displayMode",technical?"DETAILED":compact?"MINIMAL":"COMPACT");
        options(c,"environment_info","displayMode",technical?"DETAILED":id.equals("exploration")?"COMPACT":"MINIMAL");
        position(c,"environment_info",Anchor.TOP_LEFT,.02,character?.32:.14,compact?.75:.85,15);
        position(c,"block_info",Anchor.TOP,0,.07,compact?.75:.85,25);
        position(c,"interaction_info",Anchor.TOP,0,.22,compact?.75:.85,25);
        c.validate();
    }

    private static void composePointers(String id, HudConfig c) {
        var cross = PointerOptions.edit(c, PointerOptions.CROSSHAIR);
        var cursor = PointerOptions.edit(c, PointerOptions.CURSOR);
        String[] look = switch (id) {
            case "dark" -> new String[]{"DOT","ARROW","90BDD1","0.85"};
            case "rpg" -> new String[]{"CROSS","DIAMOND","E4B86C","1.10"};
            case "horror" -> new String[]{"DOT","ARROW","B77985","0.75"};
            case "pvp" -> new String[]{"CROSS","ARROW","69D8FF","0.85"};
            case "builder" -> new String[]{"T","DIAMOND","A9D6E8","1.10"};
            case "exploration" -> new String[]{"CROSS","RING","AFCB87","1.00"};
            case "technical" -> new String[]{"T","RING","7EDDDD","1.15"};
            default -> new String[]{"VANILLA","VANILLA","FFFFFF","1.00"};
        };
        cross.addProperty("shape", look[0]);
        cursor.addProperty("shape", look[1]);
        cross.addProperty("color", look[2]);
        cursor.addProperty("color", look[2]);
        cross.addProperty("size", Double.parseDouble(look[3]));
        cursor.addProperty("size", Double.parseDouble(look[3]));
        cross.addProperty("contextual", id.equals("pvp") || id.equals("exploration"));
        if (id.equals("pvp")) cross.addProperty("gap", 3);
        if (id.equals("horror")) cross.addProperty("opacity", .72);
    }
    private static void set(JsonObject j,String key,Object value){if(value instanceof Boolean b)j.addProperty(key,b);else if(value instanceof Number n)j.addProperty(key,n);else j.addProperty(key,value.toString());}
    private static void options(HudConfig c,String id,Object... values){var j=c.module(id).settings;for(int i=0;i<values.length;i+=2)set(j,(String)values[i],values[i+1]);}
    private static void position(HudConfig c,String id,Anchor anchor,double x,double y,double scale,int z){var l=c.module(id).layout;l.anchor=anchor;l.x=x;l.y=y;l.scale=scale;l.zIndex=z;}
    private static void nativePosition(HudConfig c,VanillaPart part,Anchor anchor,double x,double y,double scale){new VanillaOptions(true,true,true,anchor,x,y,scale).write(c,part);}
    private static HudConfig foundation(boolean detailed,String background,String text,String accent,String border,double opacity,int padding,int borderWidth){
        var c=styled(detailed);var s=c.customStyle;s.background=background;s.text=text;s.accent=accent;s.border=border;s.backgroundOpacity=opacity;s.padding=padding;s.borderWidth=borderWidth;s.textScale=1;s.textShadow=true;
        for(String id:List.of("equipment_main_hand","equipment_off_hand","equipment_armor","entity_info","effect_info","food_main_hand","food_off_hand","crop_info"))c.module(id).layout.fitSmallScreens=true;
        // Reset inherited native positions; each new recipe explicitly selects its own native composition.
        for(var p:VanillaPart.values())if(!p.panel())new VanillaOptions(true,true,false,Anchor.BOTTOM,0,0,1).write(c,p);
        return c;
    }
    private static void hands(HudConfig c,double y,double scale){
        position(c,"equipment_main_hand",Anchor.BOTTOM_LEFT,.02,y,scale,20);position(c,"equipment_off_hand",Anchor.BOTTOM_RIGHT,-.02,y,scale,20);
        position(c,"food_main_hand",Anchor.BOTTOM_LEFT,.02,y,scale,20);position(c,"food_off_hand",Anchor.BOTTOM_RIGHT,-.02,y,scale,20);
    }
    private static void inventory(HudConfig c,boolean expanded,String sort,double scale,int columns){
        c.module("inventory_ui").layout.scale=scale;
        options(c,"inventory_ui","inventoryMode",expanded?"CUSTOM_GRID":"VANILLA_EXTENDED","interactiveSlots",expanded,"sortingMode",sort,"showCategories",true,"enableSearch",true,"enableSorting",true);
        if(expanded){var o=InventoryStudioOptions.read(null);o=o.changed(InventoryPart.GRID,o.panel(InventoryPart.GRID).sized(columns*20+12,196).moved(.0125,.24));
            o=o.changed(InventoryPart.COUNTER,o.panel(InventoryPart.COUNTER).moved(.0125,.67));o=o.changed(InventoryPart.ITEM_INFO,o.panel(InventoryPart.ITEM_INFO).moved(.0125,.73));c.module("inventory_ui").settings.add("inventoryStudio",o.write(null));}
    }
    private static HudConfig horror(){
        var c=foundation(false,"141114","EEE5E6","B77985","534047",.48,4,0);hands(c,-.15,.8);
        position(c,"food_main_hand",Anchor.BOTTOM_LEFT,.02,-.27,.8,20);position(c,"food_off_hand",Anchor.BOTTOM_RIGHT,-.02,-.27,.8,20);
        for(String id:List.of("equipment_main_hand","equipment_off_hand"))options(c,id,"showNumbers",false,"showDurabilityBar",false);
        options(c,"equipment_info","enableDurabilityAlerts",true);
        options(c,"effect_info","displayMode","COMPACT","direction","VERTICAL","columns",1,"maximumVisible",6,"showLevels",true,"expirationWarning",true,"sorting","CATEGORY","spacing",3);
        position(c,"effect_info",Anchor.TOP_RIGHT,-.02,.06,.9,30);position(c,"entity_info",Anchor.TOP,0,.10,.8,20);
        options(c,"entity_info","hideDelay",0);options(c,"crop_info","showTime",false,"hideDelay",0);
        position(c,"crop_info",Anchor.TOP_LEFT,.02,.10,.8,20);inventory(c,false,"NAME",.8,9);c.validate();return c;
    }
    private static HudConfig pvp(){
        var c=foundation(false,"0C1017","FFFFFF","69D8FF","526A7A",.86,3,0);hands(c,-.24,.8);
        c.module("equipment_armor").enabled=true;options(c,"equipment_armor","showNumbers",false,"showDurabilityBar",false,"showAttributes",false);
        position(c,"equipment_armor",Anchor.TOP_LEFT,.02,.05,.65,20);
        options(c,"equipment_info","enableDurabilityAlerts",true,"enableItemComparison",true);
        options(c,"entity_info","showArmor",true,"showAbsorption",true,"hideDelay",0);
        position(c,"entity_info",Anchor.TOP,0,.25,.8,30);
        options(c,"effect_info","displayMode","COMPACT","columns",4,"maximumVisible",8,"showLevels",true,"expirationWarning",true,"sorting","DURATION","spacing",3);
        position(c,"effect_info",Anchor.TOP_RIGHT,-.02,.05,.8,20);
        for(String id:List.of("food_info","food_main_hand","food_off_hand","crop_info"))c.module(id).enabled=false;
        nativePosition(c,VanillaPart.HEALTH,Anchor.BOTTOM,-.20,-.13,1.1);nativePosition(c,VanillaPart.HUNGER,Anchor.BOTTOM,.20,-.13,1);
        nativePosition(c,VanillaPart.ARMOR,Anchor.BOTTOM,-.20,-.18,1);nativePosition(c,VanillaPart.AIR,Anchor.BOTTOM,.20,-.18,1);
        inventory(c,false,"DURABILITY",.9,9);c.validate();return c;
    }
    private static HudConfig builder(){
        var c=foundation(false,"27313A","F3F6FA","A9D6E8","718A9B",.72,4,1);hands(c,-.27,.9);
        for(String id:List.of("equipment_info","equipment_main_hand","equipment_off_hand"))options(c,id,"displayMode","DETAILED","showNumbers",true,"showAttributes",true,"showEnchantments",true,"enableDurabilityAlerts",true);
        c.module("entity_info").enabled=false;
        position(c,"effect_info",Anchor.TOP_RIGHT,-.02,.05,.8,20);
        options(c,"crop_info","displayMode","COMPACT","showStage",true,"showTime",false,"hideDelay",0);position(c,"crop_info",Anchor.TOP_LEFT,.02,.06,.8,20);
        options(c,"food_info","displayMode","COMPACT","showCurrent",false,"showPredicted",false);
        inventory(c,true,"TYPE",1,10);c.validate();return c;
    }
    private static HudConfig exploration(){
        var c=foundation(false,"1C2924","E4EEE0","AFCB87","637865",.66,5,0);hands(c,-.27,.85);
        options(c,"equipment_info","enableDurabilityAlerts",true);options(c,"food_info","displayMode","COMPACT","showOffHand",true,"showEffects",true,"showCurrent",false,"showPredicted",false);c.module("food_off_hand").enabled=true;
        options(c,"entity_info","showDistance",true,"hideDelay",.15);position(c,"entity_info",Anchor.TOP_LEFT,.02,.07,.85,20);
        options(c,"effect_info","displayMode","DETAILED","direction","VERTICAL","columns",1,"maximumVisible",4,"showNames",true,"showLevels",true,"expirationWarning",true);
        position(c,"effect_info",Anchor.TOP_RIGHT,-.02,.07,.8,20);
        options(c,"crop_info","displayMode","COMPACT","showTime",true,"showStage",true,"hideDelay",0,"estimateMode","STANDARD","showAssumptions",true);position(c,"crop_info",Anchor.TOP_LEFT,.02,.07,.75,20);
        inventory(c,true,"NAME",1,9);c.validate();return c;
    }
    private static HudConfig technical(){
        var c=foundation(true,"101820","EFF9FF","7EDDDD","59727E",.84,2,1);hands(c,-.27,.75);
        options(c,"equipment_info","comparisonDetailLevel","DETAILED");
        options(c,"entity_info","extendedAttributes",true,"showTargetEffects",false,"hideDelay",0);position(c,"entity_info",Anchor.TOP_LEFT,.015,.04,.72,20);
        options(c,"effect_info","displayMode","DETAILED","maximumVisible",6,"spacing",2,"showDurationBars",false,"sorting","REGISTRY");position(c,"effect_info",Anchor.TOP_RIGHT,-.015,.04,.75,20);
        options(c,"food_info","showCurrent",false,"showPredicted",false,"showEffects",true,"showProbability",true);
        options(c,"crop_info","displayMode","DETAILED","hideDelay",0,"showTime",true,"showConditions",true,"showStage",true,"showAssumptions",true,"estimateMode","STANDARD","diagnostics",true);position(c,"crop_info",Anchor.TOP_LEFT,.015,.04,.72,20);
        position(c,"equipment_armor",Anchor.TOP,0,.04,.6,20);inventory(c,true,"TYPE",1,9);c.validate();return c;
    }
    private static HudConfig styled(boolean rpg){
        var c=new HudConfig();c.validate();c.theme=ThemeId.CUSTOM;c.showDemoHud=false;
        var style=c.customStyle;style.background=rpg?"211B19":"111820";style.text=rpg?"F3E7D0":"DCE5EC";style.accent=rpg?"E4B86C":"90BDD1";style.border=rpg?"8D7046":"32424D";style.backgroundOpacity=rpg?.86:.68;style.padding=rpg?7:4;style.borderWidth=rpg?1:0;style.textScale=rpg?1:.9;style.textShadow=rpg;
        c.module("demo_status").enabled=false;c.module("demo_target").enabled=false;
        c.module("equipment_armor").enabled=rpg;c.module("food_off_hand").enabled=rpg;c.module("food_hunger_preview").enabled=false;
        for(String id:List.of("equipment_info","equipment_main_hand","equipment_off_hand","equipment_armor")){
            options(c,id,"displayMode",rpg&& !id.equals("equipment_armor")?"DETAILED":"COMPACT","showNumbers",rpg,"showPercentage",true,"showAttributes",rpg&&!id.equals("equipment_armor"),"showEnchantments",rpg,"enchantmentDisplayMode","COMPACT","enableItemComparison",rpg,"comparisonDetailLevel",rpg?"DETAILED":"COMPACT","enableDurabilityAlerts",rpg);
        }
        if(rpg)options(c,"equipment_armor","showNumbers",false,"showDurabilityBar",false,"showEnchantments",false);
        options(c,"entity_info","displayMode",rpg?"DETAILED":"COMPACT","hideDelay",rpg?.35:0,"showDistance",rpg,"showEntityType",rpg,"showToughness",rpg,"showAbsorption",rpg,"showArmor",rpg,"extendedAttributes",false,"showTargetEffects",false);
        options(c,"effect_info","displayMode",rpg?"DETAILED":"MINIMAL","direction",rpg?"VERTICAL":"HORIZONTAL","columns",rpg?1:6,"maximumVisible",rpg?4:6,"showDurationBars",rpg,"showNames",rpg,"showLevels",rpg,"sorting","DURATION","groupByCategory",false,"expirationWarning",rpg,"hideVanillaIcons",true);
        options(c,"food_info","displayMode",rpg?"DETAILED":"MINIMAL","showOffHand",rpg,"showEffects",rpg,"showCurrent",rpg,"showPredicted",rpg,"showPreview",false);
        options(c,"crop_info","displayMode",rpg?"COMPACT":"MINIMAL","hideDelay",rpg?.25:0,"showConditions",rpg,"showStage",rpg,"showTime",rpg,"showAssumptions",true,"estimateMode","STANDARD");
        position(c,"equipment_main_hand",Anchor.BOTTOM_LEFT,.02,rpg?-.18:-.14,rpg?.85:.9,20);
        position(c,"equipment_off_hand",Anchor.BOTTOM_RIGHT,-.02,rpg?-.18:-.14,rpg?.85:.9,20);
        position(c,"equipment_armor",Anchor.BOTTOM,0,-.16,.6,10);
        position(c,"entity_info",rpg?Anchor.TOP_LEFT:Anchor.TOP,rpg?.02:0,rpg?.17:.07,rpg?.85:.9,30);
        position(c,"effect_info",Anchor.TOP_RIGHT,-.02,rpg?.18:.07,.85,10);
        position(c,"food_main_hand",Anchor.BOTTOM_LEFT,.02,rpg?-.18:-.14,.85,20);
        position(c,"food_off_hand",Anchor.BOTTOM_RIGHT,-.02,-.18,.85,20);
        position(c,"crop_info",Anchor.TOP_LEFT,.02,rpg?.17:.07,rpg?.65:.85,10);
        if(rpg)for(String id:List.of("equipment_main_hand","equipment_off_hand","equipment_armor","entity_info","effect_info","food_main_hand","food_off_hand","crop_info"))c.module(id).layout.fitSmallScreens=true;
        for(var p:VanillaPart.values())if(!p.panel())new VanillaOptions(true,true,false,Anchor.BOTTOM,0,0,1).write(c,p);
        if(rpg){
            nativePosition(c,VanillaPart.HEALTH,Anchor.TOP_LEFT,.025,.04,1.25);
            nativePosition(c,VanillaPart.HUNGER,Anchor.TOP_RIGHT,-.025,.04,1.1);
            nativePosition(c,VanillaPart.ARMOR,Anchor.TOP_LEFT,.025,.10,1);
            nativePosition(c,VanillaPart.AIR,Anchor.TOP_RIGHT,-.025,.10,1);
            nativePosition(c,VanillaPart.LEVEL,Anchor.TOP,0,.035,1.2);
            nativePosition(c,VanillaPart.EXPERIENCE,Anchor.BOTTOM,0,-.09,1.15);
            nativePosition(c,VanillaPart.HOTBAR,Anchor.BOTTOM,0,-.008,1);
            new VanillaOptions(true,false,false,Anchor.BOTTOM,0,0,1).write(c,VanillaPart.ITEM_NAME);
        }else new VanillaOptions(true,true,false,Anchor.BOTTOM,0,0,.9).write(c,VanillaPart.HOTBAR);
        var inventory=c.module("inventory_ui");inventory.enabled=true;inventory.layout.scale=rpg?1:.85;
        options(c,"inventory_ui","inventoryMode",rpg?"CUSTOM_GRID":"VANILLA_EXTENDED","interactiveSlots",rpg,"direction","HORIZONTAL","sortingMode",rpg?"TYPE":"NAME");
        var preview=inventory.settings.getAsJsonObject("containerPreview");preview.addProperty("enabled",true);preview.addProperty("mode",rpg?"DETAILED":"COMPACT");preview.addProperty("maximumItems",rpg?27:12);
        // Visual presets never opt into transfers. Existing native Bundle controls remain the default.
        var interaction=inventory.settings.getAsJsonObject("containerInteraction");interaction.addProperty("actions",false);interaction.addProperty("preferVanilla",true);
        var studio=InventoryStudioOptions.read(null);if(rpg){
            var grid=studio.panel(InventoryPart.GRID);studio=studio.changed(InventoryPart.GRID,grid.sized(192,212).moved(.0125,.24));
            studio=studio.changed(InventoryPart.COUNTER,studio.panel(InventoryPart.COUNTER).moved(.0125,.71));
            studio=studio.changed(InventoryPart.ITEM_INFO,studio.panel(InventoryPart.ITEM_INFO).moved(.0125,.77));
        }
        inventory.settings.add("inventoryStudio",studio.write(null));c.validate();return c;
    }
}
