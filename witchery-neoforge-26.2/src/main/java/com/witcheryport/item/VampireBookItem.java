package com.witcheryport.item;

import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.VampireEvents;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Observations of an Immortal. Each page added (hold a page in the other hand and read) lets the quests lead one level higher:
 * the book with n pages allows level n + 1, and at least 3. Reading shows the hint for the vampire's current level.
 */
public class VampireBookItem extends Item {
    public static final int MAX_PAGES = 9;

    public VampireBookItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static int pages(ItemStack book) {
        return book.getOrDefault(WitcheryComponents.BOOK_PAGES.get(), 0);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack book = player.getItemInHand(hand);
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (other.is(WitcheryItems.ALL.get("ingredient_vbookpage").get()) && pages(book) < MAX_PAGES) {
            other.shrink(1);
            book.set(WitcheryComponents.BOOK_PAGES.get(), pages(book) + 1);
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
            serverPlayer.sendSystemMessage(Component.translatable("witchery.vampire.book.pages", pages(book)), true);
        }
        Vampirism.increaseCap(serverPlayer, pages(book) + 1);
        VampireEvents.showHint(serverPlayer);
        return InteractionResult.SUCCESS;
    }
}
