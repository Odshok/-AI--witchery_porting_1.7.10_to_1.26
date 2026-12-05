package com.witcheryport.ritual.rite;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Spreads fertility: every surface block in the expanding ring gets bone meal, and players inside the ring are cured
 * of poison, blindness and nausea. TODO: curing zombie villagers and the extra regeneration for a curse-mastery familiar.
 */
public class FertilityRite extends ExpandingEffectRite {

    public FertilityRite(int radius, int height) {
        super(radius, height, false);
    }

    @Override
    protected void doBlockAction(ServerLevel level, BlockPos pos, int currentRadius, @Nullable ServerPlayer player) {
        BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, pos);
    }

    @Override
    protected boolean doRadiusAction(ServerLevel level, BlockPos centre, int radius, @Nullable ServerPlayer player) {
        double radiusSq = (double) radius * radius;
        double minSq = Math.max(0, (radius - 1) * (radius - 1));
        Vec3 middle = Vec3.atCenterOf(centre);
        for (ServerPlayer victim : level.players()) {
            double distanceSq = victim.distanceToSqr(middle);
            if (distanceSq > minSq && distanceSq <= radiusSq) {
                victim.removeEffect(MobEffects.NAUSEA);
                victim.removeEffect(MobEffects.BLINDNESS);
                victim.removeEffect(MobEffects.POISON);
            }
        }
        return true;
    }
}
