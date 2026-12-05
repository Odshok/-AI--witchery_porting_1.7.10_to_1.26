package com.witcheryport.entity;

import java.util.List;

import com.witcheryport.familiar.Familiar;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Broom extends VehicleEntity {
    public static final int UNDYED_BRUSH = 0x664D33;
    private static final int NO_DYE = -1;
    private static final double BASE_ACCELERATION = 0.07;
    private static final double MAX_ACCELERATION = 0.35;
    private static final double MAX_SPEED = 0.9;
    private static final Vec3 SEAT = new Vec3(0, 0.6, 0);
    private static final EntityDataAccessor<Integer> BRUSH_COLOR = SynchedEntityData.defineId(Broom.class, EntityDataSerializers.INT);

    private final InterpolationHandler interpolation = new InterpolationHandler(this, 3);
    private double acceleration = BASE_ACCELERATION;

    public Broom(EntityType<? extends Broom> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    @Override
    public void tick() {
        super.tick();
        interpolation.interpolate();
        if (getHurtTime() > 0) setHurtTime(getHurtTime() - 1);
        if (getDamage() > 0) setDamage(Math.max(0, getDamage() - 1));
        if (level().isClientSide()) return;

        // The server steers using vanilla input and look packets. The client interpolates the vehicle position.
        ServerPlayer rider = getFirstPassenger() instanceof ServerPlayer player ? player : null;
        Vec3 velocity = getDeltaMovement();
        double previousSpeed = velocity.horizontalDistance();
        double speedLimit = MAX_SPEED;
        if (rider == null) {
            velocity = new Vec3(velocity.x * 0.9, -0.2, velocity.z * 0.9);
        } else {
            rider.resetFallDistance();
            boolean mastery = Familiar.hasBroomMastery(rider);
            boolean soaring = rider.hasEffect(WitcheryEffects.SOARING);
            speedLimit += (mastery ? 0.3 : 0) + (soaring ? 0.3 : 0);
            var input = rider.getLastClientInput();
            if (input.forward() && !input.backward()) {
                double yaw = rider.getYRot() * Mth.DEG_TO_RAD;
                double pitch = -Math.sin(rider.getXRot() * Mth.DEG_TO_RAD);
                if (pitch > -0.5 && pitch < 0.2) pitch = 0;
                else if (pitch < 0) pitch *= 0.5;
                double thrust = acceleration * (0.1 + (mastery ? 0.2 : 0) + (soaring ? 0.1 : 0));
                velocity = velocity.add(-Math.sin(yaw) * thrust, 0, Math.cos(yaw) * thrust)
                        .with(Direction.Axis.Y, pitch * acceleration * 2);
            } else if ((mastery || soaring) && input.forward() == input.backward()) {
                velocity = velocity.multiply(0.9, 1, 0.9);
            }
        }

        double speed = velocity.horizontalDistance();
        if (speed > speedLimit) velocity = velocity.scale(speedLimit / speed);
        double targetAcceleration = Math.min(speed, speedLimit) > previousSpeed ? MAX_ACCELERATION : BASE_ACCELERATION;
        acceleration += (targetAcceleration - acceleration) / 35;

        Vec3 before = position();
        if (rider != null) {
            // The narrow mount fits beneath ceilings the rider cannot pass through.
            velocity = Entity.collideBoundingBox(this, velocity, getBoundingBox().minmax(seatSpace(rider)), level(), List.of());
        }
        setDeltaMovement(velocity);
        move(MoverType.SELF, velocity);
        setDeltaMovement(getDeltaMovement().scale(0.99));
        Vec3 traveled = position().subtract(before);
        if (traveled.horizontalDistanceSqr() > 0.001) {
            setYRot((float) Math.toDegrees(Math.atan2(-traveled.x, traveled.z)));
        }
        applyEffectsFromBlocks();
    }

    @Override
    public InterpolationHandler getInterpolation() {
        return interpolation;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return SEAT;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Vec3 above = super.getDismountLocationForPassenger(passenger);
        return DismountHelper.canDismountTo(level(), above, passenger, passenger.getPose()) ? above
                : getPassengerRidingPosition(passenger).subtract(passenger.getVehicleAttachmentPoint(this));
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return !isVehicle() && passenger instanceof Player;
    }

    @Override
    public boolean isPickable() {
        return isAlive();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return isAlive();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 point) {
        if (!isAlive()) return InteractionResult.PASS;
        if (isVehicle()) return InteractionResult.FAIL;

        ItemStack held = player.getItemInHand(hand);
        DyeColor dye = held.get(DataComponents.DYE);
        if (dye != null) {
            if (!level().isClientSide()) {
                setBrushColor(dye.getTextureDiffuseColor());
                held.consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
        if (player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (!level().noBlockCollision(player, seatSpace(player))) return InteractionResult.PASS;
        return level().isClientSide() || player.startRiding(this) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    private AABB seatSpace(Player rider) {
        Vec3 feet = position().add(SEAT).subtract(rider.getVehicleAttachmentPoint(this));
        return rider.getBoundingBox().move(feet.subtract(rider.position()));
    }

    @Override
    protected Item getDropItem() {
        return WitcheryItems.ALL.get("ingredient_broomenchanted").get();
    }

    @Override
    public ItemStack getPickResult() {
        ItemStack stack = new ItemStack(getDropItem());
        stack.set(DataComponents.CUSTOM_NAME, getCustomName());
        int color = entityData.get(BRUSH_COLOR);
        if (color != NO_DYE) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
        return stack;
    }

    @Override
    protected void destroy(ServerLevel level, DamageSource source) {
        ItemStack drop = getPickResult();
        ejectPassengers();
        kill(level);
        if (level.getGameRules().get(GameRules.ENTITY_DROPS)) spawnAtLocation(level, drop);
    }

    public int brushColor() {
        int color = entityData.get(BRUSH_COLOR);
        return color == NO_DYE ? UNDYED_BRUSH : color;
    }

    public void setBrushColor(int color) {
        entityData.set(BRUSH_COLOR, color & 0xFFFFFF);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BRUSH_COLOR, NO_DYE);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        entityData.set(BRUSH_COLOR, Mth.clamp(input.getIntOr("BrushColor", NO_DYE), NO_DYE, 0xFFFFFF));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("BrushColor", entityData.get(BRUSH_COLOR));
    }
}
