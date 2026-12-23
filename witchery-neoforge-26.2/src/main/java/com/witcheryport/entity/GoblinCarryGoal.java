package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A leashed goblin uses its normal navigation and one equipment slot for deliveries. */
final class GoblinCarryGoal extends Goal {
    private static final int RANGE = 24;
    private static final int SEARCH_INTERVAL = 15;
    private final Goblin goblin;
    private @Nullable ItemEntity item;
    private @Nullable BlockPos destination;
    private @Nullable Path path;
    private long nextSearch;
    private long nextPath;
    private long deadline;

    GoblinCarryGoal(Goblin goblin) {
        this.goblin = goblin;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean isTool(ItemStack stack) {
        return stack.has(DataComponents.TOOL) || stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES)
                || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES) || stack.is(ItemTags.SWORDS);
    }

    private boolean eligible() {
        return goblin.isAlive() && !goblin.isBaby() && goblin.isLeashed() && !goblin.isTrading()
                && !isTool(goblin.getMainHandItem()) && goblin.level() instanceof ServerLevel;
    }

    @Override
    public boolean canUse() {
        if (!eligible() || goblin.level().getGameTime() < nextSearch) return false;
        nextSearch = goblin.level().getGameTime() + SEARCH_INTERVAL;
        ServerLevel level = (ServerLevel)goblin.level();
        item = null;
        destination = null;
        path = null;
        if (goblin.getMainHandItem().isEmpty()) findItem(level);
        else findStorage(level);
        return item != null || destination != null;
    }

    private void findItem(ServerLevel level) {
        var candidates = level.getEntitiesOfClass(ItemEntity.class, searchBox(RANGE), this::availableItem);
        candidates.sort(Comparator.comparingDouble(goblin::distanceToSqr));
        for (ItemEntity candidate : candidates) {
            Path route = reachable(candidate.blockPosition());
            if (route != null) {
                item = candidate;
                path = route;
                return;
            }
        }
    }

    private void findStorage(ServerLevel level) {
        BlockPos origin = goblin.blockPosition();
        var positions = new ArrayList<BlockPos>();
        for (int x = (origin.getX() - RANGE) >> 4; x <= (origin.getX() + RANGE) >> 4; x++) {
            for (int z = (origin.getZ() - RANGE) >> 4; z <= (origin.getZ() + RANGE) >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (!entry.getValue().isRemoved() && entry.getValue() instanceof Container inventory
                            && inventory.getContainerSize() >= 27 && goblin.distanceToSqr(Vec3.atCenterOf(pos)) <= RANGE * RANGE
                            && withinLeash(pos)) positions.add(pos);
                }
            }
        }
        positions.sort(Comparator.comparingDouble(pos -> goblin.distanceToSqr(Vec3.atCenterOf(pos))));
        for (BlockPos pos : positions) {
            Container inventory = storage(level, pos);
            if (inventory == null || !hasSpace(inventory, goblin.getMainHandItem())) continue;
            Path route = reachable(pos);
            if (route != null) {
                destination = pos;
                path = route;
                return;
            }
        }
    }

    private @Nullable Path reachable(BlockPos pos) {
        if (!withinLeash(pos) || !goblin.level().hasChunkAt(pos)) return null;
        Path route = goblin.getNavigation().createPath(pos, 1);
        return route != null && route.canReach() ? route : null;
    }

    private boolean withinLeash(BlockPos pos) {
        var holder = goblin.getLeashHolder();
        return holder != null && holder.distanceToSqr(Vec3.atCenterOf(pos)) < Math.pow(goblin.leashSnapDistance() - 1, 2);
    }

    private AABB searchBox(double radius) {
        return new AABB(goblin.getX() - radius, goblin.getY() - radius, goblin.getZ() - radius,
                goblin.getX() + radius, goblin.getY() + radius, goblin.getZ() + radius);
    }

    private boolean availableItem(ItemEntity candidate) {
        return candidate.isAlive() && !candidate.getItem().isEmpty() && withinLeash(candidate.blockPosition())
                && goblin.level().hasChunkAt(candidate.blockPosition()) && searchBox(RANGE).intersects(candidate.getBoundingBox());
    }

    @Override
    public void start() {
        goblin.setWorking(true);
        goblin.getNavigation().moveTo(path, 0.6);
        nextPath = goblin.level().getGameTime() + 10;
        deadline = goblin.level().getGameTime() + 240;
    }

    @Override
    public boolean canContinueToUse() {
        if (!eligible() || goblin.level().getGameTime() >= deadline) return false;
        if (item != null) return goblin.getMainHandItem().isEmpty() && availableItem(item);
        return destination != null && !goblin.getMainHandItem().isEmpty() && withinLeash(destination)
                && goblin.level().hasChunkAt(destination) && goblin.distanceToSqr(Vec3.atCenterOf(destination)) <= RANGE * RANGE;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel)goblin.level();
        if (item != null) {
            if (!availableItem(item) || !goblin.getMainHandItem().isEmpty()) { item = null; return; }
            goblin.getLookControl().setLookAt(item);
            if (searchBox(1.5).intersects(item.getBoundingBox())) {
                goblin.holdCargo(item.getItem().copy());
                item.discard();
                item = null;
                return;
            }
            updatePath(item.blockPosition());
        } else if (destination != null) {
            Container inventory = storage(level, destination);
            if (inventory == null || !hasSpace(inventory, goblin.getMainHandItem())) { destination = null; return; }
            goblin.getLookControl().setLookAt(destination.getX() + .5, destination.getY() + .5, destination.getZ() + .5);
            if (goblin.distanceToSqr(Vec3.atCenterOf(destination)) <= 6.25) {
                ItemStack remainder = goblin.getMainHandItem().copy();
                insert(inventory, remainder);
                goblin.holdCargo(remainder);
                destination = null;
                return;
            }
            updatePath(destination);
        }
    }

    private void updatePath(BlockPos target) {
        if (goblin.level().getGameTime() < nextPath) return;
        nextPath = goblin.level().getGameTime() + 10;
        if (!goblin.getNavigation().isDone() && path != null && path.getTarget().equals(target)) return;
        path = reachable(target);
        if (path == null) {
            item = null;
            destination = null;
        } else goblin.getNavigation().moveTo(path, 0.6);
    }

    @Override
    public void stop() {
        goblin.getNavigation().stop();
        goblin.setWorking(false);
        item = null;
        destination = null;
        path = null;
    }

    private static @Nullable Container storage(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof Container inventory) || inventory.getContainerSize() < 27) return null;
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chest) {
            if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE && !level.hasChunkAt(ChestBlock.getConnectedBlockPos(pos, state))) return null;
            return ChestBlock.getContainer(chest, state, level, pos, false);
        }
        return inventory;
    }

    private static boolean hasSpace(Container inventory, ItemStack cargo) {
        if (cargo.isEmpty()) return false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) if (capacity(inventory, slot, cargo) > 0) return true;
        return false;
    }

    private static int capacity(Container inventory, int slot, ItemStack cargo) {
        if (!inventory.canPlaceItem(slot, cargo)) return 0;
        ItemStack existing = inventory.getItem(slot);
        if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, cargo)) return 0;
        return Math.max(0, inventory.getMaxStackSize(cargo) - existing.getCount());
    }

    private static void insert(Container inventory, ItemStack cargo) {
        // Merge compatible stacks before occupying empty slots, preserving all components.
        for (boolean emptySlot : new boolean[]{false, true}) {
            for (int slot = 0; slot < inventory.getContainerSize() && !cargo.isEmpty(); slot++) {
                ItemStack existing = inventory.getItem(slot);
                if (existing.isEmpty() != emptySlot) continue;
                int count = Math.min(cargo.getCount(), capacity(inventory, slot, cargo));
                if (count == 0) continue;
                inventory.setItem(slot, cargo.copyWithCount(existing.getCount() + count));
                cargo.shrink(count);
            }
        }
        inventory.setChanged();
    }
}
