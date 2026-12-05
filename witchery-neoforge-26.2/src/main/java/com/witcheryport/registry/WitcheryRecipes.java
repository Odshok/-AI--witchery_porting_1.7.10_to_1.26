package com.witcheryport.registry;

import com.witcheryport.Witchery;
import com.witcheryport.item.AttachTaglockRecipe;
import com.witcheryport.item.BitingBeltRecipe;
import com.witcheryport.item.HunterClothesUpgradeRecipe;
import com.witcheryport.item.LeonardsUrnUpgradeRecipe;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Witchery's own crafting recipe types (the machine recipes are Java tables, see brewing/). */
public final class WitcheryRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Witchery.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<BitingBeltRecipe>> BITING_BELT_POTION =
            SERIALIZERS.register("biting_belt_potion", () -> BitingBeltRecipe.SERIALIZER);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AttachTaglockRecipe>> ATTACH_TAGLOCK = SERIALIZERS.register("attach_taglock",
            () -> AttachTaglockRecipe.SERIALIZER);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<com.witcheryport.item.BiomeCopyRecipe>> BIOME_COPY = SERIALIZERS.register("biome_copy",
            () -> com.witcheryport.item.BiomeCopyRecipe.SERIALIZER);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<HunterClothesUpgradeRecipe>> HUNTER_CLOTHES_UPGRADE =
            SERIALIZERS.register("hunter_clothes_upgrade", () -> HunterClothesUpgradeRecipe.SERIALIZER);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<LeonardsUrnUpgradeRecipe>> LEONARDS_URN_UPGRADE =
            SERIALIZERS.register("leonards_urn_upgrade", () -> LeonardsUrnUpgradeRecipe.SERIALIZER);

    private WitcheryRecipes() {
    }
}
