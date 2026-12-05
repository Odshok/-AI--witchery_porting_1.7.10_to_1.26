package com.witcheryport.block;

import java.util.List;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * A Witchery herb (legacy BlockWitchCrop). Growth stops at its own legacy stage count (4 for most herbs, 5 for garlic,
 * 7 for wolfsbane); the age property still runs 0-7 so the block states line up with the models.
 * <ul>
 * <li>Herbs grow on farmland only (legacy also took grass and dirt), with the legacy growth rate; the artichoke is a water
 * plant and floats on still water like a lily pad.</li>
 * <li>Bone meal adds 2 to the last stage, or a single stage for mindrake and wolfsbane.</li>
 * <li>Ripe wormwood grows a second wormwood on top of itself.</li>
 * <li>Breaking a ripe mandrake (not in peaceful) wakes it as a mandrake mob instead of dropping it: 9 in 10 by day,
 * 1 in 10 by night.</li>
 * </ul>
 */
public class WitchCropBlock extends CropBlock {
    public static final MapCodec<WitchCropBlock> CODEC = simpleCodec(properties -> new WitchCropBlock(properties, 7, false, true));

    private final int maxAge;
    private final boolean waterPlant;
    private final boolean canFertilize;

    public WitchCropBlock(Properties properties, int maxAge, boolean waterPlant, boolean canFertilize) {
        super(properties);
        this.maxAge = maxAge;
        this.waterPlant = waterPlant;
        this.canFertilize = canFertilize;
    }

    @Override
    public MapCodec<? extends CropBlock> codec() {
        return CODEC;
    }

    @Override
    public int getMaxAge() {
        return maxAge;
    }

    private boolean is(String name) {
        return this == WitcheryBlocks.ALL.get(name).get();
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        if (waterPlant) {
            return (level.getFluidState(pos).is(FluidTags.SUPPORTS_LILY_PAD) || state.is(BlockTags.SUPPORTS_LILY_PAD))
                    && level.getFluidState(pos.above()).is(Fluids.EMPTY);
        }
        // DEVIATION (user request): legacy also took grass and dirt; here herbs need tilled farmland like vanilla crops.
        // Only the wormwood stands on itself (the second wormwood its ripe plant grows on top).
        return state.is(Blocks.FARMLAND) || is("wormwood") && state.is(this);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !isMaxAge(state) || is("wormwood");
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.isAreaLoaded(pos, 1) || level.getRawBrightness(pos.above(), 0) < 9) {
            return;
        }
        int age = getAge(state);
        if (age < getMaxAge()) {
            float rate = growthRate(level, pos);
            if (net.neoforged.neoforge.common.CommonHooks.canCropGrow(level, pos, state, random.nextInt((int) (25.0F / rate) + 1) == 0)) {
                level.setBlock(pos, getStateForAge(age + 1), Block.UPDATE_CLIENTS);
                net.neoforged.neoforge.common.CommonHooks.fireCropGrowPost(level, pos, state);
            }
        } else if (is("wormwood") && !level.getBlockState(pos.below()).is(this) && level.isEmptyBlock(pos.above())) {
            level.setBlock(pos.above(), defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** Legacy getGrowthRate: soil this herb can stand on counts, moist farmland triple; crowding halves it; mindrake is slower. */
    private float growthRate(ServerLevel level, BlockPos pos) {
        float rate = 1.0F;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos soil = pos.offset(dx, -1, dz);
                BlockState soilState = level.getBlockState(soil);
                float part = 0.0F;
                if (mayPlaceOn(soilState, level, soil)) {
                    part = soilState.isFertile(level, soil) ? 3.0F : 1.0F;
                }
                rate += dx != 0 || dz != 0 ? part / 4.0F : part;
            }
        }
        boolean alongX = level.getBlockState(pos.west()).is(this) || level.getBlockState(pos.east()).is(this);
        boolean alongZ = level.getBlockState(pos.north()).is(this) || level.getBlockState(pos.south()).is(this);
        boolean diagonal = level.getBlockState(pos.north().west()).is(this) || level.getBlockState(pos.north().east()).is(this)
                || level.getBlockState(pos.south().east()).is(this) || level.getBlockState(pos.south().west()).is(this);
        if (diagonal || alongX && alongZ) {
            rate /= 2.0F;
        }
        return is("mindrake") ? rate / 1.5F : rate;
    }

    @Override
    protected int getBonemealAgeIncrease(Level level) {
        return canFertilize ? Mth.nextInt(level.getRandom(), 2, getMaxAge()) : 1;
    }

    @Override
    protected ItemLike getBaseSeedId() {
        // picking the herb gives its seeds (the plain block item of the crop is not the one that plants it in survival)
        Item seed = com.witcheryport.registry.WitcheryItems.seedOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(this).getPath());
        return seed != null ? seed : this;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (is("mandrake") && isMaxAge(state) && wakeMandrake(params.getLevel(), params.getParameter(LootContextParams.ORIGIN))) {
            return List.of();
        }
        return super.getDrops(state, params);
    }

    /** Legacy getDrops of the ripe mandrake: it may climb out as a mob, and then nothing drops. */
    private static boolean wakeMandrake(ServerLevel level, Vec3 at) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        double roll = level.getRandom().nextDouble();
        if (level.isBrightOutside() ? roll > 0.9 : roll > 0.1) {
            return false;
        }
        Mob mandrake = WitcheryEntities.MANDRAKE.get().create(level, EntitySpawnReason.TRIGGERED);
        if (mandrake == null) {
            return false;
        }
        BlockPos pos = BlockPos.containing(at);
        mandrake.snapTo(pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5, 0.0F, 0.0F);
        level.addFreshEntity(mandrake);
        level.sendParticles(ParticleTypes.POOF, mandrake.getX(), mandrake.getY() + 0.5, mandrake.getZ(), 12, 0.25, 0.5, 0.25, 0.02);
        return true;
    }
}
