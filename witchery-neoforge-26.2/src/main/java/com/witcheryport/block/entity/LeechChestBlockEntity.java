package com.witcheryport.block.entity;

import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** An independent single chest with a standard inventory menu and sided automation. */
public final class LeechChestBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer, LidBlockEntity {
    private static final int SIZE = 27;
    private static final int OPEN_COUNT_EVENT = 1;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final List<BoundEntity> visitors = new ArrayList<>();
    private final Set<Player> viewers = new HashSet<>();
    private final ChestLidController lid = new ChestLidController();
    private int openCount;
    private boolean openCountChanged;
    private int lastComparator = -1;

    public LeechChestBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.LEECH_CHEST.get(), pos, state);
    }

    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override protected Component getDefaultName() { return getBlockState().getBlock().getName(); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        AbstractContainerMenu menu = ChestMenu.threeRows(id, inventory, this);
        if (level instanceof ServerLevel) recordVisit(inventory.player);
        return menu;
    }

    @Override public void startOpen(ContainerUser user) {
        if (level instanceof ServerLevel && !isRemoved() && user instanceof Player player && !player.isSpectator()
                && viewers.add(player)) {
            updateOpenCount(player);
        }
    }

    @Override public void stopOpen(ContainerUser user) {
        if (level instanceof ServerLevel && !isRemoved() && user instanceof Player player && viewers.remove(player)) {
            updateOpenCount(player);
        }
    }

    @Override public List<ContainerUser> getEntitiesWithContainerOpen() {
        return List.copyOf(viewers);
    }

    private boolean stillViewing(Player player) {
        return !player.isRemoved() && !player.isSpectator() && player.level() == level
                && player.containerMenu instanceof ChestMenu menu && menu.getContainer() == this && menu.stillValid(player);
    }

    private void updateOpenCount(Player player) {
        int previous = openCount;
        openCount = viewers.size();
        if (previous == openCount) return;
        lid.shouldBeOpen(openCount > 0);
        openCountChanged = true;
        var block = getBlockState().getBlock();
        level.updateNeighborsAt(worldPosition,block);
        level.updateNeighborsAt(worldPosition.below(),block);
        if (previous == 0) level.gameEvent(player,GameEvent.CONTAINER_OPEN,worldPosition);
        else if (openCount == 0) level.gameEvent(player,GameEvent.CONTAINER_CLOSE,worldPosition);
    }

    public int openCount() { return openCount; }

    @Override public float getOpenNess(float partialTick) {
        return lid.getOpenness(partialTick);
    }

    @Override public boolean triggerEvent(int event, int value) {
        if (event != OPEN_COUNT_EVENT) return super.triggerEvent(event,value);
        if (level != null && level.isClientSide()) {
            openCount = Math.max(0,value);
            lid.shouldBeOpen(openCount > 0);
        }
        return true;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, LeechChestBlockEntity chest) {
        if (!level.isClientSide()) {
            if (chest.viewers.removeIf(player -> !chest.stillViewing(player))) chest.updateOpenCount(null);
            // Send the final count once per tick. The block event queue deduplicates equal events,
            // so several opens and closes in the same tick must not enqueue intermediate counts.
            if (chest.openCountChanged || chest.openCount > 0 && level.getGameTime() % 5 == 0) {
                level.blockEvent(pos,state.getBlock(),OPEN_COUNT_EVENT,Math.min(chest.openCount,255));
                chest.openCountChanged = false;
            }
            if (level.getGameTime() % 5 == 0) {
                int comparator = chest.isEmpty() ? 0 : state.getAnalogOutputSignal(level,pos,Direction.NORTH);
                if (comparator != chest.lastComparator) {
                    chest.lastComparator = comparator;
                    level.updateNeighbourForOutputSignal(pos,state.getBlock());
                }
            }
        }
        float previous = chest.lid.getOpenness(1);
        chest.lid.tickLid();
        if (!level.isClientSide()) {
            float current = chest.lid.getOpenness(1);
            if (previous == 0 && current > 0) playLidSound(level,pos,SoundEvents.CHEST_OPEN);
            else if (previous >= 0.5F && current < 0.5F) playLidSound(level,pos,SoundEvents.CHEST_CLOSE);
        }
    }

    private static void playLidSound(Level level, BlockPos pos, SoundEvent sound) {
        level.playSound(null,pos,sound,SoundSource.BLOCKS,0.5F,0.9F + level.getRandom().nextFloat()*0.1F);
    }

    private void recordVisit(Player player) {
        BoundEntity visitor = new BoundEntity(player.getUUID(), player.getName().getString());
        for (int i = 0; i < visitors.size(); i++) {
            if (visitors.get(i).id().equals(visitor.id())) {
                if (!visitors.get(i).equals(visitor)) {
                    visitors.set(i, visitor);
                    setChanged();
                }
                return;
            }
        }
        if (visitors.size() == 3) visitors.removeFirst();
        visitors.add(visitor);
        setChanged();
    }

    /** Select and consume the most recent other visitor in this world. */
    public ServerPlayer takeTaglock(ServerLevel level, Player user) {
        List<String> missing = new ArrayList<>();
        for (int i = visitors.size() - 1; i >= 0; i--) {
            BoundEntity visitor = visitors.get(i);
            if (visitor.id().equals(user.getUUID())) continue;
            ServerPlayer target = level.getPlayerByUUID(visitor.id()) instanceof ServerPlayer player ? player : null;
            if (target != null && !target.isRemoved()) {
                if (!com.witcheryport.item.Taglocks.allowCollection(level, user, target)) return null;
                visitors.remove(i);
                setChanged();
                return target;
            }
            missing.add(visitor.name());
        }
        if (!missing.isEmpty()) {
            user.sendOverlayMessage(Component.translatable("tile.witcheryLeechChest.playernotloggedin", String.join(" ", missing)));
        } else if (visitors.size() == 1) {
            user.sendOverlayMessage(Component.translatable("tile.witcheryLeechChest.onlyowntaglock"));
        }
        return null;
    }
    @Override public int[] getSlotsForFace(Direction side) {
        return java.util.stream.IntStream.range(0, SIZE).toArray();
    }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return true; }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return true; }

    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        visitors.clear();
        visitors.addAll(input.read("visitors", WitcheryComponents.LEECH_VISITORS_CODEC).orElse(List.of()));
    }
    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        if (!visitors.isEmpty()) output.store("visitors", WitcheryComponents.LEECH_VISITORS_CODEC, List.copyOf(visitors));
    }

    @Override protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        visitors.clear();
        visitors.addAll(components.getOrDefault(WitcheryComponents.LEECH_VISITORS.get(), List.of()));
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!visitors.isEmpty()) components.set(WitcheryComponents.LEECH_VISITORS.get(), List.copyOf(visitors));
    }
}
