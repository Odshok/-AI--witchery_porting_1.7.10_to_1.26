package com.witcheryport.infusion;

import java.util.function.Consumer;

import com.witcheryport.block.BarrierBlock;
import com.witcheryport.block.BrazierBlock;
import com.witcheryport.block.BundleType;
import com.witcheryport.block.GlyphBlock;
import com.witcheryport.block.RowanDoorBlock;
import com.witcheryport.block.WickerBundleBlock;
import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.block.entity.KettleBlockEntity;
import com.witcheryport.item.ChalkItem;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

final class BranchBlockSpells {
    private BranchBlockSpells() {
    }

    static boolean aguamenti(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        var level = caster.level();
        BlockPos pos;
        if (hit instanceof EntityHitResult entity) {
            pos = entity.getEntity().blockPosition();
        } else if (isBlock(hit)) {
            var block = (BlockHitResult) hit;
            boolean hotAtHit = level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, block.getBlockPos());
            if (strength == (hotAtHit ? 3 : 1) && canEdit(caster, block.getBlockPos())) {
                var target = level.getBlockEntity(block.getBlockPos());
                if (target instanceof CauldronBlockEntity cauldron) {
                    return cauldron.fill(CauldronBlockEntity.CAPACITY) > 0;
                }
                if (target instanceof KettleBlockEntity kettle) {
                    return kettle.fillWater();
                }
            }
            pos = adjacent(caster, block);
        } else {
            return false;
        }
        boolean hot = level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos);
        if (hot && strength != 3 || !canEdit(caster, pos) || !level.getBlockState(pos).canBeReplaced()) {
            return false;
        }
        level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
        if (strength > 1 && !hot) {
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (canEdit(caster, next) && level.isEmptyBlock(next)) {
                    level.setBlockAndUpdate(next, Blocks.WATER.defaultBlockState());
                }
            }
        }
        return true;
    }

    static boolean alohomora(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        if (!isBlock(hit)) {
            return false;
        }
        var block = (BlockHitResult) hit;
        var state = caster.level().getBlockState(block.getBlockPos());
        if (state.getBlock() instanceof DoorBlock door && canEdit(caster, block.getBlockPos())
                && canEdit(caster, otherHalf(block.getBlockPos(), state))) {
            door.setOpen(caster, caster.level(), state, block.getBlockPos(), !state.getValue(DoorBlock.OPEN));
            return true;
        }
        return false;
    }

    static boolean colloportus(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        return isBlock(hit) && replaceDoor(caster, ((BlockHitResult) hit).getBlockPos(), block("rowanwooddoor"));
    }

    static boolean caveInimicum(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        return onFace(caster, hit, strength, pos -> {
            var level = caster.level();
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.WOODEN_DOORS) && !state.is(block("rowanwooddoor")) && !state.is(block("alderwooddoor"))) {
                replaceDoor(caster, pos, Blocks.IRON_DOOR);
                return;
            }
            Block result = null;
            if (state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.PODZOL) || state.is(Blocks.GRASS_BLOCK)
                    || state.is(Blocks.MYCELIUM) || state.is(Blocks.COBBLESTONE) || state.is(BlockTags.PLANKS) || state.is(block("witchwood"))) {
                result = Blocks.STONE;
            } else if (state.is(Blocks.STONE_BRICKS) || state.is(Blocks.MOSSY_STONE_BRICKS) || state.is(Blocks.CRACKED_STONE_BRICKS)
                    || state.is(Blocks.CHISELED_STONE_BRICKS)) {
                result = Blocks.BRICKS;
            } else if (state.is(BlockTags.SAND)) {
                result = Blocks.SANDSTONE;
            } else if (state.is(Blocks.CLAY)) {
                result = Blocks.TERRACOTTA;
            }
            if (result != null) {
                level.setBlockAndUpdate(pos, result.defaultBlockState());
            }
        });
    }

    static boolean defodio(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        return onFace(caster, hit, strength, pos -> {
            var level = caster.level();
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.MINEABLE_WITH_SHOVEL) || state.is(Blocks.ICE)
                    || state.is(BlockTags.MINEABLE_WITH_PICKAXE) && state.getSoundType() != SoundType.METAL
                    && state.getSoundType() != SoundType.COPPER && state.getSoundType() != SoundType.ANVIL
                    && !state.is(Blocks.PACKED_ICE) && !state.is(Blocks.BLUE_ICE)) {
                level.destroyBlock(pos, true, caster);
            }
        });
    }

    static boolean incendio(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        if (strength == 1 && hit instanceof EntityHitResult entity) {
            if (entity.getEntity() instanceof LivingEntity living && !BranchLivingSpells.canAffect(caster, living)) {
                return false;
            }
            entity.getEntity().igniteForSeconds(1);
            entity.getEntity().hurtServer(caster.level(), caster.damageSources().onFire(), 0.1F);
            return true;
        }
        if (strength > 1) {
            BranchLivingSpells.nearHit(caster, hit, strength == 2 ? 3 : 6, living -> {
                if (living != caster) {
                    living.igniteForSeconds(strength);
                }
            });
        }
        if (!isBlock(hit)) {
            return false;
        }
        var block = (BlockHitResult) hit;
        var level = caster.level();
        BlockPos pos = block.getBlockPos();
        if (strength == 1) {
            var state = level.getBlockState(pos);
            if (state.is(block("brazier"))) {
                return canEdit(caster, pos) && BrazierBlock.tryIgnite(level, pos);
            }
            if (state.getBlock() instanceof WickerBundleBlock && state.getValue(WickerBundleBlock.BUNDLE_TYPE) == BundleType.BLOODIED) {
                return canEdit(caster, pos) && WickerBundleBlock.tryIgniteMan(level, pos, caster);
            }
            return fire(caster, adjacent(caster, block));
        }
        return block.getDirection() == Direction.UP && onFace(caster, hit, strength, surface -> fire(caster, surface.above()));
    }

    static boolean lumos(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        if (!isBlock(hit)) {
            return false;
        }
        var block = (BlockHitResult) hit;
        BlockPos pos = block.getBlockPos().relative(block.getDirection());
        var level = caster.level();
        return canEdit(caster, pos) && (level.isEmptyBlock(pos) || level.getBlockState(pos).is(Blocks.SNOW))
                && level.setBlockAndUpdate(pos, block("glowglobe").defaultBlockState());
    }

    static boolean nox(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        var level = caster.level();
        var center = caster.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-10, -10, -10), center.offset(10, 10, 10))) {
            if (level.hasChunkAt(pos) && level.getBlockState(pos).getLightEmission() > 0 && canBreak(caster, pos)) {
                level.destroyBlock(pos, true, caster);
            }
        }
        return true;
    }

    static boolean flagrate(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        if (!isBlock(hit)) {
            return false;
        }
        var block = (BlockHitResult) hit;
        BlockPos pos = block.getBlockPos();
        BlockPos destination = caster.level().getBlockState(pos).getBlock() instanceof GlyphBlock ? pos : pos.above();
        return canEdit(caster, destination) && ChalkItem.drawGlyph(caster.level(), pos, block.getDirection(), block("circleglyphinfernal"));
    }

    static boolean protego(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength) {
        if (!isBlock(hit)) {
            return false;
        }
        var level = caster.level();
        BlockPos base = ((BlockHitResult) hit).getBlockPos();
        if (!level.getBlockState(base).canBeReplaced()) {
            base = base.above();
        }
        Direction lateral = caster.getDirection().getClockWise();
        boolean placed = false;
        for (int column = -1; column <= 1; column++) {
            for (int height = 0; height < 3; height++) {
                BlockPos pos = base.relative(lateral, column).above(height);
                boolean barrier = level.getBlockState(pos).is(block("barrier"));
                if (canEdit(caster, pos) && (barrier || level.getBlockState(pos).canBeReplaced())) {
                    BarrierBlock.place(level, pos, 200, true, caster.getUUID(), barrier);
                    placed = true;
                }
            }
        }
        return placed;
    }

    private static boolean fire(ServerPlayer caster, BlockPos pos) {
        var level = caster.level();
        var fire = BaseFireBlock.getState(level, pos);
        return canEdit(caster, pos) && level.isEmptyBlock(pos) && fire.canSurvive(level, pos)
                && level.setBlockAndUpdate(pos, fire);
    }

    private static BlockPos adjacent(ServerPlayer caster, BlockHitResult hit) {
        var pos = hit.getBlockPos();
        return hit.getDirection() == Direction.UP && caster.level().getBlockState(pos).canBeReplaced()
                ? pos : pos.relative(hit.getDirection());
    }

    private static boolean replaceDoor(ServerPlayer caster, BlockPos pos, Block replacement) {
        var level = caster.level();
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof DoorBlock)) {
            return false;
        }
        BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        BlockPos upper = lower.above();
        if (!level.getBlockState(upper).is(state.getBlock()) || !level.getBlockState(lower).is(state.getBlock())
                || !canBreak(caster, lower) || !canBreak(caster, upper)) {
            return false;
        }
        BlockState newDoor = replacement.defaultBlockState().setValue(DoorBlock.FACING, caster.getDirection())
                .setValue(DoorBlock.HINGE, state.getValue(DoorBlock.HINGE));
        if (replacement instanceof RowanDoorBlock) {
            newDoor = newDoor.setValue(RowanDoorBlock.LOCKED, true);
        }
        level.setBlock(lower, newDoor, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(upper, newDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.updateNeighborsAt(lower, replacement);
        level.updateNeighborsAt(upper, replacement);
        return true;
    }

    private static BlockPos otherHalf(BlockPos pos, BlockState state) {
        return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
    }

    private static boolean onFace(ServerPlayer caster, HitResult hit, int strength, Consumer<BlockPos> action) {
        if (!isBlock(hit)) {
            return false;
        }
        var block = (BlockHitResult) hit;
        var pos = block.getBlockPos();
        int radius = strength - 1;
        for (int a = -radius; a <= radius; a++) {
            for (int b = -radius; b <= radius; b++) {
                BlockPos target = switch (block.getDirection().getAxis()) {
                    case X -> pos.offset(0, a, b);
                    case Y -> pos.offset(a, 0, b);
                    case Z -> pos.offset(a, b, 0);
                };
                if (canBreak(caster, target)) {
                    action.accept(target);
                }
            }
        }
        return true;
    }

    private static boolean isBlock(HitResult hit) {
        return hit.getType() == HitResult.Type.BLOCK;
    }

    private static boolean canEdit(ServerPlayer caster, BlockPos pos) {
        var level = caster.level();
        return caster.mayBuild() && level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.mayInteract(caster, pos);
    }

    private static boolean canBreak(ServerPlayer caster, BlockPos pos) {
        if (!canEdit(caster, pos)) {
            return false;
        }
        var level = caster.level();
        var state = level.getBlockState(pos);
        return !state.isAir() && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0
                && !CommonHooks.fireBlockBreak(level, caster.gameMode.getGameModeForPlayer(), caster, pos, state).isCanceled();
    }

    private static Block block(String name) {
        return WitcheryBlocks.ALL.get(name).get();
    }
}
