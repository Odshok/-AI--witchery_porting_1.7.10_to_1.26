package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.OwnedBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Void bramble (legacy BlockVoidBramble): an unbreakable thorn bush. Whatever living thing walks into it is thrown up to
 * 500 blocks away; it smothers every ritual circle within 32 blocks; only the player who planted it (or one in
 * creative) can pull it up, by hitting it, and then the whole stack of brambles above comes loose.
 */
public class VoidBrambleBlock extends BaseEntityBlock {
    public static final MapCodec<VoidBrambleBlock> CODEC = simpleCodec(VoidBrambleBlock::new);
    private static final VoxelShape SHAPE = Block.box(0.8, 0.0, 0.8, 15.2, 16.0, 15.2);

    public VoidBrambleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new OwnedBlockEntity(pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        // the block entity registers itself when its chunk loads; a newly grown bramble smothers circles at once
        if (!level.isClientSide()) {
            com.witcheryport.power.PowerSources.registerNull(level, pos);
        }
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide() && placer instanceof Player player && level.getBlockEntity(pos) instanceof OwnedBlockEntity owned) {
            owned.setPlayer(player);
        }
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof OwnedBlockEntity owned)
                || !player.isCreative() && !owned.isPlayer(player)) {
            return;
        }
        for (BlockPos at = pos; level.getBlockState(at).is(this); at = at.above()) {
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            Block.popResource(level, at, new ItemStack(this));
        }
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (level instanceof ServerLevel server && entity instanceof LivingEntity && entity.isAlive()) {
            teleportRandomly(server, pos, entity, 500);
        }
    }

    /**
     * Legacy teleportRandomly: a random spot up to {@code distance} blocks away along X and Z, on the first solid ground
     * (not bedrock) with three free blocks above it, found from the old height down and then up to 64 blocks higher.
     */
    public static boolean teleportRandomly(ServerLevel level, BlockPos from, Entity entity, int distance) {
        RandomSource random = level.getRandom();
        int x = from.getX() + random.nextInt(distance * 2) - distance;
        int z = from.getZ() + random.nextInt(distance * 2) - distance;
        int y = from.getY();
        int maxY = Math.min(y + 64, level.getMaxY() - 3);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, y, z);
        while (y >= level.getMinY() && !level.getBlockState(cursor.setY(y)).isSolid()) {
            y--;
        }
        while (y < maxY && !isLandingSpot(level, cursor.setY(y))) {
            y++;
        }
        if (y <= level.getMinY() || y >= maxY) {
            return false;
        }
        level.sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + 1.0, entity.getZ(), 30, 0.4, 0.8, 0.4, 0.2);
        entity.teleportTo(x + 0.5, y + 1.0, z + 0.5);
        level.playSound(null, BlockPos.containing(x, y + 1, z), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.PORTAL, x + 0.5, y + 2.0, z + 0.5, 30, 0.4, 0.8, 0.4, 0.2);
        return true;
    }

    private static boolean isLandingSpot(ServerLevel level, BlockPos pos) {
        BlockState ground = level.getBlockState(pos);
        return ground.isSolid() && !ground.is(Blocks.BEDROCK) && level.isEmptyBlock(pos.above()) && level.isEmptyBlock(pos.above(2))
                && level.isEmptyBlock(pos.above(3));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.PORTAL, pos.getX() + random.nextFloat(), pos.getY() + 0.65 + random.nextFloat() * 0.3,
                    pos.getZ() + random.nextFloat(), 0.0, -1.2, 0.0);
        }
    }
}
