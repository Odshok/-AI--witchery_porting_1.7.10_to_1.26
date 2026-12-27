package com.witcheryport.block.entity;

import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.worldgen.VillageWallConstruction;
import com.witcheryport.worldgen.VillageWallSelection;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The generation marker owns the wall job and its progress. */
public final class WallGeneratorBlockEntity extends BlockEntity {
    private static final int BUILD_DELAY = 40;
    private static final int EMPTY_TIMEOUT = 1000;
    private VillageWallSelection.Job job;
    private VillageWallConstruction construction;
    private int age;

    public WallGeneratorBlockEntity(BlockPos pos, BlockState state) { super(WitcheryBlockEntities.WALL_GENERATOR.get(), pos, state); }
    public VillageWallSelection.Job job() { return job; }
    public String status() { return job == null ? "uninitialized" : construction == null ? "pending" : "building"; }
    public int activeTicks() { return age; }
    public VillageWallConstruction.Status progress() { return construction == null ? null : construction.status(); }

    public boolean initialize(VillageWallSelection.Job value) {
        if (job != null) return false;
        job = Objects.requireNonNull(value);
        age = 0;
        setChanged();
        return true;
    }

    public void tick(ServerLevel level) {
        if (job == null) {
            if (++age > EMPTY_TIMEOUT) level.removeBlock(worldPosition, false);
            else setChanged();
            return;
        }
        if (age <= BUILD_DELAY) {
            age++;
            setChanged();
            if (age <= BUILD_DELAY) return;
        }
        if (construction == null) {
            try {
                construction = new VillageWallConstruction(job, worldPosition, null);
            } catch (IllegalArgumentException invalid) {
                // A stale or malformed job has no usable footprint.
                job = null;
                setChanged();
                return;
            }
        }
        switch (construction.tick(level)) {
            case CHANGED -> setChanged();
            case COMPLETE -> level.removeBlock(worldPosition, false);
            case WAITING -> { }
        }
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("Age", age);
        if (job != null) out.store("Job", VillageWallSelection.Job.CODEC, job);
        if (construction != null) construction.save(out.child("Construction"));
    }

    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        job = in.read("Job", VillageWallSelection.Job.CODEC).orElse(null);
        age = in.getIntOr("Age", 0);
        construction = null;
        if (job != null) {
            try {
                var saved = in.child("Construction");
                if (saved.isPresent()) construction = new VillageWallConstruction(job, worldPosition, saved.get());
            } catch (IllegalArgumentException invalid) {
                job = null;
            }
        }
    }
}
