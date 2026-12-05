package com.witcheryport.entity;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/** A burning Inferno splash. It passes through creatures and can split again when it hits a surface. */
public final class InfernoSplatter extends Projectile {
    private int strength;

    public InfernoSplatter(EntityType<? extends InfernoSplatter> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    public static void spray(ServerLevel level, BlockPos at, int strength, @Nullable Player caster) {
        spray(level, at, strength, EntityReference.of(caster));
    }

    private static void spray(ServerLevel level, BlockPos at, int strength, @Nullable EntityReference<Entity> owner) {
        if (!level.isPositionEntityTicking(at)) {
            return;
        }
        var random = level.getRandom();
        for (int i = 0; i < 3 + strength; i++) {
            InfernoSplatter splatter = new InfernoSplatter(WitcheryEntities.SPLATTER.get(), level);
            splatter.strength = strength;
            splatter.setOwner(owner);
            splatter.setPos(Vec3.atCenterOf(at));
            splatter.setDeltaMovement(random.nextDouble() * 0.2 - 0.1, 0.3 + random.nextDouble() * 0.05, random.nextDouble() * 0.2 - 0.1);
            level.addFreshEntity(splatter);
        }
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 start = position();
        Vec3 movement = getDeltaMovement();
        Vec3 end = start.add(movement);
        if (level() instanceof ServerLevel level) {
            if (tickCount >= 200 || getY() < level.getMinY() || !level.hasChunkAt(BlockPos.containing(end))) {
                discard();
                return;
            }
            BlockHitResult block = level.clipIncludingBorder(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            Vec3 limit = block.getLocation();
            if (tickCount >= 5) {
                EntityHitResult struck = ProjectileUtil.getEntityHitResult(level, this, start, limit,
                        getBoundingBox().expandTowards(limit.subtract(start)).inflate(1.0), this::canHitEntity, 0.3F);
                if (struck != null && !EventHooks.onProjectileImpact(this, struck)) {
                    struck.getEntity().igniteForSeconds(5);
                }
            }
            if (block.getType() == HitResult.Type.BLOCK && !EventHooks.onProjectileImpact(this, block)) {
                if (!block.isWorldBorderHit()) {
                    land(level, block);
                }
                discard();
                return;
            }
        }

        setPos(end);
        applyEffectsFromBlocks();
        setDeltaMovement(movement.scale(isInWater() ? 0.8 : 0.99).add(0, -0.03, 0));
        if (level().isClientSide()) {
            level().addParticle(ParticleTypes.FLAME, end.x, end.y, end.z, 0, 0, 0);
        }
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return entity instanceof LivingEntity && entity.canBeHitByProjectile();
    }

    private void land(ServerLevel level, BlockHitResult hit) {
        BlockPos at = hit.getBlockPos().relative(hit.getDirection());
        var current = level.getBlockState(at);
        var fire = BaseFireBlock.getState(level, at);
        Entity caster = getOwner();
        boolean canPlace = owner == null || caster instanceof Player player && player.mayBuild() && mayInteract(level, at);
        if (canPlace && current.canBeReplaced() && !current.is(BlockTags.FIRE) && current.getFluidState().isEmpty()
                && fire.canSurvive(level, at)) {
            level.setBlockAndUpdate(at, fire);
        }
        if (strength > 1) {
            spray(level, at, strength - 1, owner);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        strength = input.getIntOr("Strength", 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Strength", strength);
    }
}
