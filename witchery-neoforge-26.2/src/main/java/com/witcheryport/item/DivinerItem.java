package com.witcheryport.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Water or lava diviner (legacy ItemDiviner): held like a drawn bow over the top of a block, it feels down through the
 * ground one block a tick for its fluid. Finding it gives sparkles and a chime, bedrock or the bottom of the world smoke
 * and a click; either way the search ends and costs one of 50 uses. Looking away from the top of a block ends it free.
 */
public class DivinerItem extends Item {
    public static final int MAX_DAMAGE = 50;
    public static final int USE_TICKS = 400;
    /** How far the diviner reaches for the block to search under (legacy reach 6). */
    public static final double REACH = 6.0;

    /** What one tick of feeling down finds. */
    public enum Probe {
        /** Nothing yet: go one deeper next tick. */
        DEEPER,
        FOUND,
        /** Bedrock or the bottom of the world. */
        NOTHING
    }

    private final TagKey<Fluid> fluid;

    public DivinerItem(TagKey<Fluid> fluid, Properties properties) {
        super(properties.stacksTo(1).durability(MAX_DAMAGE).rarity(Rarity.UNCOMMON));
        this.fluid = fluid;
    }

    public static DivinerItem water(Properties properties) {
        return new DivinerItem(FluidTags.WATER, properties);
    }

    public static DivinerItem lava(Properties properties) {
        return new DivinerItem(FluidTags.LAVA, properties);
    }

    public TagKey<Fluid> getFluid() {
        return fluid;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return USE_TICKS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        BlockHitResult hit = aim(user);
        if (hit == null) {
            server.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
            user.stopUsingItem();
            return;
        }
        BlockPos top = hit.getBlockPos();
        Probe probe = probe(server, top, getUseDuration(stack, user) - remaining, fluid);
        if (probe == Probe.DEEPER) {
            return;
        }
        boolean found = probe == Probe.FOUND;
        effect(server, top, found ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.SMOKE,
                found ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.NOTE_BLOCK_SNARE.value());
        user.stopUsingItem();
        stack.hurtAndBreak(1, user, user.getUsedItemHand() == InteractionHand.OFF_HAND
                ? net.minecraft.world.entity.EquipmentSlot.OFFHAND : net.minecraft.world.entity.EquipmentSlot.MAINHAND);
    }

    /**
     * The top face of a block within reach of where the user looks (legacy doCustomRayTrace: liquids stop the ray and a
     * nearer creature gets in the way), or null.
     */
    public static @org.jspecify.annotations.Nullable BlockHitResult aim(LivingEntity user) {
        Vec3 eye = user.getEyePosition();
        Vec3 end = eye.add(user.getViewVector(1.0F).scale(REACH));
        BlockHitResult block = user.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, user));
        if (block.getType() != HitResult.Type.BLOCK || block.getDirection() != Direction.UP) {
            return null;
        }
        AABB box = user.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(user, eye, block.getLocation(), box, e -> !e.isSpectator() && e.isPickable(),
                eye.distanceToSqr(block.getLocation()));
        return entity == null ? block : null;
    }

    /**
     * The block {@code depth} below {@code top}: the fluid ends the search found, bedrock or the bottom of the world ends
     * it empty (legacy: y 1 or below), anything else means go deeper.
     */
    public static Probe probe(ServerLevel level, BlockPos top, int depth, TagKey<Fluid> fluid) {
        BlockPos pos = top.below(depth);
        if (level.getFluidState(pos).is(fluid)) {
            return Probe.FOUND;
        }
        return level.getBlockState(pos).is(Blocks.BEDROCK) || pos.getY() <= level.getMinY() ? Probe.NOTHING : Probe.DEEPER;
    }

    private static void effect(ServerLevel level, BlockPos top, ParticleOptions particle, SoundEvent sound) {
        double x = top.getX() + 0.5;
        double y = top.getY() + 1.0;
        double z = top.getZ() + 0.5;
        level.sendParticles(particle, x, y, z, 8, 0.5, 0.5, 0.5, 0.0);
        level.playSound(null, x, y, z, sound, SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
