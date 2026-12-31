package dev.hudinfo.inventory.creative;

import dev.hudinfo.config.*;
import dev.hudinfo.inventory.preview.PreviewLayout.Rect;
import dev.hudinfo.inventory.studio.*;
import java.util.List;

/** Same studio solver; the Creative counter also contains interactive tab arrows. */
public final class CreativeLayout {
    private CreativeLayout(){}
    public static InventoryStudioLayout solve(InventoryStudioOptions options,int width,int height,Rect nativeArea,InventoryOptions inventory){
        var layout=InventoryStudioLayout.solve(options,width,height,nativeArea,List.of(),inventory);
        if(!layout.valid()||!options.panel(InventoryPart.COUNTER).visible())return layout;
        var navigation=layout.get(InventoryPart.COUNTER);
        for(var p:InventoryPart.values())if(p!=InventoryPart.COUNTER&&p!=InventoryPart.PINNED&&options.panel(p).visible()&&navigation.intersects(layout.get(p)))return new InventoryStudioLayout(layout.bounds(),false,"panel_overlap");
        return layout;
    }
}
