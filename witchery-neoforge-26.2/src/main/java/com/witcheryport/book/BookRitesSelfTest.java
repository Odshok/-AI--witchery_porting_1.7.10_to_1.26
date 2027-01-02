package com.witcheryport.book;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.CircleBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.CircleConfig;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.werewolf.WerewolfPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Exercises the actual serialized book and performs an altar-powered rite using its displayed requirements. */
public final class BookRitesSelfTest {
    private static final BlockPos POS = new BlockPos(640, 240, 640);
    private static final AABB AREA = new AABB(POS).inflate(10);
    private BookRitesSelfTest() {}

    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        var placed = new ArrayList<BlockPos>();
        try {
            var reader = new BookOpenSelfTest.Reader(level);
            reader.setItemInHand(InteractionHand.MAIN_HAND, item("ingredient_bookcirclemagic"));
            var open = reader.open(InteractionHand.MAIN_HAND);
            var pages = open.pages();
            require(pages.size() == 90, "88 public rites and two introductions: " + pages.size());
            var visible = new HashSet<Integer>();
            for (var p : pages.subList(2, pages.size())) {
                int id = Integer.parseInt(p.key().getPath().substring(6));
                require(visible.add(id), "duplicate rite " + id);
                require(BookOpenSelfTest.translated(p.title()) && BookOpenSelfTest.translated(p.text()), "localized page " + id);
                require(!p.items().isEmpty() && p.items().stream().noneMatch(ItemStack::isEmpty), "offerings " + id);
                var rite = RiteRegistry.all().stream().filter(r -> r.id() == id).findFirst().orElseThrow();
                require(net.minecraft.locale.Language.getInstance().has(rite.name()), "missing local name " + rite.name());
                verifyMatch(level, reader, p, rite);
            }
            var expected = new HashSet<Integer>();
            for (int id = 1; id <= 96; id++) if (!Set.of(71,72,73,74,75,76,85,86).contains(id)) expected.add(id);
            require(visible.equals(expected), "public catalogue ID completeness");
            require(pages.get(2).key().getPath().equals("rites/1") && pages.get(3).key().getPath().equals("rites/45"), "catalogue group order");
            var wolf = pages.stream().filter(p -> p.key().getPath().equals("rites/92")).findFirst().orElseThrow();
            var cure = pages.stream().filter(p -> p.key().getPath().equals("rites/93")).findFirst().orElseThrow();
            require(wolf.ringLayout() == 24 && cure.ringLayout() == 1, "different wolf rings");
            require(wolf.items().stream().anyMatch(s -> s.is(item("wolfhead").getItem())) && cure.items().stream().anyMatch(s -> s.is(item("silversword").getItem())), "different wolf offerings");
            require(reader.close(open, wolf.key()) && reader.open(InteractionHand.MAIN_HAND).bookmark().equals(wolf.key()), "stable wolf bookmark");
            require(WerewolfPlayer.level(reader) == 0, "reading does not infect");
            reader.setItemInHand(InteractionHand.MAIN_HAND, item("ingredient_bookburning"));
            var burning = reader.open(InteractionHand.MAIN_HAND);
            require(burning.references().stream().map(p -> p.key().getPath()).toList().equals(List.of("rites/84", "rites/85", "rites/86")), "binding references");
            require(burning.references().stream().allMatch(p -> p.ringLayout() == 8), "binding ring");
            var recipe = pages.stream().filter(p -> p.key().getPath().equals("rites/3")).findFirst().orElseThrow();
            require(recipe.ringLayout() == 9, "two white rings");
            require(level.hasChunksAt(POS.offset(-10,0,-10), POS.offset(10,0,10)) && level.getEntitiesOfClass(ItemEntity.class, AREA).isEmpty(), "load empty area around 640 240 640");
            var altarAt = POS.east(8);
            place(level, placed, POS.below(), Blocks.STONE.defaultBlockState());
            place(level, placed, POS, WitcheryBlocks.ALL.get("circle").get().defaultBlockState());
            place(level, placed, altarAt, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            var altar = (AltarBlockEntity) level.getBlockEntity(altarAt);
            altar.chargeForTest(2000);
            BlockPos wrong = null;
            for (int row = 0; row < 17; row++) for (int col = 0; col < 17; col++) {
                char ring = CircleConfig.PATTERN[row].charAt(col);
                if (ring == '.') continue;
                int kind = recipe.ringLayout() >> ((ring - '1') * 3) & 7;
                if (kind == 0) continue;
                BlockPos at = POS.offset(col-8,0,row-8);
                place(level, placed, at.below(), Blocks.STONE.defaultBlockState());
                place(level, placed, at, WitcheryBlocks.ALL.get("circleglyphritual").get().defaultBlockState());
                wrong = at;
            }
            for (var stack : recipe.items()) {
                var entity = new ItemEntity(level, POS.getX()+0.5, POS.getY()+0.5, POS.getZ()+0.5, stack);
                entity.setNoGravity(true);
                level.addFreshEntity(entity);
            }
            var circle = (CircleBlockEntity) level.getBlockEntity(POS);
            level.setBlockAndUpdate(wrong, WitcheryBlocks.ALL.get("circleglyphinfernal").get().defaultBlockState());
            require(circle.activate(level, null) == 0 && altar.getPower() == 2000, "wrong chalk refuses without cost");
            level.setBlockAndUpdate(wrong, WitcheryBlocks.ALL.get("circleglyphritual").get().defaultBlockState());
            require(circle.activate(level, null) == 1, "diagram and offerings start real ritual");
            for (int i = 0; i < 600 && circle.isRitualActive(); i++) CircleBlockEntity.serverTick(level, POS, level.getBlockState(POS), circle);
            require(!circle.isRitualActive() && altar.getPower() == 0, "ritual completes and consumes power");
            require(level.getEntitiesOfClass(ItemEntity.class, AREA).stream().anyMatch(e -> e.getItem().is(item("ingredient_attunedstonecharged").getItem())), "charged stone created");
            Witchery.LOGGER.info("Books rites selftest passed (88 public rites, reference links, wolf bookmark, actual two-ring ritual)");
            source.sendSuccess(() -> Component.literal("Books rites selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books rites selftest failed", error);
            source.sendFailure(Component.literal("Books rites selftest failed: " + error.getMessage()));
            return 0;
        } finally {
            if (!placed.isEmpty()) level.getEntitiesOfClass(ItemEntity.class, AREA).forEach(ItemEntity::discard);
            java.util.Collections.reverse(placed);
            placed.forEach(p -> level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState()));
        }
    }
    private static void verifyMatch(ServerLevel level, BookOpenSelfTest.Reader reader, GuideBook.Page page, com.witcheryport.ritual.Ritual rite) {
        var rings = new ArrayList<com.witcheryport.ritual.Circle>();
        int[] counts = {16, 28, 40};
        String[] glyphs = {"", "circleglyphritual", "circleglyphotherwhere", "circleglyphinfernal"};
        for (int i = 0; i < counts.length; i++) {
            int kind = page.ringLayout() >> (3*i) & 7;
            if (kind == 0) continue;
            var ring = new com.witcheryport.ritual.Circle(counts[i]);
            for (int n = 0; n < counts[i]; n++) ring.addGlyph(WitcheryBlocks.ALL.get(glyphs[kind]).get().defaultBlockState());
            rings.add(ring);
        }
        var offerings = new ArrayList<ItemEntity>();
        for (var stack : page.items()) {
            if (stack.getItem() instanceof com.witcheryport.item.TaglockKitItem) stack.set(com.witcheryport.registry.WitcheryComponents.BOUND_ENTITY.get(),
                    new com.witcheryport.registry.WitcheryComponents.BoundEntity(reader.getUUID(), reader.getGameProfile().name()));
            offerings.add(new ItemEntity(level, POS.getX()+0.5, POS.getY()+0.5, POS.getZ()+0.5, stack));
        }
        var traits = rite.traits();
        boolean day = !traits.contains(com.witcheryport.ritual.Ritual.Trait.ONLY_AT_NIGHT);
        require(rite.isMatch(level, POS, rings, new ArrayList<>(offerings), day, true, true), "shown ingredients and ring match rite " + rite.id());
        if (!rings.isEmpty()) require(!rite.isMatch(level, POS, List.of(), new ArrayList<>(offerings), day, true, true), "missing ring " + rite.id());
        if (!traits.isEmpty() && (traits.contains(com.witcheryport.ritual.Ritual.Trait.ONLY_AT_NIGHT) || traits.contains(com.witcheryport.ritual.Ritual.Trait.ONLY_AT_DAY)))
            require(!rite.isMatch(level, POS, rings, new ArrayList<>(offerings), !day, true, true), "wrong time " + rite.id());
        if (traits.contains(com.witcheryport.ritual.Ritual.Trait.ONLY_IN_STORM))
            require(!rite.isMatch(level, POS, rings, new ArrayList<>(offerings), day, true, false), "no thunder " + rite.id());
        offerings.removeFirst();
        require(!rite.isMatch(level, POS, rings, offerings, day, true, true), "missing offering " + rite.id());
    }
    private static void place(ServerLevel level, List<BlockPos> placed, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        require(level.isEmptyBlock(pos), "test position occupied: " + pos);
        placed.add(pos);
        level.setBlockAndUpdate(pos, state);
    }
    private static ItemStack item(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}