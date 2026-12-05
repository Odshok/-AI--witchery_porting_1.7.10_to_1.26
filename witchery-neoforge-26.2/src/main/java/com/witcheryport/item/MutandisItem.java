package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Config;
import com.witcheryport.block.WitchWood;
import com.witcheryport.block.WoodTypedBlock;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Mutandis (ItemGeneral.useMutandis): right-click a plant to turn it into another random plant, the usual way to get the
 * rowan, alder and hawthorn saplings. A filled flower pot turns into another potted plant. Mutandis Extremis also
 * mutates crops into each other (keeping their growth), swaps grass and mycelium, and turns dirt under water into clay.
 * Plants from {@link Config#MUTANDIS_ADDITIONAL_BLOCKS} join the plant list. Not ported: nether wart in the dream world.
 */
public class MutandisItem extends Item {
    private final boolean extremis;

    public MutandisItem(boolean extremis, Properties properties) {
        super(properties);
        this.extremis = extremis;
    }

    /** One entry of the legacy MutableBlock lists: a block, optionally a single witch wood of it. */
    private record Plant(Block block, @Nullable WitchWood wood) {
        boolean matches(BlockState state) {
            return state.is(block) && (wood == null || state.getValue(WoodTypedBlock.WOOD_TYPE) == wood);
        }

        BlockState place(BlockState from) {
            BlockState state = block.defaultBlockState();
            if (wood != null) {
                return state.setValue(WoodTypedBlock.WOOD_TYPE, wood);
            }
            // crops keep their growth, capped at the new crop's last stage; cactus always starts small
            IntegerProperty age = age(state);
            IntegerProperty oldAge = age(from);
            if (age != null && oldAge != null && block != Blocks.CACTUS) {
                int max = block instanceof CropBlock crop ? crop.getMaxAge() : age.getPossibleValues().getLast();
                state = state.setValue(age, Math.min(from.getValue(oldAge), Math.min(max, 7)));
            }
            return state;
        }

        private static @Nullable IntegerProperty age(BlockState state) {
            for (Property<?> property : state.getProperties()) {
                if (property instanceof IntegerProperty ints && property.getName().equals("age")) {
                    return ints;
                }
            }
            return null;
        }
    }

    private static List<Plant> pots() {
        return plants(Blocks.POTTED_POPPY, Blocks.POTTED_DANDELION, Blocks.POTTED_OAK_SAPLING, Blocks.POTTED_SPRUCE_SAPLING,
                Blocks.POTTED_BIRCH_SAPLING, Blocks.POTTED_JUNGLE_SAPLING, Blocks.POTTED_RED_MUSHROOM, Blocks.POTTED_BROWN_MUSHROOM,
                Blocks.POTTED_CACTUS, Blocks.POTTED_DEAD_BUSH, Blocks.POTTED_FERN);
    }

    private List<Plant> plantsFor() {
        List<Plant> list = plants(Blocks.OAK_SAPLING, Blocks.SPRUCE_SAPLING, Blocks.BIRCH_SAPLING, Blocks.JUNGLE_SAPLING,
                Blocks.ACACIA_SAPLING, Blocks.DARK_OAK_SAPLING);
        Block witchSapling = WitcheryBlocks.ALL.get("witchsapling").get();
        for (WitchWood wood : WitchWood.values()) {
            list.add(new Plant(witchSapling, wood));
        }
        list.addAll(plants(WitcheryBlocks.ALL.get("embermoss").get(), Blocks.SHORT_GRASS, Blocks.LILY_PAD, Blocks.BROWN_MUSHROOM,
                Blocks.RED_MUSHROOM, Blocks.POPPY, Blocks.DANDELION, WitcheryBlocks.ALL.get("spanishmoss").get()));
        for (String id : Config.MUTANDIS_ADDITIONAL_BLOCKS.get()) {
            Identifier key = Identifier.tryParse(id);
            if (key != null) {
                BuiltInRegistries.BLOCK.getOptional(key).filter(b -> b != Blocks.AIR).ifPresent(b -> list.add(new Plant(b, null)));
            }
        }
        if (extremis) {
            list.addAll(plants(Blocks.CARROTS, Blocks.POTATOES, Blocks.WHEAT, Blocks.SUGAR_CANE, WitcheryBlocks.ALL.get("belladonna").get(),
                    WitcheryBlocks.ALL.get("mandrake").get(), WitcheryBlocks.ALL.get("artichoke").get(), Blocks.PUMPKIN_STEM, Blocks.CACTUS,
                    Blocks.MELON_STEM, Blocks.NETHER_WART));
        }
        return list;
    }

    private static List<Plant> plants(Block... blocks) {
        List<Plant> list = new ArrayList<>();
        for (Block block : blocks) {
            list.add(new Plant(block, null));
        }
        return list;
    }

    private static int indexOf(List<Plant> list, BlockState state) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).matches(state)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isDirtUnderWater(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.DIRT) && level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        boolean grass = extremis && (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM));
        boolean clay = extremis && !grass && isDirtUnderWater(level, pos);
        List<Plant> list = grass || clay ? List.of() : pots().stream().anyMatch(p -> p.matches(state)) ? pots() : plantsFor();
        int index = indexOf(list, state);
        if (!grass && !clay && index < 0) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            if (grass) {
                if (server.getRandom().nextInt(2) == 0) {
                    server.setBlockAndUpdate(pos, (state.is(Blocks.GRASS_BLOCK) ? Blocks.MYCELIUM : Blocks.GRASS_BLOCK).defaultBlockState());
                }
                fizz(server, pos.above(), SoundEvents.FIRE_EXTINGUISH);
            } else if (clay) {
                if (server.getRandom().nextInt(2) == 0) {
                    toClay(server, pos);
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        toClay(server, pos.relative(side));
                    }
                } else {
                    fizz(server, pos.above(), SoundEvents.FIRE_EXTINGUISH);
                }
            } else {
                List<Plant> others = new ArrayList<>(list);
                others.remove(index);
                // like legacy MutableBlock.mutate with allowAnyPlacement: the new plant goes in whatever it stands on
                server.setBlock(pos, others.get(server.getRandom().nextInt(others.size())).place(state), Block.UPDATE_ALL);
                fizz(server, pos, SoundEvents.FIRE_EXTINGUISH);
            }
            context.getItemInHand().consume(1, context.getPlayer());
        }
        return InteractionResult.SUCCESS;
    }

    private static void toClay(ServerLevel level, BlockPos pos) {
        if (isDirtUnderWater(level, pos)) {
            level.setBlockAndUpdate(pos, Blocks.CLAY.defaultBlockState());
            fizz(level, pos.above(), SoundEvents.SLIME_SQUISH);
        }
    }

    private static void fizz(ServerLevel level, BlockPos pos, SoundEvent sound) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.5F, 2.0F);
        level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 16, 0.5, 0.5, 0.5, 0.0);
    }
}
