package dev.hudinfo.equipment;

import dev.hudinfo.config.ConfigStore;
import dev.hudinfo.config.EquipmentOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.module.TooltipModule;
import dev.hudinfo.theme.ThemeStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class EquipmentInfo implements TooltipModule {
    public static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final ConfigStore configs;
    private final EnumMap<EquipmentSlot, EquipmentSnapshot> snapshots = new EnumMap<>(EquipmentSlot.class);
    private final EnumMap<EquipmentSlot, EquipmentSnapshot> samples = new EnumMap<>(EquipmentSlot.class);
    private final EnumMap<EquipmentSlot, EquipmentSnapshot> unboundSamples = new EnumMap<>(EquipmentSlot.class);
    private BlockState target;
    private double baseDamage = Double.NaN;
    private double baseSpeed = Double.NaN;
    private boolean dirty = true;
    private long revision;
    private final ItemComparison comparison = new ItemComparison();
    private final EquipmentAlerts alerts = new EquipmentAlerts();

    public EquipmentInfo(ConfigStore configs) { this.configs = configs; }
    @Override public String id() { return "equipment_info"; }
    public long revision() { return revision; }
    public int threshold() { return EquipmentOptions.read(configs.current().module(id()).settings).lowDurabilityThreshold(); }
    public EquipmentSnapshot snapshot(EquipmentSlot slot) { return snapshots.get(slot); }
    public ItemComparison comparison() { return comparison; }
    public EquipmentAlerts alerts() { return alerts; }

    @Override public void tick(Minecraft client, HudConfig.Module settings) {
        if (client == null || client.player == null || client.level == null) { clear(); return; }
        BlockState nextTarget = target(client);
        double damage = client.player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        double speed = client.player.getAttributeBaseValue(Attributes.ATTACK_SPEED);
        boolean contextChanged = dirty || nextTarget != target || damage != baseDamage || speed != baseSpeed;
        if (dirty) revision++;
        target = nextTarget;
        baseDamage = damage;
        baseSpeed = speed;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack live = client.player.getItemBySlot(slot);
            EquipmentSnapshot old = snapshots.get(slot);
            if (live.isEmpty()) {
                if (snapshots.remove(slot) != null) revision++;
            } else if (contextChanged || old == null || !ItemStack.matches(old.icon(), live)) {
                snapshots.put(slot, inspect(live, slot, client, nextTarget));
                revision++;
            }
        }
        dirty = false;
        comparison.tick(client, EquipmentOptions.read(dev.hudinfo.tooltip.TooltipPresentation.effective().module(id()).settings).enableItemComparison());
        alerts.tick(client, configs.current(), this);
    }
    public static BlockState target(Minecraft client) {
        if (client == null || client.level == null || !(client.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) return null;
        return client.level.getBlockState(hit.getBlockPos());
    }
    public static EquipmentSnapshot inspect(ItemStack original, EquipmentSlot slot, Minecraft client, BlockState block) {
        ItemStack copy = original.copy();
        Durability durability = Durability.of(copy);
        List<Component> attributes = new ArrayList<>();
        List<Component> armorStats = new ArrayList<>();
        List<Component> armorOther = new ArrayList<>();
        var tooltip = copy.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        var component = copy.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (!tooltip.hideTooltip() && tooltip.shows(DataComponents.ATTRIBUTE_MODIFIERS)) {
            // Unlike reading only ATTRIBUTE_MODIFIERS, this includes standard enchantment attribute effects.
            // Slot filtering is important: a sword in the off hand does not grant main-hand attributes.
            copy.forEachModifier(slot, (attribute, modifier) -> {
                var display = ItemAttributeModifiers.Display.attributeModifiers();
                for (var entry : component.modifiers()) if (entry.slot().test(slot) && entry.matches(attribute, modifier.id())) {
                    display = entry.display();
                    break;
                }
                // Minecraft owns base attack values, multiplier units, knockback units and custom display rules.
                boolean standard = display.type() == ItemAttributeModifiers.Display.Type.DEFAULT;
                String shortKey = attribute.is(Attributes.ARMOR) ? "armor" : attribute.is(Attributes.ARMOR_TOUGHNESS) ? "toughness"
                    : attribute.is(Attributes.KNOCKBACK_RESISTANCE) ? "knockback" : null;
                display.apply(line -> {
                    String full = line.getString().strip();
                    attributes.add(Component.literal(full));
                    if (standard && shortKey != null) armorStats.add(Component.literal(full.replace(
                        Component.translatable(attribute.value().getDescriptionId()).getString(),
                        Component.translatable("hudinfo.equipment.short." + shortKey).getString())));
                    else armorOther.add(Component.literal(full));
                },
                    client == null ? null : client.player, attribute, modifier);
            });
        }
        if (!armorStats.isEmpty()) {
            var summary = Component.empty();
            for (Component stat : armorStats) {
                if (!summary.getSiblings().isEmpty()) summary.append(Component.translatable("hudinfo.equipment.separator"));
                summary.append(stat);
            }
            armorOther.addFirst(summary);
        }
        return new EquipmentSnapshot(copy, copy.getHoverName().copy(), durability, List.copyOf(attributes), List.copyOf(armorOther), mining(copy, block), EnchantmentInfo.read(copy));
    }
    private static Component mining(ItemStack stack, BlockState block) {
        if (block == null || !stack.has(DataComponents.TOOL)) return null;
        float speed = stack.getDestroySpeed(block);
        if (!Float.isFinite(speed) || speed < 0) return null;
        // This is the tool's block-dependent multiplier, NOT player break speed or time-to-break.
        return Component.translatable("hudinfo.equipment.mining", String.format(Locale.ROOT, "%.2f", speed), block.getBlock().getName());
    }
    public EquipmentSnapshot sample(EquipmentSlot slot) {
        // 26.3 binds item component prototypes only after world data is loaded.
        // Never create an ItemStack from an unbound item holder in the title-screen editor.
        if (Minecraft.getInstance().level == null) return unboundSamples.computeIfAbsent(slot, key ->
            new EquipmentSnapshot(ItemStack.EMPTY, Component.translatable("hudinfo.equipment.preview"),
                new Durability(54, 100), List.of(), List.of(), null, List.of()));
        return samples.computeIfAbsent(slot, key -> {
            Item item = switch (key) {
                case MAINHAND -> Items.DIAMOND_PICKAXE;
                case OFFHAND -> Items.SHIELD;
                case HEAD -> Items.DIAMOND_HELMET;
                case CHEST -> Items.DIAMOND_CHESTPLATE;
                case LEGS -> Items.DIAMOND_LEGGINGS;
                case FEET -> Items.DIAMOND_BOOTS;
                default -> Items.AIR;
            };
            ItemStack stack = new ItemStack(item);
            stack.setDamageValue((int) (stack.getMaxDamage() * .46));
            return inspect(stack, slot, Minecraft.getInstance(), null);
        });
    }
    private void clear() {
        if (!snapshots.isEmpty()) { snapshots.clear(); revision++; }
        target = null;
        dirty = true;
        comparison.clear();
        alerts.clear();
    }
    @Override public void onWorldLeave() { clear(); alerts.hide(Minecraft.getInstance()); samples.clear(); revision++; }
    @Override public void onDisable(Minecraft client) { clear(); if (client != null) alerts.hide(client); }
    @Override public void onEnable(Minecraft client) { dirty = true; }
    @Override public void onResourcesReloaded() { dirty = true; samples.clear(); unboundSamples.clear(); comparison.clear(); revision++; }

    @Override public void appendTooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flags,
            ThemeStyle style, List<Component> existing, List<Component> additions) {
        EquipmentOptions options = EquipmentOptions.read(dev.hudinfo.tooltip.TooltipPresentation.effective().module(id()).settings);
        var tooltip = dev.hudinfo.tooltip.TooltipPresentation.options();
        var display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        if (stack.isEmpty() || display.hideTooltip()) return;
        Durability durability = Durability.of(stack);
        if (options.showTooltips() && tooltip.flag("showDurability") && !tooltip.text("detail").equals("COMPACT") && durability != null && display.shows(DataComponents.DAMAGE) && display.shows(DataComponents.MAX_DAMAGE)
                && !hasKey(existing, "hudinfo.equipment.durability") && !hasKey(existing, "hudinfo.equipment.remaining")) {
            // Advanced vanilla tooltips already contain the absolute numbers; add only the missing percentage.
            Component line = hasKey(existing, "item.durability")
                ? Component.translatable("hudinfo.equipment.remaining", durability.displayPercent())
                : Component.translatable("hudinfo.equipment.durability", durability.remaining(), durability.maximum(), durability.displayPercent());
            if (!hasText(existing, line.getString())) additions.add(line.copy().withColor(Integer.parseInt(durability.color(options.lowDurabilityThreshold(), options.criticalDurabilityThreshold()), 16)));
        }
        // Attribute lines already supplied by vanilla are intentionally retained once, including slot headings.
        if (options.showTooltips() && options.showAttributes() && display.shows(DataComponents.TOOL) && !hasKey(existing, "hudinfo.equipment.mining")) {
            Component line = mining(stack, target(Minecraft.getInstance()));
            if (line != null && !hasText(existing, line.getString())) additions.add(line.copy().withColor(Integer.parseInt(style.text, 16)));
        }
        // Vanilla already owns enchantment tooltip lines. HUD enchantment options never duplicate them here.
        Minecraft client = Minecraft.getInstance();
        if (options.enableItemComparison() && client.player != null && client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && !hasKey(existing, "hudinfo.comparison.header")) {
            var result = comparison.request(stack);
            if (result != null) {
                int budget = Math.max(0, (client.getWindow().getGuiScaledHeight() - 32) / (dev.hudinfo.theme.NativeTypography.lineHeight(client.font) + 1) - existing.size() - additions.size());
                additions.addAll(dev.hudinfo.tooltip.TooltipPresentation.comparison(result,tooltip));
            }
        }
    }
    public static boolean hasKey(List<Component> lines, String key) { for(var line:lines)if(containsKey(line,key))return true;return false; }
    private static boolean hasText(List<Component> lines, String text) { for(var line:lines)if(line.getString().equals(text))return true;return false; }
    private static boolean containsKey(Component line, String key) {
        if (line.getContents() instanceof TranslatableContents translatable) {
            if (translatable.getKey().equals(key)) return true;
            for (Object arg : translatable.getArgs()) if (arg instanceof Component child && containsKey(child, key)) return true;
        }
        for(var child:line.getSiblings())if(containsKey(child,key))return true;
        return false;
    }
}
