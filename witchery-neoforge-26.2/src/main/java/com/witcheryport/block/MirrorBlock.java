package com.witcheryport.block;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.entity.MirrorBlockEntity;
import com.witcheryport.dimension.MirrorWorld;
import com.witcheryport.item.DuplicationGrenadeItem;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Paired wall mirror. Single states preserve existing blocks from before item placement was implemented. */
public final class MirrorBlock extends Block implements EntityBlock {
    public enum Part implements StringRepresentable {
        SINGLE("single"), LOWER("lower"), UPPER("upper");

        private final String name;

        Part(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final VoxelShape NORTH = box(0, 0, 13.6, 16, 16, 16);
    private static final VoxelShape SOUTH = box(0, 0, 0, 16, 16, 2.4);
    private static final VoxelShape WEST = box(13.6, 0, 0, 16, 16, 16);
    private static final VoxelShape EAST = box(0, 0, 0, 2.4, 16, 16);

    private final boolean inner;

    public MirrorBlock(Properties properties, boolean inner) {
        super(properties);
        this.inner = inner;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, Part.SINGLE));
    }

    public boolean isInner() {
        return inner;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == Part.SINGLE ? null : new MirrorBlockEntity(pos, state);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise) {
        if (level instanceof ServerLevel server && state.getValue(PART) != Part.SINGLE && entity.tickCount % 5 == 1
                && entity.level() == server && getShape(state, level, pos, CollisionContext.of(entity)).bounds()
                        .move(pos).inflate(1.0E-4).intersects(entity.getBoundingBox())) {
            MirrorWorld.touch(server, state.getValue(PART) == Part.LOWER ? pos.above() : pos, entity);
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(PART) == Part.SINGLE) return super.getShape(state, level, pos, context);
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (state.getValue(PART) == Part.LOWER) {
            if (level.setBlockAndUpdate(pos.above(), state.setValue(PART, Part.UPPER)) && !inner
                    && level instanceof ServerLevel server) {
                var link = stack.get(WitcheryComponents.MIRROR_LINK.get());
                if (link != null) MirrorWorld.reconnect(server, pos.above(), link);
            }
        }
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (inner) return List.of();
        var drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MirrorBlockEntity mirror && mirror.link() != null) {
            for (var stack : drops) {
                if (stack.is(WitcheryItems.ALL.get("mirror").get())) stack.set(WitcheryComponents.MIRROR_LINK.get(), mirror.link());
            }
        }
        return drops;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        Part part = state.getValue(PART);
        if (part == Part.LOWER && direction == Direction.UP || part == Part.UPPER && direction == Direction.DOWN) {
            Part expected = part == Part.LOWER ? Part.UPPER : Part.LOWER;
            if (!neighbor.is(this) || neighbor.getValue(PART) != expected || neighbor.getValue(FACING) != state.getValue(FACING)) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.preventsBlockDrops() && state.getValue(PART) == Part.UPPER) {
            BlockState lower = level.getBlockState(pos.below());
            if (lower.is(this) && lower.getValue(PART) == Part.LOWER && lower.getValue(FACING) == state.getValue(FACING)) {
                level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return state.getValue(PART) == Part.SINGLE ? super.getCloneItemStack(level, pos, state, includeData)
                : new ItemStack(WitcheryItems.ALL.get("mirror").get());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(WitcheryItems.ALL.get("ingredient_quartzsphere").get())) return InteractionResult.PASS;
        if (inner || level.dimension() == WitcheryDimensions.MIRROR) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) {
            if (!server.mayInteract(player, pos)) return InteractionResult.FAIL;
            BlockPos upper = state.getValue(PART) == Part.LOWER ? pos.above() : pos;
            if (MirrorWorld.victorious(server, upper)) return InteractionResult.PASS;
            if (!PowerSources.consume(server, pos, 2000.0F)) {
                if (player instanceof ServerPlayer user) {
                    user.sendSystemMessage(Component.translatable("message.witchery.dupgrenade.no_power"), true);
                }
                return InteractionResult.FAIL;
            }

            ItemStack grenade = new ItemStack(WitcheryItems.ALL.get("dupgrenade").get());
            DuplicationGrenadeItem.bind(grenade, player);
            if (stack.getCount() == 1) {
                player.setItemInHand(hand, grenade);
            } else {
                stack.shrink(1);
                if (!player.getInventory().add(grenade)) player.drop(grenade, false);
            }
            Vec3 at = Vec3.atCenterOf(pos);
            server.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 16, 0.4, 0.45, 0.4, 0.03);
            server.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.8F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }
}
