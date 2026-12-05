package com.witcheryport.block.entity;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.witcheryport.power.NaturePower;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.witcheryport.block.AltarBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * One block of the six-block altar. The first block found when the multiblock is assembled becomes the core,
 * which gathers power from nature blocks in range and is scaled by the artefacts placed on the altar.
 */
public class AltarBlockEntity extends BlockEntity {
    public static final int SCAN_DISTANCE = 14;
    public static final int ELEMENTS_IN_COMPLETE_ALTAR = 6;
    /** artefact name per mask bit (bit i = ARTEFACT_BITS[i]); also the lang key suffix of the altar screen */
    public static final String[] ARTEFACT_BITS = {"skeleton_skull", "wither_skull", "player_head", "candelabra", "torch", "chalice", "infinity_egg", "pentacle", "arthana", "mystic_branch"};

    private BlockPos core;
    private float power;
    private float maxPower;
    private int powerScale = 1;
    private int rechargeScale = 1;
    private int rangeScale = 1;
    private int enhancementLevel;
    /** bit per artefact currently on the altar, see {@link #ARTEFACT_BITS}; synced for the altar screen */
    private int artefactMask;
    private long ticks;
    private long lastPowerUpdate;

    public AltarBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.ALTAR.get(), pos, state);
    }

    public boolean isCore() {
        return core != null && core.equals(worldPosition);
    }

    /** For the self tests: makes this block a lone core holding {@code amount} power, whatever nature grows around it. */
    public void chargeForTest(float amount) {
        setCore(worldPosition);
        power = amount;
        setChanged();
    }

    public boolean isValid() {
        return core != null;
    }

    public float getRange() {
        return 16.0F * rangeScale;
    }

    public int getEnhancementLevel() {
        return enhancementLevel;
    }

    public float getPower() {
        return power;
    }

    public float getMaxPower() {
        return maxPower * powerScale;
    }

    public boolean hasArtefact(int bit) {
        return (artefactMask & (1 << bit)) != 0;
    }

    public int getPowerScale() {
        return powerScale;
    }

    public int getRechargeScale() {
        return rechargeScale;
    }

    /** The altar block entity holding the power for this block's multiblock, or null. */
    public AltarBlockEntity getCoreEntity() {
        if (core != null && level != null && level.getBlockEntity(core) instanceof AltarBlockEntity altar) {
            return altar;
        }
        return null;
    }

    public boolean consumePower(float required) {
        AltarBlockEntity coreEntity = getCoreEntity();
        if (coreEntity == null || level == null || level.isClientSide() || coreEntity.power < required) {
            return false;
        }
        coreEntity.power -= required;
        coreEntity.setChanged();
        coreEntity.syncToClient();
        return true;
    }

    public void setCore(BlockPos newCore) {
        this.core = newCore;
        if (level == null || level.isClientSide()) {
            return;
        }
        // joined altar blocks are drawn with the red textures
        BlockState current = getBlockState();
        if (current.hasProperty(AltarBlock.JOINED) && current.getValue(AltarBlock.JOINED) != (newCore != null)) {
            level.setBlock(worldPosition, current.setValue(AltarBlock.JOINED, newCore != null), 2);
        }
        if (isCore()) {
            PowerSources.register(level, worldPosition);
            updateArtefacts();
            updatePower(false);
        } else {
            // only the core holds power; a block that stops being the core starts over if it becomes one again
            PowerSources.remove(level, worldPosition);
            power = 0;
            maxPower = 0;
            powerScale = 1;
            rechargeScale = 1;
            rangeScale = 1;
            enhancementLevel = 0;
            artefactMask = 0;
        }
        setChanged();
        syncToClient();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide()) {
            PowerSources.remove(level, worldPosition);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide() && isCore()) {
            PowerSources.register(level, worldPosition);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AltarBlockEntity altar) {
        altar.ticks++;
        if (!altar.isCore() || altar.ticks % 20 != 0) {
            return;
        }
        if (altar.ticks % 200 == 0) {
            altar.updateArtefacts();
            altar.updatePower(true);
        }
        float max = altar.getMaxPower();
        if (altar.power < max) {
            altar.power = (int) Math.min(altar.power + 10.0F * altar.rechargeScale, max);
            altar.setChanged();
            altar.syncToClient();
        } else if (altar.power > max) {
            altar.power = max;
            altar.setChanged();
            altar.syncToClient();
        }
    }

    /** Re-reads the artefacts above every altar block; applies to the core only. */
    public void updateArtefacts() {
        if (level == null || level.isClientSide() || !isCore()) {
            return;
        }
        Block altarBlock = WitcheryBlocks.ALL.get("altar").get();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> toVisit = new ArrayDeque<>();
        toVisit.add(worldPosition);
        boolean head = false;
        boolean candle = false;
        boolean cup = false;
        boolean infinity = false;
        boolean knife = false;
        boolean wand = false;
        boolean pentacle = false;
        int newMask = 0;
        int newPower = 1;
        int newRecharge = 1;
        int newRange = 1;
        int newEnhancement = 0;

        while (!toVisit.isEmpty()) {
            BlockPos pos = toVisit.poll();
            if (!visited.add(pos)) {
                continue;
            }
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(dir);
                if (!visited.contains(next) && level.getBlockState(next).is(altarBlock)) {
                    toVisit.add(next);
                }
            }
            Block above = level.getBlockState(pos.above()).getBlock();
            if (!head && above == Blocks.SKELETON_SKULL) {
                newRecharge += 1;
                newPower += 1;
                head = true;
                newMask |= 1;
            } else if (!head && above == Blocks.WITHER_SKELETON_SKULL) {
                newRecharge += 2;
                newPower += 2;
                head = true;
                newMask |= 1 << 1;
            } else if (!head && above == Blocks.PLAYER_HEAD) {
                newRecharge += 3;
                newPower += 3;
                head = true;
                newMask |= 1 << 2;
            } else if (!candle && above == WitcheryBlocks.ALL.get("candelabra").get()) {
                candle = true;
                newMask |= 1 << 3;
                newRecharge += 2;
            } else if (!candle && above == Blocks.TORCH) {
                candle = true;
                newMask |= 1 << 4;
                newRecharge += 1;
            } else if (!cup && above == WitcheryBlocks.ALL.get("chalice").get()) {
                cup = true;
                newMask |= 1 << 5;
                newPower += level.getBlockState(pos.above()).getValue(com.witcheryport.block.AltarDecorBlock.FILLED) ? 2 : 1;
            } else if (!infinity && above == WitcheryBlocks.ALL.get("infinityegg").get()) {
                infinity = true;
                newMask |= 1 << 6;
            } else if (above == WitcheryBlocks.ALL.get("placeditem").get()
                    && level.getBlockEntity(pos.above()) instanceof PlacedItemBlockEntity placed) {
                ItemStack laid = placed.getStack();
                if (!knife && laid.is(WitcheryItems.ALL.get("arthana").get())) {
                    knife = true;
                    newMask |= 1 << 8;
                    newRange++;
                } else if (!wand && laid.is(WitcheryItems.ALL.get("mysticbranch").get())) {
                    wand = true;
                    newMask |= 1 << 9;
                    newEnhancement++;
                } else if (!pentacle && laid.is(WitcheryItems.ALL.get("ingredient_pentacle").get())) {
                    pentacle = true;
                    newMask |= 1 << 7;
                }
            }
        }
        if (pentacle) {
            newRecharge *= 2;
        }
        if (infinity) {
            newRecharge *= 10;
            newPower *= 10;
        }
        if (newRecharge != rechargeScale || newPower != powerScale || newRange != rangeScale || newEnhancement != enhancementLevel || newMask != artefactMask) {
            rechargeScale = newRecharge;
            powerScale = newPower;
            rangeScale = newRange;
            enhancementLevel = newEnhancement;
            artefactMask = newMask;
            setChanged();
            syncToClient();
        }
    }

    /** Re-counts nature blocks within range and updates the altar's maximum power. */
    public void updatePower(boolean throttle) {
        if (level == null || level.isClientSide() || !isCore()) {
            return;
        }
        if (throttle && ticks - lastPowerUpdate > 0 && ticks - lastPowerUpdate <= 100) {
            return;
        }
        lastPowerUpdate = ticks;
        Map<NaturePower.Rule, Integer> counts = new HashMap<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = worldPosition.getY() - SCAN_DISTANCE; y <= worldPosition.getY() + SCAN_DISTANCE; y++) {
            for (int z = worldPosition.getZ() - SCAN_DISTANCE; z <= worldPosition.getZ() + SCAN_DISTANCE; z++) {
                for (int x = worldPosition.getX() - SCAN_DISTANCE; x <= worldPosition.getX() + SCAN_DISTANCE; x++) {
                    BlockState state = level.getBlockState(cursor.set(x, y, z));
                    if (state.isAir()) {
                        continue;
                    }
                    NaturePower.Rule rule = NaturePower.rule(state);
                    if (rule != null) {
                        counts.merge(rule, 1, Integer::sum);
                    }
                }
            }
        }
        float newMax = 0;
        for (Map.Entry<NaturePower.Rule, Integer> entry : counts.entrySet()) {
            newMax += NaturePower.power(entry.getKey(), entry.getValue());
        }
        if (newMax != maxPower) {
            maxPower = newMax;
            setChanged();
            syncToClient();
        }
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (core != null) {
            output.putLong("Core", core.asLong());
        }
        output.putFloat("Power", power);
        output.putFloat("MaxPower", maxPower);
        output.putInt("PowerScale", powerScale);
        output.putInt("RechargeScale", rechargeScale);
        output.putInt("RangeScale", rangeScale);
        output.putInt("EnhancementLevel", enhancementLevel);
        output.putInt("Artefacts", artefactMask);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        long coreLong = input.getLongOr("Core", Long.MIN_VALUE);
        core = coreLong == Long.MIN_VALUE ? null : BlockPos.of(coreLong);
        power = input.getFloatOr("Power", 0.0F);
        maxPower = input.getFloatOr("MaxPower", 0.0F);
        powerScale = input.getIntOr("PowerScale", 1);
        rechargeScale = input.getIntOr("RechargeScale", 1);
        rangeScale = input.getIntOr("RangeScale", 1);
        enhancementLevel = input.getIntOr("EnhancementLevel", 0);
        artefactMask = input.getIntOr("Artefacts", 0);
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
