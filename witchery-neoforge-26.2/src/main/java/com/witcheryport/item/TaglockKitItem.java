package com.witcheryport.item;

import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import com.witcheryport.block.entity.LeechChestBlockEntity;

/** Collects a hair of a creature (right-click it); curse rituals use the bound kit to find their victim. */
public class TaglockKitItem extends ScryingItem {
    public TaglockKitItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
            java.util.function.Consumer<Component> builder, net.minecraft.world.item.TooltipFlag flag) {
        builder.accept(PoppetItem.bindingLine(stack, false));
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (stack.has(WitcheryComponents.BOUND_ENTITY.get())) {
            return InteractionResult.PASS;
        }
        if (player.level() instanceof ServerLevel level) {
            if (!Taglocks.allowCollection(level, player, target)) return InteractionResult.FAIL;
            bind(stack, player, hand, target);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !context.getLevel().getBlockState(context.getClickedPos())
                .is(com.witcheryport.registry.WitcheryBlocks.ALL.get("leechchest").get())) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            LivingEntity victim = level.getBlockEntity(context.getClickedPos()) instanceof LeechChestBlockEntity chest
                    ? chest.takeTaglock(level, player) : null;
            if (victim != null) {
                bind(stack, player, context.getHand(), victim);
            } else {
                level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_SNARE.value(),
                        net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** A blood rose gives the hair of the last player it pricked (legacy onItemUseFirst). */
    @Override
    public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        if (player == null || stack.has(WitcheryComponents.BOUND_ENTITY.get())
                || !context.getLevel().getBlockState(context.getClickedPos()).is(com.witcheryport.registry.WitcheryBlocks.ALL.get("bloodrose").get())) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            LivingEntity victim = com.witcheryport.block.BloodRoseBlock.takeBlood(level, context.getClickedPos(), player);
            if (victim != null) {
                bind(stack, player, context.getHand(), victim);
            } else {
                level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_SNARE.value(),
                        net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static void bind(ItemStack stack, Player player, InteractionHand hand, LivingEntity target) {
        ItemStack bound = stack.split(1);
        bound.set(WitcheryComponents.BOUND_ENTITY.get(), new BoundEntity(target.getUUID(), target.getName().getString()));
        bound.remove(WitcheryComponents.TAGLOCK_CREATURE_TYPE.get());
        if (!(target instanceof Player) && !target.hasCustomName()) {
            bound.set(WitcheryComponents.TAGLOCK_CREATURE_TYPE.get(), EntityType.getKey(target.getType()));
        }
        if (stack.isEmpty()) {
            player.setItemInHand(hand, bound);
        } else if (!player.getInventory().add(bound)) {
            player.drop(bound, false);
        }
        player.sendOverlayMessage(Component.translatable("witchery.taglock.bound", target.getName()));
    }
}
