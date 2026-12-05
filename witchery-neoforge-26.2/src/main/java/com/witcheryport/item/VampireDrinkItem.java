package com.witcheryport.item;

import java.util.function.BiConsumer;

import com.witcheryport.vampire.Vampirism;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

/** A vial of blood to drink: warm blood feeds a vampire (and sickens anyone else), Lilith's blood makes or raises one. */
public class VampireDrinkItem extends Item {
    private final BiConsumer<ServerPlayer, ItemStack> onDrunk;

    public VampireDrinkItem(Properties properties, BiConsumer<ServerPlayer, ItemStack> onDrunk) {
        super(properties.stacksTo(16));
        this.onDrunk = onDrunk;
    }

    public static void warmBlood(ServerPlayer player, ItemStack stack) {
        if (Vampirism.isVampire(player)) {
            Vampirism.addBlood(player, 500);
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0));
        }
    }

    public static void lilithsBlood(ServerPlayer player, ItemStack stack) {
        if (Vampirism.level(player) == 10) {
            Vampirism.addBlood(player, 2000);
        } else {
            Vampirism.levelUp(player);
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 32;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.DRINK;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (user instanceof ServerPlayer player) {
            level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
            onDrunk.accept(player, stack);
            if (!player.isCreative()) {
                stack.shrink(1);
            }
        }
        return stack;
    }
}
