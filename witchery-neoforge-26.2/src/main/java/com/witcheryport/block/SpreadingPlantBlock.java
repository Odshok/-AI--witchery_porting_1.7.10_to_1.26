package com.witcheryport.block;

import java.util.function.Predicate;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Glintweed and ember moss (legacy BlockGlintWeed, BlockEmberMoss): wild plants that slowly spread over dirt, grass,
 * mycelium, sand and farmland like mushrooms do, until five of them grow close together.
 * <ul>
 * <li>Glintweed glows, shows little flames and also grows hanging from a ceiling.</li>
 * <li>Ember moss sets creatures that walk into it on fire and only drops itself when sheared.</li>
 * </ul>
 */
public class SpreadingPlantBlock extends VegetationBlock {
    public static final MapCodec<SpreadingPlantBlock> CODEC = simpleCodec(p -> new SpreadingPlantBlock(p, false));
    private static final VoxelShape GLINTWEED = Block.box(0.8, 0.0, 0.8, 15.2, 16.0, 15.2);
    private static final VoxelShape EMBER_MOSS = Block.box(1.6, 0.0, 1.6, 14.4, 6.4, 14.4);

    private final boolean glintweed;

    public SpreadingPlantBlock(Properties properties, boolean glintweed) {
        super(properties);
        this.glintweed = glintweed;
    }

    @Override
    protected MapCodec<? extends VegetationBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return glintweed ? GLINTWEED : EMBER_MOSS;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.isFaceSturdy(level, pos, Direction.UP);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
            return true;
        }
        BlockPos above = pos.above();
        return glintweed && level.getBlockState(above).isFaceSturdy(level, above, Direction.DOWN);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    /** Legacy updateTick: one try in six, no more spreading once five grow within four blocks. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextInt(6) != 0) {
            return;
        }
        spread(level, pos, random, this, to -> canSpreadTo(level, to));
    }

    /** Shared with BlockCotton in 1.7.10: density cap, four trial steps and a final planting attempt. */
    static void spread(ServerLevel level, BlockPos pos, RandomSource random, Block plant, Predicate<BlockPos> suitable) {
        int allowed = 5;
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-4, -1, -4), pos.offset(4, 1, 4))) {
            if (level.getBlockState(near).is(plant) && --allowed <= 0) {
                return;
            }
        }
        BlockPos from = pos;
        BlockPos to = from.offset(random.nextInt(3) - 1, random.nextInt(2) - random.nextInt(2), random.nextInt(3) - 1);
        for (int i = 0; i < 4; i++) {
            if (level.isEmptyBlock(to) && suitable.test(to)) {
                from = to;
            }
            to = from.offset(random.nextInt(3) - 1, random.nextInt(2) - random.nextInt(2), random.nextInt(3) - 1);
        }
        if (level.isEmptyBlock(to) && suitable.test(to)) {
            level.setBlock(to, plant.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private boolean canSpreadTo(LevelReader level, BlockPos pos) {
        BlockState soil = level.getBlockState(pos.below());
        return canSurvive(defaultBlockState(), level, pos) && (soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK)
                || soil.is(Blocks.MYCELIUM) || soil.is(BlockTags.SAND) || soil.is(Blocks.FARMLAND));
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (glintweed || !(level instanceof ServerLevel server) || !(entity instanceof LivingEntity) || entity.isOnFire() || entity.fireImmune()
                || entity instanceof Player player && player.isCreative()) {
            return;
        }
        entity.igniteForSeconds(3.0F);
        server.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5, 16, 0.25, 0.5, 0.25, 0.0);
        server.playSound(null, pos, SoundEvents.GHAST_SHOOT, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (glintweed) {
            level.addParticle(ParticleTypes.FLAME, pos.getX() + 0.4 + random.nextInt(3) * 0.1, pos.getY() + 0.4 + random.nextInt(3) * 0.1,
                    pos.getZ() + 0.4 + random.nextInt(3) * 0.1, 0.0, 0.0, 0.0);
        } else if (random.nextInt(100) == 0) {
            level.addParticle(ParticleTypes.FLAME, pos.getX() + 0.2 + random.nextFloat() * 0.8, pos.getY() + 0.15 + random.nextFloat() * 0.3,
                    pos.getZ() + 0.2 + random.nextFloat() * 0.8, 0.0, 0.0, 0.0);
        }
    }
}
