package com.witcheryport.entity;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** An unbound goblin waits near a covered bed during the night or rain. */
final class GoblinShelterGoal extends Goal {
    private final Goblin goblin;
    private @Nullable BlockPos target;
    private @Nullable Path path;
    private long nextSearch;

    GoblinShelterGoal(Goblin goblin) {
        this.goblin=goblin;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    private boolean eligible() {
        return !goblin.isLeashed() && !goblin.isTrading() && !goblin.isWorking() && goblin.getTarget()==null
                && (goblin.level().isDarkOutside() || goblin.level().isRaining());
    }

    @Override public boolean canUse() {
        if(!eligible() || goblin.level().getGameTime()<nextSearch) return false;
        nextSearch=goblin.level().getGameTime()+20;
        var village=goblin.village();
        if(village==null) return false;
        target=null; path=null;
        for(BlockPos home:village.homes().stream().sorted(Comparator.comparingDouble(pos -> goblin.distanceToSqr(Vec3.atCenterOf(pos)))).toList()) {
            if(!covered(home)) continue;
            if(goblin.distanceToSqr(Vec3.atCenterOf(home))<=2.25 && !goblin.level().canSeeSky(goblin.blockPosition())) {
                target=home; return true;
            }
            Path route=goblin.getNavigation().createPath(home,0);
            if(route!=null && route.canReach()) { target=home; path=route; return true; }
        }
        return false;
    }
    private boolean covered(BlockPos home) {
        return goblin.level().hasChunkAt(home) && goblin.level().getBlockState(home).getBlock() instanceof BedBlock
                && !goblin.level().canSeeSky(home.above());
    }
    @Override public void start() {
        if(path!=null) goblin.getNavigation().moveTo(path,.6);
        else goblin.getNavigation().stop();
    }
    @Override public boolean canContinueToUse() {
        return target!=null && covered(target) && eligible() && goblin.village()!=null
                && (!goblin.getNavigation().isDone() || (!goblin.level().canSeeSky(goblin.blockPosition()) && goblin.distanceToSqr(Vec3.atCenterOf(target))<=4));
    }
    @Override public void stop() {
        goblin.getNavigation().stop();
        target=null; path=null;
    }
}
