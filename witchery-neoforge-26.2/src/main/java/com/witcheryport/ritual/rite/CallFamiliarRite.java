package com.witcheryport.ritual.rite;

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
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Calls the familiar of each player standing at the circle: one that is out in the world is brought to its master,
 * one that was sent away (or lost when it died) is conjured at the middle of the circle. Fails when nobody was helped.
 */
public class CallFamiliarRite implements Rite {
    private final int radius;

    public CallFamiliarRite(int radius) {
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
                boolean done = false;
                for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area)) {
                    TamableAnimal familiar = Familiar.entityOf(player);
                    if (familiar != null) {
                        Vec3 target = player.position();
                        if (familiar.level() == player.level()) {
                            familiar.setPos(target.x, target.y, target.z);
                            familiar.getNavigation().stop();
                        } else {
                            familiar.teleport(new TeleportTransition(player.level(), target, Vec3.ZERO, familiar.getYRot(), familiar.getXRot(), TeleportTransition.DO_NOTHING));
                        }
                        done = true;
                    } else if (Familiar.summon(player, new Vec3(pos.getX() + 0.5, pos.getY() + 0.001, pos.getZ() + 0.5)) != null) {
                        done = true;
                    }
                }
                if (!done) {
                    ritual.sendMessage(level, "witchery.rite.nofamiliar");
                    return Result.ABORTED_REFUND;
                }
                level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 20, 1.0, 2.0, 1.0, 0.1);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                return Result.COMPLETED;
            }
        });
    }
}
