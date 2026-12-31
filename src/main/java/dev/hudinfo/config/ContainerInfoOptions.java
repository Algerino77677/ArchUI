package dev.hudinfo.config;
import com.google.gson.*;import java.util.*;
/** Sparse preferences in BlockInfo's existing settings. Reads never initialise a draft section. */
public record ContainerInfoOptions(boolean containers,boolean stations,boolean live,boolean history,boolean counts,boolean contents,boolean process,boolean source,boolean unavailable,boolean icons,String mode,String order,String demo){
 public static final List<String> FLAGS=List.of("containerInfo","workstationInfo","containerLive","containerHistory","containerCounts","containerContents","containerProcess","containerSource","containerIcons","worldSnapshot","snapshotLastSeen");
 public static final Map<String,List<String>> CHOICES=Map.of("containerMode",List.of("COMPACT","DETAILED"),"containerOrder",List.of("SUMMARY_CONTENTS_PROCESS","PROCESS_SUMMARY_CONTENTS","CONTENTS_SUMMARY_PROCESS"),"containerDemo",List.of("OFF","LIVE_CHEST","LAST_KNOWN","UNKNOWN","FURNACE","NO_DATA"));
 public static ContainerInfoOptions read(JsonObject j){return new ContainerInfoOptions(flag(j,"containerInfo"),flag(j,"workstationInfo"),flag(j,"containerLive"),flag(j,"containerHistory"),flag(j,"containerCounts"),flag(j,"containerContents"),flag(j,"containerProcess"),flag(j,"containerSource"),flag(j,"showUnavailable"),flag(j,"containerIcons"),choice(j,"containerMode"),choice(j,"containerOrder"),choice(j,"containerDemo"));}
 public static boolean flag(JsonObject j,String k){try{return !j.has(k)||j.get(k).getAsBoolean();}catch(RuntimeException e){return true;}}
 public static String choice(JsonObject j,String k){var all=CHOICES.get(k);try{var s=j.get(k).getAsString();return all.contains(s)?s:all.getFirst();}catch(RuntimeException e){return all.getFirst();}}
 public static final Map<String,double[]> NUMBERS=Map.of("snapshotScale",new double[]{1,.5,1.5,.05},"snapshotDelay",new double[]{.2,0,3,.1},"snapshotOpacity",new double[]{.9,0,1,.05});
 public static double number(JsonObject j,String k){var a=NUMBERS.get(k);try{return HudConfig.clamp(j.get(k).getAsDouble(),a[1],a[2],a[0]);}catch(RuntimeException e){return a[0];}}
 public static int fingerprint(JsonObject j){int h=Boolean.hashCode(flag(j,"showUnavailable"));for(String k:FLAGS)h=31*h+Boolean.hashCode(flag(j,k));for(String k:CHOICES.keySet())h=31*h+choice(j,k).hashCode();for(String k:NUMBERS.keySet())h=31*h+Double.hashCode(number(j,k));return h;}
}
