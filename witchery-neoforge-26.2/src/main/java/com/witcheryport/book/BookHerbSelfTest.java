package com.witcheryport.book;

import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.block.BrambleBlock;
import com.witcheryport.block.WitchCropBlock;
import com.witcheryport.block.WitchWood;
import com.witcheryport.block.WoodTypedBlock;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

public final class BookHerbSelfTest {
    private BookHerbSelfTest() {}

    public static int run(CommandSourceStack source) {
        try {
            var level = source.getLevel();
            var reader = new BookOpenSelfTest.Reader(level);
            reader.setItemInHand(InteractionHand.MAIN_HAND, stack("ingredient_bookherbology"));
            var open = reader.open(InteractionHand.MAIN_HAND);
            var expected = List.of("belladonna", "embermoss", "glintweed", "mandrake", "snowbell",
                    "spanishmoss", "wild_bramble", "teleport_bramble", "voidbramble", "artichoke",
                    "grassper", "crittersnare", "bloodrose", "somniancotton", "wolfsbane", "garlic",
                    "alder", "hawthorn", "rowan", "wormwood", "mindrake");
            require(open.pages().stream().map(p -> p.key().getPath()).toList()
                    .equals(expected.stream().map(id -> "herbs/" + id).toList()), "herbal catalog order or coverage");
            for (var page : open.pages()) {
                require(BookOpenSelfTest.translated(page.title()) && BookOpenSelfTest.translated(page.text())
                        && !page.items().isEmpty() && page.items().stream().noneMatch(ItemStack::isEmpty), "invalid page " + page.key());
            }
            for (String id : List.of("belladonna", "snowbell", "artichoke", "wolfsbane", "garlic", "wormwood", "mindrake")) {
                var page = open.pages().get(expected.indexOf(id));
                var crop = (WitchCropBlock) WitcheryBlocks.ALL.get(id.equals("garlic") ? "garlicplant" : id).get();
                var seed = WitcheryItems.seedOf(id.equals("garlic") ? "garlicplant" : id);
                require(page.items().stream().anyMatch(s -> s.is(seed)), id + " planting item");
                var young = drops(level, crop.getStateForAge(0));
                require(young.size() == 1 && young.getFirst().is(seed) && young.getFirst().getCount() == 1, id + " immature drop");
                var actual = new java.util.HashSet<net.minecraft.world.item.Item>();
                for (int i = 0; i < 80; i++) drops(level, crop.getStateForAge(crop.getMaxAge())).forEach(s -> actual.add(s.getItem()));
                require(actual.equals(page.results().stream().map(ItemStack::getItem).collect(java.util.stream.Collectors.toSet())),
                        id + " mature drops differ from guide " + actual);
            }
            for (var wood : WitchWood.values()) {
                var page = open.pages().get(expected.indexOf(wood.getSerializedName()));
                var sapling = WitcheryBlocks.ALL.get("witchsapling").get().defaultBlockState().setValue(WoodTypedBlock.WOOD_TYPE, wood);
                require(drops(level, sapling).stream().anyMatch(s -> s.is(page.items().getFirst().getItem())), "sapling variant " + wood);
            }
            for (boolean wild : List.of(true, false)) {
                var page = open.pages().get(expected.indexOf(wild ? "wild_bramble" : "teleport_bramble"));
                var state = WitcheryBlocks.ALL.get("bramble").get().defaultBlockState().setValue(BrambleBlock.WILD, wild);
                require(drops(level, state).stream().anyMatch(s -> ItemStack.isSameItemSameComponents(s, page.items().getFirst())),
                        "bramble variant " + wild);
            }
            var rowan = open.pages().get(expected.indexOf("rowan")).key();
            require(reader.close(open, rowan) && reader.open(InteractionHand.MAIN_HAND).bookmark().equals(rowan), "herbal bookmark");
            var legacy = stack("ingredient_bookherbology");
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putInt("CurrentPage", 18);
            legacy.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
            reader.setItemInHand(InteractionHand.MAIN_HAND, legacy);
            require(reader.open(InteractionHand.MAIN_HAND).bookmark().equals(rowan), "legacy rowan bookmark");
            Witchery.LOGGER.info("Books herbs selftest passed (21 pages, crop drops, variants, bookmark)");
            source.sendSuccess(() -> Component.literal("Books herbs selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books herbs selftest failed", error);
            source.sendFailure(Component.literal("Books herbs selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private static List<ItemStack> drops(ServerLevel level, BlockState state) {
        return state.getDrops(new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(BlockPos.ZERO))
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .withParameter(LootContextParams.BLOCK_STATE, state));
    }

    private static ItemStack stack(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }
    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
