package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.brew.EffectModifiers;
import com.witcheryport.brew.ImpactModifiers;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Triggered brews (legacy DispersalTriggered, BlockButtonBase, BlockLeverBase, BlockPressurePlateBase, BlockDoorBase and
 * TileEntityCursedBlock): a triggered brew that strikes a button, lever, pressure plate or wooden door turns it into a cursed
 * copy that looks the same. The next creature to use it gets the whole brew; each brew of the same kind thrown at it adds a
 * charge, and when the charges are spent the block is plain again.
 */
public final class CursedBlocks {
    private CursedBlocks() {
    }

    /** The cursed block for a plain one, or null. */
    private static @Nullable Block cursedFor(BlockState state) {
        if (state.is(Blocks.STONE_BUTTON)) {
            return block("cbuttonstone");
        } else if (state.is(BlockTags.WOODEN_BUTTONS)) {
            return block("cbuttonwood");
        } else if (state.is(Blocks.LEVER)) {
            return block("clever");
        } else if (state.is(Blocks.STONE_PRESSURE_PLATE)) {
            return block("cstonepressureplate");
        } else if (state.is(BlockTags.WOODEN_PRESSURE_PLATES)) {
            return block("cwoodpressureplate");
        } else if (state.is(block("snowpressureplate"))) {
            return block("csnowpressureplate");
        } else if (state.is(Blocks.OAK_DOOR)) {
            return block("cwoodendoor");
        }
        return null;
    }

    /** The plain block a cursed one goes back to. */
    private static Block plainFor(Block cursed) {
        String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(cursed).getPath();
        return switch (name) {
            case "cbuttonstone" -> Blocks.STONE_BUTTON;
            case "cbuttonwood" -> Blocks.OAK_BUTTON;
            case "clever" -> Blocks.LEVER;
            case "cstonepressureplate" -> Blocks.STONE_PRESSURE_PLATE;
            case "cwoodpressureplate" -> Blocks.OAK_PRESSURE_PLATE;
            case "csnowpressureplate" -> block("snowpressureplate");
            default -> Blocks.OAK_DOOR;
        };
    }

    private static Block block(String name) {
        return WitcheryBlocks.ALL.get(name).get();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState copyState(BlockState from, Block to) {
        BlockState state = to.defaultBlockState();
        for (Property property : from.getProperties()) {
            if (state.hasProperty(property)) {
                state = state.setValue(property, from.getValue(property));
            }
        }
        return state;
    }

    /** Curses whatever the brew struck (or the plate or door next to it); false if there is nothing to curse. */
    public static boolean curse(ServerLevel level, BrewData brew, @Nullable BlockPos struck, @Nullable Direction side, BlockPos at, ImpactModifiers impact,
            @Nullable Player thrower) {
        List<BlockPos> candidates = new ArrayList<>();
        if (struck != null) {
            candidates.add(struck);
            if (side != null) {
                candidates.add(struck.relative(side));
            }
        }
        candidates.add(at);
        for (BlockPos pos : candidates) {
            if (thrower != null && !level.mayInteract(thrower, pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
                pos = pos.below();
                state = level.getBlockState(pos);
            }
            if (level.getBlockEntity(pos) instanceof Curse curse) {
                curse.update(brew, thrower);
                return true;
            }
            Block cursed = cursedFor(state);
            if (cursed != null) {
                if (cursed instanceof Door) {
                    BlockState lower = copyState(state, cursed);
                    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2 | 16);
                    level.setBlock(pos, lower, 2 | 16);
                    level.setBlock(pos.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
                } else {
                    level.setBlock(pos, copyState(state, cursed), 2 | 16);
                }
                if (level.getBlockEntity(pos) instanceof Curse curse) {
                    curse.update(brew, thrower);
                }
                return true;
            }
        }
        return false;
    }

    /**
     * The creature that triggers a cursed block gets the brew; returns true while charges are left. When they run out the
     * block turns plain (keeping its state).
     */
    private static void trigger(Level level, BlockPos pos, Entity entity) {
        if (!(level instanceof ServerLevel server) || !(entity instanceof LivingEntity living) || !(level.getBlockEntity(pos) instanceof Curse curse)
                || curse.items.isEmpty()) {
            return;
        }
        Player thrower = curse.thrower == null ? null : server.getPlayerByUUID(curse.thrower);
        Brewing.applyToEntity(server, living, curse.items, new EffectModifiers(1.0, 1.0, false, living.position(), thrower));
        server.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000 | (curse.color == 0 ? 0x3385A3 : curse.color & 0xFFFFFF)),
                living.getX(), living.getY() + 1.0, living.getZ(), 16, 0.5, 0.5, 0.5, 0.0);
        server.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 0.6F);
        if (--curse.count > 0) {
            curse.setChanged();
            return;
        }
        BlockState state = level.getBlockState(pos);
        Block plain = plainFor(state.getBlock());
        if (state.getBlock() instanceof DoorBlock) {
            BlockState lower = copyState(state, plain);
            level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2 | 16);
            level.setBlock(pos, lower, 2 | 16);
            level.setBlock(pos.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
        } else {
            level.setBlock(pos, copyState(state, plain), 3);
        }
    }

    /** The curse a cursed block carries. */
    public static class Curse extends BlockEntity {
        private List<String> items = new ArrayList<>();
        private int color;
        private int count;
        private @Nullable UUID thrower;

        public Curse(BlockPos pos, BlockState state) {
            super(WitcheryBlockEntities.CURSED_BLOCK.get(), pos, state);
        }

        public int getCount() {
            return count;
        }

        public List<String> getItems() {
            return items;
        }

        /** A brew of the same kind adds a charge; another kind replaces the curse. */
        void update(BrewData brew, @Nullable Player by) {
            if (!items.isEmpty() && items.equals(brew.items())) {
                count++;
            } else {
                items = new ArrayList<>(brew.items());
                color = brew.color();
                count = 1;
                thrower = by == null ? null : by.getUUID();
            }
            setChanged();
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            output.putString("Items", String.join("|", items));
            output.putInt("Color", color);
            output.putInt("Count", count);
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
            count = input.getIntOr("Count", 0);
            thrower = input.read("Thrower", UUIDUtil.CODEC).orElse(null);
        }
    }

    public static class Button extends ButtonBlock implements EntityBlock {
        public Button(BlockSetType type, int ticksToStayPressed, Properties properties) {
            super(type, ticksToStayPressed, properties);
        }

        @Override
        public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Curse(pos, state);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!state.getValue(POWERED)) {
                trigger(level, pos, player);
                state = level.getBlockState(pos);
            }
            return state.getBlock() == this ? super.useWithoutItem(state, level, pos, player, hit) : state.useWithoutItem(level, player, hit);
        }
    }

    public static class Lever extends LeverBlock implements EntityBlock {
        public Lever(Properties properties) {
            super(properties);
        }

        @Override
        public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Curse(pos, state);
        }

        @Override
        protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
            return new ItemStack(Items.LEVER);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            InteractionResult result = super.useWithoutItem(state, level, pos, player, hit);
            trigger(level, pos, player);
            return result;
        }
    }

    public static class Plate extends PressurePlateBlock implements EntityBlock {
        public Plate(BlockSetType type, Properties properties) {
            super(type, properties);
        }

        @Override
        public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Curse(pos, state);
        }

        @Override
        protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean isPrecise) {
            if (!level.isClientSide() && !state.getValue(POWERED) && entity instanceof LivingEntity) {
                trigger(level, pos, entity);
                BlockState now = level.getBlockState(pos);
                if (now.getBlock() != this) {
                    now.entityInside(level, pos, entity, applier, isPrecise);
                    return;
                }
            }
            super.entityInside(state, level, pos, entity, applier, isPrecise);
        }
    }

    public static class Door extends DoorBlock implements EntityBlock {
        public Door(BlockSetType type, Properties properties) {
            super(type, properties);
        }

        @Override
        public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new Curse(pos, state) : null;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            trigger(level, lower, player);
            BlockState now = level.getBlockState(pos);
            return now.getBlock() == this ? super.useWithoutItem(now, level, pos, player, hit) : now.useWithoutItem(level, player, hit);
        }
    }
}
