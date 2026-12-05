package com.witcheryport.block;

import java.util.Locale;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Trapped plant (legacy BlockPlantMine): a rose, dandelion or dead bush with a brew hidden in it. The first creature
 * that steps into it sets it off: a web, a cloud of ink, a cactus or a sprouting branch. It needs light (or sky) and
 * soil, does not drop anything and is hard to break.
 */
public class PlantMineBlock extends VegetationBlock {
    public static final MapCodec<PlantMineBlock> CODEC = simpleCodec(PlantMineBlock::new);
    public static final EnumProperty<Flower> FLOWER = EnumProperty.create("flower", Flower.class);
    public static final EnumProperty<Trap> TRAP = EnumProperty.create("trap", Trap.class);
    private static final VoxelShape SHAPE = Block.box(4.8, 0.0, 4.8, 11.2, 9.6, 11.2);

    public enum Flower implements StringRepresentable {
        ROSE, DANDELION, SHRUB;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Trap implements StringRepresentable {
        WEBS, INK, THORNS, SPROUTING;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public PlantMineBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FLOWER, Flower.ROSE).setValue(TRAP, Trap.WEBS));
    }

    @Override
    protected MapCodec<? extends VegetationBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FLOWER, TRAP);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(Blocks.FARMLAND) || state.is(BlockTags.SAND);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return (level.getRawBrightness(pos, 0) >= 8 || level.canSeeSky(pos)) && super.canSurvive(state, level, pos);
    }

    /** The trapped plant item of a state: the item stack carries the flower and trap as its block state. */
    public static ItemStack stackOf(BlockState state) {
        ItemStack stack = new ItemStack(WitcheryBlocks.ALL.get("plantmine").get());
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(FLOWER, state.getValue(FLOWER)).with(TRAP, state.getValue(TRAP)));
        return stack;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return stackOf(state);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        level.removeBlock(pos, false);
        server.sendParticles(ParticleTypes.ENCHANTED_HIT, pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5, 16, 0.5, 1.0, 0.5, 0.0);
        server.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
        switch (state.getValue(TRAP)) {
            case WEBS -> webs(server, pos);
            case INK -> ink(server, pos, entity);
            case THORNS -> plantCactus(server, pos, 4);
            case SPROUTING -> sprout(server, pos, new AABB(pos));
        }
    }

    /** Legacy explodeWeb: cobwebs in a little cross around the spot. */
    private static void webs(ServerLevel level, BlockPos pos) {
        for (BlockPos at : new BlockPos[] {pos, pos.east(), pos.west(), pos.south(), pos.north(), pos.above(), pos.below()}) {
            setIfNotSolid(level, at, Blocks.COBWEB.defaultBlockState());
        }
    }

    /** Legacy explodeInk: blinds the creatures around, longer the closer they are, and makes mobs forget their target. */
    private static void ink(ServerLevel level, BlockPos pos, Entity trigger) {
        double radius = 4.0;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(radius, 2.0, radius))) {
            double distanceSq = living.distanceToSqr(pos.getX(), pos.getY(), pos.getZ());
            if (distanceSq < radius * radius) {
                double strength = living == trigger ? 1.0 : 1.0 - Math.sqrt(distanceSq) / radius;
                living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, (int) (strength * 400.0 + 0.5), 0));
                if (living instanceof Mob mob) {
                    mob.setTarget(null);
                }
            }
        }
    }

    /** Legacy plantCactus: the ground turns to sand and a cactus shoots up from it. */
    private static void plantCactus(ServerLevel level, BlockPos pos, int height) {
        BlockPos ground = level.getBlockState(pos).isSolid() ? pos : pos.below();
        BlockState soil = level.getBlockState(ground);
        if (soil.is(Blocks.CACTUS)) {
            while (level.getBlockState(ground.above()).is(Blocks.CACTUS)) {
                ground = ground.above();
            }
        } else if (soil.is(BlockTags.SUBSTRATE_OVERWORLD) || soil.is(BlockTags.SAND) || soil.is(BlockTags.BASE_STONE_OVERWORLD) || soil.is(Blocks.GRAVEL)
                || soil.is(Blocks.CLAY) || soil.is(Blocks.FARMLAND) || soil.is(Blocks.SNOW_BLOCK)) {
            level.setBlock(ground, Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
        } else {
            return;
        }
        for (int i = 1; i <= height && setIfNotSolid(level, ground.above(i), Blocks.CACTUS.defaultBlockState()); i++) {
        }
    }

    /** Legacy growBranch (hit from above): a log of a random wood rises ten blocks with a few leaves, lifting whoever stood there. */
    private static void sprout(ServerLevel level, BlockPos pos, AABB bounds) {
        RandomSource random = level.getRandom();
        BlockState log;
        BlockState leaves;
        if (random.nextInt(2) == 0) {
            Block[][] woods = {{Blocks.OAK_LOG, Blocks.OAK_LEAVES}, {Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES}, {Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES},
                    {Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES}};
            Block[] wood = woods[random.nextInt(woods.length)];
            log = wood[0].defaultBlockState();
            leaves = wood[1].defaultBlockState();
        } else {
            WitchWood wood = WitchWood.values()[random.nextInt(WitchWood.values().length)];
            log = WitcheryBlocks.ALL.get("witchlog").get().defaultBlockState().setValue(WoodTypedBlock.WOOD_TYPE, wood);
            leaves = WitcheryBlocks.ALL.get("witchleaves").get().defaultBlockState().setValue(WoodTypedBlock.WOOD_TYPE, wood);
        }
        if (log.hasProperty(RotatedPillarBlock.AXIS)) {
            log = log.setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.Y);
        }
        int i = 0;
        for (; i < 10; i++) {
            BlockPos at = pos.above(i);
            if (at.getY() >= level.getMaxY() || !setIfNotSolid(level, at, log)) {
                break;
            }
            if (random.nextInt(4) == 0) {
                int side = random.nextInt(3) - 1;
                setIfNotSolid(level, random.nextBoolean() ? at.offset(side, 0, 0) : at.offset(0, 0, side), leaves);
            }
        }
        BlockPos top = pos.above(i);
        if (!level.getBlockState(top.above()).isSolid() && !level.getBlockState(top.above(2)).isSolid()) {
            for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, bounds.inflate(0.0, 2.0, 0.0))) {
                living.teleportTo(top.getX() + 0.5, top.getY() + 1, top.getZ() + 0.5);
            }
        }
    }

    /** Legacy setBlockIfNotSolid: only fills what is not solid (snow layers count as free for webs). */
    private static boolean setIfNotSolid(ServerLevel level, BlockPos pos, BlockState state) {
        BlockState there = level.getBlockState(pos);
        if (there.isSolid() && !(state.is(Blocks.COBWEB) && there.is(Blocks.SNOW))) {
            return false;
        }
        level.setBlock(pos, state, Block.UPDATE_ALL);
        level.sendParticles(ParticleTypes.EXPLOSION, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
        return true;
    }
}
