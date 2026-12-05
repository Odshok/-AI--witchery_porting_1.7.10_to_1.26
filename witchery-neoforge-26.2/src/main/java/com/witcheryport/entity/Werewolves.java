package com.witcheryport.entity;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Shared rules of the werewolf creatures: the full moon, what counts as silver damage, and the changes between a
 * villager, a werevillager and a wolfman. A creature that changes is saved whole (profession, trades, inventory, health)
 * and loaded into the new one, so a cure gives back the very same villager.
 */
public final class Werewolves {
    private Werewolves() {
    }

    /** A full moon night: the moon phase is full and the sky is dark. */
    public static boolean isFullMoon(ServerLevel level, net.minecraft.world.phys.Vec3 at) {
        return level.environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, at) == MoonPhase.FULL_MOON && level.isDarkOutside();
    }

    public static boolean hasWolfsbane(LivingEntity entity) {
        Holder<MobEffect> wolfsbane = WitcheryEffects.ALL.get("wolfsbane");
        return wolfsbane != null && entity.hasEffect(wolfsbane);
    }

    /** A direct hit with a silver sword or an independently tracked silver bolt. */
    public static boolean isSilverDamage(DamageSource source) {
        if (source.getDirectEntity() instanceof BoltProjectile bolt) {
            return bolt.kind() == BoltProjectile.Kind.SILVER;
        }
        if (source.getEntity() instanceof LivingEntity attacker && source.getDirectEntity() == attacker) {
            ItemStack held = attacker.getMainHandItem();
            return !held.isEmpty() && held.is(WitcheryItems.ALL.get("silversword").get());
        }
        return false;
    }

    /** Saves a creature (without its identity) so that it can be loaded into another entity type. */
    public static CompoundTag save(ServerLevel level, Entity entity) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        entity.saveWithoutId(output);
        CompoundTag tag = output.buildResult();
        tag.remove("UUID");
        return tag;
    }

    /** Makes a new entity of the type from saved data (or a blank one when there is none), placed like {@code at}. */
    public static <T extends Entity> @Nullable T create(ServerLevel level, EntityType<T> type, @Nullable CompoundTag saved, Entity at, Consumer<T> before) {
        T entity = type.create(level, EntitySpawnReason.CONVERSION);
        if (entity == null) {
            return null;
        }
        if (saved != null) {
            entity.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        }
        entity.snapTo(at.getX(), at.getY(), at.getZ(), at.getYRot(), at.getXRot());
        before.accept(entity);
        return entity;
    }

    /** Replaces {@code old} with {@code replacement}, with the howl of a change. */
    public static void replace(ServerLevel level, Entity old, Entity replacement) {
        old.discard();
        level.addFreshEntity(replacement);
        level.playSound(null, replacement.blockPosition(), net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL, net.minecraft.sounds.SoundSource.HOSTILE, 0.6F, 1.5F);
    }
}
