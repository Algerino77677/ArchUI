package dev.hudinfo.widget;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.hudinfo.config.*;
import dev.hudinfo.entity.*;
import dev.hudinfo.crop.*;
import dev.hudinfo.HudInfoClient;
import net.minecraft.world.phys.*;

/** One lazy client-tick snapshot shared by all custom widgets; no file I/O or hidden server reads. */
public final class WidgetBindings {
    public enum Type { NUMBER,RATIO,STRING,ITEM }
    public record Meta(String id,Type type,String provider,String context,Set<WidgetDefinition.Kind> components,String owner){}
    public record Value(Type type,boolean available,double number,double maximum,String text,ItemStack item){
        public static Value missing(Type type){return new Value(type,false,0,0,"",ItemStack.EMPTY);}
    }
    public static final Map<String,String> ICONS=Map.of("health","hud/heart/full","armor","hud/armor_full","hunger","hud/food_full","air","hud/air","xp","hud/experience_bar_progress","effect","hud/heart/absorbing_full","target","hud/heart/full");
    private static final Map<String,Meta> CATALOG;
    static {
        var map=new LinkedHashMap<String,Meta>();
        for(String id:List.of("player.health","player.hunger","held.durability","offhand.durability","target.entity.health","crop.stage"))add(map,id,Type.RATIO,id.startsWith("target")?"EntityTargetReader":id.startsWith("crop")?"CropTargetReader":"native synchronized player/ItemStack",id.startsWith("target")?"current entity target":id.startsWith("crop")?"current crop target":"player",id.startsWith("target")?"entity_info":id.startsWith("crop")?"crop_info":id.startsWith("held")?"equipment_main_hand":"");
        for(String id:List.of("player.armor","player.absorption","player.saturation","player.level","effects.count","inventory.count"))add(map,id,Type.NUMBER,id.equals("player.saturation")?"local client FoodData; may be stale, not server-confirmed":id.startsWith("inventory")?"shared Inventory read-only main36 snapshot":"native synchronized player", "player","");
        for(String id:List.of("held.name","target.entity.name","target.block.name","crop.name","effects.summary"))add(map,id,Type.STRING,id.startsWith("target.entity")?"EntityTargetReader":id.startsWith("crop")?"CropTargetReader":"native received client values",id.startsWith("target")||id.startsWith("crop")?"current target":"player",id.startsWith("target.entity")?"entity_info":id.startsWith("target.block")?"block_info":id.startsWith("crop")?"crop_info":"");
        for(String id:List.of("held.item","offhand.item","equipment.head.item","equipment.chest.item","equipment.legs.item","equipment.feet.item"))add(map,id,Type.ITEM,"native ItemStack copy","player",id.startsWith("equipment")?"equipment_armor":"");
        for(String slot:List.of("head","chest","legs","feet"))add(map,"equipment."+slot+".durability",Type.RATIO,"native ItemStack components","player","equipment_armor");
        CATALOG=Collections.unmodifiableMap(map);
    }
    private static void add(Map<String,Meta> map,String id,Type type,String provider,String context,String owner){var kinds=new HashSet<>(Set.of(WidgetDefinition.Kind.TEXT,WidgetDefinition.Kind.ROW));if(type==Type.NUMBER||type==Type.RATIO)kinds.add(WidgetDefinition.Kind.NUMBER);if(type==Type.RATIO)kinds.add(WidgetDefinition.Kind.BAR);if(type==Type.ITEM)kinds= new HashSet<>(Set.of(WidgetDefinition.Kind.ITEM));map.put(id,new Meta(id,type,provider,context,Set.copyOf(kinds),owner));}
    public static Map<String,Meta> catalog(){return CATALOG;}
    private Object level;private int tick=Integer.MIN_VALUE;private final Map<String,Value> values=new HashMap<>();private Map<String,Long> inventory;
    public long snapshots,inventoryScans,reads;private EntitySnapshot entity;private CropSnapshot crop;private boolean entityRead,cropRead;
    private java.lang.ref.WeakReference<Object> player=new java.lang.ref.WeakReference<>(null);
    private HitResult checkedHit;
    private Object lookedAt;
    private long snapshotRevision,aimRevision;
    private static final List<String> AIM=List.of("target.entity.name","target.entity.health","target.block.name","crop.name","crop.stage");
    public void clear(){
        level=null;player.clear();checkedHit=null;lookedAt=null;tick=Integer.MIN_VALUE;
        values.clear();inventory=null;entity=null;crop=null;entityRead=cropRead=false;
        snapshotRevision++;aimRevision++;
    }
    static boolean tracksTarget(List<WidgetDefinition.Node> nodes){
        for(var n:nodes)if(AIM.contains(n.binding())||!n.children().isEmpty()&&tracksTarget(n.children()))return true;
        return false;
    }
    /** Only invalidate the target fields if the crosshair moved between ticks. */
    long revision(Minecraft mc,boolean targets){
        if(mc.level==null||mc.player==null){
            if(level!=null)clear();
            return snapshotRevision;
        }
        boolean replaced=level!=mc.level||player.get()!=mc.player;
        if(replaced||tick!=mc.player.tickCount){
            if(replaced)player=new java.lang.ref.WeakReference<>(mc.player);
            level=mc.level;tick=mc.player.tickCount;checkedHit=null;lookedAt=null;
            values.clear();inventory=null;entityRead=cropRead=false;entity=null;crop=null;
            snapshots++;snapshotRevision++;aimRevision++;
        }
        if(!targets)return snapshotRevision;
        if(checkedHit!=mc.hitResult){
            checkedHit=mc.hitResult;
            Object next=checkedHit instanceof EntityHitResult e?e.getEntity():
                checkedHit instanceof BlockHitResult b&&b.getType()==HitResult.Type.BLOCK?b.getBlockPos():null;
            if(lookedAt!=next&&!(next instanceof net.minecraft.core.BlockPos&&next.equals(lookedAt))){
                lookedAt=next;
                for(String key:AIM)values.remove(key);
                entityRead=cropRead=false;entity=null;crop=null;
                aimRevision++;
            }
        }
        return aimRevision;
    }
    public static boolean registered(String parameter){
        var key=net.minecraft.resources.Identifier.tryParse(parameter);
        return key!=null&&BuiltInRegistries.ITEM.containsKey(key);
    }
    public Value read(String id,String parameter,boolean demo){var meta=CATALOG.get(id);if(meta==null)return Value.missing(Type.STRING);if(demo)return id.equals("inventory.count")&&!registered(parameter)?Value.missing(meta.type()):demo(meta,parameter);
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null){clear();return Value.missing(meta.type());}
        revision(mc,id.startsWith("target.")||id.startsWith("crop."));
        String key=id.equals("inventory.count")?id+"|"+parameter:id;
        var saved=values.get(key);
        if(saved!=null)return saved;
        reads++;
        var next=actual(mc,meta,parameter);
        values.put(key,next);
        return next;
    }
    private Value actual(Minecraft mc,Meta m,String parameter){var p=mc.player;String id=m.id();
        switch(id){
            case "player.health":return ratio(p.getHealth(),p.getMaxHealth());case "player.hunger":return ratio(p.getFoodData().getFoodLevel(),20);
            case "player.armor":return number(p.getArmorValue());case "player.absorption":return number(p.getAbsorptionAmount());case "player.saturation":return number(p.getFoodData().getSaturationLevel());case "player.level":return number(p.experienceLevel);
            case "effects.count":return number(p.getActiveEffects().size());
            case "effects.summary":{
                var effects=p.getActiveEffects();
                if(effects.isEmpty())return Value.missing(Type.STRING);
                var names=effects.stream().limit(4).map(e->e.getEffect().value().getDisplayName().getString())
                    .collect(java.util.stream.Collectors.joining(", "));
                return text(effects.size()>4?names+" +"+(effects.size()-4):names);
            }
            case "inventory.count":{if(!registered(parameter))return Value.missing(Type.NUMBER);if(inventory==null){inventory=new HashMap<>();for(int i=0;i<36;i++){var stack=p.getInventory().getItem(i);if(!stack.isEmpty())inventory.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),(long)stack.getCount(),Long::sum);}inventoryScans++;}return number(inventory.getOrDefault(parameter,0L));}
            case "held.name":return p.getMainHandItem().isEmpty()?Value.missing(m.type()):text(p.getMainHandItem().getHoverName().getString());
            case "held.item":return item(p.getMainHandItem());case "offhand.item":return item(p.getOffhandItem());case "held.durability":return durability(p.getMainHandItem());case "offhand.durability":return durability(p.getOffhandItem());
            case "target.entity.name":case "target.entity.health":{var e=entity(mc);if(e==null)return Value.missing(m.type());return id.endsWith("name")?text(e.name().getString()):e.metrics().hasHealthRatio()?ratio(e.metrics().health(),e.metrics().maximumHealth()):Value.missing(Type.RATIO);}
            case "target.block.name":{if(!(mc.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK||!CropTargetReader.loaded(mc.level,hit.getBlockPos())||mc.getCameraEntity()==null||mc.getCameraEntity().getEyePosition().distanceTo(hit.getLocation())>p.blockInteractionRange()+1e-6)return Value.missing(m.type());return text(mc.level.getBlockState(hit.getBlockPos()).getBlock().getName().getString());}
            case "crop.name":case "crop.stage":{var c=crop(mc);if(c==null)return Value.missing(m.type());return id.endsWith("name")?text(c.name()):c.age()<0||c.maximum()<=0?Value.missing(Type.RATIO):ratio(c.age(),c.maximum());}
            default:{if(id.startsWith("equipment.")){String slot=id.split("\\.")[1];var stack=p.getItemBySlot(switch(slot){case "head"->EquipmentSlot.HEAD;case "chest"->EquipmentSlot.CHEST;case "legs"->EquipmentSlot.LEGS;default->EquipmentSlot.FEET;});return id.endsWith("item")?item(stack):durability(stack);}return Value.missing(m.type());}
        }
    }
    private EntitySnapshot entity(Minecraft mc){if(entityRead)return entity;entityRead=true;var target=EntityTargetReader.target(mc,EntityOptions.defaults());if(target==null)return null;var app=HudInfoClient.instance();var existing=app.entityInfo().snapshot();entity=existing!=null&&!app.entityInfo().stale()&&existing.entityId()==target.getId()&&existing.uuid().equals(target.getUUID())?existing:EntityTargetReader.read(mc,target,null,false);return entity;}
    private CropSnapshot crop(Minecraft mc){if(cropRead)return crop;cropRead=true;var target=CropTargetReader.target(mc,CropOptions.defaults());if(target==null)return null;var app=HudInfoClient.instance();var existing=app.cropInfo().snapshot();crop=existing!=null&&!app.cropInfo().stale()&&existing.position()==target.position().asLong()&&app.cropInfo().matches(target.state())?existing:CropTargetReader.read(mc,target);return crop;}
    public static Value number(double n){return Double.isFinite(n)?new Value(Type.NUMBER,true,n,0,"",ItemStack.EMPTY):Value.missing(Type.NUMBER);}
    public static Value ratio(double n,double max){return Double.isFinite(n)&&Double.isFinite(max)&&n>=0&&max>0?new Value(Type.RATIO,true,n,max,"",ItemStack.EMPTY):Value.missing(Type.RATIO);}
    private static Value text(String s){return new Value(Type.STRING,true,0,0,s.length()>160?s.substring(0,160):s,ItemStack.EMPTY);}
    private static Value item(ItemStack stack){return stack.isEmpty()?Value.missing(Type.ITEM):new Value(Type.ITEM,true,0,0,"",stack.copy());}
    private static Value durability(ItemStack s){return s.isDamageableItem()?ratio(Math.max(0,s.getMaxDamage()-s.getDamageValue()),s.getMaxDamage()):Value.missing(Type.RATIO);}
    private static Value demo(Meta m,String parameter){if(m.type()==Type.ITEM)return item(new ItemStack(Items.DIAMOND_PICKAXE));if(m.type()==Type.RATIO)return ratio(m.id().contains("durability")?843:14,m.id().contains("durability")?1561:20);if(m.type()==Type.NUMBER)return number(m.id().equals("inventory.count")?128:3);return text(m.id().equals("held.name")?"Diamond Pickaxe":m.id().startsWith("crop")?"Wheat":m.id().startsWith("target")?"Example target":"Speed");}
}
