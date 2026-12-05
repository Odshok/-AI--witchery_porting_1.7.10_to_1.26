package com.witcheryport.ritual.rite;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The curse of blindness: everything alive in the expanding ring goes blind for two minutes. A player in the ring with anti-voodoo poppets (six protections) stops the whole rite. */
public class BlindnessRite extends ExpandingEffectRite {
    public BlindnessRite(int radius, int height) {
        super(radius, height, true);
    }

    @Override
    protected void doBlockAction(ServerLevel level, BlockPos pos, int currentRadius, @Nullable ServerPlayer player) {
    }

    @Override
    protected boolean doRadiusAction(ServerLevel level, BlockPos centre, int radius, @Nullable ServerPlayer player) {
        double radiusSq = (double) radius * radius;
        double minSq = Math.max(0, (radius - 1) * (radius - 1));
        Vec3 middle = Vec3.atCenterOf(centre);
        for (ServerPlayer victim : level.players()) {
            double distanceSq = victim.distanceToSqr(middle);
            if (distanceSq > minSq && distanceSq <= radiusSq
                    && com.witcheryport.poppet.Poppets.voodooProtection(player, null, victim, BlightRite.VOODOO_STRENGTH)) {
                return false;
            }
            blind(victim, middle, minSq, radiusSq);
        }
        AABB area = new AABB(middle.x - radius, middle.y - 32, middle.z - radius, middle.x + radius, middle.y + 32, middle.z + radius);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area)) {
            blind(mob, middle, minSq, radiusSq);
        }
        return true;
    }

    private static void blind(LivingEntity victim, Vec3 middle, double minSq, double radiusSq) {
        double distanceSq = victim.distanceToSqr(middle);
        if (distanceSq > minSq && distanceSq <= radiusSq && !victim.hasEffect(MobEffects.BLINDNESS)) {
            victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 2 * 1200, 0));
        }
    }
}
