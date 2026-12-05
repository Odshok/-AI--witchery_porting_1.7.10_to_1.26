package com.witcheryport.block.entity;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.TrapBlock;
import com.witcheryport.entity.Werewolves;
import com.witcheryport.entity.Wolfman;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class TrapBlockEntity extends BlockEntity {
    private @Nullable UUID owner;
    private @Nullable UUID luredWolf;
    private long armedAt = -21;
    private boolean baitSeen;

    public TrapBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.TRAP.get(), pos, state);
    }

    public void setOwner(UUID id) {
        owner = id;
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    public boolean concealedFrom(@Nullable UUID viewer) {
        return getBlockState().getBlock() instanceof TrapBlock.Bear && !getBlockState().getValue(TrapBlock.SPRUNG)
                && owner != null && !owner.equals(viewer);
    }

    public void arm(long now) {
        armedAt = now;
        baitSeen = false;
        setChanged();
    }

    public boolean canSpring(long now) {
        return now - armedAt > 20;
    }

    public boolean lured(Wolfman wolf) {
        return wolf.getUUID().equals(luredWolf);
    }

    /** Two successive bait checks on a full moon night draw one wolfman per trap. */
    public boolean updateLure(ServerLevel level) {
        if (luredWolf != null) return false;
        Vec3 center = Vec3.atCenterOf(worldPosition);
        boolean bait = level.getDifficulty() != Difficulty.PEACEFUL && Werewolves.isFullMoon(level, center) && hasBait(level, center);
        if (bait && baitSeen) {
            Wolfman wolf = spawn(level);
            if (wolf != null) {
                luredWolf = wolf.getUUID();
                setChanged();
                return false;
            }
        }
        if (baitSeen != bait) {
            baitSeen = bait;
            setChanged();
        }
        return true;
    }

    private boolean hasBait(ServerLevel level, Vec3 center) {
        boolean altar = false;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = worldPosition.relative(side);
            if (level.hasChunkAt(neighbor) && level.getBlockState(neighbor).is(WitcheryBlocks.ALL.get("wolfaltar").get())) {
                altar = true;
                break;
            }
        }
        return altar && !level.getEntitiesOfClass(Sheep.class, AABB.ofSize(center, 16, 16, 16),
                sheep -> sheep.isAlive() && sheep.isLeashed() && sheep.distanceToSqr(center) <= 64).isEmpty();
    }

    private @Nullable Wolfman spawn(ServerLevel level) {
        var random = level.getRandom();
        int dx = (random.nextBoolean() ? 1 : -1) * (16 + random.nextInt(17));
        int dz = (random.nextBoolean() ? 1 : -1) * (16 + random.nextInt(17));
        BlockPos at = worldPosition.offset(dx, 0, dz);
        if (!level.isPositionEntityTicking(at)) return null;
        while (!level.isEmptyBlock(at) && at.getY() < worldPosition.getY() + 8 && at.getY() < level.getMaxY()) at = at.above();
        while (at.getY() > level.getMinY() + 1 && level.isEmptyBlock(at.below())) at = at.below();
        if (!level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                || !level.isEmptyBlock(at) || !level.isEmptyBlock(at.above())) return null;
        var wolf = WitcheryEntities.WOLFMAN.get().create(level, EntitySpawnReason.TRIGGERED);
        if (wolf == null) return null;
        wolf.snapTo(Vec3.atBottomCenterOf(at));
        if (!level.noCollision(wolf) || !level.addFreshEntity(wolf)) return null;
        level.sendParticles(ParticleTypes.SMOKE, wolf.getX(), wolf.getY() + 0.5, wolf.getZ(), 16, 0.5, 0.6, 0.5, 0.01);
        level.playSound(null, at, Wolfman.SAY, SoundSource.HOSTILE, 1.0F, 1.0F);
        return wolf;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (owner != null) output.store("Owner", UUIDUtil.CODEC, owner);
        if (luredWolf != null) output.store("LuredWolf", UUIDUtil.CODEC, luredWolf);
        output.putLong("ArmedAt", armedAt);
        output.putBoolean("BaitSeen", baitSeen);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        owner = input.read("Owner", UUIDUtil.CODEC).orElse(null);
        luredWolf = input.read("LuredWolf", UUIDUtil.CODEC).orElse(null);
        armedAt = input.getLongOr("ArmedAt", -21);
        baitSeen = input.getBooleanOr("BaitSeen", false);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (owner != null) tag.store("Owner", UUIDUtil.CODEC, owner);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
