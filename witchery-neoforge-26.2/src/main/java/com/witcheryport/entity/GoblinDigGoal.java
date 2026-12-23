package com.witcheryport.entity;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Searches along the legacy random horizontal ray, occasionally looking straight down. */
final class GoblinDigGoal extends Goal {
    private final Goblin goblin;
    private @Nullable BlockPos target;
    private @Nullable BlockState expected;
    private @Nullable Path path;
    private ItemStack tool = ItemStack.EMPTY;
    private int failedChecks;
    private int delay = 60;
    private int remaining;
    private boolean completed;
    private long nextSearch;

    GoblinDigGoal(Goblin goblin) {
        this.goblin=goblin;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!GoblinMining.hasPickaxe(goblin)) {
            resetDelay();
            return false;
        }
        if (!ItemStack.matches(tool,goblin.getMainHandItem())) {
            resetDelay();
            tool=goblin.getMainHandItem().copy();
        }
        if (goblin.level().getGameTime()<nextSearch) return false;
        nextSearch=goblin.level().getGameTime()+2;
        return chooseTarget();
    }

    private boolean chooseTarget() {
        target=null;
        expected=null;
        path=null;
        boolean down=failedChecks>=15;
        if (down) failedChecks=0;
        float yaw=goblin.getRandom().nextInt(360);
        Vec3 start=goblin.getEyePosition();
        Vec3 end=start.add(Vec3.directionFromRotation(down ? 90 : 0,yaw).scale(down ? 1 : 4));
        var hit=GoblinMining.clip(goblin,end);
        if (hit!=null) {
            BlockPos pos=hit.getBlockPos();
            BlockState state=goblin.level().getBlockState(pos);
            var holder=goblin.getLeashHolder();
            if (holder!=null && holder.distanceToSqr(Vec3.atCenterOf(pos))<Math.pow(goblin.leashSnapDistance()-1,2)
                    && GoblinMining.mineable(goblin,pos,state)) {
                if (!GoblinMining.inReach(goblin,pos)) {
                    path=goblin.getNavigation().createPath(pos,1);
                    if (path==null || !path.canReach()) { failedChecks++; return false; }
                }
                failedChecks=0;
                target=pos;
                expected=state;
                remaining=delay;
                return true;
            }
        }
        failedChecks++;
        return false;
    }

    @Override
    public void start() {
        goblin.setWorking(true);
        completed=false;
        if (path!=null) goblin.getNavigation().moveTo(path,0.6);
        else goblin.getNavigation().stop();
    }

    @Override
    public boolean canContinueToUse() {
        return target!=null && expected!=null && GoblinMining.hasPickaxe(goblin)
                && ItemStack.matches(tool,goblin.getMainHandItem()) && GoblinMining.mineable(goblin,target,expected)
                && goblin.level().getBlockState(target)==expected;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        if (!canContinueToUse()) { target=null; return; }
        goblin.getLookControl().setLookAt(target.getX()+.5,target.getY()+.5,target.getZ()+.5);
        if (!GoblinMining.inReach(goblin,target)) {
            if (goblin.getNavigation().isDone()) target=null;
            return;
        }
        goblin.getNavigation().stop();
        if (!GoblinMining.visible(goblin,target)) { target=null; return; }
        if (remaining%6==0) goblin.swing(InteractionHand.MAIN_HAND);
        if (--remaining>0) return;
        completed=GoblinMining.harvest(goblin,target,expected,goblin.getRandom());
        if (completed) {
            delay=GoblinMining.isKoboldite(tool)?4:60;
            if (chooseTarget()) {
                completed=false;
                if (path!=null) goblin.getNavigation().moveTo(path,0.6);
                return;
            }
        }
        target=null;
    }

    private void resetDelay() {
        delay=60;
        failedChecks=0;
        tool=ItemStack.EMPTY;
    }

    @Override
    public void stop() {
        goblin.getNavigation().stop();
        goblin.setWorking(false);
        target=null;
        expected=null;
        path=null;
        if (!completed) resetDelay();
        completed=false;
    }
}
