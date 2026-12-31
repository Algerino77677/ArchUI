package dev.hudinfo.widget;
import dev.hudinfo.config.*;import dev.hudinfo.module.*;import dev.hudinfo.studio.ContentLibrary;import java.util.*;
/** External definitions add ordinary HUD participants; first-party catalog ownership/counts stay intact. */
public final class WidgetRuntime {
 private final ContentLibrary library;private final ModuleRegistry registry;public final WidgetBindings bindings=new WidgetBindings();private final Map<String,CustomWidget> instances=new LinkedHashMap<>();
 public WidgetRuntime(ContentLibrary library,ModuleRegistry registry){this.library=library;this.registry=registry;}
 private java.lang.ref.WeakReference<HudConfig> active=new java.lang.ref.WeakReference<>(null);
 private boolean hasDraftParticipants;
 /** Registry membership follows the effective document once per change. Editor examples can
  * coexist with it until the editor closes, without re-registering on each preview paint. */
 public void tick(HudConfig config,boolean editing){
  if(library==null)return;
  boolean changed=active.get()!=config;
  if(!changed&&(!hasDraftParticipants||editing))return;
  if(!editing){
   prune(config);
   hasDraftParticipants=false;
  }
  if(changed)active=new java.lang.ref.WeakReference<>(config);
  synchronize(config);
 }
 private void prune(HudConfig config){
  var ids=instances.keySet().iterator();
  while(ids.hasNext()){
   var id=ids.next();
   if(!WidgetOptions.valid(id,config.modules.get(id))){
    registry.unregisterExternal(id);
    ids.remove();
   }
  }
 }
 public void synchronize(HudConfig config){
  if(library==null)return;
  for(var entry:config.modules.entrySet()){
   var id=entry.getKey();
   if(!WidgetOptions.valid(id,entry.getValue())||instances.containsKey(id))continue;
   if(instances.size()>=WidgetDefinition.MAX_INSTANCES)prune(config);
   if(instances.size()>=WidgetDefinition.MAX_INSTANCES)break;
   var widget=new CustomWidget(id,WidgetOptions.reference(entry.getValue()),this);
   registry.registerExternal(widget);instances.put(id,widget);
   if(config!=active.get())hasDraftParticipants=true;
  }
 }
 public WidgetDefinition definition(HudConfig config,String identity){return library==null?null:library.widget(config,identity);}
 public String name(HudConfig config,String module){var m=config.modules.get(module);String identity=WidgetOptions.reference(m);var d=identity==null?null:definition(config,identity);return d==null?net.minecraft.network.chat.Component.translatable("hudinfo.widget.file_missing").getString():d.name();}
 public ContentLibrary library(){return library;}
 public int instanceCount(){return instances.size();}
 public CustomWidget instance(String id){return instances.get(id);}
}
