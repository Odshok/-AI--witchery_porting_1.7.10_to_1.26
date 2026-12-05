package com.witcheryport.block;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.brew.Brewing;
import com.witcheryport.trade.CreatureMerchant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Critter snare (legacy BlockCritterSnare): a plant that snaps up a bat, silverfish or the smallest slime or magma cube
 * that touches it and holds it, also as an item. Sneak-using a full snare lets the critter out next to the player.
 * A bat whose stock was already generated is released with empty stock (legacy metadata 9).
 */
public class CritterSnareBlock extends VegetationBlock {
    public static final MapCodec<CritterSnareBlock> CODEC = simpleCodec(CritterSnareBlock::new);
    public static final EnumProperty<Critter> CRITTER = EnumProperty.create("critter", Critter.class);
    private static final VoxelShape SHAPE = Block.box(0.8, 0.0, 0.8, 15.2, 16.0, 15.2);

    public enum Critter implements StringRepresentable {
        EMPTY(null), BAT(SoundEvents.BAT_AMBIENT), BAT_EMPTY_STOCK(SoundEvents.BAT_AMBIENT),
        SILVERFISH(SoundEvents.SILVERFISH_AMBIENT), SLIME(SoundEvents.SLIME_SQUISH_SMALL),
        MAGMACUBE(SoundEvents.MAGMA_CUBE_SQUISH_SMALL);

        final @Nullable SoundEvent sound;

        Critter(@Nullable SoundEvent sound) {
            this.sound = sound;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public CritterSnareBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CRITTER, Critter.EMPTY));
    }

    @Override
    protected MapCodec<? extends VegetationBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CRITTER);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.isFaceSturdy(level, pos, Direction.UP);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (level.isClientSide() || state.getValue(CRITTER) != Critter.EMPTY || !entity.isAlive()) {
            return;
        }
        Critter caught = entity instanceof Bat bat
                ? CreatureMerchant.hasStock(bat) || bat.entityTags().contains(Brewing.NO_DROPS_TAG) ? Critter.BAT_EMPTY_STOCK : Critter.BAT
                : entity instanceof Silverfish ? Critter.SILVERFISH
                : entity instanceof MagmaCube cube && cube.getSize() == 1 ? Critter.MAGMACUBE
                : entity instanceof Slime slime && slime.getSize() == 1 ? Critter.SLIME
                : Critter.EMPTY;
        if (caught != Critter.EMPTY) {
            level.setBlock(pos, state.setValue(CRITTER, caught), Block.UPDATE_ALL);
            entity.discard();
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        Critter caught = state.getValue(CRITTER);
        if (caught == Critter.EMPTY || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            level.setBlock(pos, state.setValue(CRITTER, Critter.EMPTY), Block.UPDATE_ALL);
            release(server, pos, player, caught);
        }
        return InteractionResult.SUCCESS;
    }

    /** Legacy onBlockActivated: the bat flies up out of the snare, the others land beside it on the player's side. */
    private static void release(ServerLevel level, BlockPos pos, Player player, Critter caught) {
        EntityType<? extends Mob> type = switch (caught) {
            case BAT, BAT_EMPTY_STOCK -> EntityTypes.BAT;
            case SILVERFISH -> EntityTypes.SILVERFISH;
            case SLIME -> EntityTypes.SLIME;
            default -> EntityTypes.MAGMA_CUBE;
        };
        Mob critter = type.create(level, EntitySpawnReason.TRIGGERED);
        if (critter == null) {
            return;
        }
        if (critter instanceof Slime slime) {
            slime.setSize(1, true);
        }
        if (caught == Critter.BAT || caught == Critter.BAT_EMPTY_STOCK) {
            critter.snapTo(pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 0.0F, 0.0F);
            if (caught == Critter.BAT_EMPTY_STOCK) {
                CreatureMerchant.markStockEmpty(critter);
            }
        } else {
            critter.snapTo(player.getX() < pos.getX() ? pos.getX() - 0.5 : pos.getX() + 1.5, player.getY() + 0.5,
                    player.getZ() < pos.getZ() ? pos.getZ() - 0.5 : pos.getZ() + 1.5, 0.0F, 0.0F);
        }
        level.addFreshEntity(critter);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        SoundEvent sound = state.getValue(CRITTER).sound;
        if (sound != null && random.nextInt(24) == 0) {
            level.playLocalSound(pos.getX(), pos.getY(), pos.getZ(), sound, SoundSource.BLOCKS, 0.5F, 0.4F / (random.nextFloat() * 0.4F + 0.8F), false);
        }
    }
}
