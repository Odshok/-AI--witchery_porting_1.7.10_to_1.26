package com.witcheryport.book;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.witcheryport.block.entity.DistilleryBlockEntity;
import com.witcheryport.brewing.DistilleryRecipes;
import com.witcheryport.brewing.OvenRecipes;
import com.witcheryport.brewing.OvenRecipes.Funnel;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class MachineGuidePages {
    private MachineGuidePages() {}

    static List<GuideBook.Page> oven(ServerPlayer reader) {
        var pages = new ArrayList<GuideBook.Page>();
        pages.add(intro("oven/heating", new ItemStack(WitcheryBlocks.ALL.get("witchesovenidle").get())));
        pages.add(intro("oven/jars", jars(1)));
        pages.add(intro("oven/funnels", new ItemStack(WitcheryBlocks.ALL.get("fumefunnel").get()),
                OvenRecipes.FUNNEL_SPEEDUP, percent(Funnel.PLAIN.sideBonus()), percent(Funnel.FILTERED.sideBonus())));

        var examples = Stream.concat(OvenRecipes.specialFumes().stream().map(OvenRecipes.Fume::input), Stream.of(Items.POTATO));
        examples.forEach(item -> {
            var input = new ItemStack(item);
            var result = OvenRecipes.bakeResult(reader.level(), input);
            if (!result.isEmpty()) {
                pages.add(new GuideBook.Page(GuideBook.key("oven/batch/" + itemPath(item)), input.getHoverName(),
                        Component.translatable("witchery.guide.oven.batch", percent(OvenRecipes.BASE_FUME_CHANCE)),
                        List.of(input, jars(1)), List.of(result, new ItemStack(OvenRecipes.fume(input)))));
            }
        });
        return pages;
    }

    static List<GuideBook.Page> distilling(ServerPlayer reader) {
        var pages = new ArrayList<GuideBook.Page>();
        pages.add(intro("distilling/power", new ItemStack(WitcheryBlocks.ALL.get("distilleryidle").get()),
                DistilleryBlockEntity.COOK_TIME, DistilleryBlockEntity.POWER_PER_TICK, percent(Funnel.FILTERED.sideBonus())));
        for (var recipe : DistilleryRecipes.all()) {
            var inputs = new ArrayList<ItemStack>();
            if (recipe.input1() != null) inputs.add(new ItemStack(recipe.input1()));
            if (recipe.input2() != null) inputs.add(new ItemStack(recipe.input2()));
            if (recipe.jars() > 0) inputs.add(jars(recipe.jars()));
            List<ItemStack> products = recipe.outputs().stream().filter(stack -> !stack.isEmpty()).toList();
            pages.add(new GuideBook.Page(recipe.key(), products.getFirst().getHoverName(),
                    Component.translatable("witchery.guide.distilling.batch", recipe.jars()), inputs, products));
        }
        return pages;
    }

    static List<Identifier> legacyDistillingOrder() {
        // The built-in list retains the original recipe order, after the introductory page.
        return Stream.concat(Stream.of(GuideBook.key("distilling/power")),
                DistilleryRecipes.all().stream().map(DistilleryRecipes.Recipe::key)).toList();
    }

    private static String itemPath(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString().replace(':', '/');
    }

    private static ItemStack jars(int count) {
        return new ItemStack(WitcheryItems.ALL.get("ingredient_clayjar").get(), count);
    }

    private static String percent(double chance) {
        return Math.round(chance * 100) + "%";
    }

    private static GuideBook.Page intro(String path, ItemStack icon, Object... args) {
        var key = GuideBook.key(path);
        String translation = key.toLanguageKey("witchery.guide").replace('/', '.');
        return new GuideBook.Page(key, Component.translatable(translation + ".title"),
                Component.translatable(translation + ".text", args), List.of(icon), List.of());
    }
}
