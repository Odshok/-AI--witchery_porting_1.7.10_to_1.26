package com.witcheryport.ritual.rite;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.familiar.Familiar;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.AABB;

/**
 * Binds the tamed cat, toad or owl of each player at the circle (the player and the animal both within the radius) as
 * that player's familiar. One familiar per player; the earlier one is let go. Fails when nobody was bound.
 */
public class BindFamiliarRite implements Rite {
    private final int radius;

    public BindFamiliarRite(int radius) {
        this.radius = radius;
    }

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(false) {
            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                if (ticks % 20 != 0) {
                    return Result.STARTING;
                }
                AABB area = new AABB(pos.getX() - radius, pos.getY() - 1, pos.getZ() - radius, pos.getX() + radius + 1, pos.getY() + 2, pos.getZ() + radius + 1);
                List<ServerPlayer> bound = new ArrayList<>();
                for (TamableAnimal animal : level.getEntitiesOfClass(TamableAnimal.class, area)) {
                    if (!Familiar.canBecomeFamiliar(animal) || animal.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) > radius * radius) {
                        continue;
                    }
                    if (animal.getOwner() instanceof ServerPlayer owner && owner.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= radius * radius
                            && !bound.contains(owner) && Familiar.bind(owner, animal)) {
                        bound.add(owner);
                    }
                }
                if (bound.isEmpty()) {
                    ritual.sendMessage(level, "witchery.rite.nofamiliar");
                    return Result.ABORTED_REFUND;
                }
                level.sendParticles(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 20, 3.0, 1.0, 3.0, 0.02);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                return Result.COMPLETED;
            }
        });
    }
}
