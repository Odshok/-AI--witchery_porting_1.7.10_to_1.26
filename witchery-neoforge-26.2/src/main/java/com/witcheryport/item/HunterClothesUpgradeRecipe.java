package com.witcheryport.item;

import java.util.List;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.registry.WitcheryRecipes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.NormalCraftingRecipe;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.level.Level;

/** The shaped hunter upgrades keep the dye and wear of the clothing in the center. */
public final class HunterClothesUpgradeRecipe extends NormalCraftingRecipe {
    private static final MapCodec<HunterClothesUpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            CraftingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
            ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(recipe -> recipe.result)
    ).apply(instance, HunterClothesUpgradeRecipe::new));
    private static final StreamCodec<RegistryFriendlyByteBuf, HunterClothesUpgradeRecipe> STREAM_CODEC = StreamCodec.composite(
            CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
            CraftingBookInfo.STREAM_CODEC, recipe -> recipe.bookInfo,
            ShapedRecipePattern.STREAM_CODEC, recipe -> recipe.pattern,
            ItemStackTemplate.STREAM_CODEC, recipe -> recipe.result,
            HunterClothesUpgradeRecipe::new);
    public static final RecipeSerializer<HunterClothesUpgradeRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);

    private final ShapedRecipePattern pattern;
    private final ItemStackTemplate result;
    private final ShapedRecipe shaped;

    private HunterClothesUpgradeRecipe(CommonInfo commonInfo, CraftingBookInfo bookInfo, ShapedRecipePattern pattern, ItemStackTemplate result) {
        super(commonInfo, bookInfo);
        this.pattern = pattern;
        this.result = result;
        this.shaped = new ShapedRecipe(commonInfo, bookInfo, pattern, result);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return shaped.matches(input, level);
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        return TransmuteRecipe.createWithOriginalComponents(result, input.getItem(input.width() / 2, input.height() / 2));
    }

    @Override
    public RecipeSerializer<HunterClothesUpgradeRecipe> getSerializer() {
        return WitcheryRecipes.HUNTER_CLOTHES_UPGRADE.get();
    }

    @Override
    protected PlacementInfo createPlacementInfo() {
        return shaped.placementInfo();
    }

    @Override
    public List<RecipeDisplay> display() {
        return shaped.display();
    }
}
