package com.witcheryport.entity;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Flies a rider to a waystone, or fetches one specific creature and brings it to departure. */
final class MonkeyTransport extends Goal {
    private static final int LEG_TICKS = 1200;
    private static final double ARRIVAL_SQR = 0.45 * 0.45;

    private final WingedMonkey monkey;
    private @Nullable Vec3 home;
    private @Nullable ResourceKey<Level> dimension;
    private ItemStack address = ItemStack.EMPTY;
    private @Nullable UUID rider;
    private @Nullable Vec3 landing;
    private int remaining;
    private int restoreTicks;

    MonkeyTransport(WingedMonkey monkey) {
        this.monkey = monkey;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    boolean active() {
        return home != null;
    }

    boolean expects(Entity passenger) {
        return active() && passenger instanceof LivingEntity && passenger.getUUID().equals(rider);
    }

    boolean sendRider(ServerLevel level, Player player, ItemStack stone) {
        Vec3 destination = waystoneDestination(level, stone);
        if (!eligible(player) || Taglocks.isBoundTo(stone, player, 1)
                || destination == null || findLanding(level, player, destination) == null) return false;
        Vec3 lift = monkey.position().add(0, -ridingOffset(player).y + 0.1, 0);
        if (!clear(level, monkey, monkey.getBoundingBox().minmax(monkeyBoxAt(lift)))
                || !clear(level, player, passengerBoxAt(player, lift))) return false;
        begin(stone);
        if (!mount(player, lift, false)) {
            clearRoute();
            return false;
        }
        takeOff();
        return true;
    }

    boolean fetch(ServerLevel level, ItemStack taglock) {
        LivingEntity target = Taglocks.find(level.getServer(), taglock, 1);
        if (target == null || target.level() != level || !eligible(target) || pickup(level, target) == null) return false;
        begin(taglock);
        takeOff();
        return true;
    }

    private void begin(ItemStack routeAddress) {
        home = monkey.position();
        dimension = monkey.level().dimension();
        address = routeAddress.copyWithCount(1);
        remaining = LEG_TICKS;
    }

    private void takeOff() {
        monkey.setOrderedToSit(false);
        monkey.setInSittingPose(false);
        monkey.getNavigation().stop();
        monkey.setTarget(null);
    }

    private boolean eligible(LivingEntity target) {
        return target != monkey && target.isAlive() && !target.isPassenger() && !target.isVehicle()
                && !target.isSpectator() && !target.isSleeping() && target.getType() != EntityTypes.ARMOR_STAND
                && target.getType() != EntityTypes.ENDER_DRAGON && target.getType() != EntityTypes.WITHER;
    }

    private boolean mount(LivingEntity passenger, Vec3 at, boolean force) {
        rider = passenger.getUUID();
        if (!passenger.startRiding(monkey, force, true)) {
            rider = null;
            return false;
        }
        monkey.setPos(at);
        monkey.setDeltaMovement(Vec3.ZERO);
        monkey.positionRider(passenger);
        return true;
    }

    @Override
    public boolean canUse() {
        return active() && monkey.isTame() && !monkey.isTemp();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        if (active() && !monkey.isRemoved()) finish();
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) monkey.level();
        if (home == null) return;
        if (!level.dimension().equals(dimension)) {
            finish();
            return;
        }
        LivingEntity passenger = monkey.getFirstPassenger() instanceof LivingEntity living && expects(living) && living.isAlive()
                ? living : null;
        if (rider != null && passenger == null) {
            if (restoreTicks-- <= 0) finish();
            return;
        }
        restoreTicks = 0;
        boolean returning = address.isEmpty();
        if (--remaining < 0) {
            if (returning) finish();
            else returnHome();
            return;
        }
        if (passenger == null && !returning) {
            fetchTarget(level);
            return;
        }
        Vec3 destination = returning ? home.add(0, 0.1, 0) : waystoneDestination(level, address);
        Vec3 feet = passenger == null || destination == null ? null : findLanding(level, passenger, destination);
        Vec3 at = passenger == null ? destination : feet == null ? null : feet.subtract(ridingOffset(passenger)).add(0, 0.1, 0);
        if (at == null || !clear(level, monkey, monkeyBoxAt(at))) {
            if (returning) finish();
            else returnHome();
            return;
        }
        if (monkey.distanceToSqr(at) <= ARRIVAL_SQR) {
            landing = feet;
            finish();
        } else {
            flyTo(level, at, passenger);
        }
    }

    private void fetchTarget(ServerLevel level) {
        LivingEntity target = Taglocks.find(level.getServer(), address, 1);
        if (target == null || target.level() != level || !eligible(target)) {
            returnHome();
            return;
        }
        Vec3 at = pickup(level, target);
        if (at == null) {
            returnHome();
        } else if (monkey.distanceToSqr(at) <= 1.0
                && clear(level, monkey, monkey.getBoundingBox().minmax(monkeyBoxAt(at)))) {
            mount(target, at, true);
            returnHome();
        } else {
            flyTo(level, at, null);
        }
    }

    private @Nullable Vec3 pickup(ServerLevel level, LivingEntity target) {
        Vec3 at = target.position().add(0, 0.1, 0).subtract(ridingOffset(target));
        return clear(level, monkey, monkeyBoxAt(at)) && clear(level, target, passengerBoxAt(target, at)) ? at : null;
    }

    private @Nullable Vec3 waystoneDestination(ServerLevel level, ItemStack stone) {
        var bound = stone.get(WitcheryComponents.BOUND_LOCATION);
        if (bound != null) {
            return bound.dimension().equals(level.dimension()) ? Vec3.atBottomCenterOf(bound.pos()).add(0, 1.5, 0) : null;
        }
        LivingEntity target = Taglocks.find(level.getServer(), stone, 1);
        return target != null && target.isAlive() && !target.isSpectator() && target.level() == level
                && !expects(target) ? target.position().add(0, 1, 0) : null;
    }

    private @Nullable Vec3 findLanding(ServerLevel level, LivingEntity passenger, Vec3 destination) {
        BlockPos at = BlockPos.containing(destination);
        if (!level.isInWorldBounds(at) || !level.isPositionEntityTicking(at)
                || !clear(level, monkey, monkeyBoxAt(destination))) return null;
        for (int down = 0; down <= 5; down++) {
            BlockPos pos = at.below(down);
            if (!level.isInWorldBounds(pos.below()) || !level.getFluidState(pos).isEmpty()) return null;
            double floor = level.getBlockFloorHeight(DismountHelper.nonClimbableShape(level, pos),
                    () -> DismountHelper.nonClimbableShape(level, pos.below()));
            if (!DismountHelper.isBlockFloorValid(floor)) continue;
            if (passenger.getType().isBlockDangerous(level.getBlockState(pos))
                    || passenger.getType().isBlockDangerous(level.getBlockState(pos.below()))) return null;
            Vec3 feet = new Vec3(destination.x, pos.getY() + floor, destination.z);
            Vec3 carrier = feet.subtract(ridingOffset(passenger));
            return clear(level, passenger, passenger.getLocalBoundsForPose(Pose.STANDING).move(feet))
                    && clear(level, monkey, monkeyBoxAt(carrier)) ? feet : null;
        }
        return null;
    }

    private void flyTo(ServerLevel level, Vec3 at, @Nullable LivingEntity passenger) {
        Vec3 movement = at.subtract(monkey.position());
        AABB corridor = monkey.getBoundingBox().expandTowards(movement);
        if (passenger != null) corridor = corridor.minmax(passengerBoxAt(passenger, monkey.position()).expandTowards(movement));
        if (!loaded(level, corridor)) {
            if (address.isEmpty()) finish();
            else returnHome();
            return;
        }
        Vec3 center = monkey.getBoundingBox().getCenter();
        boolean direct = !monkey.horizontalCollision && level.clip(new ClipContext(center, center.add(movement),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, monkey)).getType() == HitResult.Type.MISS;
        if (direct) {
            monkey.getNavigation().stop();
            monkey.getMoveControl().setWantedPosition(at.x, at.y, at.z, 1.0);
        } else if (monkey.getNavigation().isDone() || remaining % 10 == 0) {
            monkey.getNavigation().moveTo(at.x, at.y, at.z, 1.0);
        }
    }

    Vec3 limitMotion(ServerLevel level, LivingEntity passenger, Vec3 movement) {
        AABB start = passengerBoxAt(passenger, monkey.position());
        return loaded(level, start.expandTowards(movement))
                ? Entity.collideBoundingBox(passenger, movement, start, level, List.of()) : Vec3.ZERO;
    }

    private Vec3 ridingOffset(LivingEntity passenger) {
        return monkey.getPassengerRidingPosition(passenger).subtract(monkey.position())
                .subtract(passenger.getVehicleAttachmentPoint(monkey));
    }

    private AABB monkeyBoxAt(Vec3 at) {
        return monkey.getBoundingBox().move(at.subtract(monkey.position()));
    }

    private AABB passengerBoxAt(LivingEntity passenger, Vec3 at) {
        return passenger.getLocalBoundsForPose(Pose.STANDING).move(at.add(ridingOffset(passenger)));
    }

    private static boolean clear(ServerLevel level, Entity entity, AABB area) {
        return area.minY >= level.getMinY() && area.maxY <= level.getMaxY() + 1
                && level.getWorldBorder().isWithinBounds(area) && loaded(level, area) && level.noBlockCollision(entity, area);
    }

    private static boolean loaded(ServerLevel level, AABB area) {
        return level.hasChunksAt(BlockPos.containing(area.minX, area.minY, area.minZ), BlockPos.containing(area.maxX, area.maxY, area.maxZ));
    }

    Vec3 dismountPosition(LivingEntity passenger) {
        return landing != null ? landing : monkey.position().add(ridingOffset(passenger));
    }

    private void returnHome() {
        address = ItemStack.EMPTY;
        remaining = LEG_TICKS;
        monkey.getNavigation().stop();
    }

    void finish() {
        var passenger = monkey.getFirstPassenger();
        if (passenger != null) {
            monkey.positionRider(passenger);
            passenger.stopRiding();
        }
        clearRoute();
        monkey.getNavigation().stop();
        monkey.setDeltaMovement(Vec3.ZERO);
        monkey.setNoGravity(false);
        monkey.setOrderedToSit(true);
        monkey.setInSittingPose(true);
    }

    private void clearRoute() {
        home = null;
        dimension = null;
        address = ItemStack.EMPTY;
        rider = null;
        landing = null;
        restoreTicks = 0;
    }

    void save(ValueOutput output) {
        if (home == null || dimension == null) return;
        output.store("TransportHome", Vec3.CODEC, home);
        output.store("TransportDimension", Level.RESOURCE_KEY_CODEC, dimension);
        if (!address.isEmpty()) output.store("TransportAddress", ItemStack.CODEC, address);
        if (rider != null) output.store("TransportRider", UUIDUtil.CODEC, rider);
        output.putInt("TransportTicks", remaining);
    }

    void load(ValueInput input) {
        clearRoute();
        home = input.read("TransportHome", Vec3.CODEC).orElse(null);
        dimension = input.read("TransportDimension", Level.RESOURCE_KEY_CODEC).orElse(monkey.level().dimension());
        address = input.read("TransportAddress", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        rider = input.read("TransportRider", UUIDUtil.CODEC).orElse(null);
        remaining = input.getIntOr("TransportTicks", LEG_TICKS);
        restoreTicks = rider == null ? 0 : 20;
    }
}
