package com.witcheryport.block;

import com.witcheryport.registry.WitcherySounds;
import net.minecraft.sounds.SoundEvent;
import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.brew.BrewAction;
import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The Witch's Cauldron, where brews are made from whatever is thrown in. See {@link CauldronBlockEntity}. */
public class CauldronBlock extends BaseEntityBlock {
    private static final SoundEvent BUBBLE = WitcherySounds.event("random.blop");
    public static final MapCodec<CauldronBlock> CODEC = simpleCodec(CauldronBlock::new);
    private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 14.0, 15.0);
    /** What one bottle takes from a full pot at each yield level (the legacy table). */
    private static final int[] BOTTLE_AMOUNTS = {3000, 1500, 1000, 750, 600, 500, 375, 300, 200, 100};

    public CauldronBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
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
        return new CauldronBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, WitcheryBlockEntities.CAULDRON.get(), CauldronBlockEntity::serverTick);
    }

    /** How many bottles of the pot's brew the brewer gets: the pot's yield level, from what they wear and what they drank. */
    public static int bottleAmount(Player player, CauldronBlockEntity cauldron) {
        int gear = 0;
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        gear += head.is(WitcheryItems.ALL.get("witchhat").get()) ? 1 : 0;
        gear += head.is(WitcheryItems.ALL.get("babashat").get()) ? 2 : 0;
        gear += chest.is(WitcheryItems.ALL.get("witchrobe").get()) ? 1 : 0;
        gear += chest.is(WitcheryItems.ALL.get("necromancerrobe").get()) ? 1 : 0;
        var expertise = player.getEffect(WitcheryEffects.ALL.get("brewingexpertise"));
        int potion = expertise == null ? 0 : expertise.getAmplifier() + 1;
        int familiar = com.witcheryport.familiar.Familiar.hasBrewMastery(player) ? 1 : 0;
        int skill = com.witcheryport.brew.BrewSkill.get(player) / 30;
        int yield;
        if (skill == 0) {
            yield = 0;
        } else if (skill == 1) {
            yield = gear < 1 && potion < 1 ? 1 : 2;
        } else if (gear >= 3 && potion >= 3 && familiar >= 1) {
            yield = 9;
        } else if (gear >= 2 && potion >= 3 && familiar >= 1) {
            yield = 8;
        } else if (gear >= 2 && potion >= 3) {
            yield = 7;
        } else if (gear >= 2 && potion >= 2) {
            yield = 6;
        } else if (gear >= 2 && potion >= 1) {
            yield = 5;
        } else if (gear < 2 && potion < 1) {
            yield = gear < 1 ? 2 : 3;
        } else {
            yield = 4;
        }
        int index = Math.max(yield - Math.max(Brewing.yieldPenalty(cauldron.getBrew().items()) - 0, 0), 0);
        return BOTTLE_AMOUNTS[Math.min(index, BOTTLE_AMOUNTS.length - 1)];
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof CauldronBlockEntity cauldron)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        boolean server = !level.isClientSide();
        if (stack.is(Items.WATER_BUCKET)) {
            if (server && cauldron.fill(1000) > 0) {
                if (!player.isCreative()) {
                    player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                }
                level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.5F, 1.0F);
            }
            return InteractionResult.SUCCESS;
        }
        if (stack.is(Items.BUCKET) && cauldron.isFilled() && !cauldron.hasBrew() && cauldron.getWater() >= 1000) {
            if (server) {
                cauldron.drain(1000);
                if (!player.isCreative()) {
                    give(level, pos, player, hand, stack, new ItemStack(Items.WATER_BUCKET));
                }
                level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.5F, 1.0F);
            }
            return InteractionResult.SUCCESS;
        }
        if (stack.is(Items.GLASS_BOTTLE) && cauldron.isFilled()) {
            if (server) {
                bottle(level, pos, player, hand, stack, cauldron);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    private void bottle(Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack stack, CauldronBlockEntity cauldron) {
        ItemStack result;
        int amount;
        if (!cauldron.hasBrew()) {
            if (cauldron.getWater() < 333) {
                return;
            }
            result = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            amount = 333;
        } else {
            amount = bottleAmount(player, cauldron);
            if (!cauldron.isBoiling() || !cauldron.isPowered() || amount > cauldron.getWater()) {
                return;
            }
            int power = cauldron.getPower();
            if (power != 0 && !PowerSources.consume(level, pos, power)) {
                return;
            }
            result = Brewing.bottle(cauldron.getBrew(), new ItemStack(WitcheryItems.ALL.get("brewbottle").get()));
            com.witcheryport.brew.BrewSkill.onBottled(player, cauldron.getBrew().items());
        }
        cauldron.drain(amount);
        level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.5F, 1.0F);
        give(level, pos, player, hand, stack, result);
    }

    private static void give(Level level, BlockPos pos, Player player, InteractionHand hand, ItemStack held, ItemStack reward) {
        if (held.getCount() == 1) {
            player.setItemInHand(hand, reward);
        } else {
            held.shrink(1);
            if (!player.getInventory().add(reward)) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, reward);
            }
        }
    }

    /** Things thrown in: gypsum empties the pot, quicklime blows a brew up, an ingredient joins the brew. */
    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (level.isClientSide() || !(entity instanceof ItemEntity itemEntity) || !(level.getBlockEntity(pos) instanceof CauldronBlockEntity cauldron) || !cauldron.isFilled()) {
            return;
        }
        ItemStack thrown = itemEntity.getItem();
        String key = Brewing.keyOf(thrown);
        if (key.equals("witchery:ingredient_gypsum")) {
            thrown.shrink(1);
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 2.0F);
            cauldron.drain(cauldron.getWater());
        } else if (key.equals("witchery:ingredient_quicklime") && cauldron.hasBrew()) {
            thrown.shrink(1);
            level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, Math.min(1.0F + cauldron.getBrew().items().size() * 0.5F, 10.0F), Level.ExplosionInteraction.NONE);
            cauldron.drain(cauldron.getWater());
        } else if (cauldron.isBoiling()) {
            BrewAction action = Brewing.actionFor(thrown);
            if (action != null && cauldron.addItem(action, thrown)) {
                var remainder = thrown.getCraftingRemainder();
                thrown.shrink(1);
                if (remainder != null) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, remainder.create());
                }
                level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.4F, 1.2F);
            }
        }
        if (thrown.isEmpty()) {
            itemEntity.discard();
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof CauldronBlockEntity cauldron && cauldron.isBoiling()) {
            double y = pos.getY() + 0.3 + cauldron.fillFraction() * 0.5;
            if (cauldron.hasBrew() && random.nextInt(5) == 0) {
                level.playLocalSound(pos.getX() + 0.5, y, pos.getZ() + 0.5, BUBBLE, SoundSource.BLOCKS,
                        0.8F + random.nextFloat() * 0.2F, 0.8F + random.nextFloat() * 0.2F, false);
            }
            level.addParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, cauldron.getColor()), pos.getX() + 0.2 + random.nextDouble() * 0.6, y,
                    pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0.0, 0.0, 0.0);
            if (cauldron.isPowered()) {
                level.addParticle(ParticleTypes.WITCH, pos.getX() + 0.3 + random.nextDouble() * 0.4, y, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0.0, 0.05, 0.0);
            }
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        return super.playerWillDestroy(level, pos, state, player);
    }
}
