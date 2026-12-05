package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.TrapBlockEntity;
import com.witcheryport.entity.Wolfman;
import com.witcheryport.registry.WitcheryEffects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public abstract class TrapBlock extends FacingBlock implements EntityBlock {
    public static final BooleanProperty SPRUNG = BooleanProperty.create("sprung");
    private static final VoxelShape PLATE = Block.box(3.2, 0.16, 3.2, 12.8, 1.6, 12.8);
    private static final VoxelShape CLOSED = Block.box(3.2, 0, 3.2, 12.8, 7.2, 12.8);
    private static final SoundEvent CLICK = sound("random.click");
    private static final SoundEvent SNAP = sound("random.mantrap");
    private static final SoundEvent INFECTED = sound("mob.wolfman.lord");
    private static final int LURE_INTERVAL = 200;

    protected TrapBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(SPRUNG, true));
    }

    public static final class Bear extends TrapBlock {
        private static final MapCodec<Bear> CODEC = simpleCodec(Bear::new);

        public Bear(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
            return CODEC;
        }
    }

    public static final class Wolf extends TrapBlock {
        private static final MapCodec<Wolf> CODEC = simpleCodec(Wolf::new);

        public Wolf(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
            return CODEC;
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SPRUNG);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(SPRUNG) ? CLOSED : PLATE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TrapBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel && this instanceof Bear && placer instanceof Player player
                && level.getBlockEntity(pos) instanceof TrapBlockEntity trap) {
            trap.setOwner(player.getUUID());
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof TrapBlockEntity trap) {
            boolean arm = state.getValue(SPRUNG);
            if (arm) {
                trap.arm(server.getGameTime());
                if (this instanceof Wolf) server.scheduleTick(pos, this, LURE_INTERVAL);
            }
            level.setBlockAndUpdate(pos, state.setValue(SPRUNG, !arm));
            level.playSound(null, pos, CLICK, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean movedByPiston) {
        super.onPlace(state, level, pos, previous, movedByPiston);
        if (this instanceof Wolf && !previous.is(this) && level instanceof ServerLevel server && !state.getValue(SPRUNG)) {
            server.scheduleTick(pos, this, LURE_INTERVAL);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (this instanceof Wolf && !state.getValue(SPRUNG)
                && level.getBlockEntity(pos) instanceof TrapBlockEntity trap && trap.updateLure(level)) {
            level.scheduleTick(pos, this, LURE_INTERVAL);
        }
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (!(level instanceof ServerLevel server) || !(entity instanceof LivingEntity living) || !living.isAlive()
                || !PLATE.bounds().move(pos).intersects(entity.getBoundingBox())) {
            return;
        }
        BlockState current = level.getBlockState(pos);
        if (!current.is(this) || current.getValue(SPRUNG) || !(level.getBlockEntity(pos) instanceof TrapBlockEntity trap)
                || !trap.canSpring(server.getGameTime())) {
            return;
        }
        if (this instanceof Wolf) {
            if (!(living instanceof Wolfman wolf) || !trap.lured(wolf)) return;
            wolf.setInfectious(true);
            level.playSound(null, pos, INFECTED, SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        level.setBlockAndUpdate(pos, current.setValue(SPRUNG, true));
        if (!(living instanceof Player player) || !player.isCreative()) {
            living.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("paralysed"), 600, 2, true, true));
        }
        living.hurtServer(server, level.damageSources().source(DamageTypes.FALLING_ANVIL), 4.0F);
        level.playSound(null, pos, SNAP, SoundSource.BLOCKS, 1.0F, 1.0F);
        server.sendParticles(DustParticleOptions.REDSTONE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                16, 0.25, 0.5, 0.25, 0.0);
    }

    private static SoundEvent sound(String path) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, path));
    }
}
