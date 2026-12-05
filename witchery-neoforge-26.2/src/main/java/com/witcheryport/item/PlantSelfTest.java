package com.witcheryport.item;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.witcheryport.block.WitchCropBlock;
import com.witcheryport.block.WitchWood;
import com.witcheryport.block.WoodTypedBlock;
import com.witcheryport.block.WoodTypedSapling;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /witchery plants selftest}: the survival start of section 1.1 — Mutandis and Mutandis Extremis, witch saplings
 * growing their own trees, herb seeds from grass, spawn eggs and the hand-written crafting recipes. Works in the sky
 * above x 300, z 300 and clears up after itself.
 */
public final class PlantSelfTest {
    private static final BlockPos BASE = new BlockPos(300, 250, 300);

    private PlantSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        List<String> failures = new ArrayList<>();
        List<BlockPos> touched = new ArrayList<>();
        try {
            mutandis(level, failures, touched);
            saplings(level, failures, touched);
            herbs(level, failures, touched);
            grassSeeds(level, failures);
            eggsAndRecipes(level, failures);
            woodRecipes(level, failures);
        } catch (RuntimeException e) {
            failures.add("exception " + e);
            com.witcheryport.Witchery.LOGGER.error("Plant self-test", e);
        } finally {
            for (BlockPos pos : touched) {
                for (BlockPos p : BlockPos.betweenClosed(pos.offset(-6, -1, -6), pos.offset(6, 16, 6))) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        String summary = failures.isEmpty() ? "Plant self-test: all checks passed" : "Plant self-test FAILED: " + String.join("; ", failures);
        source.sendSuccess(() -> Component.literal(summary), true);
        com.witcheryport.Witchery.LOGGER.info(summary);
        return failures.size();
    }

    private static Block block(String name) {
        return WitcheryBlocks.ALL.get(name).get();
    }

    private static InteractionResult use(ServerLevel level, BlockPos pos, ItemStack stack) {
        return stack.getItem().useOn(new UseOnContext(level, null, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
    }

    /** Places {@code plant} on a grass block at {@code pos}. */
    private static void plant(ServerLevel level, BlockPos pos, BlockState plant, Block ground) {
        level.setBlock(pos.below(), ground.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos, plant, Block.UPDATE_CLIENTS);
    }

    private static void mutandis(ServerLevel level, List<String> failures, List<BlockPos> touched) {
        BlockPos pos = BASE;
        touched.add(pos);
        ItemStack mutandis = new ItemStack(WitcheryItems.ALL.get("ingredient_mutandis").get(), 64);
        ItemStack extremis = new ItemStack(WitcheryItems.ALL.get("ingredient_mutandisextremis").get(), 64);

        plant(level, pos, Blocks.OAK_SAPLING.defaultBlockState(), Blocks.GRASS_BLOCK);
        check(failures, "mutandis changes an oak sapling", use(level, pos, mutandis).consumesAction()
                && !level.getBlockState(pos).is(Blocks.OAK_SAPLING) && mutandis.getCount() == 63);
        level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        check(failures, "mutandis ignores stone", use(level, pos, mutandis) == InteractionResult.PASS && mutandis.getCount() == 63);

        Set<WitchWood> woods = EnumSet.noneOf(WitchWood.class);
        Block witchSapling = block("witchsapling");
        for (int i = 0; i < 400 && woods.size() < 3; i++) {
            plant(level, pos, Blocks.OAK_SAPLING.defaultBlockState(), Blocks.GRASS_BLOCK);
            mutandis.setCount(64);
            use(level, pos, mutandis);
            BlockState state = level.getBlockState(pos);
            if (state.is(witchSapling)) {
                woods.add(state.getValue(WoodTypedBlock.WOOD_TYPE));
            }
        }
        check(failures, "mutandis gives rowan, alder and hawthorn saplings (got " + woods + ")", woods.size() == 3);

        plant(level, pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 5), Blocks.FARMLAND);
        check(failures, "plain mutandis leaves crops alone", use(level, pos, mutandis) == InteractionResult.PASS);
        boolean cropsKeepAge = true;
        for (int i = 0; i < 40; i++) {
            plant(level, pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 5), Blocks.FARMLAND);
            use(level, pos, extremis);
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof WitchCropBlock crop) {
                cropsKeepAge &= state.getValue(CropBlock.AGE) == Math.min(5, crop.getMaxAge());
            } else if (state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES)) {
                cropsKeepAge &= state.getValue(CropBlock.AGE) == 5;
            }
            cropsKeepAge &= !state.is(Blocks.WHEAT);
        }
        check(failures, "extremis turns wheat into another crop keeping its growth", cropsKeepAge);

        boolean mycelium = false;
        boolean grass = false;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        extremis.setCount(64);
        level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (int i = 0; i < 30; i++) {
            use(level, pos.below(), extremis);
            mycelium |= level.getBlockState(pos.below()).is(Blocks.MYCELIUM);
            grass |= mycelium && level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK);
        }
        check(failures, "extremis swaps grass and mycelium", mycelium && grass);

        extremis.setCount(64);
        level.setBlock(pos.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (int i = 0; i < 30 && !level.getBlockState(pos.below()).is(Blocks.CLAY); i++) {
            use(level, pos.below(), extremis);
        }
        check(failures, "extremis turns dirt under water into clay", level.getBlockState(pos.below()).is(Blocks.CLAY));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);

        level.setBlock(pos, Blocks.POTTED_POPPY.defaultBlockState(), Block.UPDATE_CLIENTS);
        use(level, pos, mutandis);
        BlockState potted = level.getBlockState(pos);
        check(failures, "a potted poppy becomes another potted plant", !potted.is(Blocks.POTTED_POPPY)
                && BuiltInRegistries.BLOCK.getKey(potted.getBlock()).getPath().startsWith("potted_"));
    }

    private static void saplings(ServerLevel level, List<String> failures, List<BlockPos> touched) {
        Block sapling = block("witchsapling");
        Block log = block("witchlog");
        Block leaves = block("witchleaves");
        int x = 0;
        for (WitchWood wood : WitchWood.values()) {
            BlockPos pos = BASE.offset(20 + x, -40, 0);
            x += 20;
            touched.add(pos);
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-6, 0, -6), pos.offset(6, 16, 6))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            BlockState state = sapling.defaultBlockState().setValue(WoodTypedBlock.WOOD_TYPE, wood).setValue(SaplingBlock.STAGE, 1);
            plant(level, pos, state, Blocks.DIRT);
            for (int i = 0; i < 20 && level.getBlockState(pos).is(sapling); i++) {
                ((WoodTypedSapling) sapling).advanceTree(level, pos, level.getBlockState(pos), level.getRandom());
            }
            BlockState trunk = level.getBlockState(pos);
            int leafCount = 0;
            boolean leavesMatch = true;
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-6, 0, -6), pos.offset(6, 16, 6))) {
                BlockState s = level.getBlockState(p);
                if (s.is(leaves)) {
                    leafCount++;
                    leavesMatch &= s.getValue(WoodTypedBlock.WOOD_TYPE) == wood;
                }
            }
            check(failures, wood.getSerializedName() + " sapling grows its own tree",
                    trunk.is(log) && trunk.getValue(WoodTypedBlock.WOOD_TYPE) == wood && leafCount > 10 && leavesMatch);
        }
        for (String tree : List.of("rowan_tree", "alder_tree", "hawthorn_tree")) {
            check(failures, "configured feature " + tree, level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE)
                    .get(ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.fromNamespaceAndPath("witchery", tree))).isPresent());
        }
    }

    private static int witcherySeeds(ServerLevel level, Block grass, ItemStack tool, int rolls) {
        int seeds = 0;
        for (int i = 0; i < rolls; i++) {
            LootParams.Builder params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(BASE))
                    .withParameter(LootContextParams.TOOL, tool).withParameter(LootContextParams.BLOCK_STATE, grass.defaultBlockState());
            for (ItemStack drop : grass.defaultBlockState().getDrops(params)) {
                if (BuiltInRegistries.ITEM.getKey(drop.getItem()).getNamespace().equals("witchery")) {
                    seeds += drop.getCount();
                }
            }
        }
        return seeds;
    }

    /** Soil, the water artichoke, tall wormwood, bone meal and the waking mandrake of the herbs. */
    private static void herbs(ServerLevel level, List<String> failures, List<BlockPos> touched) {
        BlockPos pos = BASE.offset(0, 0, 20);
        touched.add(pos);
        BlockState belladonna = block("belladonna").defaultBlockState();
        for (Block soil : List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.FARMLAND)) {
            level.setBlock(pos.below(), soil.defaultBlockState(), Block.UPDATE_CLIENTS);
            boolean farmland = soil == Blocks.FARMLAND;
            check(failures, "belladonna " + (farmland ? "grows" : "does not grow") + " on " + BuiltInRegistries.BLOCK.getKey(soil).getPath(),
                    belladonna.canSurvive(level, pos) == farmland);
        }
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        check(failures, "belladonna does not grow on stone", !belladonna.canSurvive(level, pos));

        BlockState artichoke = block("artichoke").defaultBlockState();
        level.setBlock(pos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
        check(failures, "artichoke floats on water", artichoke.canSurvive(level, pos));
        level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        check(failures, "artichoke does not grow on grass", !artichoke.canSurvive(level, pos));
        check(failures, "artichoke seeds are placed on water", WitcheryItems.ALL.get("seedsartichoke").get() instanceof net.minecraft.world.item.PlaceOnWaterBlockItem);

        WitchCropBlock wormwood = (WitchCropBlock) block("wormwood");
        plant(level, pos, wormwood.getStateForAge(wormwood.getMaxAge()), Blocks.FARMLAND);
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (int i = 0; i < 3; i++) {
            level.getBlockState(pos).randomTick(level, pos, level.getRandom());
        }
        BlockState top = level.getBlockState(pos.above());
        check(failures, "ripe wormwood grows a second wormwood on top", top.is(wormwood) && wormwood.getAge(top) == 0);
        level.setBlock(pos.above(), wormwood.getStateForAge(wormwood.getMaxAge()), Block.UPDATE_CLIENTS);
        level.getBlockState(pos.above()).randomTick(level, pos.above(), level.getRandom());
        check(failures, "wormwood stops at two blocks", level.getBlockState(pos.above(2)).isAir());
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);

        WitchCropBlock mindrake = (WitchCropBlock) block("mindrake");
        plant(level, pos, mindrake.getStateForAge(0), Blocks.FARMLAND);
        mindrake.performBonemeal(level, level.getRandom(), pos, level.getBlockState(pos));
        check(failures, "bone meal gives mindrake one stage", mindrake.getAge(level.getBlockState(pos)) == 1);
        WitchCropBlock bella = (WitchCropBlock) block("belladonna");
        level.setBlock(pos, bella.getStateForAge(0), Block.UPDATE_CLIENTS);
        bella.performBonemeal(level, level.getRandom(), pos, level.getBlockState(pos));
        int bellaAge = bella.getAge(level.getBlockState(pos));
        check(failures, "bone meal gives belladonna 2-4 stages (" + bellaAge + ")", bellaAge >= 2 && bellaAge <= 4);
        check(failures, "picking a herb gives its seeds", block("belladonna").defaultBlockState().getCloneItemStack(level, pos, false)
                .is(WitcheryItems.ALL.get("seedsbelladonna").get()));
        for (WitchWood wood : WitchWood.values()) {
            String item = wood == WitchWood.ROWAN ? "witchleaves" : "witchleaves_" + wood.getSerializedName();
            check(failures, "picking " + wood.getSerializedName() + " leaves gives " + item, block("witchleaves").defaultBlockState()
                    .setValue(WoodTypedBlock.WOOD_TYPE, wood).getCloneItemStack(level, pos, false).is(WitcheryItems.ALL.get(item).get()));
        }
        for (String plant : List.of("witchsapling", "belladonna")) {
            BlockState state = block(plant).defaultBlockState();
            check(failures, plant + " is walked through and breaks at a touch", state.getCollisionShape(level, pos).isEmpty()
                    && state.getDestroySpeed(level, pos) == 0.0F);
        }
        check(failures, "witch saplings tick (grow on their own)", block("witchsapling").defaultBlockState().isRandomlyTicking());

        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
            return;
        }
        if (!level.isPositionEntityTicking(pos)) {
            failures.add("mandrake check needs the chunk at " + pos.getX() + " " + pos.getZ() + " loaded (forceload it)");
            return;
        }
        WitchCropBlock mandrake = (WitchCropBlock) block("mandrake");
        // day or night as it is now (run once after /time set day and once after /time set midnight)
        int wakes = mandrakeWakes(level, pos, mandrake.getStateForAge(mandrake.getMaxAge()), 100);
        if (level.isBrightOutside()) {
            check(failures, "a ripe mandrake wakes 9 in 10 by day (" + wakes + "/100)", wakes > 75);
        } else {
            check(failures, "a ripe mandrake wakes 1 in 10 by night (" + wakes + "/100)", wakes > 0 && wakes < 25);
        }
        check(failures, "an unripe mandrake never wakes", mandrakeWakes(level, pos, mandrake.getStateForAge(1), 50) == 0);
    }

    /** Breaks a mandrake of {@code state} {@code times} times; returns how often it came out as a mob (and removes the mobs). */
    private static int mandrakeWakes(ServerLevel level, BlockPos pos, BlockState state, int times) {
        int wakes = 0;
        for (int i = 0; i < times; i++) {
            LootParams.Builder params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                    .withParameter(LootContextParams.TOOL, ItemStack.EMPTY).withParameter(LootContextParams.BLOCK_STATE, state);
            if (state.getDrops(params).isEmpty()) {
                wakes++;
            }
        }
        var mobs = level.getEntitiesOfClass(com.witcheryport.entity.Mandrake.class, new net.minecraft.world.phys.AABB(pos).inflate(2.0));
        mobs.forEach(net.minecraft.world.entity.Entity::discard);
        return wakes == mobs.size() ? wakes : -1000 - mobs.size();
    }

    private static void grassSeeds(ServerLevel level, List<String> failures) {
        int seeds = witcherySeeds(level, Blocks.SHORT_GRASS, ItemStack.EMPTY, 3000);
        // 7.69 % per block, so about 230 in 3000
        check(failures, "grass drops herb seeds (" + seeds + " in 3000)", seeds > 150 && seeds < 320);
        int ferns = witcherySeeds(level, Blocks.FERN, ItemStack.EMPTY, 1000);
        check(failures, "ferns drop herb seeds (" + ferns + " in 1000)", ferns > 30);
        check(failures, "sheared grass drops no seeds", witcherySeeds(level, Blocks.SHORT_GRASS, new ItemStack(Items.SHEARS), 500) == 0);
    }

    private static void eggsAndRecipes(ServerLevel level, List<String> failures) {
        int eggs = 0;
        for (var entry : WitcheryItems.ALL.entrySet()) {
            if (entry.getKey().endsWith("_spawn_egg")) {
                String mob = entry.getKey().substring(0, entry.getKey().length() - "_spawn_egg".length());
                EntityType<?> type = SpawnEggItem.getType(new ItemStack(entry.getValue().get()));
                check(failures, entry.getKey() + " spawns " + mob, type != null && BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath().equals(mob));
                eggs++;
            }
        }
        check(failures, "32 spawn eggs (" + eggs + ")", eggs == 32);

        var recipes = level.getServer().getRecipeManager();
        for (String name : List.of("altar_1", "divinerwater_1", "leapinglily_1", "poppet_protectvoodoo_1", "poppetshelf_1", "fumefunnel_1",
                "witchrobe_1", "necromancerrobe_1", "iceslippers_1", "bitingbelt_1", "seepingshoes_1", "brewbag_1", "ingredient_quartzsphere_1",
                "potion_antidote_1")) {
            check(failures, "recipe " + name, recipes.byKey(recipeKey("craft_" + name)).isPresent());
        }
        ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
        ItemStack awkward = PotionContents.createItemStack(Items.POTION, Potions.AWKWARD);
        check(failures, "altar recipe takes a water bottle", altarMatches(level, water) && !altarMatches(level, awkward));
    }

    private static ResourceKey<Recipe<?>> recipeKey(String name) {
        return ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("witchery", name));
    }

    private static void woodRecipes(ServerLevel level, List<String> failures) {
        for (WitchWood wood : WitchWood.values()) {
            String name = wood.getSerializedName();
            String suffix = wood == WitchWood.ROWAN ? "" : "_" + name;
            var planks = new ItemStack(WitcheryItems.ALL.get("witchwood" + suffix).get());
            expectWoodRecipe(level, failures, "witchery:witchwoodslab" + suffix, 6, planks, "###");
            expectWoodRecipe(level, failures, "witchery:" + name + "_fence", 3, planks, "#S#", "#S#");
            expectWoodRecipe(level, failures, "witchery:" + name + "_fence_gate", 1, planks, "S#S", "S#S");
            expectWoodRecipe(level, failures, "witchery:stairswood" + name, 4, planks, "#  ", "## ", "###");
            expectWoodRecipe(level, failures, "minecraft:oak_boat", 1, planks, "# #", "###");
            if (wood != WitchWood.HAWTHORN) {
                expectWoodRecipe(level, failures, "witchery:" + name + "wooddoor", 1, planks, "##", "##", "##");
            }
        }

        ItemStack rowan = new ItemStack(WitcheryItems.ALL.get("witchwood").get());
        ItemStack alder = new ItemStack(WitcheryItems.ALL.get("witchwood_alder").get());
        ItemStack hawthorn = new ItemStack(WitcheryItems.ALL.get("witchwood_hawthorn").get());
        ItemStack vanilla = new ItemStack(Items.SPRUCE_PLANKS);
        var mixedBoat = CraftingInput.of(3, 2, List.of(rowan, ItemStack.EMPTY, alder, hawthorn, rowan, alder));
        check(failures, "mixed Witchery planks craft an oak boat", craft(level, mixedBoat).is(Items.OAK_BOAT));
        var mixedSlab = CraftingInput.of(3, 1, List.of(rowan, alder, hawthorn));
        check(failures, "mixed planks do not resolve to a slab of any single wood", craft(level, mixedSlab).isEmpty());
        var mixedFence = CraftingInput.of(3, 2, List.of(rowan, new ItemStack(Items.STICK), alder, rowan, new ItemStack(Items.STICK), alder));
        check(failures, "mixed planks do not resolve to a fence of any single wood", craft(level, mixedFence).isEmpty());
        expectWoodRecipe(level, failures, "minecraft:spruce_boat", 1, vanilla, "# #", "###");
    }

    private static void expectWoodRecipe(ServerLevel level, List<String> failures, String output, int count,
            ItemStack planks, String... pattern) {
        List<ItemStack> slots = new ArrayList<>();
        for (String row : pattern) {
            for (char slot : row.toCharArray()) {
                slots.add(switch (slot) {
                    case '#' -> planks;
                    case 'S' -> new ItemStack(Items.STICK);
                    default -> ItemStack.EMPTY;
                });
            }
        }
        var result = craft(level, CraftingInput.of(pattern[0].length(), pattern.length, slots));
        check(failures, "craft " + count + " " + output + " from " + BuiltInRegistries.ITEM.getKey(planks.getItem()),
                result.getCount() == count && BuiltInRegistries.ITEM.getKey(result.getItem()).toString().equals(output));
    }

    private static ItemStack craft(ServerLevel level, CraftingInput input) {
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(holder -> holder.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static boolean altarMatches(ServerLevel level, ItemStack bottle) {
        ItemStack bricks = new ItemStack(Items.STONE_BRICKS);
        ItemStack log = new ItemStack(WitcheryItems.ALL.get("witchlog").get());
        CraftingInput input = CraftingInput.of(3, 3, List.of(
                new ItemStack(WitcheryItems.ALL.get("ingredient_breathofthegoddess").get()), bottle,
                new ItemStack(WitcheryItems.ALL.get("ingredient_exhaleofthehornedone").get()),
                bricks, log, bricks, bricks, log, bricks));
        return level.getServer().getRecipeManager().byKey(recipeKey("craft_altar_1"))
                .map(holder -> holder.value() instanceof CraftingRecipe recipe && recipe.matches(input, level)).orElse(false);
    }

    private static void check(List<String> failures, String what, boolean ok) {
        if (!ok) {
            failures.add(what);
        }
    }
}
