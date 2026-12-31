package dev.hudinfo.block;

import dev.hudinfo.config.BlockInfoOptions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

/** Player-facing facts from the selected state and the verified sign update flag. */
final class BlockDetails {
    private BlockDetails() {}

    static boolean craftingStation(BlockState state) {
        return state.is(Blocks.CRAFTING_TABLE) || state.getBlock() instanceof net.minecraft.world.level.block.AnvilBlock
            || state.is(Blocks.SMITHING_TABLE) || state.is(Blocks.STONECUTTER) || state.is(Blocks.GRINDSTONE)
            || state.is(Blocks.LOOM) || state.is(Blocks.CARTOGRAPHY_TABLE) || state.is(Blocks.ENCHANTING_TABLE);
    }

    static List<Component> describe(BlockState state, boolean waxed, BlockInfoOptions mode) {
        if (mode == BlockInfoOptions.HIDDEN) return List.of();
        if (craftingStation(state)) return List.of(row("station"));

        var rows = new ArrayList<Component>();
        boolean detailed = mode == BlockInfoOptions.DETAILED;
        if (state.getBlock() instanceof BeehiveBlock) {
            int honey = state.getValue(BeehiveBlock.HONEY_LEVEL);
            rows.add(row(honey == BeehiveBlock.MAX_HONEY_LEVELS ? "honey_ready" : "honey",
                honey, BeehiveBlock.MAX_HONEY_LEVELS));
        } else if (state.getBlock() instanceof CropBlock crop) {
            int age = crop.getAge(state);
            rows.add(row(age == crop.getMaxAge() ? "growth_ready" : "growth", age, crop.getMaxAge()));
        } else if (state.is(Blocks.NETHER_WART) || state.is(Blocks.COCOA) || state.is(Blocks.SWEET_BERRY_BUSH)) {
            var age = state.is(Blocks.COCOA) ? AGE_2 : AGE_3;
            int value = state.getValue(age);
            int max = maximum(age);
            boolean ready = state.is(Blocks.SWEET_BERRY_BUSH) ? value >= 2 : value == max;
            rows.add(row(ready ? "growth_ready" : "growth", value, max));
        } else if (state.is(Blocks.FARMLAND)) {
            rows.add(row("moisture", state.getValue(MOISTURE), maximum(MOISTURE)));
        } else if (state.is(Blocks.COMPOSTER)) {
            int level = state.getValue(LEVEL_COMPOSTER);
            rows.add(row(level == maximum(LEVEL_COMPOSTER) ? "compost_ready" : "fill",
                level, maximum(LEVEL_COMPOSTER)));
        } else if (state.hasProperty(LEVEL_CAULDRON)) {
            rows.add(row("fill", state.getValue(LEVEL_CAULDRON), maximum(LEVEL_CAULDRON)));
        } else if (state.is(Blocks.CAULDRON)) {
            rows.add(row("empty_cauldron"));
        } else if (state.is(Blocks.LAVA_CAULDRON)) {
            rows.add(row("full_cauldron"));
        } else if (state.is(Blocks.REPEATER)) {
            rows.add(row("repeater_delay", state.getValue(DELAY)));
            if (state.getValue(LOCKED)) rows.add(row("repeater_locked"));
        } else if (state.is(Blocks.COMPARATOR)) {
            rows.add(row(state.getValue(MODE_COMPARATOR) == ComparatorMode.SUBTRACT ? "subtract" : "compare"));
        } else if (state.is(Blocks.REDSTONE_WIRE)) {
            rows.add(row("signal", state.getValue(POWER), maximum(POWER)));
        } else if (state.is(Blocks.BREWING_STAND)) {
            int bottles = 0;
            for (var property : net.minecraft.world.level.block.BrewingStandBlock.HAS_BOTTLE) {
                if (state.getValue(property)) bottles++;
            }
            rows.add(row("bottles", bottles, net.minecraft.world.level.block.BrewingStandBlock.HAS_BOTTLE.length));
        } else if (state.hasProperty(CHEST_TYPE)) {
            rows.add(row(state.getValue(CHEST_TYPE) == net.minecraft.world.level.block.state.properties.ChestType.SINGLE
                ? "single_chest" : "double_chest"));
        } else if (state.is(Blocks.HOPPER)) {
            rows.add(row(state.getValue(ENABLED) ? "hopper_enabled" : "hopper_locked"));
        } else if (waxed) {
            rows.add(row("waxed"));
        }

        if (rows.isEmpty() || detailed) {
            if (state.hasProperty(OPEN)) rows.add(row(state.getValue(OPEN) ? "open" : "closed"));
            if (state.hasProperty(LIT)) rows.add(row(state.getValue(LIT) ? "lit" : "unlit"));
            if (state.hasProperty(POWERED)) rows.add(row(state.getValue(POWERED) ? "powered" : "unpowered"));
            if (state.hasProperty(TRIGGERED)) rows.add(row(state.getValue(TRIGGERED) ? "triggered" : "untriggered"));
        }
        if (detailed) {
            if (state.hasProperty(SIGNAL_FIRE) && state.getValue(SIGNAL_FIRE)) rows.add(row("signal_fire"));
            if (state.hasProperty(WATERLOGGED) && state.getValue(WATERLOGGED)) rows.add(row("waterlogged"));
            var facing = state.getOptionalValue(FACING).or(() -> state.getOptionalValue(HORIZONTAL_FACING))
                .or(() -> state.getOptionalValue(FACING_HOPPER));
            facing.ifPresent(direction -> rows.add(row("facing", row("direction." + direction.getName()))));
            state.getOptionalValue(AXIS).ifPresent(axis -> rows.add(row("axis", axis.getName())));
        }
        if (mode == BlockInfoOptions.COMPACT && rows.size() > 1) return List.of(rows.getFirst());
        return List.copyOf(rows);
    }

    private static int maximum(IntegerProperty property) {
        return property.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElseThrow();
    }

    private static Component row(String key, Object... values) {
        return Component.translatable("hudinfo.block_info." + key, values);
    }
}

