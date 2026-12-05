package com.witcheryport.entity;

import java.util.EnumSet;

import org.jspecify.annotations.Nullable;

import com.witcheryport.item.BrewBottleItem;
import com.witcheryport.item.BrewItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Flies the owl to its address and back to the place where it was sent. */
final class OwlDelivery extends Goal {
    private static final int LEG_TICKS = 400;
    private static final double LONG_FLIGHT_SQR = 128 * 128;
    private final Owl owl;
    private @Nullable Vec3 home;
    private @Nullable ResourceKey<Level> homeDimension;
    private ItemStack address = ItemStack.EMPTY;
    private int remaining;

    OwlDelivery(Owl owl) {
        this.owl = owl;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    void send(ItemStack stone) {
        home = owl.position();
        homeDimension = owl.level().dimension();
        address = stone.copyWithCount(1);
        remaining = LEG_TICKS;
        owl.setOrderedToSit(false);
        owl.setInSittingPose(false);
        owl.getNavigation().stop();
        owl.setTarget(null);
    }

    boolean active() {
        return home != null;
    }

    @Override
    public boolean canUse() {
        return active() && owl.isTame();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) owl.level();
        if (!level.dimension().equals(homeDimension)) {
            finish();
            return;
        }
        boolean returning = address.isEmpty();
        Vec3 target = returning ? home : destination(level);
        if (--remaining < 0 || target == null || !available(level, target)) {
            if (returning) finish();
            else returnHome();
            return;
        }

        double distance = owl.distanceToSqr(target);
        if (distance >= LONG_FLIGHT_SQR) {
            owl.getNavigation().stop();
            owl.teleportTo(target.x, target.y, target.z);
            owl.setDeltaMovement(Vec3.ZERO);
            distance = 0;
        }
        if (distance <= 1) {
            if (returning) finish();
            else {
                deliver(level, target);
                returnHome();
            }
            return;
        }
        if (!loaded(level, owl.getBoundingBox().expandTowards(target.subtract(owl.position())))) {
            if (returning) finish();
            else returnHome();
            return;
        }

        Vec3 centre = owl.getBoundingBox().getCenter();
        Vec3 destinationCentre = target.add(0, owl.getBbHeight() / 2, 0);
        if (!owl.horizontalCollision && level.clip(new ClipContext(centre, destinationCentre,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owl)).getType() == HitResult.Type.MISS) {
            owl.getNavigation().stop();
            owl.getMoveControl().setWantedPosition(target.x, target.y, target.z, 1.0);
        } else if (remaining % 10 == 0) {
            owl.getNavigation().moveTo(target.x, target.y, target.z, 1.0);
        }
    }

    private @Nullable Vec3 destination(ServerLevel level) {
        var location = address.get(WitcheryComponents.BOUND_LOCATION);
        if (location != null) {
            return location.dimension().equals(level.dimension()) ? Vec3.atBottomCenterOf(location.pos()).add(0, 1.5, 0) : null;
        }
        var bound = address.get(WitcheryComponents.BOUND_ENTITY);
        var target = bound == null ? null : Taglocks.find(level.getServer(), bound.id());
        return target != null && target.isAlive() && target.level() == level ? target.position().add(0, 1, 0) : null;
    }

    private boolean available(ServerLevel level, Vec3 position) {
        BlockPos at = BlockPos.containing(position);
        var box = owl.getBoundingBox().move(position.subtract(owl.position()));
        return level.isInWorldBounds(at) && level.getWorldBorder().isWithinBounds(box)
                && loaded(level, box)
                && level.isPositionEntityTicking(at) && level.noBlockCollision(owl, box) && level.getFluidState(at).isEmpty();
    }

    private static boolean loaded(ServerLevel level, AABB box) {
        return level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ));
    }

    private void deliver(ServerLevel level, Vec3 at) {
        ItemStack cargo = owl.getMainHandItem();
        if (cargo.isEmpty()) return;
        var projectile = cargo.is(Items.SPLASH_POTION) ? new ThrownSplashPotion(level, owl, cargo)
                : cargo.getItem() instanceof BrewItem || BrewBottleItem.isSplash(cargo) ? new ThrownBrew(level, owl, cargo) : null;
        if (projectile != null) {
            projectile.setPos(at);
            projectile.setDeltaMovement(Vec3.ZERO);
            if (!level.addFreshEntity(projectile)) return;
            level.playSound(null, owl.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.NEUTRAL, 0.5F, 1);
        } else {
            var drop = new ItemEntity(level, at.x, at.y, at.z, cargo.copy(), 0, 0, 0);
            if (!level.addFreshEntity(drop)) return;
        }
        owl.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    private void returnHome() {
        address = ItemStack.EMPTY;
        remaining = LEG_TICKS;
        owl.getNavigation().stop();
    }

    private void finish() {
        home = null;
        homeDimension = null;
        address = ItemStack.EMPTY;
        owl.getNavigation().stop();
        owl.setDeltaMovement(Vec3.ZERO);
        owl.setNoGravity(false);
        owl.setOrderedToSit(true);
        owl.setInSittingPose(true);
    }

    void save(ValueOutput output) {
        if (home == null) return;
        output.store("DeliveryHome", Vec3.CODEC, home);
        if (homeDimension != null) output.store("DeliveryDimension", Level.RESOURCE_KEY_CODEC, homeDimension);
        if (!address.isEmpty()) output.store("DeliveryAddress", ItemStack.CODEC, address);
    }

    void load(ValueInput input) {
        home = input.read("DeliveryHome", Vec3.CODEC).orElse(null);
        homeDimension = input.read("DeliveryDimension", Level.RESOURCE_KEY_CODEC).orElse(owl.level().dimension());
        address = input.read("DeliveryAddress", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        remaining = LEG_TICKS;
    }
}
