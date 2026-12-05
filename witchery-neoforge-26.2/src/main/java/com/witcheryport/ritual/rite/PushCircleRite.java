package com.witcheryport.ritual.rite;

import com.witcheryport.ritual.ActiveRitual;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pushes creatures out of the circle (repulsive) or pulls them in once they get close to its edge (attractive). */
public class PushCircleRite extends ProtectionCircleRite {
    private final boolean attract;

    public PushCircleRite(int radius, float upkeepPowerCost, boolean attract) {
        super(radius, upkeepPowerCost, 0);
        this.attract = attract;
    }

    @Override
    protected void update(ServerLevel level, BlockPos centre, long age, ActiveRitual ritual) {
        double cx = centre.getX() + 0.5;
        double cz = centre.getZ() + 0.5;
        AABB area = new AABB(cx - radius, centre.getY() - 2, cz - radius, cx + radius, centre.getY() + 4, cz + radius);
        for (PathfinderMob mob : level.getEntitiesOfClass(PathfinderMob.class, area)) {
            double dx = mob.getX() - cx;
            double dz = mob.getZ() - cz;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance >= radius || distance < 0.01) {
                continue;
            }
            Vec3 motion = mob.getDeltaMovement();
            if (attract) {
                if (distance >= radius - 1.0) {
                    mob.setDeltaMovement(-dx / distance * 0.3, Math.max(motion.y, 0.1), -dz / distance * 0.3);
                    mob.hurtMarked = true;
                }
            } else {
                mob.setDeltaMovement(motion.x + dx / distance * 0.22, Math.max(motion.y, 0.12), motion.z + dz / distance * 0.22);
                mob.hurtMarked = true;
            }
        }
    }
}
