package com.witcheryport.infusion;

import com.witcheryport.entity.Soulfire;
import com.witcheryport.entity.SpellProjectile;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Ranged attacks using the same symbol definitions as the Witch's Branch. */
public final class BossSpells {
    private static final WeightedList<BranchSymbols.ProjectileEffect> LEONARD = WeightedList.<BranchSymbols.ProjectileEffect>builder()
            .add(BranchSpellEffects.IGNIANIMA, 14)
            .add(BranchSpellEffects.EXPELLIARMUS, 2)
            .add(BranchSpellEffects.FLIPENDO, 2)
            .add(BranchSpellEffects.IMPEDIMENTA, 2)
            .add(BranchSpellEffects.CONFUNDUS, 1)
            .build();
    private static final WeightedList<BranchSymbols.ProjectileEffect> LILITH = WeightedList.<BranchSymbols.ProjectileEffect>builder()
            .add(BranchSpellEffects.IGNIANIMA, 1)
            .add(BranchSpellEffects.FLIPENDO, 5)
            .add(BranchSpellEffects.IMPEDIMENTA, 1)
            .add(BranchSpellEffects.CONFUNDUS, 1)
            .add(BranchSpellEffects.ATTRAHO, 5)
            .build();

    private BossSpells() {
    }

    public static void leonard(ServerLevel level, LivingEntity caster, LivingEntity target, float power) {
        cast(level, caster, target, power, LEONARD.getRandomOrThrow(caster.getRandom()));
    }

    public static void lilith(ServerLevel level, LivingEntity caster, LivingEntity target, float power) {
        if (caster.getRandom().nextInt(3) != 0) {
            cast(level, caster, target, power, LILITH.getRandomOrThrow(caster.getRandom()));
            return;
        }
        Vec3 start = centre(caster).add(0, 0.5, 0);
        Vec3 offset = start.add(caster.getViewVector(1).multiply(1, 0, 1));
        if (level.clip(new ClipContext(start, offset, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster))
                .getType() == HitResult.Type.MISS) {
            start = offset;
        }
        var fireball = new LargeFireball(level, caster, aim(start, target, power, caster.getRandom()).normalize(), 1);
        fireball.setPos(start);
        level.addFreshEntity(fireball);
    }

    public static void torment(ServerLevel level, LivingEntity caster, LivingEntity target, float power) {
        level.playSound(null, caster.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.HOSTILE, 1.0F, 1.0F);
        cast(level, caster, target, power, BranchSpellEffects.IGNIANIMA);
        Vec3 start = centre(caster).add(0, 0.5, 0);
        int count = caster.getRandom().nextInt(10) == 0 ? 9 : 3;
        for (int i = 0; i < count; i++) {
            var fireball = new Soulfire(WitcheryEntities.SOULFIRE.get(), level);
            fireball.setOwner(caster);
            fireball.setPos(start);
            fireball.setDeltaMovement(aim(start, target, power, caster.getRandom()).normalize().scale(fireball.accelerationPower));
            level.addFreshEntity(fireball);
        }
    }

    private static void cast(ServerLevel level, LivingEntity caster, LivingEntity target, float power, BranchSymbols.ProjectileEffect effect) {
        Vec3 start = centre(caster);
        SpellProjectile.launchAimed(level, caster, effect.flight(), effect, start, aim(start, target, power, caster.getRandom()));
    }

    private static Vec3 centre(LivingEntity entity) {
        return entity.position().add(0, entity.getBbHeight() * 0.5, 0);
    }

    private static Vec3 aim(Vec3 start, LivingEntity target, float power, RandomSource random) {
        double spread = Math.sqrt(power) * 0.5;
        return centre(target).subtract(start).add(random.nextGaussian() * spread, 0, random.nextGaussian() * spread);
    }
}
