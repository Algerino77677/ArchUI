package dev.hudinfo.inventory.container;

import com.google.gson.*;
import java.util.*;

/** Theme values are separate from the optional layout.screens.container_screens capsule. */
public final class ContainerProfiles {
    private ContainerProfiles(){}
    public static JsonObject takeTheme(JsonObject layout){var theme=new JsonObject();for(var entry:layout.entrySet()){if(!entry.getValue().isJsonObject())continue;var value=entry.getValue().getAsJsonObject();if(entry.getKey().equals("groups")){var groups=takeTheme(value);if(!groups.isEmpty())theme.add("groups",groups);continue;}var local=dev.hudinfo.studio.ScreenProfileSections.takeTheme(value);if(!local.isEmpty())theme.add(entry.getKey(),local);}layout.entrySet().removeIf(e->e.getValue().isJsonObject()&&e.getValue().getAsJsonObject().isEmpty());return theme;}
    public static void restore(JsonObject layout,JsonObject theme)throws java.io.IOException{dev.hudinfo.studio.ScreenProfileSections.restore(layout,theme);}
}