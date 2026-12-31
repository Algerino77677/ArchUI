package dev.hudinfo.inventory.studio;

import java.util.Locale;

public enum InventoryPart {
    GRID(70,54), CATEGORIES(48,20), SEARCH(70,18), SORT(70,20), COUNTER(60,20), PREVIEW(100,50), PINNED(120,30), ITEM_INFO(90,40);
    public final int minWidth,minHeight;
    InventoryPart(int w,int h){minWidth=w;minHeight=h;}
    public String key(){return name().toLowerCase(Locale.ROOT);}
    public String translationKey(){return "hudinfo.studio.part."+key();}
    public boolean interactive(){return this!=COUNTER&&this!=ITEM_INFO;}
    public boolean preview(){return this==PREVIEW||this==PINNED;}
}
