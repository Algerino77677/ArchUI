package dev.hudinfo.equipment;

import com.google.gson.JsonObject;
import dev.hudinfo.vanilla.VitalOptions;
import net.minecraft.world.entity.EquipmentSlot;

public record EquipmentPanelOptions(Layout layout,int columns,boolean allSlots,boolean showEmpty,
                                    boolean duplicates,boolean reverse,Format format,java.util.List<EquipmentSlot> order) {
    public enum Layout { LEGACY, COLUMN, ROW, GRID }
    public enum Format { CURRENT_MAX, PERCENT, CURRENT, BAR, COMBINED }
    public static EquipmentPanelOptions read(JsonObject settings) {
        var data=settings==null?null:dev.hudinfo.vanilla.StatusOptions.child(settings,"panelLayout");
        return new EquipmentPanelOptions(VitalOptions.en(data,"layout",Layout.LEGACY),
            VitalOptions.integer(data,"columns",2,1,6),VitalOptions.flag(data,"allSlots",false),
            VitalOptions.flag(data,"showEmpty",false),VitalOptions.flag(data,"duplicates",false),
            VitalOptions.flag(data,"reverse",false),VitalOptions.en(data,"format",Format.COMBINED),order(data));
    }
    private static java.util.List<EquipmentSlot> order(JsonObject data) {
        var result=new java.util.ArrayList<EquipmentSlot>();
        if(data!=null&&data.has("order")&&data.get("order").isJsonArray())
            for(var element:data.getAsJsonArray("order")){
                try{var slot=EquipmentSlot.valueOf(element.getAsString());if(java.util.Arrays.asList(EquipmentInfo.SLOTS).contains(slot)&&!result.contains(slot))result.add(slot);}
                catch(RuntimeException ignored){}
            }
        for(var slot:EquipmentInfo.SLOTS)if(!result.contains(slot))result.add(slot);
        return java.util.List.copyOf(result);
    }
    public EquipmentSlot[] slots() {
        var slots=order.stream().filter(slot->allSlots||java.util.Arrays.asList(EquipmentHudElement.Part.ARMOR.slots).contains(slot)).toArray(EquipmentSlot[]::new);
        if(reverse)for(int i=0;i<slots.length/2;i++){var old=slots[i];slots[i]=slots[slots.length-1-i];slots[slots.length-1-i]=old;}
        return slots;
    }
}
