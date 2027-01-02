package com.witcheryport.book;

import java.util.List;
import java.util.HashSet;

import com.witcheryport.Witchery;
import com.witcheryport.item.BiomeBookItem;
import com.witcheryport.item.BiomeBookPages;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.biome.Biomes;

public final class BookBiomesSelfTest {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final ResourceKey<net.minecraft.world.level.biome.Biome> FIXTURE = ResourceKey.create(Registries.BIOME,Identifier.fromNamespaceAndPath("booktest","test_grove"));
    private BookBiomesSelfTest() {}
    public static int run(CommandSourceStack source) {
        try {
            var level = source.getLevel();
            var registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
            boolean fixture = registry.get(FIXTURE).isPresent();
            var reader = new BookOpenSelfTest.Reader(level);
            var ordinary = stack("ingredient_bookbiomes");
            var extended = stack("bookbiomes2");
            reader.setItemInHand(MAIN,ordinary);
            var open = reader.open(MAIN);
            var names = List.of("intro","forest","plains","mountain","hills","swamp","water","desert","frozen","jungle","wasteland","beach","mushroom","magical");
            require(open.pages().stream().map(p -> p.key().getPath()).toList().equals(names.stream().map(n -> "biomes/"+n).toList()),"ordinary section order");
            require(open.pages().getFirst().text().getString().contains("four stone") && open.pages().getFirst().text().getString().contains("paper"),"upgrade and note instructions");
            var seen = new HashSet<ResourceKey<net.minecraft.world.level.biome.Biome>>();
            boolean repeated = false;
            for (var topic : BiomeBookPages.TOPICS) {
                var page = open.pages().get(names.indexOf(topic.name()));
                var members = BiomeBookPages.members(registry,topic.tags());
                require(new HashSet<>(members).size() == members.size(),"no duplicates within " + topic.name());
                for (var key : members) {
                    repeated |= !seen.add(key);
                    require(page.text().getString().contains(BiomeBookItem.biomeName(key).getString()),"listed biome " + key);
                }
                if (members.isEmpty()) require(page.text().getString().contains("No registered biomes"),"empty group explicit");
            }
            require(repeated,"a biome can occur in multiple groups");
            var forest = open.pages().get(1).key();
            require(reader.close(open,forest),"ordinary bookmark");
            reader.setItemInHand(MAIN,saved(level,ordinary));
            require(reader.open(MAIN).bookmark().equals(forest),"ordinary bookmark survives serialization");
            require(copy(level,ordinary).isEmpty(),"ordinary edition cannot copy a note");
            require(!BiomeBookItem.turnTo(reader,MAIN,Biomes.DARK_FOREST),"ordinary edition rejects biome packet");

            var pages = BiomeBookPages.build(registry);
            require(BiomeBookPages.SECTIONS.stream().map(BiomeBookPages.Section::name).toList().equals(List.of("beach","forest","hills","mesa","mountain","plains","sandy","snowy","swamp","wasteland","river","ocean","spooky","magical")),"extended section order");
            require(pages.get(pages.indexOf(BiomeBookItem.DEFAULT)).equals(Biomes.BEACH),"beach default");
            require(copy(level,extended).get(WitcheryComponents.BIOME.get()).equals(Biomes.BEACH),"new extended book copies beach");
            reader.setItemInHand(MAIN,extended);
            require(BiomeBookItem.turnTo(reader,MAIN,Biomes.DARK_FOREST),"choose dark forest");
            ItemStack note = copy(level,extended);
            require(note.is(WitcheryItems.ALL.get("biomenote").get()) && Biomes.DARK_FOREST.equals(note.get(WitcheryComponents.BIOME.get())),"copy chosen biome");
            reader.setItemInHand(MAIN,saved(level,extended));
            require(BiomeBookItem.selected(reader.getMainHandItem()).equals(Biomes.DARK_FOREST),"saved extended book");
            require(BiomeBookItem.turnTo(reader,MAIN,Biomes.DESERT) && Biomes.DARK_FOREST.equals(saved(level,note).get(WitcheryComponents.BIOME.get())),"note independent of subsequent choice");
            ItemStack stale = stack("bookbiomes2");
            BiomeBookItem.select(stale,FIXTURE);
            stale = saved(level,stale);
            require(BiomeBookItem.selected(stale).equals(FIXTURE),"persist key even without registry entry");
            var cursor = new BiomeBookPages.Cursor(pages,FIXTURE);
            require(cursor.missing() != fixture && cursor.changedTo()==null,"opening or closing fallback must not change key");
            cursor.turn(-1);
            require(cursor.changedTo()==null,"invalid navigation never changes key");
            if (fixture) {
                require(pages.biomes().stream().filter(FIXTURE::equals).count()==2,"data pack biome in forest and magical sections");
                require(pages.get(cursor.page()).equals(FIXTURE) && !pages.emptySection(13),"restored custom page and populated magical section");
                require(open.pages().get(1).text().getString().contains(BiomeBookItem.biomeName(FIXTURE).getString()) && open.pages().get(13).text().getString().contains(BiomeBookItem.biomeName(FIXTURE).getString()),"custom biome appears in both ordinary groups");
                require(FIXTURE.equals(copy(level,stale).get(WitcheryComponents.BIOME.get())),"copy custom biome key");
            } else {
                require(copy(level,stale).isEmpty(),"missing biome must not make a misleading note");
            }
            cursor.turn(pages.indexOf(Biomes.DARK_FOREST));
            require(Biomes.DARK_FOREST.equals(cursor.changedTo()),"explicit navigation replaces absent or previous selection");
            var empty = new BiomeBookPages.Cursor(new BiomeBookPages.Pages(List.of(),new int[14]),FIXTURE);
            empty.turn(0);
            require(empty.missing() && empty.changedTo()==null,"empty catalogue does not write selection");
            String result = "Books biomes selftest passed (13 ordinary groups, 14 extended sections, fixture="+fixture+")";
            Witchery.LOGGER.info(result); source.sendSuccess(()->Component.literal(result),false); return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books biomes selftest failed",error);source.sendFailure(Component.literal("Books biomes selftest failed: "+error.getMessage()));return 0;
        }
    }
    private static ItemStack copy(ServerLevel level,ItemStack book) {
        var input = CraftingInput.of(2,1,List.of(book,new ItemStack(Items.PAPER)));
        var match = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level);
        if(match.isEmpty()) return ItemStack.EMPTY;
        var recipe = match.get().value();
        var result = recipe.assemble(input);
        require(ItemStack.isSameItemSameComponents(book,recipe.getRemainingItems(input).getFirst()),"copy preserves book and biome key");
        require(recipe.getRemainingItems(input).get(1).isEmpty(),"paper consumed");
        return result;
    }
    private static ItemStack saved(ServerLevel level,ItemStack stack) {
        var ops=level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return ItemStack.CODEC.parse(ops,ItemStack.CODEC.encodeStart(ops,stack).getOrThrow()).getOrThrow();
    }
    private static ItemStack stack(String name) { return new ItemStack(WitcheryItems.ALL.get(name).get()); }
    private static void require(boolean passed,String what) { if(!passed) throw new IllegalStateException(what); }
}
