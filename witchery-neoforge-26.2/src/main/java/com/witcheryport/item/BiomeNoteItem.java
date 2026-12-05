package com.witcheryport.item;

import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;

/**
 * Biome note (legacy ItemBiomeNote): a page copied from the book of biomes, named after its biome ("Biome Forest").
 * The shifting seasons brew turns the land into that biome.
 */
public class BiomeNoteItem extends Item {
    public BiomeNoteItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceKey<Biome> biome = stack.get(WitcheryComponents.BIOME.get());
        return Component.translatable(getDescriptionId(), biome == null ? Component.empty() : BiomeBookItem.biomeName(biome));
    }
}
