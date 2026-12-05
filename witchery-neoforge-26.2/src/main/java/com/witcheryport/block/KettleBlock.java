package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.KettleBlockEntity;
import com.witcheryport.brewing.KettleRecipes;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The witches' kettle: a water-filled pot over a fire in which brews are made. See {@link KettleBlockEntity}. */
public class KettleBlock extends BaseEntityBlock {
    public static final MapCodec<KettleBlock> CODEC = simpleCodec(KettleBlock::new);
    private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 15.0, 15.0);

    /** Legacy ModelKettle: the crossbar shows unless a solid block sits on the kettle; one or two bottles hang by it. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty CROSSBAR =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("crossbar");
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty BOTTLES =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("bottles", 0, 2);

    public KettleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH).setValue(CROSSBAR, true).setValue(BOTTLES, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING, CROSSBAR, BOTTLES);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos above = context.getClickedPos().above();
        return defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, context.getHorizontalDirection().getOpposite())
                .setValue(CROSSBAR, !context.getLevel().getBlockState(above).isSolidRender());
    }

    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader level, net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        if (direction == Direction.UP) {
            return state.setValue(CROSSBAR, !neighbor.isSolidRender());
        }
        return state;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new KettleBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, WitcheryBlockEntities.KETTLE.get(), KettleBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof KettleBlockEntity kettle)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        boolean server = !level.isClientSide();

        if (stack.is(Items.GLASS_BOTTLE) && kettle.isReady()) {
            ItemStack result = kettle.getItem(KettleBlockEntity.RESULT_SLOT);
            KettleRecipes.Recipe recipe = KettleRecipes.findRecipeFor(result);
            if (recipe != null && com.witcheryport.familiar.Familiar.isBrewableBy(recipe.familiarType(), player) && server) {
                ItemStack brew = kettle.takeOneResult();
                brew.grow(clothingBonus(level.getRandom(), player, recipe));
                giveToPlayer(level, pos, player, hand, stack, brew);
                level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.5F, 1.0F);
            }
            return InteractionResult.SUCCESS;
        }
        if (stack.is(Items.WATER_BUCKET)) {
            if (server && kettle.fillWater()) {
                if (!player.isCreative()) {
                    player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                }
                level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.5F, 1.0F);
            }
            return InteractionResult.SUCCESS;
        }
        if (stack.is(Items.BUCKET) && kettle.isFilled()) {
            if (server && kettle.drainWater()) {
                if (!player.isCreative()) {
                    giveToPlayer(level, pos, player, hand, stack, new ItemStack(Items.WATER_BUCKET));
                }
                level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.5F, 1.0F);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    /** Steam and sparkles over the pot: smoke when ruined, slime and swirls when a brew is ready or cooking. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof KettleBlockEntity kettle)) {
            return;
        }
        double x = pos.getX() + 0.45;
        double y = pos.getY() + 0.4;
        double z = pos.getZ() + 0.5;
        if (kettle.isRuined()) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, x, y, z, 0.0, 0.0, 0.0);
        } else if (kettle.isReady()) {
            level.addParticle(ParticleTypes.ITEM_SLIME, x, y, z, 0.0, 0.0, 0.0);
            level.addParticle(kettle.isPowered() ? ParticleTypes.WITCH : swirl(kettle), x, y, z, 0.0, 0.0, 0.0);
        } else if (kettle.isBrewing()) {
            level.addParticle(swirl(kettle), x, y, z, 0.0, 0.0, 0.0);
        }
    }

    private static ColorParticleOption swirl(KettleBlockEntity kettle) {
        int color = kettle.getColor() == 0 ? 0xFF3F5F7F : kettle.getColor();
        return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, color);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (level.isClientSide() || !(entity instanceof ItemEntity itemEntity) || !(level.getBlockEntity(pos) instanceof KettleBlockEntity kettle)) {
            return;
        }
        ItemStack thrown = itemEntity.getItem();
        if (kettle.acceptThrownItem(thrown, thrown.is(Items.GLASS_BOTTLE))) {
            itemEntity.discard();
            if (!thrown.is(Items.GLASS_BOTTLE) && kettle.isFilled()) {
                level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.4F, 1.2F);
            }
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof KettleBlockEntity kettle) {
            for (ItemStack stack : kettle.getDrops()) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            }
            kettle.getDrops().clear();
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** Legacy kettle bonuses from hats, the matching robe, and a brewing familiar. */
    public static int clothingBonus(net.minecraft.util.RandomSource random, Player player, KettleRecipes.Recipe recipe) {
        if (recipe.hatBonus() <= 0) {
            return 0;
        }
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        double first = 0.0;
        double second = 0.0;
        if (head.is(WitcheryItems.ALL.get("witchhat").get())) {
            first = 0.35;
        } else if (head.is(WitcheryItems.ALL.get("babashat").get())) {
            first = 0.25;
            second = 0.25;
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean raising = recipe.output() == WitcheryItems.ALL.get("ingredient_brewraising").get();
        if (chest.is(WitcheryItems.ALL.get(raising ? "necromancerrobe" : "witchrobe").get())) {
            first += 0.35;
        }
        // a toad familiar out beside the brewer adds five percent
        if (com.witcheryport.familiar.Familiar.hasBrewMastery(player)) {
            first += 0.05;
            if (second > 0.0) {
                second += 0.05;
            }
        }
        int bonus = 0;
        if (first > 0.0 && random.nextDouble() <= first) {
            bonus += recipe.hatBonus();
        }
        if (second > 0.0 && random.nextDouble() <= second) {
            bonus += recipe.hatBonus();
        }
        return bonus;
    }

    private static void giveToPlayer(Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack held, ItemStack reward) {
        if (held.getCount() == 1) {
            player.setItemInHand(hand, reward);
        } else {
            held.shrink(1);
            if (!player.getInventory().add(reward)) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, reward);
            }
        }
    }
}
