package com.witcheryport.block.entity;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.BrazierBlock;
import com.witcheryport.brewing.BrazierRecipes;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The brazier (legacy {@code TileEntityBrazier}): three ingredient slots and a fourth that holds the wood ash once it is
 * lit. While a recipe burns it draws one power a tick from an altar within range; ingredients that make no recipe go out
 * in a puff of smoke. Hoppers can feed the three ingredient slots, one item each, but take nothing out.
 */
public class BrazierBlockEntity extends BlockEntity implements WorldlyContainer {
    public static final int SLOT_ASH = 3;
    private static final int[] INPUTS = {0, 1, 2};
    private static final float POWER_PER_TICK = 1.0F;

    private NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);
    private int cookTime;
    private int powerLevel;
    private long storage;
    private long ticks;

    public BrazierBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.BRAZIER.get(), pos, state);
    }

    public boolean isBurning() {
        return items.stream().noneMatch(ItemStack::isEmpty);
    }

    public boolean hasIngredients() {
        return getIngredientCount() > 0;
    }

    public int getIngredientCount() {
        int count = 0;
        for (int slot = 0; slot < SLOT_ASH; slot++) {
            count += items.get(slot).isEmpty() ? 0 : 1;
        }
        return count;
    }

    public int getCookTime() {
        return cookTime;
    }

    public boolean isPowered() {
        return powerLevel > 0;
    }

    public List<ItemStack> ingredients() {
        return items.subList(0, SLOT_ASH);
    }

    /** Lights the brazier (flint and steel, a redstone pulse, a fire symbol): needs at least one ingredient. */
    public boolean ignite() {
        if (!hasIngredients() || !items.get(SLOT_ASH).isEmpty()) {
            return false;
        }
        setItem(SLOT_ASH, new ItemStack(WitcheryItems.ALL.get("ingredient_ashwood").get()));
        return true;
    }

    /** Puts one of the held item into the first free ingredient slot. */
    public boolean addIngredient(ItemStack stack) {
        if (stack.isEmpty() || isBurning()) {
            return false;
        }
        for (int slot = 0; slot < SLOT_ASH; slot++) {
            if (items.get(slot).isEmpty()) {
                setItem(slot, stack.copyWithCount(1));
                return true;
            }
        }
        return false;
    }

    /** Douses the brazier: everything in it is lost. */
    public void reset() {
        items.clear();
        cookTime = 0;
        storage = 0;
        setChanged();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BrazierBlockEntity brazier) {
        ServerLevel server = (ServerLevel) level;
        brazier.ticks++;
        boolean powered = brazier.powerLevel > 0;
        boolean update = false;
        BrazierRecipes.Recipe recipe = BrazierRecipes.find(brazier.ingredients());
        boolean lit = !brazier.items.get(SLOT_ASH).isEmpty();
        if (recipe != null && lit) {
            boolean hasSource = !PowerSources.inRange(level, pos).isEmpty();
            brazier.powerLevel = recipe.needsPower() && !hasSource ? 0 : 1;
            if (recipe.needsPower() && (!hasSource || !PowerSources.consume(level, pos, POWER_PER_TICK))) {
                brazier.powerLevel = 0;
                update = powered != brazier.powerLevel > 0;
            } else {
                update = brazier.cookTime == 0;
                brazier.cookTime++;
                if (brazier.cookTime >= recipe.burnTicks + brazier.storage * 400L) {
                    brazier.cookTime = 0;
                    brazier.storage = 0;
                    recipe.onBurnt(server, pos, brazier.ticks, brazier);
                    for (int slot = 0; slot < SLOT_ASH; slot++) {
                        brazier.items.set(slot, ItemStack.EMPTY);
                    }
                    update = true;
                } else {
                    brazier.storage += recipe.onBurning(server, pos, brazier.ticks, brazier);
                }
                update |= powered != brazier.powerLevel > 0;
            }
        } else {
            if (lit) {
                brazier.items.clear();
                brazier.storage = 0;
                BrazierRecipes.particles(server, ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 0.5, 0.5, 8);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F);
                update = true;
            }
            if (brazier.ticks % 40 == 0) {
                brazier.powerLevel = PowerSources.inRange(level, pos).isEmpty() ? 0 : 1;
            }
            update |= brazier.cookTime > 0 || powered != brazier.powerLevel > 0;
            brazier.cookTime = 0;
        }
        if (update) {
            brazier.setChanged();
        }
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            int ash = Math.min(getIngredientCount(), 3);
            if (state.hasProperty(BrazierBlock.ASH) && state.getValue(BrazierBlock.ASH) != ash) {
                level.setBlock(worldPosition, state.setValue(BrazierBlock.ASH, ash), 3);
            }
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** A burning brazier leaves only its ash behind; a cold one gives back what was put in. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level == null) {
            return;
        }
        if (isBurning()) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(WitcheryItems.ALL.get("ingredient_ashwood").get()));
        } else {
            Containers.dropContents(level, pos, this);
        }
    }

    // --- Container ---

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        setItem(slot, stack, false);
    }

    @Override
    public void setItem(int slot, ItemStack stack, boolean insideTransaction) {
        items.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        if (!insideTransaction) setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot != SLOT_ASH && stack.getCount() == 1 && items.get(slot).isEmpty();
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return INPUTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return false;
    }

    // --- persistence and sync ---

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("CookTime", cookTime);
        output.putInt("PowerLevel", powerLevel);
        output.putLong("PowerStorage", storage);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(4, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        cookTime = input.getIntOr("CookTime", 0);
        powerLevel = input.getIntOr("PowerLevel", 0);
        storage = input.getLongOr("PowerStorage", 0L);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }
}
