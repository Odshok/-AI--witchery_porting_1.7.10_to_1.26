package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.vampire.Vampirism;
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
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** The wolf token adjusts the holder's supernatural level (legacy ItemWolfToken). */
public final class WolfTokenItem extends Item {
    public WolfTokenItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 20;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof ServerPlayer player) || remaining != 1) {
            return;
        }
        if (player.isShiftKeyDown()) {
            Vampirism.setLevel(player, (Vampirism.level(player) + 1) % (Vampirism.MAX_LEVEL + 1));
        } else {
            WerewolfPlayer.setLevel(player, (WerewolfPlayer.level(player) + 1) % (WerewolfPlayer.MAX_LEVEL + 1));
        }
        server.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY(0.5), player.getZ(),
                16, 0.6, 0.6, 0.6, 0.0);
        server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("item.witchery.wolftoken.tip.werewolf"));
        lines.accept(Component.translatable("item.witchery.wolftoken.tip.vampire"));
    }
}
