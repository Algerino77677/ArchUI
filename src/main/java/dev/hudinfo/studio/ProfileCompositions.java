package dev.hudinfo.studio;
import dev.hudinfo.config.*;import dev.hudinfo.hud.Anchor;import dev.hudinfo.vanilla.*;
import java.util.*;
/** Version-15 recipes only. No startup reapplication and no renderer-specific configuration store. */
public final class ProfileCompositions {
 private static final com.google.gson.Gson MODULE_JSON = new com.google.gson.Gson();
 private ProfileCompositions(){}
 static void set(HudConfig c,String id,Object...args){var j=c.module(id).settings;for(int i=0;i<args.length;i+=2){String k=(String)args[i];Object v=args[i+1];if(v instanceof Boolean b)j.addProperty(k,b);else if(v instanceof Number n)j.addProperty(k,n);else j.addProperty(k,v.toString());}}
 static void at(HudConfig c,String id,Anchor a,double x,double y,int group){var m=c.module(id);m.enabled=true;m.layout.anchor=a;m.layout.x=x;m.layout.y=y;m.layout.scale=.8;m.layout.fitSmallScreens=true;m.layout.group=group;m.layout.zIndex=20;}
 public static void compose(String id,HudConfig c){
  c.enabled=!id.equals("vanilla");c.showDemoHud=false;
  for(var m:c.modules.values())m.enabled=false;
  for(var part:VanillaPart.values()){new VanillaOptions(false,true,false,Anchor.BOTTOM,0,0,1).write(c,part);StatusOptions.edit(c,part,"behavior").addProperty("custom",false);PresentationVisibility.set(c,part,true);}
  for(String part:List.of(PointerOptions.CROSSHAIR,PointerOptions.CURSOR)){var p=PointerOptions.edit(c,part);p.addProperty("shape","VANILLA");p.addProperty("visible",true);}
  if(id.equals("vanilla"))return;
  c.module("equipment_info").enabled=true;
  for(String owner:List.of("entity_info","crop_info","block_info","environment_info","interaction_info","equipment_armor","equipment_main_hand","equipment_off_hand","effect_info","food_info"))set(c,owner,"displayMode",id.equals("technical")?"DETAILED":"COMPACT");
  set(c,"crop_info","showAssumptions",false,"diagnostics",false,"showConditions",id.equals("technical"),"showTime",true,"showStage",true);
  set(c,"block_info","displayMode",id.equals("technical")?"DETAILED":"COMPACT","worldSnapshot",id.equals("builder")||id.equals("technical"));
  set(c,"environment_info","displayMode","COMPACT","showCoordinates",false,"showDiagnostics",false);
  set(c,"effect_info","harmfulOnly",false,"displayMode","COMPACT","direction","VERTICAL","columns",1,"maximumVisible",4,"hideVanillaIcons",true,"showDurationBars",false,"sorting","CATEGORY");
  set(c,"entity_info","showEntityType",false,"showArmor",id.equals("technical"),"showToughness",false,"showAbsorption",false,"showDistance",id.equals("technical"),"extendedAttributes",false,"hideDelay",0);
  set(c,"equipment_armor","displayMode","COMPACT","showNumbers",true,"showPercentage",true,"showAttributes",false,"showEnchantments",false);
  var equipment=new com.google.gson.JsonObject();equipment.addProperty("layout","GRID");equipment.addProperty("columns",2);equipment.addProperty("showEmpty",false);equipment.addProperty("allSlots",false);equipment.addProperty("duplicates",false);equipment.addProperty("format","COMBINED");c.module("equipment_armor").settings.add("panelLayout",equipment);
  for(String owner:List.of("equipment_main_hand","equipment_off_hand"))set(c,owner,"displayMode","COMPACT","showNumbers",true,"showAttributes",false,"showEnchantments",false);
  if(id.equals("story")){target(c,Anchor.TOP_RIGHT,-.035,.18);return;}
  if(id.equals("horror")||id.equals("immersion")){
   target(c,Anchor.TOP_RIGHT,id.equals("horror")?-.222:-.156,id.equals("horror")?.573:.568);
   character(c,.033,.76,false,true);if(id.equals("horror")){for(String owner:List.of("block_info","crop_info","interaction_info"))c.module(owner).enabled=false;set(c,"entity_info","showPlayers",false,"showPassive",false,"showHostile",true);set(c,"effect_info","harmfulOnly",true,"hideVanillaIcons",false);at(c,"effect_info",Anchor.TOP_RIGHT,-.027,.093,3);set(c,"effect_info","sorting","CATEGORY");}return;
  }
  switch(id){
   case "dark"->{character(c,.030,.098,false,false);at(c,"equipment_armor",Anchor.BOTTOM_LEFT,.030,-.134,1);target(c,Anchor.TOP_RIGHT,-.041,.338);at(c,"effect_info",Anchor.TOP_RIGHT,-.023,.087,3);}
   case "rpg"->{character(c,.031,.088,true,false);at(c,"equipment_armor",Anchor.TOP_RIGHT,-.026,.405,1);target(c,Anchor.TOP,0,.158);at(c,"effect_info",Anchor.TOP_RIGHT,-.028,.081,3);}
   case "pvp"->{character(c,.297,.670,false,false);at(c,"equipment_armor",Anchor.TOP_LEFT,.622,.720,1);target(c,Anchor.TOP_RIGHT,-.227,.480);at(c,"effect_info",Anchor.TOP_RIGHT,-.025,.100,3);}
   case "builder"->{target(c,Anchor.TOP_LEFT,.031,.131);at(c,"equipment_main_hand",Anchor.BOTTOM_LEFT,.031,-.123,1);at(c,"equipment_off_hand",Anchor.BOTTOM_RIGHT,-.027,-.131,1);at(c,"effect_info",Anchor.TOP_RIGHT,-.028,.094,3);}
   case "exploration"->{at(c,"environment_info",Anchor.TOP_LEFT,.032,.094,3);target(c,Anchor.TOP_RIGHT,-.028,.398);at(c,"equipment_armor",Anchor.BOTTOM_LEFT,.030,-.134,1);at(c,"effect_info",Anchor.TOP_RIGHT,-.029,.103,3);}
   case "technical"->{target(c,Anchor.TOP_LEFT,.026,.132);at(c,"effect_info",Anchor.TOP_RIGHT,-.022,.105,3);at(c,"equipment_armor",Anchor.TOP_RIGHT,-.023,.513,1);at(c,"equipment_main_hand",Anchor.BOTTOM_RIGHT,-.028,-.127,1);}
   case "custom_all_basic"->{character(c,.013,.081,true,false);target(c,Anchor.TOP_RIGHT,-.019,.640);at(c,"equipment_armor",Anchor.TOP_LEFT,.013,.283,1);at(c,"equipment_main_hand",Anchor.TOP_LEFT,.013,.48,1);at(c,"equipment_off_hand",Anchor.TOP_LEFT,.013,.60,1);at(c,"environment_info",Anchor.TOP_RIGHT,-.018,.081,3);at(c,"effect_info",Anchor.TOP_RIGHT,-.018,.295,3);}
   default->throw new IllegalArgumentException(id);
  }
 }
 private static void character(HudConfig c,double x,double y,boolean portrait,boolean critical){new VanillaOptions(true,true,true,Anchor.TOP_LEFT,x,y,.7).write(c,VanillaPart.HEALTH);StatusOptions.edit(c,VanillaPart.HEALTH,"behavior").addProperty("custom",true);var v=VitalOptions.edit(c,VanillaPart.HEALTH);v.addProperty("portraitPanel",true);v.addProperty("portrait",portrait);v.addProperty("secondary",!critical);v.addProperty("groupFrame",true);v.addProperty("mode","BAR");if(critical){var b=StatusOptions.edit(c,VanillaPart.HEALTH,"behavior");b.addProperty("rule","HEALTH_BELOW");b.addProperty("threshold",25);} }
 private static void target(HudConfig c,Anchor a,double x,double y){for(String id:SharedTargetPlacement.IDS)at(c,id,a,x,y,2);var l=new HudConfig.Layout();l.anchor=a;l.x=x;l.y=y;SharedTargetPlacement.enabled(c,true);SharedTargetPlacement.write(c,l);}
 /** Resolve only during explicit selection/apply; saved runtime overrides never trigger this method. */
 public static HudConfig resolve(String id,HudConfig recipe,HudConfig working){
  var app=dev.hudinfo.HudInfoClient.instance();if(app==null)return recipe;
  var hud=app.registry().hud().stream().map(dev.hudinfo.module.HudElement::id).collect(java.util.stream.Collectors.toSet());
  // HUD presets preserve native GUI, inventory safety, integrations and user opaque module settings.
  for(var e:working.modules.entrySet())if(!hud.contains(e.getKey()))recipe.modules.put(e.getKey(),MODULE_JSON.fromJson(MODULE_JSON.toJson(e.getValue()),HudConfig.Module.class));
  if(id.equals("custom_all_basic"))for(var owner:app.registry().catalog())if(owner.available()&&!owner.id().startsWith("demo_")){
   // compose() already sets the compact fields for each HUD owner. A descriptor
   // can be a menu or a bridge and does not imply support for any of those keys.
   String key=owner.id();
   recipe.module(key).enabled=true;
   if(key.equals("item_tooltip"))set(recipe,key,"informationMode","COMPACT","detail","COMPACT");
   if(key.equals("pinned_advancement"))set(recipe,key,"trackerMode","COMPACT");
  }
  recipe.validate();return recipe;
 }
}
