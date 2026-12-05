package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

public class WickerBundleBlock extends Block {
    public static final EnumProperty<BundleType> BUNDLE_TYPE = EnumProperty.create("bundle_type", BundleType.class);

    public WickerBundleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BUNDLE_TYPE, BundleType.PLAIN));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BUNDLE_TYPE);
    }

    /** Lights the original two-wide, seven-high bloodied figure and summons the Horned Huntsman. */
    public static boolean tryIgniteMan(ServerLevel level, BlockPos hit, Player caster) {
        for (Direction axis : List.of(Direction.EAST, Direction.SOUTH)) {
            for (int height = 0; height <= 6; height++) {
                for (int across = -1; across <= 2; across++) {
                    if (figureCell(across, height)
                            && igniteFigure(level, hit.below(height).relative(axis, -across), axis, caster)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean igniteFigure(ServerLevel level, BlockPos base, Direction axis, Player caster) {
        List<BlockPos> burn = new ArrayList<>();
        for (int height = 0; height <= 7; height++) {
            int margin = height >= 2 && height <= 4 ? 1 : 0;
            for (int across = -margin - 1; across <= 2 + margin; across++) {
                BlockPos pos = base.above(height).relative(axis, across);
                if (!level.hasChunkAt(pos)) {
                    return false;
                }
                boolean expected = figureCell(across, height);
                var state = level.getBlockState(pos);
                boolean actual = state.getBlock() instanceof WickerBundleBlock && state.getValue(BUNDLE_TYPE) == BundleType.BLOODIED;
                if (expected != actual) {
                    return false;
                }
                if (expected && (height <= 3 && across >= 0 && across <= 1 || height == 4 && (across == -1 || across == 2) || height == 6)) {
                    if (!level.mayInteract(caster, pos)) {
                        return false;
                    }
                    burn.add(pos);
                }
            }
        }
        var huntsman = WitcheryEntities.HORNEDHUNTSMAN.get().create(level, EntitySpawnReason.TRIGGERED);
        if (huntsman == null) {
            return false;
        }
        huntsman.snapTo(base.getX() + 0.5 + axis.getStepX() * 0.5, base.getY() + 0.1,
                base.getZ() + 0.5 + axis.getStepZ() * 0.5, caster.getYRot() + 180, 0);
        huntsman.setPersistenceRequired();
        huntsman.startInvulnerability();
        huntsman.causeExplosiveEntrance();
        if (!level.addFreshEntity(huntsman)) {
            return false;
        }
        for (BlockPos pos : burn) {
            level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
        }
        level.sendParticles(ParticleTypes.POOF, huntsman.getX(), huntsman.getY() + 1, huntsman.getZ(), 40, 0.8, 1.3, 0.8, 0.1);
        return true;
    }

    private static boolean figureCell(int across, int height) {
        return height < 7 && (height >= 2 && height <= 4 ? across >= -1 && across <= 2 : across == 0 || across == 1);
    }
}
