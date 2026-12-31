package dev.hudinfo.inventory;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;

public record InventoryCategory(String id,String nameKey,Item icon,int priority,Predicate<ItemStack> rule) {
    public InventoryCategory {if(!id.matches("[a-z0-9_.:-]{1,96}"))throw new IllegalArgumentException("Invalid category id");Objects.requireNonNull(rule);}
    public Component name(){return Component.translatable(nameKey);}
    /** Bounded list lookup without per-frame streams or category rebuilding. */
    public static int index(List<InventoryCategory> categories,String id){for(int i=0;i<categories.size();i++)if(categories.get(i).id().equals(id))return i;return 0;}
    /** Registration is explicit and deterministic; no per-frame registry scan. */
    public static final class Catalog {
        private final Map<String,InventoryCategory> entries=new LinkedHashMap<>();
        private int revision;
        public void register(InventoryCategory category){if(entries.size()>=128 || entries.putIfAbsent(category.id(),category)!=null)throw new IllegalArgumentException("Duplicate/too many categories");revision++;}
        public int revision(){return revision;}
        public List<InventoryCategory> all(){return entries.values().stream().sorted(Comparator.comparingInt(InventoryCategory::priority).thenComparing(InventoryCategory::id)).toList();}
        public Set<String> classify(ItemStack stack){
            var found=new LinkedHashSet<String>();found.add("all");
            for(var c:entries.values())if(!c.id.equals("all") && !c.id.equals("miscellaneous") && c.rule.test(stack))found.add(c.id);
            if(found.size()==1)found.add("miscellaneous");return Set.copyOf(found);
        }
        private void add(String id,Item icon,int priority,Predicate<ItemStack> rule){register(new InventoryCategory(id,"hudinfo.inventory.category."+id,icon,priority,rule));}
    }
    private static boolean tags(ItemStack s,String... names){for(String name:names)if(s.is(TagKey.create(Registries.ITEM,Identifier.parse(name))))return true;return false;}
    private static boolean container(ItemStack s){
        if(s.has(DataComponents.CONTAINER) || s.has(DataComponents.BUNDLE_CONTENTS) || tags(s,"c:containers"))return true;
        if(!(s.getItem() instanceof BlockItem item))return false;
        var b=item.getBlock();return b instanceof AbstractChestBlock<?> || b instanceof BarrelBlock || b instanceof ShulkerBoxBlock || b instanceof HopperBlock || b instanceof AbstractFurnaceBlock || b instanceof DispenserBlock || b instanceof BrewingStandBlock;
    }
    public static Catalog builtins(){
        var c=new Catalog();c.add("all",Items.COMPASS,0,s->true);
        c.add("blocks",Items.BRICKS,10,s->s.getItem() instanceof BlockItem);
        c.add("food",Items.APPLE,20,s->s.has(DataComponents.FOOD));
        c.add("weapons",Items.IRON_SWORD,30,s->s.has(DataComponents.WEAPON) || s.getItem() instanceof ProjectileWeaponItem || tags(s,"minecraft:swords","minecraft:axes","minecraft:spears","c:tools/bow","c:tools/crossbow","c:tools/trident","c:tools/mace"));
        c.add("tools",Items.IRON_PICKAXE,40,s->s.has(DataComponents.TOOL) || tags(s,"c:tools","minecraft:pickaxes","minecraft:axes","minecraft:shovels","minecraft:hoes"));
        c.add("armor",Items.IRON_CHESTPLATE,50,s->{var e=s.get(DataComponents.EQUIPPABLE);return e!=null && e.slot().isArmor();});
        c.add("potions",Items.POTION,60,s->s.has(DataComponents.POTION_CONTENTS));
        c.add("materials",Items.IRON_INGOT,70,s->tags(s,"c:ingots","c:gems","c:raw_materials","c:dusts","c:nuggets","c:rods","c:leathers","c:strings","minecraft:wooden_tool_materials","minecraft:stone_tool_materials","minecraft:copper_tool_materials","minecraft:iron_tool_materials","minecraft:gold_tool_materials","minecraft:diamond_tool_materials","minecraft:netherite_tool_materials"));
        c.add("enchanted",Items.ENCHANTED_BOOK,80,s->!s.getOrDefault(DataComponents.ENCHANTMENTS,net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).isEmpty() || !s.getOrDefault(DataComponents.STORED_ENCHANTMENTS,net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).isEmpty());
        c.add("containers",Items.CHEST,90,InventoryCategory::container);
        c.add("miscellaneous",Items.PAPER,100,s->false);return c;
    }
}
