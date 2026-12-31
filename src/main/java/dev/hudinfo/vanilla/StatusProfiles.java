package dev.hudinfo.vanilla;

import com.google.gson.*;
import java.io.IOException;
import java.util.*;

/** Split only the new optional section; pre-8.4 profile JSON stays unchanged. */
public final class StatusProfiles {
    private StatusProfiles(){}
    public static void capture(JsonObject vanilla,JsonObject theme,JsonObject behavior){
        var themes=new JsonObject();var behaviors=new JsonObject();
        for(var p:VanillaPart.values()){var entry=StatusOptions.child(vanilla,p.id);var s=StatusOptions.child(entry,"status");if(s==null)continue;
            if(s.has("theme"))themes.add(p.id,s.remove("theme"));if(s.has("behavior"))behaviors.add(p.id,s.remove("behavior"));
            var vital=StatusOptions.child(s,"vital");
            if(vital!=null){
                var colors=new JsonObject();
                for(String key:List.of("absorptionColor","secondaryColor","groupFrame","backgroundColor","frameColor","backgroundOpacity"))if(vital.has(key))colors.add(key,vital.remove(key));
                if(!colors.isEmpty()){
                    var target=StatusOptions.child(themes,p.id);if(target==null){target=new JsonObject();themes.add(p.id,target);}
                    target.add("adaptiveVital",colors);
                }
                if(vital.isEmpty())s.remove("vital");
            }
            if(s.isEmpty()){entry.remove("status");if(entry.isEmpty())vanilla.remove(p.id);}
        }
        if(!themes.isEmpty())theme.add("nativeIndicators",themes);if(!behaviors.isEmpty())behavior.add("nativeIndicators",behaviors);
    }
    public static JsonObject materialize(JsonObject vanilla,JsonObject theme,JsonObject behavior)throws IOException{
        var result=vanilla.deepCopy();merge(result,theme,"theme");merge(result,behavior,"behavior");return result;
    }
    private static void merge(JsonObject vanilla,JsonObject source,String section)throws IOException{
        if(!source.has("nativeIndicators"))return;var value=source.get("nativeIndicators");if(!value.isJsonObject())throw new IOException("Invalid native indicator capsule");
        for(var e:value.getAsJsonObject().entrySet()){
            if(!e.getValue().isJsonObject())throw new IOException("Invalid native indicator section");
            if(vanilla.has(e.getKey())&&!vanilla.get(e.getKey()).isJsonObject())throw new IOException("Invalid native layout entry");
            var entry=StatusOptions.child(vanilla,e.getKey());if(entry==null){entry=new JsonObject();vanilla.add(e.getKey(),entry);}if(entry.has("status")&&!entry.get("status").isJsonObject())throw new IOException("Invalid status section");var s=StatusOptions.child(entry,"status");if(s==null){s=new JsonObject();entry.add("status",s);}
            if(s.has(section))throw new IOException("Duplicate native indicator section");
            var restored=e.getValue().getAsJsonObject().deepCopy();
            if(section.equals("theme")&&restored.has("adaptiveVital")){
                var colors=restored.remove("adaptiveVital");
                if(!colors.isJsonObject())throw new IOException("Invalid adaptive palette");
                var vital=StatusOptions.child(s,"vital");if(vital==null){vital=new JsonObject();s.add("vital",vital);}
                for(var color:colors.getAsJsonObject().entrySet())vital.add(color.getKey(),color.getValue());
            }
            s.add(section,restored);
        }
    }
}
