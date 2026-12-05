package com.witcheryport.item;

import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;

/** A bottle of a brew made in the cauldron: drunk, or (when made a splash) thrown. See {@link Brewing}. */
public class BrewBottleItem extends Item {
    public BrewBottleItem(Properties properties) {
        super(properties.stacksTo(8));
    }

    private static BrewData data(ItemStack stack) {
        return stack.getOrDefault(WitcheryComponents.BREW.get(), BrewData.EMPTY);
    }

    public static boolean isSplash(ItemStack stack) {
        return Brewing.isSplash(data(stack).items());
    }

    public static void registerDispenserBehavior() {
        var eject = new DefaultDispenseItemBehavior();
        var throwBrew = new DefaultDispenseItemBehavior() {
            @Override
            protected ItemStack execute(BlockSource source, ItemStack stack) {
                Direction face = source.state().getValue(DispenserBlock.FACING);
                var at = DispenserBlock.getDispensePosition(source);
                var brew = new ThrownBrew(source.level(), at, stack);
                brew.shoot(face.getStepX(), face.getStepY() + 0.1, face.getStepZ(), 1.375F, 3.0F);
                if (source.level().addFreshEntity(brew)) {
                    brew.applyOnProjectileSpawned(source.level(), stack);
                    stack.shrink(1);
                }
                return stack;
            }

            @Override
            protected void playSound(BlockSource source) {
                source.level().levelEvent(1002, source.pos(), 0);
            }
        };
        DispenserBlock.registerBehavior(WitcheryItems.ALL.get("brewbottle").get(),
                (source, stack) -> (isSplash(stack) ? throwBrew : eject).dispense(source, stack));
    }

    static boolean launch(ServerLevel level, Player player, ItemStack stack) {
        float speed = stack.has(WitcheryComponents.BREW.get()) ? 0.75F : 0.5F;
        var brew = new ThrownBrew(level, player, stack);
        brew.shootFromRotation(player, player.getXRot(), player.getYRot(), -20.0F, speed, 1.0F);
        if (!level.addFreshEntity(brew)) return false;
        brew.applyOnProjectileSpawned(level, stack);
        return true;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isSplash(stack)) {
            if (level instanceof ServerLevel serverLevel && !launch(serverLevel, player, stack)) return InteractionResult.FAIL;
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
            stack.consume(1, player);
            return InteractionResult.SUCCESS;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return Brewing.drinkSpeed(data(stack).items());
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.DRINK;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (level instanceof ServerLevel serverLevel && user instanceof Player player) {
            Brewing.drink(serverLevel, player, data(stack).items());
            level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
            if (!player.isCreative()) {
                stack.shrink(1);
                ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
                if (stack.isEmpty()) {
                    return bottle;
                }
                player.getInventory().add(bottle);
            }
        }
        return stack;
    }
}
