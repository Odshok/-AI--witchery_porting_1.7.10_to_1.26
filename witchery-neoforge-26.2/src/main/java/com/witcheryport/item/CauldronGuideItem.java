package com.witcheryport.item;

import java.util.ArrayList;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;

/** The Witchery cauldron guide uses the vanilla read-only book screen. */
public class CauldronGuideItem extends WrittenBookItem {
    private static final String KEY = "witchery.cauldron_guide.";
    private static final WrittenBookContent CONTENT = content();

    public CauldronGuideItem(Properties properties) {
        super(properties.stacksTo(1).component(DataComponents.WRITTEN_BOOK_CONTENT, CONTENT));
    }

    private static WrittenBookContent content() {
        String[] sections = {"cauldron", "brewing", "capacity", "modifiers", "dispersal", "crafting", "rituals", "example"};
        var index = Component.translatable("item.witchery.cauldronbook").withStyle(ChatFormatting.BOLD);
        var pages = new ArrayList<Filterable<Component>>();
        for (int i = 0; i < sections.length; i++) {
            String key = KEY + sections[i];
            int page = i + 2;
            index.append("\n").append(Component.translatable(key + ".title")
                    .withStyle(style -> style.withClickEvent(new ClickEvent.ChangePage(page))
                            .withColor(ChatFormatting.DARK_BLUE)));
            pages.add(Filterable.passThrough(Component.empty()
                    .append(Component.translatable(key + ".title").withStyle(ChatFormatting.BOLD))
                    .append("\n\n").append(Component.translatable(key + ".text"))));
        }
        pages.addFirst(Filterable.passThrough(index));
        return new WrittenBookContent(Filterable.passThrough("Witches' Brews"), "Witchery", 0, pages, true);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        var book = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer && !book.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
            book.set(DataComponents.WRITTEN_BOOK_CONTENT, CONTENT);
            serverPlayer.containerMenu.broadcastChanges();
        }
        return super.use(level, player, hand);
    }
}
