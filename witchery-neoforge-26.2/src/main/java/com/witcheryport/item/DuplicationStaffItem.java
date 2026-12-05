package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.block.CritterSnareBlock;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Copies the block states between two marker blocks, with each successful paste advancing the rotation. */
public final class DuplicationStaffItem extends Item {
    private static final int MAX_BLOCKS = 4096;

    public record Schematic(int width, int height, int depth, List<BlockState> blocks) {
        public static final Codec<Schematic> CODEC = RecordCodecBuilder.<Schematic>create(builder -> builder.group(
                Codec.intRange(1, MAX_BLOCKS).fieldOf("width").forGetter(Schematic::width),
                Codec.intRange(1, MAX_BLOCKS).fieldOf("height").forGetter(Schematic::height),
                Codec.intRange(1, MAX_BLOCKS).fieldOf("depth").forGetter(Schematic::depth),
                BlockState.CODEC.listOf(1, MAX_BLOCKS).fieldOf("blocks").forGetter(Schematic::blocks)
        ).apply(builder, Schematic::new)).validate(s -> (long) s.width * s.height * s.depth == s.blocks.size()
                ? DataResult.success(s) : DataResult.error(() -> "Schematic dimensions do not match its blocks"));

        public Schematic {
            blocks = List.copyOf(blocks);
        }
    }

    public DuplicationStaffItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.isShiftKeyDown() && getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE).getType() == HitResult.Type.MISS) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.has(WitcheryComponents.BOUND_LOCATION) || stack.has(WitcheryComponents.DUPLICATION_SCHEMATIC)) {
                if (level instanceof ServerLevel server) {
                    stack.remove(WitcheryComponents.BOUND_LOCATION);
                    stack.remove(WitcheryComponents.DUPLICATION_SCHEMATIC);
                    stack.remove(WitcheryComponents.DUPLICATION_ROTATION);
                    server.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.0F);
                    tell(player, "cleared");
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        if (!player.mayBuild() || !accessible(level, player, pos)) return InteractionResult.FAIL;

        Schematic saved = stack.get(WitcheryComponents.DUPLICATION_SCHEMATIC);
        GlobalPos marker = stack.get(WitcheryComponents.BOUND_LOCATION);
        String message;
        if (saved != null) {
            int turn = player.isShiftKeyDown() ? 0 : (stack.getOrDefault(WitcheryComponents.DUPLICATION_ROTATION, 0) + 1) % 4;
            if (!paste(level, player, pos.above(), saved, turn)) return rejected(player);
            stack.set(WitcheryComponents.DUPLICATION_ROTATION, turn);
            message = "pasted";
        } else if (marker != null) {
            if (!marker.dimension().equals(level.dimension())) return rejected(player);
            Schematic captured = capture(level, player, marker.pos(), pos);
            if (captured == null) return rejected(player);
            stack.set(WitcheryComponents.DUPLICATION_SCHEMATIC, captured);
            stack.remove(WitcheryComponents.BOUND_LOCATION);
            message = "captured";
        } else {
            stack.set(WitcheryComponents.BOUND_LOCATION, GlobalPos.of(level.dimension(), pos));
            message = "marked";
        }
        Vec3 at = Vec3.atCenterOf(pos);
        level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 16, 0.5, 0.5, 0.5, 0.04);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.0F);
        tell(player, message);
        return InteractionResult.SUCCESS_SERVER;
    }

    private static InteractionResult rejected(Player player) {
        tell(player, "rejected");
        return InteractionResult.FAIL;
    }

    private static void tell(Player player, String result) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(Component.translatable("item.witchery.dupstaff." + result), true);
        }
    }

    private static Schematic capture(ServerLevel level, Player player, BlockPos first, BlockPos second) {
        int width = Math.abs(first.getX() - second.getX()) - 1;
        int height = Math.abs(first.getY() - second.getY()) - 1;
        int depth = Math.abs(first.getZ() - second.getZ()) - 1;
        if (width <= 0 || height <= 0 || depth <= 0 || (long) width * height * depth > MAX_BLOCKS) return null;
        BlockPos min = new BlockPos(Math.min(first.getX(), second.getX()) + 1, Math.min(first.getY(), second.getY()) + 1,
                Math.min(first.getZ(), second.getZ()) + 1);
        var blocks = new ArrayList<BlockState>(width * height * depth);
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    BlockPos from = min.offset(x, y, z);
                    if (!accessible(level, player, from)) return null;
                    BlockState state = level.getBlockState(from);
                    if (!copyable(level, from, state) || level.getBlockEntity(from) != null) return null;
                    blocks.add(state);
                }
            }
        }
        return new Schematic(width, height, depth, blocks);
    }

    private record Placement(BlockPos pos, BlockState state) {}

    private static boolean paste(ServerLevel level, Player player, BlockPos origin, Schematic saved, int turn) {
        Rotation rotation = switch (turn) {
            case 1 -> Rotation.COUNTERCLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.CLOCKWISE_90;
            default -> Rotation.NONE;
        };
        var changes = new ArrayList<Placement>(saved.blocks.size());
        int index = 0;
        for (int y = 0; y < saved.height; y++) {
            for (int z = 0; z < saved.depth; z++) {
                for (int x = 0; x < saved.width; x++) {
                    BlockPos pos = switch (turn) {
                        case 1 -> origin.offset(z, y, saved.width - 1 - x);
                        case 2 -> origin.offset(saved.width - 1 - x, y, saved.depth - 1 - z);
                        case 3 -> origin.offset(saved.depth - 1 - z, y, x);
                        default -> origin.offset(x, y, z);
                    };
                    if (!accessible(level, player, pos)) return false;
                    BlockState from = saved.blocks.get(index++).rotate(level, pos, rotation);
                    BlockState to = level.getBlockState(pos);
                    if (!copyable(level, pos, from) || !copyable(level, pos, to) || level.getBlockEntity(pos) != null) return false;
                    if (from != to) changes.add(new Placement(pos, from));
                }
            }
        }
        for (Placement change : changes) {
            level.setBlock(change.pos, change.state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        for (Placement change : changes) {
            level.updateNeighborsAt(change.pos, change.state.getBlock());
            level.getBlockState(change.pos).updateNeighbourShapes(level, change.pos, Block.UPDATE_ALL);
        }
        return true;
    }

    private static boolean accessible(ServerLevel level, Player player, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos);
    }

    private static boolean copyable(ServerLevel level, BlockPos pos, BlockState state) {
        return !state.hasBlockEntity() && !(state.getBlock() instanceof GameMasterBlock)
                && !(state.getBlock() instanceof com.witcheryport.block.MirrorBlock) && state.getDestroySpeed(level, pos) >= 0
                && (!(state.getBlock() instanceof CritterSnareBlock) || state.getValue(CritterSnareBlock.CRITTER) == CritterSnareBlock.Critter.EMPTY);
    }
}
