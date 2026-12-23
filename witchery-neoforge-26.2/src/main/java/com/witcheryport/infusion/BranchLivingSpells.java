package com.witcheryport.infusion;

import java.util.Optional;
import java.util.function.Consumer;

import com.witcheryport.dimension.Torment;
import com.witcheryport.entity.BabaYaga;
import com.witcheryport.entity.DarkMark;
import com.witcheryport.entity.Death;
import com.witcheryport.entity.Demon;
import com.witcheryport.entity.Ent;
import com.witcheryport.entity.GoblinBoss;
import com.witcheryport.entity.HellBoss;
import com.witcheryport.entity.HornedHuntsman;
import com.witcheryport.entity.Imp;
import com.witcheryport.entity.LordOfTorment;
import com.witcheryport.registry.WitcheryDamage;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class BranchLivingSpells {
    private BranchLivingSpells() {
    }

    static boolean accio(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        if (hit.getType() == HitResult.Type.MISS) {
            return false;
        }
        Vec3 at = hit.getLocation();
        double radius = strength == 1 ? 0.8 : strength == 2 ? 3 : 9;
        for (ItemEntity item : caster.level().getEntitiesOfClass(ItemEntity.class, pointBox(at).inflate(radius))) {
            if (item.distanceToSqr(at) <= radius * radius) {
                item.setPos(caster.position().add(0, 1, 0));
            }
        }
        return true;
    }

    static boolean attraho(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength) {
        return nearLiving(level, caster, hit, 2, true, target -> {
            Vec3 delta = caster.position().subtract(target.position());
            if (target != caster && target.getType() != EntityTypes.ENDER_DRAGON && !(target instanceof HornedHuntsman)
                    && delta.lengthSqr() > 0.0001) {
                target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 20, 1));
                push(target, new Vec3(delta.x * 0.14, delta.y * 0.2 + 0.3, delta.z * 0.14));
            }
        });
    }

    static boolean confundus(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength) {
        return nearLiving(level, caster, hit, radius(strength, 2, 4), true, target -> {
            if (!target.hasEffect(MobEffects.NAUSEA)) {
                target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 600));
            }
        });
    }

    static boolean ennervate(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        return nearLiving(caster.level(), caster, hit, radius(strength, 2, 4), false, target -> {
            target.removeEffect(MobEffects.SLOWNESS);
            target.removeEffect(MobEffects.MINING_FATIGUE);
            target.removeEffect(MobEffects.NAUSEA);
        });
    }

    static boolean episkey(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        return nearLiving(caster.level(), caster, new EntityHitResult(caster), radius(strength, 2, 4), false, target -> {
            int food = target instanceof Player player ? player.getFoodData().getFoodLevel() : 5;
            if (food > 1 && target.getHealth() < target.getMaxHealth()) {
                int amount = Math.min(food, 5);
                target.heal(amount);
                if (target instanceof Player player) {
                    player.getFoodData().setFoodLevel(food - amount);
                }
                if (!target.hasEffect(MobEffects.NAUSEA)) {
                    target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80));
                }
                caster.level().sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + 0.8, target.getZ(), 16, 0.5, 0.5, 0.5, 0.1);
                caster.level().playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS);
            }
        });
    }

    static boolean expelliarmus(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength) {
        return nearLiving(level, caster, hit, radius(strength, 3, 5), true, target -> {
            if (target == caster || target.getMainHandItem().isEmpty() || isBoss(target)
                    || target instanceof Player player && player.containerMenu != player.inventoryMenu) {
                return;
            }
            ItemStack held = target.getMainHandItem().copy();
            ItemEntity dropped;
            if (target instanceof Player player) {
                dropped = player.drop(held, true, false);
            } else {
                dropped = target.spawnAtLocation(level, held, 0.5F);
            }
            if (dropped != null) {
                target.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
        });
    }

    static boolean flipendo(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength) {
        return nearLiving(level, caster, hit, radius(strength, 3, 6), true, target -> {
            if (strength == 2 || target != caster) {
                double scale = target.hasEffect(MobEffects.SLOWNESS) ? 2.5 : 2.0;
                push(target, new Vec3(velocity.x * scale, 0.3, velocity.z * scale));
            }
        });
    }

    static boolean impedimenta(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength) {
        return nearLiving(level, caster, hit, radius(strength, 3, 6), true, target -> {
            if (target != caster && !target.hasEffect(MobEffects.SLOWNESS)) {
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 600, 1));
            }
        });
    }

    static boolean stupefy(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        return nearHit(caster, hit, 0, target -> {
            if (!target.hasEffect(MobEffects.SLOWNESS)) {
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 6000, 9));
            }
        });
    }

    static boolean crucio(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        return nearHit(caster, hit, 0, target -> {
            if (target instanceof Mob || target instanceof Player) {
                target.hurtServer(caster.level(), caster.damageSources().indirectMagic(caster, caster), target instanceof Player ? 4 * strength : 4);
            }
        });
    }

    static boolean avadaKedavra(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        return nearHit(caster, hit, 0, target -> {
            if (target instanceof Player || caster.isCreative() && target instanceof Mob) {
                target.kill(caster.level());
            } else if (target instanceof Mob) {
                boolean vulnerable = canEnslave(target) || target.getType() == EntityTypes.WITCH || target instanceof Ent
                        || target instanceof AbstractGolem;
                target.hurtServer(caster.level(), caster.damageSources().indirectMagic(caster, caster),
                        vulnerable && target.getMaxHealth() <= 200 ? 200 : 25);
            }
        });
    }

    static boolean imperio(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        if (!(hit instanceof EntityHitResult entity) || !(entity.getEntity() instanceof Mob mob) || !canEnslave(mob)
                || InfernalPowers.isEnslavedBy(mob, caster)) {
            return false;
        }
        mob.setData(InfernalPowers.MASTER.get(), Optional.of(caster.getUUID()));
        mob.setTarget(null);
        mob.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("enslaved"), MobEffectInstance.INFINITE_DURATION));
        caster.level().sendParticles(ParticleTypes.WITCH, mob.getX(), mob.getY() + 1, mob.getZ(), 8, 0.4, 0.6, 0.4, 0.1);
        caster.level().playSound(null, mob.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.PLAYERS);
        return true;
    }

    static boolean ignianima(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength) {
        return nearLiving(level, caster, hit, 1.5, true, target -> {
            float health = 20 * caster.getHealth() / caster.getMaxHealth();
            float damage = health > 19 ? 2 : health > 15 ? 3 : health > 10 ? 5 : 6 + (12 - health) / 2;
            float scale = target instanceof Player ? target.getMaxHealth() / 20 : 1;
            LivingEntity owner = target == caster ? null : caster;
            target.hurtServer(level, WitcheryDamage.demonic(level, owner, owner), damage * scale);
            level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 0.8, target.getZ(), 16, 0.5, 0.5, 0.5, 0.05);
        });
    }

    static boolean carnosaDiem(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        caster.hurtServer(caster.level(), WitcheryDamage.demonic(caster.level(), null, null), caster.getMaxHealth() * 0.1F);
        var infusion = Infusions.get(caster);
        int available = infusion.max() - infusion.charges() - (caster.isCreative() ? 0 : 1);
        if (available > 0) {
            Infusions.recharge(caster, Math.min(10, available));
        }
        caster.level().sendParticles(ParticleTypes.DAMAGE_INDICATOR, caster.getX(), caster.getY() + 1, caster.getZ(), 16, 0.5, 0.5, 0.5, 0.05);
        return true;
    }

    static boolean morsmordre(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        DarkMark mark = WitcheryEntities.DARK_MARK.get().create(caster.level(), EntitySpawnReason.TRIGGERED);
        if (mark == null) {
            return false;
        }
        Vec3 at = hit.getLocation();
        mark.snapTo(at.x, at.y, at.z, caster.getYRot(), 0);
        return caster.level().addFreshEntity(mark);
    }

    static boolean tormentum(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        var level = caster.level();
        if (hit.getType() == HitResult.Type.MISS || level.dimension() == WitcheryDimensions.TORMENT) {
            return false;
        }
        boolean removedMob = false;
        boolean queuedPlayer = false;
        var cast = caster.isCreative() ? Optional.<SpellKnowledge.TormentCast>empty() : Optional.of(SpellKnowledge.tormentCast(caster));
        var area = pointBox(hit.getLocation()).inflate(2);
        for (var target : level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> canAffect(caster, entity) && !isBoss(entity))) {
            if (target instanceof Mob mob) {
                mob.discard();
                removedMob = true;
            } else if (target instanceof ServerPlayer player) {
                queuedPlayer |= Torment.requestEntry(player, cast);
            }
        }
        if (removedMob) {
            cast.ifPresent(impact -> SpellKnowledge.cooldown(level.getServer(), impact));
        }
        return removedMob || queuedPlayer;
    }

    static boolean meteolojinx(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        var level = caster.level();
        if (!level.isRaining() && !level.isThundering()) {
            return false;
        }
        level.getServer().setWeatherParameters(0, 0, false, false);
        return true;
    }

    static boolean canAffect(LivingEntity caster, LivingEntity target) {
        return target.isAlive() && (!(target instanceof Player player) || target == caster
                || !player.isCreative() && !player.isSpectator() && (!(caster instanceof Player attacker) || attacker.canHarmPlayer(player)));
    }

    static boolean nearHit(ServerPlayer caster, HitResult hit, double radius, Consumer<LivingEntity> action) {
        return nearLiving(caster.level(), caster, hit, radius, true, action);
    }

    private static boolean nearLiving(ServerLevel level, LivingEntity caster, HitResult hit, double radius, boolean hostile,
            Consumer<LivingEntity> action) {
        if (hit.getType() == HitResult.Type.MISS) {
            return false;
        }
        if (radius == 0) {
            if (hit instanceof EntityHitResult entity && entity.getEntity() instanceof LivingEntity target
                    && (!hostile || canAffect(caster, target))) {
                action.accept(target);
                return true;
            }
            return false;
        }
        Vec3 at = hit.getLocation();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, pointBox(at).inflate(radius))) {
            if (target.distanceToSqr(at) <= radius * radius && (!hostile || canAffect(caster, target))) {
                action.accept(target);
            }
        }
        return true;
    }

    private static AABB pointBox(Vec3 point) {
        return new AABB(point, point);
    }

    private static int radius(int strength, int second, int third) {
        return strength == 1 ? 0 : strength == 2 ? second : third;
    }

    private static boolean isBoss(LivingEntity target) {
        return target.getType() == EntityTypes.ENDER_DRAGON || target.getType() == EntityTypes.WITHER
                || target instanceof HellBoss || target instanceof GoblinBoss || target instanceof LordOfTorment
                || target instanceof Death || target instanceof BabaYaga;
    }

    private static boolean canEnslave(LivingEntity target) {
        return target instanceof Mob && !isBoss(target) && target.getType() != EntityTypes.WITCH
                && !(target instanceof AbstractGolem || target instanceof Demon || target instanceof Imp || target instanceof Ent);
    }

    private static void push(LivingEntity target, Vec3 motion) {
        target.setDeltaMovement(motion);
        target.hurtMarked = true;
    }

}
