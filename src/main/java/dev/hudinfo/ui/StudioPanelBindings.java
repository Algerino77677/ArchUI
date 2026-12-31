package dev.hudinfo.ui;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.vanilla.*;
import java.util.*;
/** The same Inspector widgets, sparse leaf sources and transactional edits as existing components. */
final class StudioPanelBindings {
 static List<StudioBindings.Binding> groupFields(VanillaPart part,int group){var out=new ArrayList<StudioBindings.Binding>();for(var f:NativePanelOptions.fields(part))if(f.scope().equals("theme")&&f.kind()==NativePanelOptions.Kind.COLOR){
  out.add(new StudioBindings.Binding("group.panel."+group+"."+f.key(),"indicatorTheme.nativePanelGroups."+group+"."+f.key(),"hudinfo.panel.group_"+f.key(),StudioBindings.Kind.COLOR,0,0,0,List.of(),
   c->{var g=NativePanelOptions.group(c,group);return g!=null&&g.has(f.key())?g.get(f.key()):NativePanelOptions.read(c,part).value(f.key());},(c,v)->NativePanelOptions.editGroup(c,group).add(f.key(),v),c->StudioBindings.Source.GROUP,c->{var g=NativePanelOptions.group(c,group);if(g!=null)g.remove(f.key());}));}return List.copyOf(out);}
 static List<StudioBindings.Binding> fields(VanillaPart part){var out=new ArrayList<StudioBindings.Binding>();
  for(var f:NativePanelOptions.fields(part))if(!(part==VanillaPart.MOUNT_HEALTH&&f.key().equals("linked")))out.add(new StudioBindings.Binding("native."+part.id+".panel."+f.key(),"vanillaHud."+part.id+".status."+f.scope()+"."+f.key(),"hudinfo.panel."+f.key(),StudioBindings.Kind.valueOf(f.kind().name()),f.min(),f.max(),f.step(),f.choices(),
   c->NativePanelOptions.read(c,part).value(f.key()),(c,v)->{
        StatusOptions.edit(c,part,f.scope()).add(f.key(),v.deepCopy());
        // An explicit presentation choice applies to this part in the same undo step.
        // Leave hidden parts hidden and preserve position, unknown fields and parent settings.
        if(f.key().equals("panelStyle")&&!v.getAsString().equals("VANILLA"))
            c.vanillaHud.getAsJsonObject().getAsJsonObject(part.id).addProperty("enabled",true);
    },
   c->{var local=NativePanelOptions.local(c,part,f.scope());if(local!=null&&(local.has(f.key())||(part.message()||part.tab()||part.contextual())&&f.key().equals("nativeTextColor")&&local.has("textColor")))return StudioBindings.Source.LOCAL;var o=NativePanelOptions.read(c,part);var group=NativePanelOptions.group(c,o.integer("group"));if(f.scope().equals("theme")&&group!=null&&group.has(f.key()))return StudioBindings.Source.GROUP;if(f.scope().equals("theme")&&(part==VanillaPart.TITLE||part==VanillaPart.SUBTITLE||part.tabChild()))return StudioBindings.Source.GROUP;return f.scope().equals("theme")?StudioBindings.Source.GLOBAL:StudioBindings.Source.DEFAULT;},
   c->{var local=NativePanelOptions.local(c,part,f.scope());if(local!=null)local.remove(f.key());}));
  return List.copyOf(out);
 }
}
