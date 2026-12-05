package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.werewolf.WerewolfEvents;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** The held-use Moon Charm from Witchery 1.7.10. */
public final class MoonCharmItem extends Item {
    public MoonCharmItem(Properties properties) {
        super(properties.durability(49).repairable(Items.GOLD_INGOT).rarity(Rarity.RARE));
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 60;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof ServerPlayer player)
                || remaining != Math.max((WerewolfPlayer.level(player) - 1) * 4, 1)) {
            return;
        }
        boolean shifted = WerewolfEvents.shiftWithCharm(player);
        server.sendParticles(shifted ? ParticleTypes.EXPLOSION : ParticleTypes.SMOKE,
                player.getX(), player.getY(0.5), player.getZ(), shifted ? 16 : 8, 0.5, 0.5, 0.5, 0.0);
        server.playSound(null, player.blockPosition(), shifted ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.NOTE_BLOCK_PLING.value(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        stack.hurtAndBreak(1, player, player.getUsedItemHand());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("item.witchery.mooncharm.tip"));
    }
}
