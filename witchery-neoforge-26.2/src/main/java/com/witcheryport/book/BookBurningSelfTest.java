package com.witcheryport.book;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.block.FetishBlock;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.BrazierBlockEntity;
import com.witcheryport.block.entity.FetishBlockEntity;
import com.witcheryport.brewing.BrazierRecipes;
import com.witcheryport.entity.Banshee;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Follows the displayed summoning through a real brazier, then a binding and an alarm. */
public final class BookBurningSelfTest {
    private static final BlockPos POS = new BlockPos(600, 240, 600);
    private static final BlockPos ALTAR = POS.east(3);
    private static final AABB AREA = new AABB(POS).inflate(20);
    private BookBurningSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        var floor = BlockPos.betweenClosedStream(POS.offset(-3, -1, -3), POS.offset(3, -1, 3)).map(BlockPos::immutable).toList();
        if (!level.hasChunksAt(POS.offset(-20, 0, -20), POS.offset(20, 0, 20)) || !level.isEmptyBlock(POS)
                || !level.isEmptyBlock(ALTAR) || floor.stream().anyMatch(p -> !level.isEmptyBlock(p))
                || !level.getEntitiesOfClass(Entity.class, AREA).isEmpty()) {
            source.sendFailure(Component.literal("Books burning needs loaded empty area around 600 240 600"));
            return 0;
        }
        try {
            var reader = new BookOpenSelfTest.Reader(level);
            var book = item("ingredient_bookburning");
            reader.setItemInHand(InteractionHand.MAIN_HAND, book);
            var open = reader.open(InteractionHand.MAIN_HAND);
            var pages = open.pages();
            List<String> expected = List.of("brazier", "brazier/spectre", "brazier/banshee", "brazier/smoke", "brazier/strong",
                    "brazier/tough", "brazier/invisible", "brazier/wilting", "fetishes", "fetish/1", "fetish/2", "fetish/3", "fetish/4", "fetish/5");
            require(pages.stream().map(p -> p.key().getPath()).toList().equals(expected.stream().map(s -> "burning/" + s).toList()), "public pages and order");
            require(BrazierRecipes.all().size() == 8 && BrazierRecipes.all().contains(BrazierRecipes.POLTERGEIST), "hidden recipe remains registered");
            for (var page : pages) require(BookOpenSelfTest.translated(page.title()) && BookOpenSelfTest.translated(page.text()), "translation " + page.key());
            for (int i = 1; i <= 7; i++) {
                var page = pages.get(i);
                var inputs = new ArrayList<>(page.items());
                require(inputs.size() == 3 && inputs.stream().allMatch(s -> s.getCount() == 1), "three individual inputs");
                Collections.reverse(inputs);
                var recipe = BrazierRecipes.find(inputs);
                require(recipe != null && page.key().getPath().endsWith("/" + recipe.name), "shown reversed ingredients " + page.key());
                require(BrazierRecipes.find(inputs.subList(1, 3)) == null, "missing ingredient");
                inputs.set(0, inputs.get(1).copy());
                require(BrazierRecipes.find(inputs) == null, "incorrect duplicate");
            }
            for (int i = 9; i < 14; i++) {
                var page = pages.get(i);
                require(page.items().size() == 3 && page.items().stream().map(s -> s.getItem()).distinct().count() == 3, "three compatible fetish forms");
            }
            var old = new CompoundTag();
            old.putInt("CurrentPage", 11);
            book.set(DataComponents.CUSTOM_DATA, CustomData.of(old));
            require(reader.open(InteractionHand.MAIN_HAND).bookmark().equals(pages.get(11).key()), "legacy bookmark");
            require(reader.close(reader.open(InteractionHand.MAIN_HAND), pages.get(2).key())
                    && reader.open(InteractionHand.MAIN_HAND).bookmark().equals(pages.get(2).key()), "new bookmark");
            for (var p : floor) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(POS, WitcheryBlocks.ALL.get("brazier").get().defaultBlockState());
            level.setBlockAndUpdate(ALTAR, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            var brazier = (BrazierBlockEntity) level.getBlockEntity(POS);
            var altar = (AltarBlockEntity) level.getBlockEntity(ALTAR);
            var inputs = new ArrayList<>(pages.get(2).items());
            Collections.reverse(inputs);
            for (var stack : inputs.subList(1, 3)) require(brazier.addIngredient(stack), "load incomplete mix");
            require(brazier.ignite(), "ignite incomplete mix");
            tick(level, brazier, 1);
            require(brazier.isEmpty() && level.getEntitiesOfClass(Banshee.class, AREA).isEmpty(), "incomplete mix extinguishes");
            for (var stack : inputs) require(brazier.addIngredient(stack), "load shown mix");
            require(brazier.ignite(), "ignite shown mix");
            altar.chargeForTest(0);
            tick(level, brazier, 20);
            require(brazier.getCookTime() == 0 && brazier.isBurning(), "no power waits");
            altar.chargeForTest(600);
            tick(level, brazier, 599);
            require(brazier.isBurning() && level.getEntitiesOfClass(Banshee.class, AREA).isEmpty() && altar.getPower() == 1, "not before 30 seconds");
            tick(level, brazier, 1);
            var banshees = level.getEntitiesOfClass(Banshee.class, AREA);
            require(banshees.size() == 1 && !brazier.hasIngredients() && altar.getPower() == 0, "banshee and 600 power");
            banshees.getFirst().snapTo(Vec3.atBottomCenterOf(POS.west(2)));
            spawn(level, WitcheryEntities.BANSHEE.get());
            for (int i = 0; i < 3; i++) spawn(level, WitcheryEntities.SPIRIT.get());
            var ritual = RiteRegistry.all().stream().filter(r -> r.id() == 86).findFirst().orElseThrow();
            var steps = ritual.createSteps(new AABB(POS).inflate(8));
            var active = new ActiveRitual(ritual, steps, null, 0);
            var ladder = pages.get(11).items().stream().filter(s -> s.is(item("witchsladder").getItem())).findFirst().orElseThrow();
            active.sacrificedItems().add(new RitualStep.SacrificedItem(ladder, POS));
            require(steps.getLast().run(level, POS, 20, active) == RitualStep.Result.COMPLETED, "bind shown spirits");
            var drops = level.getEntitiesOfClass(ItemEntity.class, AREA);
            require(drops.size() == 1 && drops.getFirst().getItem().getOrDefault(WitcheryComponents.SPIRIT_EFFECT.get(), 0) == 3, "bound screamer from rite 86");
            var bound = drops.getFirst().getItem().copy();
            drops.getFirst().discard();
            brazier.reset();
            level.setBlock(POS, WitcheryBlocks.ALL.get("witchsladder").get().defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            var fetish = (FetishBlockEntity) level.getBlockEntity(POS);
            fetish.applyComponentsFromItemStack(bound);
            sample(level, fetish);
            require(!level.getBlockState(POS).getValue(FetishBlock.POWERED), "off by default");
            for (int i = 0; i < 3; i++) fetish.cycleMode();
            var pig = spawn(level, EntityTypes.PIG);
            sample(level, fetish);
            require(level.getBlockState(POS).getValue(FetishBlock.POWERED), "screamer detects mob");
            pig.snapTo(Vec3.atBottomCenterOf(POS.west(17)));
            sample(level, fetish);
            require(!level.getBlockState(POS).getValue(FetishBlock.POWERED), "outside range");
            Witchery.LOGGER.info("Books burning selftest passed (7 public mixes, 5 effects, banshee and bound screamer)");
            source.sendSuccess(() -> Component.literal("Books burning selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books burning selftest failed", error);
            source.sendFailure(Component.literal("Books burning selftest failed: " + error.getMessage()));
            return 0;
        } finally {
            level.getEntitiesOfClass(Entity.class, AREA).forEach(Entity::discard);
            if (level.getBlockEntity(POS) instanceof BrazierBlockEntity brazier) brazier.reset();
            for (var p : List.of(POS, ALTAR)) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            for (var p : floor) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        }
    }

    private static void tick(ServerLevel level, BrazierBlockEntity brazier, int ticks) {
        for (int i = 0; i < ticks; i++) BrazierBlockEntity.serverTick(level, POS, level.getBlockState(POS), brazier);
    }
    private static void sample(ServerLevel level, FetishBlockEntity fetish) {
        for (int i = 0; i < 20; i++) FetishBlockEntity.serverTick(level, POS, level.getBlockState(POS), fetish);
    }
    private static Mob spawn(ServerLevel level, EntityType<? extends Mob> type) {
        var mob = type.create(level, EntitySpawnReason.TRIGGERED);
        require(mob != null, "spawn fixture " + type);
        mob.snapTo(Vec3.atBottomCenterOf(POS.west(2)));
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        require(level.addFreshEntity(mob), "add fixture " + type);
        return mob;
    }
    private static ItemStack item(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }
    private static void require(boolean passed, String message) { if (!passed) throw new IllegalStateException(message); }
}
