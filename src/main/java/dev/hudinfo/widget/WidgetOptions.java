package dev.hudinfo.widget;
import dev.hudinfo.config.*;import dev.hudinfo.hud.Anchor;import com.google.gson.*;import java.util.*;import java.nio.charset.StandardCharsets;
/** Widget references and instance appearance live in the existing module/profile capsules. */
public final class WidgetOptions {
 private WidgetOptions(){}
 public record NodeRef(JsonArray parent,int index,JsonObject node,int depth){}
 public static java.util.List<NodeRef> nodes(JsonObject definition){var result=new java.util.ArrayList<NodeRef>();collect(definition.getAsJsonArray("components"),0,result);return result;}
 private static void collect(JsonArray nodes,int depth,java.util.List<NodeRef> result){if(nodes==null)return;for(int i=0;i<nodes.size();i++){var n=nodes.get(i).getAsJsonObject();result.add(new NodeRef(nodes,i,n,depth));if(n.get("components") instanceof JsonArray children)collect(children,depth+1,result);}}
 public static JsonObject node(JsonObject definition,int index){var refs=nodes(definition);return refs.get(Math.clamp(index,0,refs.size()-1)).node();}
 public static void removeNode(JsonObject definition,int index){var refs=nodes(definition);if(refs.size()>1){var ref=refs.get(index);ref.parent().remove(ref.index());}}
 public static void moveNode(JsonObject definition,int index,int delta){var ref=nodes(definition).get(index);int other=ref.index()+delta;if(other>=0&&other<ref.parent().size()){var old=ref.parent().get(other);ref.parent().set(other,ref.node());ref.parent().set(ref.index(),old);}}
 private static final Map<String,String> IDENTITIES=java.util.Collections.synchronizedMap(new LinkedHashMap<>(128,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,String> e){return size()>128;}});
 public static String moduleId(String identity){var found=IDENTITIES.get(identity);if(found!=null)return found;try{String value= "widget_"+HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8))).substring(0,24);IDENTITIES.put(identity,value);return value;}catch(Exception e){throw new IllegalStateException(e);}}
 public static boolean custom(String id){if(id==null||id.length()!=31||!id.startsWith("widget_"))return false;for(int i=7;i<31;i++){char c=id.charAt(i);if(!(c>='a'&&c<='f'||c>='0'&&c<='9'))return false;}return true;}
 public static String reference(HudConfig.Module m){
  if(m==null||m.settings==null)return null;
  var value=m.settings.get("widgetId");
  return value instanceof JsonPrimitive text&&text.isString()?text.getAsString():null;
 }
 public static boolean valid(String id,HudConfig.Module m){if(!custom(id))return false;String ref=reference(m);return ref!=null&&id.equals(moduleId(ref));}
 /** Creation order is the existing module order, including disabled instances. */
 public static void initialPosition(HudConfig.Layout layout,long index){
  layout.anchor=Anchor.TOP_LEFT;
  layout.x=Math.min(1.0,.02+(index/4)*.22);
  layout.y=.12+(index%4)*.17;
 }
 public static String activate(HudConfig config,String identity,boolean enable){String id=moduleId(identity);var m=config.modules.get(id);if(m==null){long count=config.modules.keySet().stream().filter(WidgetOptions::custom).count();if(count>=WidgetDefinition.MAX_INSTANCES)throw new IllegalStateException("Widget instance limit:32");m=new HudConfig.Module();m.enabled=false;initialPosition(m.layout,count);m.layout.fitSmallScreens=true;config.modules.put(id,m);}m.settings.addProperty("widgetId",identity);if(enable)m.enabled=true;return id;}
 public static dev.hudinfo.studio.ContextRule rule(HudConfig c,String id){
  var m=c.modules.get(id);var ref=reference(m);var def=ref==null?null:dev.hudinfo.HudInfoClient.instance().customWidgets().definition(c,ref);
  var context=m!=null&&m.context!=null?m.context.deepCopy():new JsonObject();if(!context.has("rule"))context.addProperty("rule",def==null?"ALWAYS":def.visibility().name());
  return dev.hudinfo.studio.ContextRule.read(context,id);
 }
 private static final Gson COPY = new Gson();
 public static void publishVisual(HudConfig target,HudConfig draft){
  // Removing an instance is a visual edit too. Only prune known widget instances
  // on the private preview document, never their definitions or unknown providers.
  target.modules.entrySet().removeIf(entry -> valid(entry.getKey(),entry.getValue())
          && !draft.modules.containsKey(entry.getKey()));
  draft.modules.forEach((id,m)->{
   if(valid(id,m))target.modules.put(id,COPY.fromJson(COPY.toJsonTree(m),HudConfig.Module.class));
  });
  if(draft.uiStudio instanceof JsonObject s&&s.get("externalPending") instanceof JsonArray ops){var widgetOps=new JsonArray();for(var op:ops)if(op instanceof JsonObject j&&j.has("kind")&&j.get("kind").getAsString().equals("widget"))widgetOps.add(j.deepCopy());if(!widgetOps.isEmpty()){var ui=target.uiStudio instanceof JsonObject j?j.deepCopy():new JsonObject();ui.add("externalPending",widgetOps);target.uiStudio=ui;}}
 }
}
