package com.witcheryport.power;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which blocks feed an altar. Each rule contributes {@code min(count, limit) * factor} to the altar's maximum
 * power, as in the legacy altar. Blocks of one rule are counted together under the rule's key.
 */
public final class NaturePower {
    /** {@code name} is what the altar screen shows for this block or group of blocks. */
    public record Rule(String key, Component name, int factor, int limit) {
        int power(int count) {
            return Math.min(count, limit) * factor;
        }
    }

    private static final Map<Block, Optional<Rule>> CACHE = new ConcurrentHashMap<>();
    private static Map<Block, Rule> specific;

    private NaturePower() {
    }

    public static int power(Rule rule, int count) {
        return rule.power(count);
    }

    /** The rule for a block state, or null when it gives no power. */
    public static Rule rule(BlockState state) {
        return CACHE.computeIfAbsent(state.getBlock(), block -> Optional.ofNullable(compute(state))).orElse(null);
    }

    private static Rule compute(BlockState state) {
        Rule rule = specific().get(state.getBlock());
        if (rule != null) {
            return rule;
        }
        if (state.getBlock() instanceof SaplingBlock) {
            return new Rule("#saplings", Component.translatable("witchery.power.group.saplings"), 4, 20);
        }
        if (state.is(BlockTags.LOGS)) {
            return new Rule("#logs", Component.translatable("witchery.power.group.logs"), 2, 50);
        }
        if (state.is(BlockTags.LEAVES)) {
            return new Rule("#leaves", Component.translatable("witchery.power.group.leaves"), 3, 100);
        }
        if (state.is(BlockTags.FLOWERS)) {
            return new Rule("#flowers", Component.translatable("witchery.power.group.flowers"), 2, 4);
        }
        if (state.is(BlockTags.CROPS)) {
            return new Rule("#crops", Component.translatable("witchery.power.group.crops"), 2, 4);
        }
        return null;
    }

    private static synchronized Map<Block, Rule> specific() {
        if (specific == null) {
            Map<Block, Rule> map = new HashMap<>();
            put(map, Blocks.GRASS_BLOCK, 2, 80);
            put(map, Blocks.DIRT, 1, 80);
            put(map, Blocks.FARMLAND, 1, 100);
            put(map, Blocks.SHORT_GRASS, 3, 50);
            put(map, Blocks.DANDELION, 4, 30);
            put(map, Blocks.POPPY, 4, 30);
            put(map, Blocks.WHEAT, 4, 20);
            put(map, Blocks.WATER, 1, 50);
            put(map, Blocks.RED_MUSHROOM, 3, 20);
            put(map, Blocks.BROWN_MUSHROOM, 3, 20);
            put(map, Blocks.CACTUS, 3, 50);
            put(map, Blocks.VINE, 3, 50);
            put(map, Blocks.PUMPKIN, 4, 20);
            put(map, Blocks.MELON, 4, 20);
            put(map, Blocks.SUGAR_CANE, 3, 20);
            put(map, Blocks.RED_MUSHROOM_BLOCK, 3, 20);
            put(map, Blocks.BROWN_MUSHROOM_BLOCK, 3, 20);
            put(map, Blocks.LILY_PAD, 3, 20);
            put(map, Blocks.MYCELIUM, 1, 80);
            put(map, Blocks.DRAGON_EGG, 250, 1);
            put(map, Blocks.NETHER_WART, 3, 20);
            put(map, Blocks.CARROTS, 4, 20);
            put(map, Blocks.POTATOES, 4, 20);
            put(map, WitcheryBlocks.ALL.get("demonheart").get(), 40, 2);
            put(map, WitcheryBlocks.ALL.get("belladonna").get(), 4, 20);
            put(map, WitcheryBlocks.ALL.get("mandrake").get(), 4, 20);
            put(map, WitcheryBlocks.ALL.get("artichoke").get(), 4, 20);
            put(map, WitcheryBlocks.ALL.get("snowbell").get(), 4, 20);
            put(map, WitcheryBlocks.ALL.get("embermoss").get(), 4, 20);
            put(map, WitcheryBlocks.ALL.get("witchleaves").get(), 4, 50);
            put(map, WitcheryBlocks.ALL.get("witchlog").get(), 3, 100);
            put(map, WitcheryBlocks.ALL.get("spanishmoss").get(), 3, 20);
            put(map, WitcheryBlocks.ALL.get("glintweed").get(), 2, 20);
            put(map, WitcheryBlocks.ALL.get("crittersnare").get(), 2, 10);
            put(map, WitcheryBlocks.ALL.get("bloodrose").get(), 2, 10);
            put(map, WitcheryBlocks.ALL.get("grassper").get(), 2, 10);
            put(map, WitcheryBlocks.ALL.get("somniancotton").get(), 3, 20);
            put(map, WitcheryBlocks.ALL.get("infinityegg").get(), 1000, 1);
            specific = map;
        }
        return specific;
    }

    private static void put(Map<Block, Rule> map, Block block, int factor, int limit) {
        map.put(block, new Rule(block.getDescriptionId(), block.getName(), factor, limit));
    }
}
