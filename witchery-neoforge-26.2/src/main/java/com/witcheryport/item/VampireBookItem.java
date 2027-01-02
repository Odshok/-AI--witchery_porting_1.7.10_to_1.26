package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.book.GuideBook;
import com.witcheryport.book.GuideBookItem;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.VampireEvents;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * Observations of an Immortal. Each page added (hold a page in the other hand and read) lets the quests lead one level higher:
 * the book with n pages allows level n + 1, and at least 3. Reading shows the hint for the vampire's current level.
 */
public final class VampireBookItem extends GuideBookItem {
    public static final int MAX_PAGES = 9;

    public VampireBookItem(Properties properties) {
        super(properties.stacksTo(1), GuideBook.VAMPIRE);
    }

    public static int pages(ItemStack book) {
        return Mth.clamp(book.getOrDefault(WitcheryComponents.BOOK_PAGES.get(), 0), 0, MAX_PAGES);
    }

    static boolean isTornPage(ItemStack stack) {
        return stack.is(WitcheryItems.ALL.get("ingredient_vbookpage").get());
    }

    static boolean canRestore(ItemStack stack) {
        return stack.getItem() instanceof VampireBookItem && pages(stack) < MAX_PAGES;
    }

    static boolean restorePage(ItemStack book) {
        if (!canRestore(book)) return false;
        book.set(WitcheryComponents.BOOK_PAGES.get(), pages(book) + 1);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.translatable("witchery.guide.vampire.pages", pages(stack), MAX_PAGES));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack book = player.getItemInHand(hand);
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (isTornPage(other) && restorePage(book)) {
            other.shrink(1);
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
            serverPlayer.sendSystemMessage(Component.translatable("witchery.vampire.book.pages", pages(book)), true);
        }
        Vampirism.increaseCap(serverPlayer, pages(book) + 1);
        VampireEvents.showHint(serverPlayer);
        return super.use(level, player, hand);
    }
}
