package com.witcheryport.block;

import java.util.Map;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Wolf head and alluring skull (legacy BlockWolfHead, BlockAlluringSkull): heads that stand on the floor, looking at
 * whoever set them down, or hang on a wall, looking away from it.
 * <p>
 * The alluring skull cannot be broken. A necromancer's stone wakes it (its eyes start burning): every five seconds it
 * then calls the undead from one of eight sections around it, up to 64 blocks away and ten blocks up or down, to come to
 * it. The stone used on an awake skull knocks it off as an item.
 */
public class MountedHeadBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<MountedHeadBlock> CODEC = simpleCodec(p -> new MountedHeadBlock(p, false));
    public static final BooleanProperty WALL = BooleanProperty.create("wall");
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final VoxelShape FLOOR = Block.box(4.0, 0.0, 4.0, 12.0, 8.0, 12.0);
    private static final Map<Direction, VoxelShape> WALLS = Shapes.rotateHorizontal(Block.boxZ(8.0, 4.0, 12.0, 8.0, 16.0));
    private static final int ALLURE_INTERVAL = 100;

    private final boolean alluring;

    public MountedHeadBlock(Properties properties, boolean alluring) {
        super(properties);
        this.alluring = alluring;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WALL, false).setValue(ACTIVE, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WALL, ACTIVE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction clicked = context.getClickedFace();
        if (clicked.getAxis().isHorizontal()) {
            return defaultBlockState().setValue(FACING, clicked).setValue(WALL, true);
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // the wall shape is the floor head pushed up and against the wall behind it, FACING away from that wall (legacy setBlockBoundsBasedOnState)
        return state.getValue(WALL) ? WALLS.get(state.getValue(FACING)) : FLOOR;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (!alluring || !stack.is(WitcheryItems.ALL.get("ingredient_necrostone").get())) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (level instanceof ServerLevel server) {
            double x = pos.getX() + 0.5;
            double y = pos.getY() + 0.3;
            double z = pos.getZ() + 0.5;
            if (!state.getValue(ACTIVE)) {
                server.sendParticles(ParticleTypes.FLAME, x, y, z, 16, 0.25, 0.25, 0.25, 0.0);
                server.playSound(null, pos, SoundEvents.SKELETON_HORSE_DEATH, SoundSource.BLOCKS, 1.0F, 1.0F);
                level.setBlock(pos, state.setValue(ACTIVE, true), Block.UPDATE_ALL);
                level.scheduleTick(pos, this, ALLURE_INTERVAL);
            } else {
                server.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
                server.playSound(null, pos, SoundEvents.SKELETON_HORSE_HURT, SoundSource.BLOCKS, 1.0F, 1.0F);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                Block.popResource(level, pos, new ItemStack(this));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (alluring && state.getValue(ACTIVE)) {
            allure(level, pos, (int) (level.getGameTime() / ALLURE_INTERVAL % 8));
            level.scheduleTick(pos, this, ALLURE_INTERVAL);
        }
    }

    /** Legacy allure: the undead of one section around the skull set off towards it. */
    public static void allure(ServerLevel level, BlockPos pos, int quad) {
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        double r = 64.0;
        double dy = 10.0;
        AABB bounds = switch (quad) {
            case 0 -> new AABB(x, y - dy, z - r, x + r, y, z);
            case 1 -> new AABB(x - r, y - dy, z - r, x, y, z);
            case 2 -> new AABB(x, y - dy, z, x + r, y, z + r);
            case 3 -> new AABB(x - r, y - dy, z, x, y, z + r);
            case 4 -> new AABB(x - r, y + 1.0, z - r, x, y + dy, z);
            case 5 -> new AABB(x, y + 1.0, z, x + r, y + dy, z + r);
            case 6 -> new AABB(x - r, y + 1.0, z, x, y + dy, z + r);
            default -> new AABB(x, y + 1.0, z - r, x + r, y + dy, z);
        };
        for (PathfinderMob mob : level.getEntitiesOfClass(PathfinderMob.class, bounds, mob -> mob.is(EntityTypeTags.UNDEAD))) {
            mob.getNavigation().moveTo(x + 0.5, y, z + 0.5, 1.0);
        }
    }
}
