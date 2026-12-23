package com.witcheryport.entity;

import com.witcheryport.block.entity.WorshipStatueBlockEntity;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** An invitation from a bound statue takes precedence over work, trading and wandering. */
final class GoblinWorshipGoal extends Goal {
    private final Goblin goblin;
    private @Nullable BlockPos statue;
    private int duration;
    private int elapsed;

    GoblinWorshipGoal(Goblin goblin) {
        this.goblin = goblin;
        setFlags(EnumSet.allOf(Flag.class));
    }

    void invite(BlockPos pos) {
        if (!goblin.isWorshipping() && goblin.getRandom().nextInt(3) != 0) statue = pos.immutable();
    }

    private boolean validStatue() {
        return statue != null && goblin.level().hasChunkAt(statue)
                && goblin.level().getBlockEntity(statue) instanceof WorshipStatueBlockEntity tile && tile.owner() != null;
    }

    @Override public boolean canUse() {
        return goblin.isAlive() && !goblin.isNoAi() && validStatue();
    }

    @Override public void start() {
        elapsed = 0;
        duration = 600 + goblin.getRandom().nextInt(10);
        goblin.setWorshipping(true);
        goblin.setTradingPlayer(null);
        goblin.getNavigation().moveTo(statue.getX(), statue.getY(), statue.getZ(), 0.4);
    }

    @Override public boolean canContinueToUse() {
        return canUse() && (elapsed < duration || goblin.getRandom().nextInt(3) == 0);
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void tick() {
        elapsed++;
        Vec3 center = Vec3.atCenterOf(statue);
        goblin.getLookControl().setLookAt(center.x, center.y, center.z);
    }

    @Override public void stop() {
        goblin.setWorshipping(false);
        goblin.getNavigation().stop();
        statue = null;
    }
}
