package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/**
 * Book of Biomes, extended edition (legacy ItemBook, id bookbiomes2): one page per biome. The open page is the
 * {@code witchery:biome} component (the biome key, not the page number, so notes keep their biome when mods or data
 * packs add biomes); crafted with paper it copies that page into a biome note.
 */
public class BiomeBookItem extends Item {
    /** The page of a new book: legacy page 0 is the first beach biome. */
    public static final ResourceKey<Biome> DEFAULT = Biomes.BEACH;

    public BiomeBookItem(Properties properties) {
        super(properties);
    }

    public static ResourceKey<Biome> selected(ItemStack stack) {
        return stack.getOrDefault(WitcheryComponents.BIOME.get(), DEFAULT);
    }

    public static void select(ItemStack stack, ResourceKey<Biome> biome) {
        stack.set(WitcheryComponents.BIOME.get(), biome);
    }

    /** Opens the book on the client; the page the player leaves it on comes back as a {@link com.witcheryport.network.BiomePagePayload}. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            com.witcheryport.client.WitcheryClientEvents.openBiomeBook(hand);
        }
        return InteractionResult.SUCCESS;
    }

    /** Server side of the page packet: turns the book in that hand to the biome, if it is a biome of this world. */
    public static boolean turnTo(ServerPlayer player, InteractionHand hand, ResourceKey<Biome> biome) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof BiomeBookItem)
                || player.level().registryAccess().lookupOrThrow(Registries.BIOME).get(biome).isEmpty()) {
            return false;
        }
        select(stack, biome);
        return true;
    }

    /** The translated name of a biome. */
    public static Component biomeName(ResourceKey<Biome> biome) {
        return Component.translatable(biome.identifier().toLanguageKey("biome"));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.translatable("witchery.biomebook.currentpage", biomeName(selected(stack)).copy().withStyle(ChatFormatting.DARK_PURPLE)));
        builder.accept(Component.empty());
        for (int line = 1; line <= 3; line++) {
            builder.accept(Component.translatable("item.witchery.bookbiomes2.tip" + line).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        }
    }
}
