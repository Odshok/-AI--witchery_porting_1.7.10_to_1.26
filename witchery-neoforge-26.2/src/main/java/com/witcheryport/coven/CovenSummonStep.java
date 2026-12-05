package com.witcheryport.coven;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.entity.CovenWitch;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;

/** Calls one member of the coven of the initiating player to a place around the circle, where she stays a while. */
public final class CovenSummonStep extends RitualStep {
    private static final int[][] OFFSETS = {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}, {0, 3}, {0, -3}};
    private static final float[] FACING = {-45.0F, 45.0F, -135.0F, 135.0F, 180.0F, 0.0F};

    private final int index;
    private final BlockPos spot;

    private CovenSummonStep(int index, BlockPos spot) {
        super(false);
        this.index = index;
        this.spot = spot;
    }

    /** One step per coven member, each calling her to her own place around the circle. */
    public static List<RitualStep> stepsFor(BlockPos circle, int members) {
        List<RitualStep> steps = new ArrayList<>();
        for (int i = 0; i < Math.min(members, OFFSETS.length); i++) {
            steps.add(new CovenSummonStep(i, circle.offset(OFFSETS[i][0], 0, OFFSETS[i][1])));
        }
        return steps;
    }

    @Override
    protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
        if (ticks % 20 != 0) {
            return Result.STARTING;
        }
        ServerPlayer player = ritual.getInitiatingPlayer(level);
        if (player == null || index >= Coven.size(player)) {
            return Result.COMPLETED;
        }
        Coven.Member member = Coven.members(player).get(index);
        CovenWitch witch = null;
        AABB area = new AABB(player.getX() - 64, player.getY() - 16, player.getZ() - 64, player.getX() + 64, player.getY() + 16, player.getZ() + 64);
        for (CovenWitch candidate : level.getEntitiesOfClass(CovenWitch.class, area)) {
            if (player.getUUID().equals(candidate.getOwner()) && candidate.getName().getString().equalsIgnoreCase(member.name())) {
                witch = candidate;
                break;
            }
        }
        boolean fresh = witch == null;
        if (fresh) {
            witch = WitcheryEntities.COVEN_WITCH.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (witch == null) {
                return Result.COMPLETED;
            }
            witch.setCustomName(net.minecraft.network.chat.Component.literal(member.name()));
            witch.setSkin(member.skin());
            witch.setOwner(player.getUUID());
        }
        witch.setPos(spot.getX() + 0.5, spot.getY() + 0.01, spot.getZ() + 0.5);
        witch.setYRot(FACING[index]);
        witch.setYHeadRot(FACING[index]);
        witch.setYBodyRot(FACING[index]);
        witch.getNavigation().stop();
        witch.setTimeToLive(300);
        if (fresh) {
            level.addFreshEntity(witch);
        }
        level.sendParticles(ParticleTypes.PORTAL, witch.getX(), witch.getY() + 1.0, witch.getZ(), 30, 0.4, 1.0, 0.4, 0.1);
        level.playSound(null, spot, SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.0F, 1.0F);
        return Result.COMPLETED;
    }
}
