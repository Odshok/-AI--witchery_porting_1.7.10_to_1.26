package com.witcheryport.entity;

import java.util.UUID;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Shared behaviour of the illusion creatures that haunt the insane: they follow their victim, never hurt anyone, cannot
 * be hurt, and fade away within a few seconds. Each illusion is a vanilla creeper, spider or zombie underneath so it
 * looks right with the vanilla renderers.
 */
public final class Illusions {
    private Illusions() {
    }

    /** Implemented by the three illusion entities. */
    public interface Illusion {
        @Nullable UUID victim();

        void setVictim(@Nullable UUID victim);
    }

    /** Goals shared by all illusions: wander, watch and chase the victim only. */
    public static <T extends PathfinderMob & Illusion> void addGoals(T mob) {
        mob.goalSelector.addGoal(1, new FloatGoal(mob));
        mob.goalSelector.addGoal(2, new MeleeAttackGoal(mob, 1.0, false));
        mob.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(mob, 0.8));
        mob.goalSelector.addGoal(4, new LookAtPlayerGoal(mob, Player.class, 8.0F));
        mob.goalSelector.addGoal(5, new RandomLookAroundGoal(mob));
        Predicate<LivingEntity> isVictim = target -> target.getUUID().equals(mob.victim());
        mob.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(mob, Player.class, 0, true, false, (target, level) -> isVictim.test(target)));
    }

    /** Each tick: fade out, one health point at a time. */
    public static void tick(Mob mob) {
        if (!mob.level().isClientSide() && mob.getRandom().nextInt(15) == 0) {
            float health = mob.getHealth() - 1.0F;
            if (health <= 0.5F) {
                mob.discard();
            } else {
                mob.setHealth(health);
            }
        }
    }

    public static void save(ValueOutput output, Illusion illusion) {
        if (illusion.victim() != null) {
            output.putString("Victim", illusion.victim().toString());
        }
    }

    public static void load(ValueInput input, Illusion illusion) {
        String stored = input.getStringOr("Victim", "");
        illusion.setVictim(stored.isEmpty() ? null : UUID.fromString(stored));
    }
    /** Spawns a random illusion between {@code min} and {@code max} blocks away from the player, haunting that player. */
    public static void haunt(ServerPlayer victim, int min, int max) {
        ServerLevel level = victim.level();
        EntityType<? extends Mob> type = switch (level.getRandom().nextInt(3)) {
            case 1 -> WitcheryEntities.ILLUSION_SPIDER.get();
            case 2 -> WitcheryEntities.ILLUSION_ZOMBIE.get();
            default -> WitcheryEntities.ILLUSION_CREEPER.get();
        };
        Mob mob = spawnNear(victim, type, min, max);
        if (mob instanceof Illusion illusion) {
            illusion.setVictim(victim.getUUID());
        }
    }

    /** Spawns a creature on the ground {@code min} to {@code max} blocks from the player; null if no spot was found. */
    public static @Nullable Mob spawnNear(ServerPlayer player, EntityType<? extends Mob> type, int min, int max) {
        ServerLevel level = player.level();
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0;
            double distance = min + level.getRandom().nextDouble() * (max - min);
            double x = player.getX() + Math.cos(angle) * distance;
            double z = player.getZ() + Math.sin(angle) * distance;
            net.minecraft.core.BlockPos ground = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    net.minecraft.core.BlockPos.containing(x, player.getY(), z));
            if (Math.abs(ground.getY() - player.getY()) > 6) {
                continue;
            }
            Mob mob = type.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (mob == null) {
                return null;
            }
            mob.setPos(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5);
            level.addFreshEntity(mob);
            return mob;
        }
        return null;
    }
}
