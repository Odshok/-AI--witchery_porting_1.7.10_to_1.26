package com.witcheryport.item;

import com.witcheryport.block.BarrierBlock;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.infusion.OtherwherePowers;
import com.witcheryport.infusion.OverworldPowers;
import com.witcheryport.infusion.InfernalPowers;
import net.minecraft.server.level.ServerPlayer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Witch's Hand, the focus of the infusion powers: hold right-click to use the power of the current infusion,
 * left-click a creature for its attack power.
 */
public class WitchHandItem extends Item {
    private static final int USE_TICKS = 400;
    private static final int BARRIER_TICKS = 200;
    private static final int AGGRO_RADIUS = 20;

    public WitchHandItem(Properties properties) {
        super(properties.stacksTo(1));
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
        return ItemUseAnimation.BLOCK;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel serverLevel) || !(user instanceof ServerPlayer player)) {
            return;
        }
        int elapsed = USE_TICKS - remaining;
        if (Infusions.id(player) == Infusions.OTHERWHERE) {
            OtherwherePowers.onUseTick(player, elapsed);
            return;
        }
        if (Infusions.id(player) == Infusions.OVERWORLD) {
            OverworldPowers.onUseTick(player, elapsed);
            return;
        }
        if (Infusions.id(player) != Infusions.LIGHT) {
            return;
        }
        if (elapsed % 30 == 0 && elapsed > 19) {
            bendLight(serverLevel, player, Infusions.acquire(player, Infusions.LIGHT, 1, true));
        }
    }

    /** Light bends around the player: invisible, quick, and nearby hunters lose them. */
    private static void bendLight(ServerLevel level, Player player, boolean active) {
        if (!active) {
            player.removeEffect(MobEffects.INVISIBILITY);
            return;
        }
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false));
        player.addEffect(new MobEffectInstance(MobEffects.SPEED, 40, 1, true, false));
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(player.blockPosition()).inflate(AGGRO_RADIUS, 2, AGGRO_RADIUS))) {
            if (mob.getTarget() == player) {
                mob.setTarget(null);
            }
        }
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel serverLevel) || !(user instanceof ServerPlayer player)) {
            return false;
        }
        int elapsed = USE_TICKS - remaining;
        if (Infusions.id(player) == Infusions.OTHERWHERE) {
            if (!player.getCooldowns().isOnCooldown(stack) && OtherwherePowers.onRelease(player, elapsed)) {
                player.getCooldowns().addCooldown(stack, OtherwherePowers.COOLDOWN_TICKS);
            }
            return false;
        }
        if (Infusions.id(player) == Infusions.OVERWORLD) {
            OverworldPowers.onRelease(player, elapsed);
            return false;
        }
        if (Infusions.id(player) == Infusions.INFERNAL) {
            InfernalPowers.onRelease(player, elapsed);
            return false;
        }
        if (Infusions.id(player) != Infusions.LIGHT) {
            return false;
        }
        bendLight(serverLevel, player, false);
        if (elapsed < 20 && player.isShiftKeyDown()) {
            castBarrier(serverLevel, player);
        }
        return false;
    }

    private static void castBarrier(ServerLevel level, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(16.0));
        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double blockDistance = blockHit.getType() == HitResult.Type.MISS ? 16.0 * 16.0 : eye.distanceToSqr(blockHit.getLocation());
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(player, eye, end, player.getBoundingBox().expandTowards(player.getLookAngle().scale(16.0)).inflate(1.0),
                e -> e instanceof LivingEntity && !e.isSpectator(), blockDistance);
        if (entityHit != null) {
            if (Infusions.acquire(player, Infusions.LIGHT, 3, true)) {
                cage(level, player, entityHit.getEntity().blockPosition(), 1);
            }
        } else if (blockHit.getType() == HitResult.Type.BLOCK) {
            if (blockHit.getDirection() == Direction.UP) {
                if (Infusions.acquire(player, Infusions.LIGHT, 3, true)) {
                    shield(level, player, blockHit.getBlockPos());
                }
            } else if (Infusions.acquire(player, Infusions.LIGHT, 3, true)) {
                bridge(level, player, blockHit);
            }
        }
    }

    /** Three columns of barrier, 3 high, standing on the struck block and either side of it across the player's line of sight. */
    private static void shield(ServerLevel level, Player player, BlockPos hit) {
        Direction across = player.getDirection().getClockWise();
        int y = level.getBlockState(hit).canBeReplaced() ? 0 : 1;
        for (int side = -1; side <= 1; side++) {
            for (int h = 0; h < 3; h++) {
                setBarrier(level, hit.relative(across, side).above(y + h), player);
            }
        }
    }

    /** A line of barrier out from the struck face, until something solid stops it. */
    private static void bridge(ServerLevel level, Player player, BlockHitResult hit) {
        Direction out = hit.getDirection();
        for (int i = 1; i < 16; i++) {
            if (!setBarrier(level, hit.getBlockPos().relative(out, i), player)) {
                break;
            }
        }
    }

    /** A hollow 5x5 barrier cage, 3 high, closed top and bottom. */
    private static void cage(ServerLevel level, Player player, BlockPos centre, int innerRadius) {
        for (int dy = -1; dy <= 3; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    double distance = Math.sqrt(dx * dx + dz * dz);
                    boolean cap = dy == -1 || dy == 3;
                    if (cap ? distance <= 2.2 : distance > 1.5 && distance <= 2.2) {
                        setBarrier(level, centre.offset(dx, dy, dz), player);
                    }
                }
            }
        }
    }

    private static boolean setBarrier(ServerLevel level, BlockPos pos, Player owner) {
        BlockState state = level.getBlockState(pos);
        boolean barrier = state.is(com.witcheryport.registry.WitcheryBlocks.ALL.get("barrier").get());
        if (state.canBeReplaced() || barrier) {
            BarrierBlock.place(level, pos, BARRIER_TICKS, true, owner.getUUID(), barrier);
            return true;
        }
        return false;
    }

    /** Left-click a creature: lift it into a barrier cage four blocks up (5 charges). */
    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (player instanceof ServerPlayer serverPlayer && entity instanceof LivingEntity living && Infusions.id(player) == Infusions.OTHERWHERE) {
            OtherwherePowers.onLeftClick(serverPlayer, living);
        } else if (player instanceof ServerPlayer overworldPlayer && entity instanceof LivingEntity victim && Infusions.id(player) == Infusions.OVERWORLD) {
            OverworldPowers.onLeftClick(overworldPlayer, victim);
        } else if (player instanceof ServerPlayer infernalPlayer && entity instanceof LivingEntity thrall && Infusions.id(player) == Infusions.INFERNAL) {
            InfernalPowers.onLeftClick(infernalPlayer, thrall);
        } else if (player.level() instanceof ServerLevel level && entity instanceof LivingEntity target && Infusions.id(player) == Infusions.LIGHT) {
            BlockPos up = target.blockPosition().above(4);
            boolean free = true;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 0; dy < 3; dy++) {
                        free &= level.getBlockState(up.offset(dx, dy, dz)).isAir();
                    }
                }
            }
            if (free && Infusions.acquire(player, Infusions.LIGHT, 5, true)) {
                cage(level, player, up, 2);
                target.teleportTo(up.getX() + 0.5, up.getY(), up.getZ() + 0.5);
            }
        }
        return true;
    }
}
