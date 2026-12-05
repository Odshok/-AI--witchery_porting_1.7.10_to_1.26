package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.CircleConfig;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Rites that work on the chalk circle itself. */
public final class GlyphRites {
    private GlyphRites() {
    }

    /** Folds the drawn circle into a circle talisman that remembers its rings and can draw it again. */
    public static class BindCircleToTalisman implements Rite {
        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    int config = CircleConfig.read(level, pos);
                    ItemStack stack = new ItemStack(WitcheryItems.ALL.get("circletalisman").get());
                    stack.set(WitcheryComponents.CIRCLE_CONFIG.get(), config);
                    level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5, stack));
                    level.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.5, 0.5, 0.5, 0.1);
                    if (config > 0) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                    return Result.COMPLETED;
                }
            });
        }
    }

    /**
     * Changes the glyphs of one ring to the kind of the chalk lying near the circle: the more chalk of that kind, the larger the
     * ring (one piece the small ring, two the middle, three or more the large). Red chalk wins over blue, blue over white; one
     * piece of chalk is used up.
     */
    public static class GlyphicTransformation implements Rite {
        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    String[] chalks = { "chalkritual", "chalkotherwhere", "chalkinfernal" };
                    int[] counts = new int[3];
                    ItemEntity[] first = new ItemEntity[3];
                    for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(8.0, 2.0, 8.0))) {
                        for (int i = 0; i < 3; i++) {
                            if (item.getItem().is(WitcheryItems.ALL.get(chalks[i]).get())) {
                                counts[i] += item.getItem().getCount();
                                if (first[i] == null) {
                                    first[i] = item;
                                }
                            }
                        }
                    }
                    int kind = counts[2] > 0 ? 3 : counts[1] > 0 ? 2 : counts[0] > 0 ? 1 : 0;
                    if (kind == 0) {
                        return Result.ABORTED_REFUND;
                    }
                    int ring = Math.min(counts[kind - 1], 3);
                    ItemEntity used = first[kind - 1];
                    used.getItem().shrink(1);
                    if (used.getItem().isEmpty()) {
                        used.discard();
                    }
                    CircleConfig.convertRing(level, pos, ring, kind);
                    level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
                    return Result.COMPLETED;
                }
            });
        }
    }
}
