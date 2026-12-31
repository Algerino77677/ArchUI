package dev.hudinfo.equipment;

import dev.hudinfo.config.EquipmentOptions;
import dev.hudinfo.hud.HudText;
import dev.hudinfo.theme.ThemeStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;

/** A single hover request is copied in the tooltip callback; all attribute work runs on a client tick. */
public final class ItemComparison {
    private static final List<TagKey<Item>> TYPES = List.of(ItemTags.PICKAXES, ItemTags.AXES, ItemTags.SHOVELS, ItemTags.HOES,
        ItemTags.SWORDS, ItemTags.BOW_ENCHANTABLE, ItemTags.CROSSBOW_ENCHANTABLE, ItemTags.TRIDENT_ENCHANTABLE, ItemTags.MACE_ENCHANTABLE);
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    public record Row(Component label, double before, double after, int benefit, boolean maximum) {
        public double delta() { return ComparisonMath.delta(after, before); }
        public Component text(boolean detailed, ThemeStyle style) {
            String symbol = benefit > 0 ? "[+]" : benefit < 0 ? "[-]" : "[=]";
            var value = detailed
                ? Component.translatable("hudinfo.comparison.row_detailed", symbol, label, ComparisonMath.number(before), ComparisonMath.number(after), ComparisonMath.signed(delta()))
                : Component.translatable("hudinfo.comparison.row", symbol, label, ComparisonMath.signed(delta()));
            return value.withColor(Integer.parseInt(style.deltaColor(benefit), 16));
        }
    }
    public record Result(EquipmentSlot slot, Component equipped, List<Row> rows, Map<Holder<Attribute>, Double> bases, List<Component> unavailable) {
        public Result(EquipmentSlot slot,Component equipped,List<Row> rows,Map<Holder<Attribute>,Double> bases){this(slot,equipped,rows,bases,List.of());}
        public List<Component> lines(EquipmentOptions.Mode mode, ThemeStyle style, int budget, net.minecraft.client.gui.Font font, int width) {
            if (rows.isEmpty() || budget < 2) return List.of();
            boolean detailed = mode == EquipmentOptions.Mode.DETAILED;
            var selected = rows.stream().filter(row -> detailed || !row.maximum).toList();
            int limit = Math.max(0, Math.min(detailed ? 10 : 6, budget) - 1);
            List<Component> lines = new ArrayList<>();
            var slotName = Component.translatable("hudinfo.slot." + slot.getName());
            int prefixWidth = font.width(Component.translatable("hudinfo.comparison.header", slotName, Component.empty()));
            if (prefixWidth >= width) return List.of();
            lines.add(Component.translatable("hudinfo.comparison.header", slotName, HudText.fit(font, equipped, width - prefixWidth))
                .withColor(Integer.parseInt(style.accent, 16)));
            int shown = Math.min(selected.size(), limit);
            if (selected.size() > limit) shown = Math.max(0, limit - 1);
            for (int i = 0; i < shown; i++) {
                // Fit the label first so numbers and the sign remain complete.
                Row row = selected.get(i);
                int valuesWidth = font.width(new Row(Component.empty(), row.before, row.after, row.benefit, row.maximum).text(detailed, style));
                Row fitted = new Row(HudText.fit(font, row.label, Math.max(0, width - valuesWidth)), row.before, row.after, row.benefit, row.maximum);
                lines.add(fitted.text(detailed, style));
            }
            if (shown < selected.size()) lines.add(HudText.fit(font, Component.translatable("hudinfo.comparison.more", selected.size() - shown), width));
            return List.copyOf(lines);
        }
    }
    private static final class Modifiers {
        final Map<Identifier, AttributeModifier> values = new LinkedHashMap<>();
        boolean invalid;
    }
    private ItemStack requested = ItemStack.EMPTY;
    private ItemStack evaluated = ItemStack.EMPTY;
    private ItemStack equipped = ItemStack.EMPTY;
    private Result result;
    private long ticks;
    private long requestedAt;
    private long calculations;
    public long calculations() { return calculations; }
    public void clear() { requested = ItemStack.EMPTY; evaluated = ItemStack.EMPTY; equipped = ItemStack.EMPTY; result = null; }
    public Result request(ItemStack stack) {
        requestedAt = ticks;
        if (!ItemStack.matches(requested, stack)) requested = stack.copy();
        return ItemStack.matches(evaluated, stack) ? result : null;
    }
    public void tick(Minecraft client, boolean enabled) {
        ticks++;
        if (!enabled || client.player == null || !(client.gui.screen() instanceof AbstractContainerScreen<?>) || ticks - requestedAt > 2) { clear(); return; }
        if (requested.isEmpty()) return;
        EquipmentSlot slot = matchingSlot(requested, client.player);
        if (slot == null) { evaluated = requested; result = null; equipped = ItemStack.EMPTY; return; }
        ItemStack current = client.player.getItemBySlot(slot);
        boolean baseChanged = result != null && result.bases.entrySet().stream().anyMatch(e -> Double.compare(base(client.player, e.getKey()), e.getValue()) != 0);
        if (result == null || result.slot != slot || !ItemStack.matches(requested, evaluated) || !ItemStack.matches(equipped, current) || baseChanged) {
            evaluated = requested.copy();
            equipped = current.copy();
            result = evaluate(evaluated, equipped, slot, client.player);
            calculations++;
        }
    }
    public static EquipmentSlot matchingSlot(ItemStack candidate, Player player) {
        if (candidate.isEmpty() || player == null) return null;
        var equippable = candidate.get(DataComponents.EQUIPPABLE);
        if (equippable != null && ARMOR.contains(equippable.slot()))
            return compatible(candidate, player.getItemBySlot(equippable.slot())) ? equippable.slot() : null;
        for (var slot : List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND))
            if (compatible(candidate, player.getItemBySlot(slot))) return slot;
        return null;
    }
    public static boolean compatible(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return false;
        var first = a.get(DataComponents.EQUIPPABLE);
        var second = b.get(DataComponents.EQUIPPABLE);
        if (first != null && ARMOR.contains(first.slot()) || second != null && ARMOR.contains(second.slot())) {
            if (first == null || second == null || first.slot() != second.slot()) return false;
            // A chest slot alone is insufficient: elytra/cosmetic wearables are not chest armor.
            return ItemStack.isSameItem(a, b) || hasArmor(a, first.slot()) && hasArmor(b, second.slot());
        }
        var typesA = TYPES.stream().filter(a::is).toList();
        var typesB = TYPES.stream().filter(b::is).toList();
        if (!typesA.isEmpty() || !typesB.isEmpty()) return typesA.equals(typesB);
        // Unknown modded categories are only safely comparable to the exact same item type.
        return ItemStack.isSameItem(a, b) && (a.isDamageableItem() || a.has(DataComponents.ATTRIBUTE_MODIFIERS));
    }
    private static boolean hasArmor(ItemStack stack, EquipmentSlot slot) {
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers().stream()
            .anyMatch(entry -> entry.slot().test(slot) && entry.attribute().is(Attributes.ARMOR) && entry.modifier().amount() > 0);
    }
    private static Map<Holder<Attribute>, Modifiers> modifiers(ItemStack stack, EquipmentSlot slot) {
        Map<Holder<Attribute>, Modifiers> result = new LinkedHashMap<>();
        var component = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        stack.forEachModifier(slot, (attribute, modifier) -> {
            var bucket = result.computeIfAbsent(attribute, ignored -> new Modifiers());
            if (!Double.isFinite(modifier.amount()) || bucket.values.putIfAbsent(modifier.id(), modifier) != null) bucket.invalid = true;
            for (var entry : component.modifiers()) if (entry.slot().test(slot) && entry.matches(attribute, modifier.id())
                    && entry.display().type() != ItemAttributeModifiers.Display.Type.DEFAULT) bucket.invalid = true;
        });
        return result;
    }
    private static double base(Player player, Holder<Attribute> attribute) {
        var instance = player == null ? null : player.getAttribute(attribute);
        return instance == null ? Double.NaN : instance.getBaseValue();
    }
    private static double value(Holder<Attribute> attribute, Modifiers modifiers, double base) {
        if (modifiers != null && modifiers.invalid || !Double.isFinite(base)) return Double.NaN;
        var instance = new AttributeInstance(attribute, ignored -> {});
        instance.setBaseValue(base);
        if (modifiers != null) modifiers.values.values().forEach(instance::addTransientModifier);
        return instance.getValue();
    }
    public static int benefit(Holder<Attribute> attribute, double delta) {
        if (Math.abs(delta) < .0000001) return 0;
        return switch (attribute.value().getStyle(delta > 0)) { case BLUE -> 1; case RED -> -1; default -> 0; };
    }
    private static int positive(double delta) { return Math.abs(delta) < .0000001 ? 0 : delta > 0 ? 1 : -1; }
    public static Result evaluate(ItemStack candidate, ItemStack equipped, EquipmentSlot slot, Player player) {
        if (!compatible(candidate, equipped)) return new Result(slot, equipped.getHoverName().copy(), List.of(), Map.of());
        List<Row> rows = new ArrayList<>();
        List<Component> unavailable = new ArrayList<>();
        Map<Holder<Attribute>, Double> bases = new LinkedHashMap<>();
        var firstDisplay = candidate.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        var secondDisplay = equipped.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        if (firstDisplay.hideTooltip() || secondDisplay.hideTooltip()) return new Result(slot, equipped.getHoverName().copy(), List.of(), Map.of());
        if (firstDisplay.shows(DataComponents.ATTRIBUTE_MODIFIERS) && secondDisplay.shows(DataComponents.ATTRIBUTE_MODIFIERS)) {
            var first = modifiers(candidate, slot);
            var second = modifiers(equipped, slot);
            var keys = new java.util.LinkedHashSet<>(first.keySet());
            keys.addAll(second.keySet());
            for (var attribute : keys) {
                double base = base(player, attribute);
                bases.put(attribute, base);
                double before = value(attribute, second.get(attribute), base);
                double after = value(attribute, first.get(attribute), base);
                double delta = ComparisonMath.delta(after, before);
                if (!Double.isFinite(delta)) {if((first.get(attribute)==null||!first.get(attribute).invalid)&&(second.get(attribute)==null||!second.get(attribute).invalid))unavailable.add(Component.translatable(attribute.value().getDescriptionId()));continue;}
                // Match the units used by Minecraft's own knockback modifier tooltip.
                double unit = attribute.is(Attributes.KNOCKBACK_RESISTANCE) ? 10 : 1;
                rows.add(new Row(Component.translatable(attribute.value().getDescriptionId()), before * unit, after * unit, benefit(attribute, delta), false));
            }
        }
        var a = Durability.of(candidate);
        var b = Durability.of(equipped);
        if (a != null && b != null && firstDisplay.shows(DataComponents.DAMAGE) && firstDisplay.shows(DataComponents.MAX_DAMAGE)
                && secondDisplay.shows(DataComponents.DAMAGE) && secondDisplay.shows(DataComponents.MAX_DAMAGE)) {
            rows.add(new Row(Component.translatable("hudinfo.comparison.durability"), b.remaining(), a.remaining(), positive((double) a.remaining() - b.remaining()), false));
            rows.add(new Row(Component.translatable("hudinfo.comparison.percentage"), b.fraction() * 100, a.fraction() * 100, positive(a.fraction() - b.fraction()), false));
            rows.add(new Row(Component.translatable("hudinfo.comparison.maximum"), b.maximum(), a.maximum(), positive((double) a.maximum() - b.maximum()), true));
        }
        return new Result(slot, equipped.getHoverName().copy(), List.copyOf(rows), Map.copyOf(bases),List.copyOf(unavailable));
    }
}
