package com.witcheryport.entity;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import org.jspecify.annotations.Nullable;

/** Reciprocal pairing reserves exactly two available adults and creates at most one child. */
final class GoblinMateGoal extends Goal {
    private final Goblin goblin;
    private @Nullable Goblin partner;
    private boolean leader;
    private boolean active;
    private int remaining;

    GoblinMateGoal(Goblin goblin) {
        this.goblin=goblin;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    private static boolean willing(Goblin candidate) {
        return candidate.isAlive() && candidate.getAge()==0 && !candidate.isLeashed() && !candidate.isTrading()
                && !candidate.isWorking() && candidate.getTarget()==null && !candidate.isNoAi();
    }

    private boolean compatible(Goblin candidate,GoblinVillage village) {
        var other=candidate.village();
        return candidate!=goblin && willing(candidate) && other!=null && other.center().equals(village.center());
    }

    @Override public boolean canUse() {
        if(!willing(goblin) || !(goblin.level() instanceof ServerLevel level)) return false;
        if(goblin.getRandom().nextInt(500)!=0) return false;
        var village=goblin.village();
        if(village==null || !village.hasRoom(level)) return false;
        if(partner!=null) return compatible(partner,village) && partner.mateGoal().partner==goblin;
        var nearby=level.getEntitiesOfClass(Goblin.class,goblin.getBoundingBox().inflate(8,3,8),
                candidate -> candidate.mateGoal().partner==null && compatible(candidate,village));
        partner=nearby.stream().min(Comparator.comparingDouble(goblin::distanceToSqr)).orElse(null);
        if(partner==null) return false;
        partner.mateGoal().partner=goblin;
        partner.mateGoal().leader=false;
        leader=true;
        return true;
    }

    @Override public void start() { active=true; remaining=300; }
    @Override public boolean canContinueToUse() {
        if(partner==null || !willing(goblin) || !(goblin.level() instanceof ServerLevel level)) return false;
        var village=goblin.village();
        return village!=null && compatible(partner,village) && partner.mateGoal().partner==goblin && village.hasRoom(level)
                && (!leader || remaining>0);
    }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void tick() {
        Goblin mate=partner;
        if(mate==null) return;
        goblin.getLookControl().setLookAt(mate,10,30);
        if(goblin.distanceToSqr(mate)>2.25) goblin.getNavigation().moveTo(mate,.25);
        else goblin.getNavigation().stop();
        if(goblin.getRandom().nextInt(35)==0) goblin.level().broadcastEntityEvent(goblin,(byte)12);
        if(!leader || --remaining>0) return;
        if(mate.mateGoal().active && goblin.distanceToSqr(mate)<=2.25 && goblin.level() instanceof ServerLevel level) {
            GoblinVillage village=goblin.village();
            if(village!=null && village.hasRoom(level) && willing(goblin) && compatible(mate,village)) {
                Goblin child=(Goblin)goblin.getBreedOffspring(level,mate);
                if(child!=null) {
                    child.setAge(-24000);
                    child.snapTo(goblin.position());
                    child.setPersistenceRequired();
                    if(level.addFreshEntity(child)) {
                        goblin.setAge(6000); mate.setAge(6000);
                        level.broadcastEntityEvent(child,(byte)12);
                    }
                }
            }
        }
        releasePair();
    }

    private void releasePair() {
        Goblin mate=partner;
        partner=null;
        if(mate!=null && mate.mateGoal().partner==goblin) mate.mateGoal().partner=null;
    }
    @Override public void stop() {
        releasePair();
        active=false;
        leader=false;
        goblin.getNavigation().stop();
    }
}
