package com.witcheryport.network;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.brewing.OvenRecipes;
import com.witcheryport.item.BrewFuelItem;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;

/** The batches selected by the server's recipe manager and the fuels accepted by its oven. */
public record OvenCataloguePayload(List<Batch> batches, List<Fuel> fuels, boolean enhancedFilter)
        implements CustomPacketPayload {
    public static final Type<OvenCataloguePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Witchery.MODID, "oven_catalogue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OvenCataloguePayload> CODEC = StreamCodec.composite(
            Batch.CODEC.apply(ByteBufCodecs.list()), OvenCataloguePayload::batches,
            Fuel.CODEC.apply(ByteBufCodecs.list()), OvenCataloguePayload::fuels,
            ByteBufCodecs.BOOL, OvenCataloguePayload::enhancedFilter,
            OvenCataloguePayload::new);

    public record Batch(Identifier sourceRecipe, ItemStack input, ItemStack product, ItemStack fume) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Batch> CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, Batch::sourceRecipe,
                ItemStack.STREAM_CODEC, Batch::input,
                ItemStack.STREAM_CODEC, Batch::product,
                ItemStack.STREAM_CODEC, Batch::fume,
                Batch::new);

        public Identifier key() {
            Identifier item = BuiltInRegistries.ITEM.getKey(input.getItem());
            return Identifier.fromNamespaceAndPath(Witchery.MODID, "oven/" + item.getNamespace() + "/" + item.getPath());
        }
    }

    public record Fuel(ItemStack stack, int ticks, ItemStack remainder) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Fuel> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Fuel::stack,
                ByteBufCodecs.VAR_INT, Fuel::ticks,
                ItemStack.OPTIONAL_STREAM_CODEC, Fuel::remainder,
                Fuel::new);
    }

    public static OvenCataloguePayload from(ServerLevel level) {
        var batches = level.getServer().getRecipeManager().getRecipes().stream()
                .flatMap(holder -> holder.value() instanceof SmeltingRecipe recipe ? recipe.input().items() : Stream.empty())
                .map(Holder::value)
                .distinct()
                .filter(item -> item.isEnabled(level.enabledFeatures()))
                .sorted(java.util.Comparator.comparing(BuiltInRegistries.ITEM::getKey))
                .map(ItemStack::new)
                .flatMap(stack -> {
                    // Resolve overlaps exactly as the oven does, even when the winning output is rejected.
                    var input = new SingleRecipeInput(stack);
                    return OvenRecipes.smeltingRecipe(level, input).stream().flatMap(holder -> {
                        ItemStack result = holder.value().assemble(input);
                        return OvenRecipes.acceptsResult(result)
                                ? Stream.of(new Batch(holder.id().identifier(), stack.copy(), result.copy(),
                                        new ItemStack(OvenRecipes.fume(stack))))
                                : Stream.empty();
                    });
                }).toList();
        var itemFuels = BuiltInRegistries.ITEM.stream()
                .filter(item -> item.isEnabled(level.enabledFeatures()) && !(item instanceof BrewFuelItem))
                .map(ItemStack::new);
        var brewFuels = IntStream.range(0, 4).mapToObj(BrewFuelItem::create);
        var fuels = Stream.concat(itemFuels, brewFuels)
                .filter(stack -> !stack.isEmpty())
                .map(stack -> {
                    int ticks = OvenRecipes.burnDuration(level.fuelValues(), stack);
                    var remainder = stack.getItem().getCraftingRemainder();
                    return new Fuel(stack.copy(), ticks, remainder == null ? ItemStack.EMPTY : remainder.create());
                }).filter(fuel -> fuel.ticks() > 0).toList();
        return new OvenCataloguePayload(batches, fuels, Config.DOUBLE_FUME_FILTER_CHANCE.get());
    }

    @Override
    public Type<OvenCataloguePayload> type() {
        return TYPE;
    }
}
