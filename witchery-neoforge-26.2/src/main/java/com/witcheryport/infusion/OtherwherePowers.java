package com.witcheryport.infusion;

import java.util.Optional;
import java.util.function.Supplier;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryDimensions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The powers of the otherwhere infusion, used through the Witch's Hand: hold to charge a teleport (longer hold, longer
 * reach), sneak and hold a few seconds to set the recall point, sneak and tap to return to it; left-click a creature
 * to hike both of you eight blocks up (or, sneaking, recall both of you).
 */
public final class OtherwherePowers {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    /** The recall point; kept through death. */
    public static final Supplier<AttachmentType<Optional<GlobalPos>>> RECALL = ATTACHMENTS.register("recall",
            () -> AttachmentType.<Optional<GlobalPos>>builder(Optional::empty)
                    .serialize(GlobalPos.CODEC.optionalFieldOf("pos")).copyOnDeath().build());

    private static final int SET_RECALL_TICKS = 60;
    public static final int COOLDOWN_TICKS = 30;

    private OtherwherePowers() {
    }

    public static void onUseTick(ServerPlayer player, int elapsed) {
        if (player.isShiftKeyDown() && elapsed == SET_RECALL_TICKS) {
            Infusions.message(player, Component.translatable("witchery.infuse.cansetrecall"));
            ping(player, SoundEvents.NOTE_BLOCK_PLING.value());
        } else if (!player.isShiftKeyDown() && elapsed > 0 && elapsed % 20 == 0) {
            if (trace(player, reach(elapsed)) != null) {
                ping(player, SoundEvents.EXPERIENCE_ORB_PICKUP);
                Infusions.message(player, Component.translatable("witchery.infuse.canteleport"));
            } else {
                ping(player, SoundEvents.ITEM_PICKUP);
            }
        }
    }

    /** Returns true when the power fired and the hand should cool down. */
    public static boolean onRelease(ServerPlayer player, int elapsed) {
        if (player.isShiftKeyDown() && elapsed >= SET_RECALL_TICKS) {
            player.setData(RECALL.get(), Optional.of(GlobalPos.of(player.level().dimension(), player.blockPosition())));
            BlockPos p = player.blockPosition();
            Infusions.message(player, Component.translatable("witchery.infuse.setrecall", player.level().dimension().identifier().toString(),
                    p.getX(), p.getY(), p.getZ()));
            ping(player, SoundEvents.FIRE_EXTINGUISH);
            return false;
        }
        if (player.isShiftKeyDown()) {
            if (recall(player, 2)) {
                return true;
            }
            ping(player, SoundEvents.NOTE_BLOCK_SNARE.value());
            return false;
        }
        HitResult hit = trace(player, reach(elapsed));
        if (hit != null && Infusions.acquire(player, Infusions.OTHERWHERE, 1, false)) {
            teleportToHit(player, hit);
            return true;
        }
        ping(player, SoundEvents.NOTE_BLOCK_SNARE.value());
        if (hit == null) {
            Infusions.message(player, Component.translatable("witchery.infuse.cannotteleport"));
        }
        return false;
    }

    public static void onLeftClick(ServerPlayer player, LivingEntity target) {
        if (player.isShiftKeyDown()) {
            Optional<GlobalPos> point = recallPoint(player);
            if (point.isPresent() && Infusions.acquire(player, Infusions.OTHERWHERE, 4, false)) {
                player.fallDistance = 0;
                send(player, point.get());
                target.fallDistance = 0;
                send(target, point.get());
            } else {
                ping(player, SoundEvents.NOTE_BLOCK_SNARE.value());
            }
        } else if (Infusions.acquire(player, Infusions.OTHERWHERE, 2, true)) {
            double mine = headroom(player);
            double theirs = headroom(target);
            if (mine > 0 && theirs > 0) {
                player.teleportTo(player.getX(), player.getY() + mine, player.getZ());
                target.teleportTo(target.getX(), target.getY() + theirs, target.getZ());
            }
        }
    }

    private static Optional<GlobalPos> recallPoint(ServerPlayer player) {
        if (player.level().dimension() == WitcheryDimensions.SPIRIT_WORLD
                || player.level().dimension() == WitcheryDimensions.TORMENT
                || player.level().dimension() == WitcheryDimensions.MIRROR) return Optional.empty();
        return player.getData(RECALL).filter(point -> point.dimension() != WitcheryDimensions.SPIRIT_WORLD
                && point.dimension() != WitcheryDimensions.TORMENT
                && point.dimension() != WitcheryDimensions.MIRROR
                && player.level().getServer().getLevel(point.dimension()) != null);
    }

    private static boolean recall(ServerPlayer player, int cost) {
        Optional<GlobalPos> point = recallPoint(player);
        if (point.isPresent() && Infusions.acquire(player, Infusions.OTHERWHERE, cost, false)) {
            player.fallDistance = 0;
            send(player, point.get());
            return true;
        }
        return false;
    }

    private static void send(Entity entity, GlobalPos point) {
        if (entity.level() instanceof ServerLevel level && level.getServer().getLevel(point.dimension()) != null) {
            ServerLevel target = level.getServer().getLevel(point.dimension());
            Vec3 at = Vec3.atBottomCenterOf(point.pos());
            entity.teleport(new TeleportTransition(target, at, Vec3.ZERO, entity.getYRot(), entity.getXRot(), TeleportTransition.DO_NOTHING));
        }
    }

    /** Free blocks above the entity, at most eight. */
    private static double headroom(LivingEntity entity) {
        Vec3 eye = entity.getEyePosition();
        BlockHitResult up = entity.level().clip(new ClipContext(eye, eye.add(0, 8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        return up.getType() == HitResult.Type.MISS ? 8.0 : Math.min(up.getLocation().y - entity.getY() - 2.0, 8.0);
    }

    private static int reach(int elapsed) {
        return 40 + 20 * (elapsed / 20);
    }

    public static HitResult trace(ServerPlayer player, double reach) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(reach));
        BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double blockDistance = block.getType() == HitResult.Type.MISS ? reach * reach : eye.distanceToSqr(block.getLocation());
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, eye, end,
                player.getBoundingBox().expandTowards(player.getLookAngle().scale(reach)).inflate(1.0), e -> !e.isSpectator() && e.isPickable(), blockDistance);
        if (entity != null) {
            return entity;
        }
        return block.getType() == HitResult.Type.MISS ? null : block;
    }

    private static void teleportToHit(ServerPlayer player, HitResult hit) {
        Vec3 at = hit.getLocation();
        if (hit instanceof BlockHitResult block) {
            switch (block.getDirection()) {
                case DOWN -> at = at.add(0, -2.0, 0);
                case NORTH, SOUTH, EAST, WEST -> at = at.add(block.getDirection().getStepX() * 0.5, 0, block.getDirection().getStepZ() * 0.5);
                default -> {
                }
            }
        }
        ping(player, SoundEvents.ENDERMAN_TELEPORT);
        player.fallDistance = 0;
        player.teleportTo(at.x, at.y, at.z);
        ping(player, SoundEvents.ENDERMAN_TELEPORT);
    }

    private static void ping(ServerPlayer player, SoundEvent sound) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 0.5F, 1.0F);
    }
}
