package com.witcheryport.vampire;

import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.ClockAdjustment;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;

/** A bed-shaped coffin with one authoritative sleeping position shared by both halves. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class CoffinBlock extends BedBlock {
    private static final MapCodec<BedBlock> COFFIN_CODEC = simpleCodec(CoffinBlock::new);
    public static final BooleanProperty PAIRED = BooleanProperty.create("paired");
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    private static final VoxelShape OPEN_SIDES = Shapes.or(box(0, 0, 0, 16, 7, 16),
            box(0, 7, 0, 0.8, 32, 16), box(15.2, 7, 0, 16, 16, 16));
    private static final Map<Direction, VoxelShape> OPEN_HEAD = Shapes.rotateHorizontal(
            Shapes.or(OPEN_SIDES, box(0, 7, 0, 16, 16, 0.8)));
    private static final Map<Direction, VoxelShape> OPEN_FOOT = Shapes.rotateHorizontal(
            Shapes.or(OPEN_SIDES, box(0, 7, 15.2, 16, 16, 16)));

    public CoffinBlock(Properties properties) {
        super(DyeColor.BLACK, properties);
        // Existing worlds stored only the facing of their single-block coffins.
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, BedPart.HEAD)
                .setValue(PAIRED, false).setValue(OPEN, false));
    }

    @Override
    public MapCodec<BedBlock> codec() {
        return COFFIN_CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PAIRED, OPEN);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        Direction facing = context.getHorizontalDirection();
        BlockPos foot = context.getClickedPos();
        BlockPos head = foot.relative(facing);
        if (context.getClickedFace() != Direction.UP || !level.hasChunkAt(head) || level.isOutsideBuildHeight(head)
                || !level.getWorldBorder().isWithinBounds(head) || !level.isEmptyBlock(foot) || !level.isEmptyBlock(head)
                || !supported(level, foot) || !supported(level, head)) return null;
        Player player = context.getPlayer();
        BlockState state = defaultBlockState().setValue(FACING, facing).setValue(PART, BedPart.FOOT).setValue(PAIRED, true);
        CollisionContext collision = player == null ? CollisionContext.empty() : CollisionContext.of(player);
        if (player != null && (!level.mayInteract(player, head) || !player.mayUseItemAt(head, Direction.UP, context.getItemInHand()))) return null;
        return level.isUnobstructed(state.setValue(PART, BedPart.HEAD), head, collision) ? state : null;
    }

    private static boolean supported(Level level, BlockPos at) {
        BlockPos below = at.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        if (state.getValue(PAIRED) && state.getValue(PART) == BedPart.FOOT) super.setPlacedBy(level, pos, state, by, stack);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        if (!state.getValue(PAIRED) || direction != getConnectedDirection(state)) return state;
        if (!matches(state, neighbor)) return Blocks.AIR.defaultBlockState();
        return state.setValue(OCCUPIED, neighbor.getValue(OCCUPIED));
    }

    private static boolean matches(BlockState state, BlockState other) {
        return other.is(state.getBlock()) && other.getValue(PAIRED) && other.getValue(PART) != state.getValue(PART)
                && other.getValue(FACING) == state.getValue(FACING);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.preventsBlockDrops() && state.getValue(PAIRED) && state.getValue(PART) == BedPart.HEAD) {
            BlockPos foot = pos.relative(getConnectedDirection(state));
            if (matches(state, level.getBlockState(foot))) {
                level.setBlock(foot, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!state.getValue(OPEN)) return Shapes.block();
        return (state.getValue(PART) == BedPart.HEAD ? OPEN_HEAD : OPEN_FOOT).get(state.getValue(FACING));
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(WitcheryItems.ALL.get("coffin").get());
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS_SERVER;
        BlockPos head = headAt(level, pos);
        if (head == null) return InteractionResult.CONSUME;
        BlockState headState = level.getBlockState(head);
        BlockPos foot = headState.getValue(PAIRED) ? head.relative(getConnectedDirection(headState)) : head;
        boolean open = headState.getValue(OPEN);
        if (player.isShiftKeyDown()) {
            if (!headState.getValue(OCCUPIED) && !lidBlocked(level, head) && !lidBlocked(level, foot)) {
                level.setBlock(head, headState.setValue(OPEN, !open), UPDATE_CLIENTS);
                if (!head.equals(foot)) level.setBlock(foot, level.getBlockState(foot).setValue(OPEN, !open), UPDATE_CLIENTS);
                level.playSound(null, head, open ? SoundEvents.CHEST_CLOSE : SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 0.95F);
            }
        } else if (!open) {
            player.sendOverlayMessage(Component.translatable("witchery.nosleep.closedcoffin"));
        } else if (!level.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, head).explodes()) {
            if (headState.getValue(OCCUPIED)) {
                player.sendOverlayMessage(Component.translatable("block.minecraft.bed.occupied"));
            } else {
                player.startSleepInBed(head).ifLeft(problem -> {
                    if (problem.message() != null) player.sendOverlayMessage(problem.message());
                });
            }
        } else {
            level.setBlock(head, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            if (!head.equals(foot)) level.setBlock(foot, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            var center = AABB.encapsulatingFullBlocks(head, foot).getCenter();
            server.explode(null, level.damageSources().badRespawnPointExplosion(center), null, center,
                    5.0F, true, Level.ExplosionInteraction.BLOCK);
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    private static boolean lidBlocked(Level level, BlockPos pos) {
        BlockPos above = pos.above();
        return level.getBlockState(above).isFaceSturdy(level, above, Direction.DOWN);
    }

    private static @Nullable BlockPos headAt(LevelReader level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof CoffinBlock)) return null;
        if (!state.getValue(PAIRED)) return pos;
        BlockPos other = pos.relative(getConnectedDirection(state));
        if (!level.hasChunkAt(other) || !matches(state, level.getBlockState(other))) return null;
        return state.getValue(PART) == BedPart.HEAD ? pos : other;
    }

    public static @Nullable BlockPos findHome(LevelReader level, BlockPos target, int radius) {
        BlockPos best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (BlockPos pos : BlockPos.betweenClosed(target.offset(-radius, -radius, -radius), target.offset(radius, radius, radius))) {
            double candidate = pos.distSqr(target);
            if (candidate < distance) {
                BlockPos head = headAt(level, pos);
                if (head != null) {
                    best = head.immutable();
                    distance = candidate;
                }
            }
        }
        return best;
    }

    public static boolean isShelteredSleeper(LivingEntity sleeper) {
        Level level = sleeper.level();
        return sleeper.isSleeping() && sleeper.getSleepingPos().filter(pos -> pos.equals(headAt(level, pos))
                && level.getBlockState(pos).getValue(OPEN)).isPresent();
    }

    @SubscribeEvent
    static void onStartSleep(CanPlayerSleepEvent event) {
        if (!(event.getState().getBlock() instanceof CoffinBlock)) return;
        ServerPlayer player = event.getEntity();
        ServerLevel level = player.level();
        BlockPos pos = event.getPos();
        if (!event.getState().getValue(OPEN) || !pos.equals(headAt(level, pos))) {
            event.setProblem(Player.BedSleepingProblem.OTHER_PROBLEM);
            return;
        }
        if (!Vampirism.isVampire(player) || level.dimension() != Level.OVERWORLD || !level.isBrightOutside()) return;
        var rule = level.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, pos);
        if (!rule.canSetSpawn(level) || rule.canSleep(level) || !rule.asProblem().equals(event.getProblem())) return;
        // Vanilla returns the daylight refusal before checking for nearby monsters.
        if (!player.isCreative() && !level.getEntitiesOfClass(Monster.class, new AABB(pos).inflate(8, 5, 8),
                monster -> monster.isPreventingPlayerRest(level, player)).isEmpty()) {
            event.setProblem(Player.BedSleepingProblem.NOT_SAFE);
        } else {
            event.setProblem(null);
        }
    }

    @SubscribeEvent
    static void onContinueSleep(CanContinueSleepingEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && Vampirism.isVampire(player)
                && player.level().dimension() == Level.OVERWORLD && player.level().isBrightOutside()
                && event.getProblem() == Player.BedSleepingProblem.OTHER_PROBLEM && isShelteredSleeper(player)) {
            event.setContinueSleeping(true);
        }
    }

    @SubscribeEvent
    static void onSleepFinished(SleepFinishedTimeEvent event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD && level.isBrightOutside()
                && level.players().stream().anyMatch(player -> Vampirism.isVampire(player) && isShelteredSleeper(player))) {
            level.dimensionType().defaultClock().ifPresent(clock -> {
                long now = level.clockManager().getTotalTicks(clock);
                event.setAdjustment(new ClockAdjustment.Absolute(now - Math.floorMod(now, 24000L) + 13000L));
            });
        }
    }
}
