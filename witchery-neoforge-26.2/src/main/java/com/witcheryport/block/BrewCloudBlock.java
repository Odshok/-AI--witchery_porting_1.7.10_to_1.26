package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.brew.Brewing;
import com.witcheryport.brew.EffectModifiers;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryEffects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The cloud a gas or liquid brew leaves where it lands (legacy {@code BlockBrewGas} and {@code BlockBrewLiquidEffect} with
 * {@code TileEntityBrewFluid}). The gas billows out in every direction up to its expansion and then thins away; the liquid
 * runs down and along the ground. Every creature inside is now and then touched by the brew at a quarter of its power; the
 * gas spares those under a gas mask.
 * DEVIATION: the legacy rendered them as a tinted fluid; here they are invisible blocks that show as coloured particles.
 */
public class BrewCloudBlock extends BaseEntityBlock {
    public static final MapCodec<BrewCloudBlock> GAS_CODEC = simpleCodec(p -> new BrewCloudBlock(p, true));
    public static final MapCodec<BrewCloudBlock> LIQUID_CODEC = simpleCodec(p -> new BrewCloudBlock(p, false));
    public static final IntegerProperty SPREAD = IntegerProperty.create("spread", 0, 10);
    private static final int GAS_TICK = 5;
    private static final int LIQUID_TICK = 10;
    private static final double[] GAS_CHANCE = {0.2, 0.4, 0.8, 0.8, 0.8, 0.8};
    private static final Direction[] GAS_DIRECTIONS = {Direction.UP, Direction.DOWN, Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};

    private final boolean gas;

    public BrewCloudBlock(Properties properties, boolean gas) {
        super(properties);
        this.gas = gas;
        registerDefaultState(stateDefinition.any().setValue(SPREAD, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return gas ? GAS_CODEC : LIQUID_CODEC;
    }

    public boolean isGas() {
        return gas;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SPREAD);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /**
     * Lets a cloud of the brew loose at {@code pos} (legacy DispersalGas / DispersalLiquid): false if the spot is not free.
     * {@code lifetime} and {@code extent} are the brew's impact modifiers.
     */
    public static boolean release(ServerLevel level, BlockPos pos, boolean gas, List<String> items, int color, int lifetime, int extent, @Nullable Player thrower) {
        BlockState there = level.getBlockState(pos);
        if (!there.canBeReplaced() || there.getBlock() instanceof BrewCloudBlock || thrower != null && !level.mayInteract(thrower, pos)) {
            return false;
        }
        Block block = com.witcheryport.registry.WitcheryBlocks.ALL.get(gas ? "brewgas" : "brewliquid").get();
        level.setBlock(pos, block.defaultBlockState(), 3);
        if (level.getBlockEntity(pos) instanceof Entity cloud) {
            cloud.items = new ArrayList<>(items);
            cloud.color = color;
            cloud.duration = lifetime >= 0 ? 5 + lifetime * lifetime * 5 : 100;
            cloud.expansion = Math.min(4 + extent, 10);
            cloud.thrower = thrower == null ? null : thrower.getUUID();
            cloud.sync();
        }
        level.scheduleTick(pos, block, gas ? GAS_TICK : LIQUID_TICK);
        return true;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !oldState.is(this)) {
            level.scheduleTick(pos, this, gas ? GAS_TICK : LIQUID_TICK);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof Entity cloud) || cloud.items.isEmpty() || ++cloud.runTicks > 120) {
            level.removeBlock(pos, false);
            return;
        }
        touchCreatures(level, pos, cloud, random);
        int spread = state.getValue(SPREAD);
        if (gas) {
            if (spread >= cloud.expansion) {
                if (cloud.duration == 0 || cloud.duration > 0 && random.nextInt(cloud.duration) == 0) {
                    level.removeBlock(pos, false);
                    return;
                }
            } else {
                boolean expanded = false;
                for (int i = 0; i < GAS_DIRECTIONS.length && spread < cloud.expansion; i++) {
                    if (random.nextDouble() < GAS_CHANCE[i]) {
                        expanded |= spreadTo(level, pos.relative(GAS_DIRECTIONS[i]), Math.min(spread + 1, cloud.expansion), cloud);
                    }
                }
                if (expanded) {
                    level.setBlock(pos, state.setValue(SPREAD, Math.min(spread + 1, cloud.expansion)), 2);
                }
            }
        } else {
            if (++cloud.updateCount > 3 && (cloud.duration == 0 || random.nextInt(cloud.duration) == 0)) {
                level.removeBlock(pos, false);
                return;
            }
            BlockPos below = pos.below();
            if (isFree(level.getBlockState(below))) {
                spreadTo(level, below, spread, cloud);
            } else if (spread < cloud.expansion) {
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    if (random.nextDouble() < 0.6) {
                        spreadTo(level, pos.relative(direction), spread + 1, cloud);
                    }
                }
                level.setBlock(pos, state.setValue(SPREAD, cloud.expansion), 2);
            }
        }
        level.scheduleTick(pos, this, gas ? GAS_TICK : LIQUID_TICK);
    }

    private static boolean isFree(BlockState state) {
        return state.isAir() || state.is(Blocks.SNOW);
    }

    private boolean spreadTo(ServerLevel level, BlockPos to, int spread, Entity from) {
        if (!isFree(level.getBlockState(to))) {
            return false;
        }
        level.setBlock(to, defaultBlockState().setValue(SPREAD, spread), 3);
        if (level.getBlockEntity(to) instanceof Entity cloud) {
            cloud.items = new ArrayList<>(from.items);
            cloud.color = from.color;
            cloud.duration = from.duration;
            cloud.expansion = from.expansion;
            cloud.thrower = from.thrower;
            cloud.runTicks = from.runTicks;
            cloud.sync();
        }
        return true;
    }

    /** One chance in ten a tick (so about one in two a step) for each creature inside to be touched by the brew. */
    private void touchCreatures(ServerLevel level, BlockPos pos, Entity cloud, RandomSource random) {
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos))) {
            if (random.nextInt(2) != 0 || gas && living.hasEffect(WitcheryEffects.ALL.get("gasmask"))) {
                continue;
            }
            Player thrower = cloud.thrower == null ? null : level.getPlayerByUUID(cloud.thrower);
            Brewing.applyToEntity(level, living, cloud.items, new EffectModifiers(0.25, 0.5, false, Vec3.atCenterOf(pos), thrower));
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof Entity cloud)) {
            return;
        }
        int argb = 0xFF000000 | (cloud.color == 0 ? 0x3385A3 : cloud.color & 0xFFFFFF);
        for (int i = 0; i < (gas ? 3 : 2); i++) {
            double y = gas ? pos.getY() + random.nextDouble() : pos.getY() + 0.05 + random.nextDouble() * 0.15;
            level.addParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, argb), pos.getX() + random.nextDouble(), y, pos.getZ() + random.nextDouble(),
                    0.0, gas ? 0.01 : 0.0, 0.0);
        }
    }

    public static class Entity extends BlockEntity {
        private List<String> items = new ArrayList<>();
        private int color;
        private int duration;
        private int expansion;
        private int runTicks;
        private int updateCount;
        private @Nullable UUID thrower;

        public Entity(BlockPos pos, BlockState state) {
            super(WitcheryBlockEntities.BREW_CLOUD.get(), pos, state);
        }

        public List<String> getItems() {
            return items;
        }

        public int getExpansion() {
            return expansion;
        }

        private void sync() {
            setChanged();
            if (level != null) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
            }
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            output.putString("Items", String.join("|", items));
            output.putInt("Color", color);
            output.putInt("Duration", duration);
            output.putInt("Expansion", expansion);
            output.putInt("RunTicks", runTicks);
            output.putInt("UpdateCount", updateCount);
            if (thrower != null) {
                output.store("Thrower", UUIDUtil.CODEC, thrower);
            }
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            items = new ArrayList<>();
            for (String key : input.getStringOr("Items", "").split("\\|")) {
                if (!key.isEmpty()) {
                    items.add(key);
                }
            }
            color = input.getIntOr("Color", 0);
            duration = input.getIntOr("Duration", 5);
            expansion = input.getIntOr("Expansion", 4);
            runTicks = input.getIntOr("RunTicks", 0);
            updateCount = input.getIntOr("UpdateCount", 0);
            thrower = input.read("Thrower", UUIDUtil.CODEC).orElse(null);
        }

        @Override
        public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveCustomOnly(registries);
        }
    }
}
