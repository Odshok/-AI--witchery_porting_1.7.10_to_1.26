package com.witcheryport.client.jei;

import java.util.List;

import com.witcheryport.brewing.OvenRecipes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import org.jspecify.annotations.Nullable;

final class JeiSyncCheck {
    static final Identifier PROBE_ID = Identifier.fromNamespaceAndPath("witchery_test", "oven_probe");
    private static final TagKey<Item> PROBE_TAG =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("witchery_test", "oven_inputs"));
    private static final Identifier AMETHYST = Identifier.withDefaultNamespace("amethyst_shard");
    private static final Identifier ECHO = Identifier.withDefaultNamespace("echo_shard");

    enum Expected {
        NONE(List.of(), ItemStack.EMPTY),
        A(List.of(AMETHYST), new ItemStack(Items.CHARCOAL)),
        B(List.of(AMETHYST, ECHO), new ItemStack(Items.BAKED_POTATO, 2));

        private final List<Identifier> inputs;
        private final ItemStack output;

        Expected(List<Identifier> inputs, ItemStack output) {
            this.inputs = inputs;
            this.output = output;
        }
    }

    private JeiSyncCheck() {}

    static String run(ClientLevel level, List<RecipeHolder<SmeltingRecipe>> smelting, @Nullable Expected expected) {
        var matches = smelting.stream().filter(holder -> holder.id().identifier().equals(PROBE_ID)).toList();
        if (matches.size() > 1) throw new IllegalStateException("Duplicate recipe " + PROBE_ID);
        var tag = level.registryAccess().lookupOrThrow(Registries.ITEM).get(PROBE_TAG);
        var tagItems = tag.stream().flatMap(holders -> holders.stream())
                .map(holder -> holder.unwrapKey().orElseThrow().identifier()).sorted().toList();
        List<Identifier> inputs = List.of();
        ItemStack output = ItemStack.EMPTY;
        if (!matches.isEmpty()) {
            var recipe = matches.getFirst().value();
            inputs = recipe.input().items().map(holder -> holder.unwrapKey().orElseThrow().identifier()).sorted().toList();
            output = recipe.assemble(new SingleRecipeInput(new ItemStack(Items.AMETHYST_SHARD)));
            if (!OvenRecipes.acceptsResult(output)) {
                throw new IllegalStateException(PROBE_ID + " has an output the oven rejects: " + output);
            }
        }
        String actual = PROBE_ID + " matches=" + matches.size() + ", inputs=" + inputs + ", output=" + output
                + ", tag=" + (tag.isPresent() ? tagItems : "absent") + ", smelting recipes=" + smelting.size();
        if (expected != null && (matches.size() != (expected == Expected.NONE ? 0 : 1)
                || !inputs.equals(expected.inputs) || !ItemStack.matches(output, expected.output)
                || !tagItems.equals(expected.inputs) || tag.isPresent() != (expected != Expected.NONE))) {
            throw new IllegalStateException("Expected " + expected.name() + " with inputs and tag " + expected.inputs
                    + " and output " + expected.output + ", received " + actual);
        }
        return actual;
    }
}
