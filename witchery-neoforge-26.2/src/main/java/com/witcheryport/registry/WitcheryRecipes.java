package com.witcheryport.registry;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.item.AttachTaglockRecipe;
import com.witcheryport.item.BitingBeltRecipe;
import com.witcheryport.item.HunterClothesUpgradeRecipe;
import com.witcheryport.item.LeonardsUrnUpgradeRecipe;
import com.witcheryport.item.VampireBookRestoreRecipe;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Witchery's own crafting recipe types (the machine recipes are Java tables, see brewing/). */
public final class WitcheryRecipes {
    public static final ResourceKey<Recipe<?>> VOID_BRAMBLE =
            ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(Witchery.MODID, "craft_voidbramble_1"));
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Witchery.MODID);
    public static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS =
            DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, Witchery.MODID);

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

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<VampireBookRestoreRecipe>> VAMPIRE_BOOK_RESTORE =
            SERIALIZERS.register("vampire_book_restore", () -> VampireBookRestoreRecipe.SERIALIZER);

    static {
        CONDITIONS.register("allow_statue_goddess_recipe", () -> GoddessRecipeCondition.CODEC);
        CONDITIONS.register("allow_void_bramble_recipe", () -> VoidBrambleRecipeCondition.CODEC);
    }

    private record VoidBrambleRecipeCondition() implements ICondition {
        private static final MapCodec<VoidBrambleRecipeCondition> CODEC = MapCodec.unit(new VoidBrambleRecipeCondition());

        @Override
        public boolean test(IContext context) {
            return Config.ALLOW_VOID_BRAMBLE_RECIPE.get();
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    private record GoddessRecipeCondition() implements ICondition {
        private static final MapCodec<GoddessRecipeCondition> CODEC = MapCodec.unit(new GoddessRecipeCondition());

        @Override
        public boolean test(IContext context) {
            return Config.ALLOW_STATUE_GODDESS_RECIPE.get();
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    private WitcheryRecipes() {
    }
}
