package com.witcheryport.entity;

import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A reusable quartz shell that breaks on impact and projects the bound player's decoy. */
public final class DuplicationGrenade extends ThrowableItemProjectile {
    public DuplicationGrenade(EntityType<? extends DuplicationGrenade> type, Level level) {
        super(type, level);
    }

    public DuplicationGrenade(Level level, LivingEntity thrower, ItemStack stack) {
        super(WitcheryEntities.GRENADE.get(), thrower, level, stack);
    }

    public DuplicationGrenade(Level level, Position position, ItemStack stack) {
        super(WitcheryEntities.GRENADE.get(), position.x(), position.y(), position.z(), level, stack.copyWithCount(1));
    }

    @Override
    protected Item getDefaultItem() {
        return WitcheryItems.ALL.get("dupgrenade").get();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.05;
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level) || isRemoved()) return;
        Vec3 impact = hit.getLocation();
        Vec3 spawn = hit instanceof BlockHitResult block
                ? impact.add(Vec3.atLowerCornerOf(block.getDirection().getUnitVec3i()).scale(0.32)) : impact;
        ResolvableProfile profile = getItem().getOrDefault(DataComponents.PROFILE, ResolvableProfile.createUnresolved("Steve"));
        Follower decoy = WitcheryEntities.FOLLOWER.get().create(level, EntitySpawnReason.TRIGGERED);
        if (decoy != null) {
            decoy.setUpDecoy(level, profile, getOwner() instanceof net.minecraft.world.entity.player.Player player ? player : null);
            for (int dy = 0; dy <= 2; dy++) {
                decoy.snapTo(spawn.x, spawn.y + dy, spawn.z, getYRot(), 0);
                BlockPos pos = decoy.blockPosition();
                if (level.isInWorldBounds(pos) && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(decoy.getBoundingBox())
                        && level.noCollision(decoy, decoy.getBoundingBox())) {
                    if (level.addFreshEntity(decoy)) decoy.attractAttention(level);
                    break;
                }
            }
        }
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_quartzsphere").get()), 0.2F);
        level.sendParticles(ParticleTypes.POOF, impact.x, impact.y, impact.z, 20, 0.35, 0.35, 0.35, 0.03);
        level.playSound(null, BlockPos.containing(impact), SoundEvents.SPLASH_POTION_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        discard();
    }
}
