package com.witcheryport.block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.block.entity.BarrierBlockEntity;
import com.witcheryport.block.entity.GrassperBlockEntity;
import com.witcheryport.block.entity.OwnedBlockEntity;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * {@code /witchery blocks selftest}: block 2 of the porting plan, the plants with behaviour, the brew blocks and the
 * simple decor. Calls the block code directly (walking into a block, using it, breaking it) on platforms in the sky
 * above x 340, z 300; the chunk there has to be loaded with entities ticking. Clears up after itself.
 */
public final class SpecialBlockSelfTest {
    private static final BlockPos BASE = new BlockPos(340, 240, 300);
    private static final GameProfile OWNER = new GameProfile(UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f002"), "[WitcheryBlockTest]");
    private static final GameProfile STRANGER = new GameProfile(UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f003"), "[WitcheryBlockTest2]");

    private SpecialBlockSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (!level.isPositionEntityTicking(BASE)) {
            source.sendFailure(Component.literal("Block self-test: the chunk at 340 300 is not loaded; forceload it, wait a few seconds and run again"));
            return 1;
        }
        List<String> failures = new ArrayList<>();
        List<Entity> spawned = new ArrayList<>();
        try {
            noPlainCubes(level, failures);
            spreadingPlants(level, failures, spawned);
            brambles(level, failures, spawned);
            lilies(level, failures, spawned);
            plantMines(level, failures, spawned);
            bloodRoseAndSnare(level, failures, spawned);
            grassper(level, failures);
            brewBlocks(level, failures, spawned);
            decor(level, failures, spawned);
            doubleSlabs(level, failures);
            buildingBlocks(level, failures);
            iceFenceConnections(level, failures);
            woodFenceConnections(level, failures);
            ritualBlockOcclusion(level, failures);
            barrier(level, failures);
        } catch (RuntimeException e) {
            failures.add("exception " + e);
            com.witcheryport.Witchery.LOGGER.error("Block self-test", e);
        } finally {
            for (Entity entity : spawned) {
                entity.discard();
            }
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(BASE).inflate(40))) {
                item.discard();
            }
            for (BlockPos p : BlockPos.betweenClosed(BASE.offset(-2, -2, -2), BASE.offset(60, 14, 8))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        String summary = failures.isEmpty() ? "Block self-test: all checks passed" : "Block self-test FAILED: " + String.join("; ", failures);
        source.sendSuccess(() -> Component.literal(summary), true);
        com.witcheryport.Witchery.LOGGER.info(summary);
        return failures.size();
    }

    private static Block block(String name) {
        return WitcheryBlocks.ALL.get(name).get();
    }

    private static void barrier(ServerLevel level, List<String> failures) {
        BlockPos pos = spot(59).above(10);
        BlockPos wall = pos.east();
        level.setBlockAndUpdate(wall, block("force").defaultBlockState());
        var owner = new FakePlayer(level, OWNER);
        var stranger = new FakePlayer(level, STRANGER);
        BarrierBlock.place(level, pos, 3, true, owner.getUUID(), false);
        var state = level.getBlockState(pos);
        var entity = (BarrierBlockEntity) level.getBlockEntity(pos);
        check(failures, "barrier passes its owner and blocks a stranger",
                state.getCollisionShape(level, pos, CollisionContext.of(owner)).isEmpty()
                        && !state.getCollisionShape(level, pos, CollisionContext.of(stranger)).isEmpty());
        BarrierBlockEntity.serverTick(level, pos, state, entity);
        BarrierBlock.place(level, pos, 2, false, owner.getUUID(), true);
        check(failures, "renewed mob barrier lets a stranger through",
                state.getCollisionShape(level, pos, CollisionContext.of(stranger)).isEmpty()
                        && !state.getCollisionShape(level, pos).isEmpty());
        BarrierBlockEntity.serverTick(level, pos, state, entity);
        check(failures, "renewed barrier survives until the last tick", level.getBlockState(pos).is(block("barrier")));
        BarrierBlockEntity.serverTick(level, pos, state, entity);
        check(failures, "only the expiring barrier disappears", level.isEmptyBlock(pos) && level.getBlockState(wall).is(block("force")));
    }

    private static BlockPos spot(int x) {
        return BASE.offset(x, 0, 0);
    }

    /** Puts {@code ground} under {@code pos} and {@code state} on it. */
    private static void place(ServerLevel level, BlockPos pos, Block ground, BlockState state) {
        level.setBlock(pos.below(), ground.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    private static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, BlockPos pos, List<Entity> spawned) {
        T entity = type.create(level, EntitySpawnReason.COMMAND);
        entity.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
        level.addFreshEntity(entity);
        spawned.add(entity);
        return entity;
    }

    /** What happens when {@code entity} walks into the block at {@code pos}. */
    private static void walkInto(ServerLevel level, BlockPos pos, Entity entity) {
        BlockState state = level.getBlockState(pos);
        state.entityInside(level, pos, entity, InsideBlockEffectApplier.NOOP, true);
    }

    private static List<ItemStack> drops(ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        LootParams.Builder params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.TOOL, tool).withParameter(LootContextParams.BLOCK_STATE, state);
        return state.getDrops(params);
    }

    private static boolean useOn(ServerLevel level, FakePlayer player, BlockPos pos, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return stack.getItem().useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false))).consumesAction();
    }

    private static void noPlainCubes(ServerLevel level, List<String> failures) {
        for (String name : List.of("voidbramble", "bramble", "glintweed", "spanishmoss", "leapinglily", "plantmine", "embermoss", "crittersnare",
                "grassper", "bloodrose", "somniancotton", "web", "vine", "cactus", "lilypad", "demonheart", "wolfhead", "chalice", "candelabra",
                "alluringskull", "glowglobe", "stockade", "icestockade", "perpetualice", "infinityegg", "pitdirt", "pitgrass", "light")) {
            check(failures, name + " has its own block class", block(name).getClass() != Block.class);
        }
        check(failures, "blooded wool sounds like wool", block("bloodedwool").defaultBlockState().getSoundType() == net.minecraft.world.level.block.SoundType.WOOL);
    }

    private static void spreadingPlants(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockState glintweed = block("glintweed").defaultBlockState();
        BlockPos floor = spot(0);
        level.setBlock(floor.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "glintweed grows on stone", glintweed.canSurvive(level, floor));
        BlockPos hanging = spot(0).above(3);
        level.setBlock(hanging.above(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "glintweed hangs from a ceiling", glintweed.canSurvive(level, hanging));
        check(failures, "glintweed does not float", !glintweed.canSurvive(level, spot(0).above(6)));
        check(failures, "ember moss does not hang", !block("embermoss").defaultBlockState().canSurvive(level, hanging));
        check(failures, "glintweed shines", glintweed.getLightEmission() == 14);

        // spreading over a grass field, but no more than five close together
        BlockPos centre = spot(6);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-4, -1, -4), centre.offset(4, -1, 4))) {
            level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlock(centre, glintweed, Block.UPDATE_ALL);
        for (int i = 0; i < 2000; i++) {
            BlockState state = level.getBlockState(centre);
            if (state.is(glintweed.getBlock())) {
                state.randomTick(level, centre, level.getRandom());
            }
        }
        int count = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-5, -1, -5), centre.offset(5, 1, 5))) {
            count += level.getBlockState(p).is(glintweed.getBlock()) ? 1 : 0;
        }
        check(failures, "glintweed spreads to 2-5 plants (" + count + ")", count >= 2 && count <= 5);

        BlockPos moss = spot(12);
        place(level, moss, Blocks.STONE, block("embermoss").defaultBlockState());
        LivingEntity pig = spawn(level, EntityTypes.PIG, moss, spawned);
        walkInto(level, moss, pig);
        check(failures, "ember moss sets a pig on fire", pig.isOnFire());
        check(failures, "ember moss drops only to shears", drops(level, moss, level.getBlockState(moss), ItemStack.EMPTY).isEmpty()
                && !drops(level, moss, level.getBlockState(moss), new ItemStack(Items.SHEARS)).isEmpty());
        check(failures, "Spanish moss is a vine that cannot be climbed and burns well",
                block("spanishmoss") instanceof VineBlock && !block("spanishmoss").defaultBlockState().is(BlockTags.CLIMBABLE)
                        && block("spanishmoss").defaultBlockState().getFlammability(level, moss, Direction.UP) == 100);
    }

    private static void brambles(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockPos pos = spot(18);
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, -1, 1))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockState bramble = block("bramble").defaultBlockState();
        level.setBlock(pos, bramble, Block.UPDATE_ALL);
        LivingEntity pig = spawn(level, EntityTypes.PIG, pos, spawned);
        float health = pig.getHealth();
        walkInto(level, pos, pig);
        check(failures, "wild bramble pricks", pig.getHealth() < health);
        FakePlayer player = new FakePlayer(level, OWNER);
        bramble.getBlock().playerDestroy(level, player, pos, bramble, null, new ItemStack(Items.SHEARS));
        int sheared = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
            sheared += level.getBlockState(p).is(bramble.getBlock()) ? 1 : 0;
        }
        check(failures, "sheared bramble does not spread (" + (sheared - 1) + ")", sheared == 1);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ((BrambleBlock) bramble.getBlock()).playerDestroy(level, player, pos, bramble, null, ItemStack.EMPTY,
                net.minecraft.util.RandomSource.create(11));
        int grown = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
            grown += level.getBlockState(p).is(bramble.getBlock()) ? 1 : 0;
        }
        check(failures, "bramble cut by hand grows around (" + grown + ")", grown >= 1);

        // void bramble: owned, smothers circles, throws creatures away
        BlockPos voidPos = spot(24);
        level.setBlock(voidPos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(voidPos, block("voidbramble").defaultBlockState(), Block.UPDATE_ALL);
        block("voidbramble").setPlacedBy(level, voidPos, level.getBlockState(voidPos), player, ItemStack.EMPTY);
        check(failures, "void bramble remembers its planter",
                level.getBlockEntity(voidPos) instanceof OwnedBlockEntity owned && owned.isPlayer(player));
        check(failures, "void bramble smothers circles within 32 blocks",
                PowerSources.isAreaNulled(level, voidPos.offset(20, 0, 0)) && !PowerSources.isAreaNulled(level, voidPos.offset(40, 0, 0)));
        level.getBlockState(voidPos).attack(level, voidPos, new FakePlayer(level, STRANGER));
        check(failures, "a stranger cannot pull up a void bramble", level.getBlockState(voidPos).is(block("voidbramble")));
        level.getBlockState(voidPos).attack(level, voidPos, player);
        check(failures, "the planter pulls up the void bramble", level.getBlockState(voidPos).isAir()
                && !level.getEntitiesOfClass(ItemEntity.class, new AABB(voidPos).inflate(1), e -> e.getItem().is(WitcheryItems.ALL.get("voidbramble").get())).isEmpty());
        check(failures, "a pulled void bramble no longer smothers", !PowerSources.isAreaNulled(level, voidPos.offset(20, 0, 0)));
        // Keep the entire random landing range above the other bramble fixtures.
        BlockPos landing = voidPos.above(8);
        LivingEntity sheep = spawn(level, EntityTypes.SHEEP, landing, spawned);
        var original = new HashMap<BlockPos, BlockState>();
        try {
            for (BlockPos p : BlockPos.betweenClosed(landing.offset(-8, -1, -8), landing.offset(8, -1, 8))) {
                original.put(p.immutable(), level.getBlockState(p));
                level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            boolean moved = VoidBrambleBlock.teleportRandomly(level, landing, sheep, 8);
            check(failures, "void bramble throws a sheep onto free ground", moved && sheep.blockPosition().getY() == landing.getY()
                    && level.isEmptyBlock(sheep.blockPosition()) && !level.isEmptyBlock(sheep.blockPosition().below()));
        } finally {
            original.forEach((p, state) -> level.setBlock(p, state, Block.UPDATE_CLIENTS));
        }
    }

    private static void lilies(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockState lily = block("leapinglily").defaultBlockState();
        BlockPos dry = spot(30);
        level.setBlock(dry.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos wet = spot(31);
        level.setBlock(wet.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "leaping lily grows on stone and water", lily.canSurvive(level, dry) && lily.canSurvive(level, wet));
        level.setBlock(dry, lily, Block.UPDATE_ALL);
        LivingEntity pig = spawn(level, EntityTypes.PIG, dry, spawned);
        walkInto(level, dry, pig);
        check(failures, "leaping lily gives speed and jump boost", pig.hasEffect(MobEffects.SPEED) && pig.hasEffect(MobEffects.JUMP_BOOST)
                && pig.getEffect(MobEffects.JUMP_BOOST).getAmplifier() == 4);

        // the brew lily pad spreads over a pond
        BlockPos pond = spot(36);
        for (BlockPos p : BlockPos.betweenClosed(pond.offset(-2, -1, -2), pond.offset(2, -1, 2))) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlock(pond, BrewLilyPadBlock.withGrowth(3), Block.UPDATE_ALL);
        for (int i = 0; i < 60; i++) {
            for (BlockPos p : BlockPos.betweenClosed(pond.offset(-2, 0, -2), pond.offset(2, 0, 2))) {
                BlockState state = level.getBlockState(p);
                if (state.is(block("lilypad")) && state.getValue(BrewLilyPadBlock.GROWTH) > 0) {
                    state.tick(level, p.immutable(), level.getRandom());
                }
            }
        }
        int pads = 0;
        for (BlockPos p : BlockPos.betweenClosed(pond.offset(-2, 0, -2), pond.offset(2, 0, 2))) {
            pads += level.getBlockState(p).is(block("lilypad")) ? 1 : 0;
        }
        check(failures, "brew lily pad grows into a raft (" + pads + ")", pads >= 3);
    }

    private static void plantMines(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockState mine = block("plantmine").defaultBlockState();
        int x = 42;
        for (PlantMineBlock.Trap trap : PlantMineBlock.Trap.values()) {
            BlockPos pos = spot(x);
            x += 4;
            place(level, pos, Blocks.GRASS_BLOCK, mine.setValue(PlantMineBlock.TRAP, trap));
            LivingEntity pig = spawn(level, EntityTypes.PIG, pos, spawned);
            walkInto(level, pos, pig);
            boolean fired = switch (trap) {
                case WEBS -> level.getBlockState(pos).is(Blocks.COBWEB) && level.getBlockState(pos.east()).is(Blocks.COBWEB);
                case INK -> pig.hasEffect(MobEffects.BLINDNESS);
                case THORNS -> level.getBlockState(pos.below()).is(Blocks.SAND) && level.getBlockState(pos).is(Blocks.CACTUS);
                case SPROUTING -> level.getBlockState(pos).is(BlockTags.LOGS) && level.getBlockState(pos.above(5)).is(BlockTags.LOGS);
            };
            check(failures, "trapped plant of " + trap.getSerializedName() + " goes off (" + level.getBlockState(pos.below()).getBlock() + " " + level.getBlockState(pos).getBlock() + " " + level.getBlockState(pos.above()).getBlock() + ")", fired);
        }
        BlockPos dark = spot(41).above(8);
        level.setBlock(dark.above(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(dark.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        check(failures, "trapped plant needs soil", !mine.canSurvive(level, spot(41).above(12)));
        ItemStack picked = PlantMineBlock.stackOf(mine.setValue(PlantMineBlock.FLOWER, PlantMineBlock.Flower.DANDELION).setValue(PlantMineBlock.TRAP, PlantMineBlock.Trap.INK));
        BlockItemStateProperties props = picked.get(DataComponents.BLOCK_STATE);
        check(failures, "picked trapped plant keeps flower and trap", props != null && "dandelion".equals(props.properties().get("flower"))
                && "ink".equals(props.properties().get("trap")));
        ItemStack brew = new ItemStack(WitcheryItems.ALL.get("ingredient_brewink").get());
        ItemStack plate = new ItemStack(Items.STONE_PRESSURE_PLATE);
        CraftingInput input = CraftingInput.of(3, 2, List.of(brew, brew, brew, plate, new ItemStack(Items.DANDELION), plate));
        var recipe = level.getServer().getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,
                Identifier.fromNamespaceAndPath("witchery", "craft_plantmine_dandelion_ink")));
        check(failures, "trapped plant recipe gives four dandelions of ink", recipe.isPresent() && recipe.get().value() instanceof CraftingRecipe crafting
                && crafting.matches(input, level) && crafting.assemble(input).getCount() == 4
                && "ink".equals(crafting.assemble(input).get(DataComponents.BLOCK_STATE).properties().get("trap")));
        check(failures, "trapped plant drops nothing", drops(level, spot(42), mine, ItemStack.EMPTY).isEmpty());
    }

    private static void bloodRoseAndSnare(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockPos rose = spot(0).offset(0, 0, 4);
        place(level, rose, Blocks.GRASS_BLOCK, block("bloodrose").defaultBlockState());
        FakePlayer player = new FakePlayer(level, OWNER);
        player.snapTo(rose.getX() + 0.5, rose.getY(), rose.getZ() + 0.5);
        walkInto(level, rose, player);
        check(failures, "blood rose keeps the blood of a player", level.getBlockState(rose).getValue(BloodRoseBlock.FULL)
                && level.getBlockEntity(rose) instanceof OwnedBlockEntity owned && owned.isPlayer(player));
        check(failures, "blood rose gives no taglock for an offline player", BloodRoseBlock.takeBlood(level, rose, player) == null
                && level.getBlockState(rose).getValue(BloodRoseBlock.FULL));

        BlockPos snare = spot(4).offset(0, 0, 4);
        place(level, snare, Blocks.STONE, block("crittersnare").defaultBlockState());
        Slime big = spawn(level, EntityTypes.SLIME, snare, spawned);
        big.setSize(2, true);
        walkInto(level, snare, big);
        check(failures, "critter snare lets a big slime go", level.getBlockState(snare).getValue(CritterSnareBlock.CRITTER) == CritterSnareBlock.Critter.EMPTY);
        Entity bat = spawn(level, EntityTypes.BAT, snare, spawned);
        walkInto(level, snare, bat);
        check(failures, "critter snare catches a bat", level.getBlockState(snare).getValue(CritterSnareBlock.CRITTER) == CritterSnareBlock.Critter.BAT
                && bat.isRemoved());
        List<ItemStack> drop = drops(level, snare, level.getBlockState(snare), ItemStack.EMPTY);
        check(failures, "a full critter snare drops with its bat", drop.size() == 1 && drop.get(0).get(DataComponents.BLOCK_STATE) != null
                && "bat".equals(drop.get(0).get(DataComponents.BLOCK_STATE).properties().get("critter")));
        player.setShiftKeyDown(true);
        player.snapTo(snare.getX() + 2.5, snare.getY(), snare.getZ() + 0.5);
        level.getBlockState(snare).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(snare), Direction.UP, snare, false));
        List<net.minecraft.world.entity.ambient.Bat> bats = level.getEntitiesOfClass(net.minecraft.world.entity.ambient.Bat.class, new AABB(snare).inflate(3));
        spawned.addAll(bats);
        check(failures, "sneak-using the snare lets the bat out", level.getBlockState(snare).getValue(CritterSnareBlock.CRITTER) == CritterSnareBlock.Critter.EMPTY
                && !bats.isEmpty());
    }

    private static void grassper(ServerLevel level, List<String> failures) {
        BlockPos pos = spot(8).offset(0, 0, 4);
        place(level, pos, Blocks.STONE, block("grassper").defaultBlockState());
        FakePlayer player = new FakePlayer(level, OWNER);
        ItemStack apples = new ItemStack(Items.APPLE, 5);
        level.getBlockState(pos).useItemOn(apples, level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        check(failures, "grassper takes one item", level.getBlockEntity(pos) instanceof GrassperBlockEntity g && g.getStack().is(Items.APPLE)
                && g.getStack().getCount() == 1 && apples.getCount() == 4);
        check(failures, "comparator reads a full grassper", level.getBlockState(pos).getAnalogOutputSignal(level, pos, Direction.NORTH) == 15);
        check(failures, "a circle nearby sees the grassper's item", GrassperBlockEntity.around(level, pos.offset(3, 0, 2)).size() == 1);
        level.getBlockState(pos).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        check(failures, "grassper hands the item back", level.getBlockEntity(pos) instanceof GrassperBlockEntity g && g.getStack().isEmpty()
                && !level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1), e -> e.getItem().is(Items.APPLE)).isEmpty());
    }

    private static void brewBlocks(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockPos cactus = spot(12).offset(0, 0, 4);
        place(level, cactus, Blocks.STONE, block("cactus").defaultBlockState());
        LivingEntity pig = spawn(level, EntityTypes.PIG, cactus.above(), spawned);
        float health = pig.getHealth();
        walkInto(level, cactus, pig);
        check(failures, "brew cactus pricks", pig.getHealth() < health);
        level.setBlock(cactus.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "brew cactus falls apart without ground", level.getBlockState(cactus).isAir());
        check(failures, "brew cactus drops nothing", drops(level, cactus, block("cactus").defaultBlockState(), ItemStack.EMPTY).isEmpty());
        check(failures, "brew vine is climbable", block("vine").defaultBlockState().is(BlockTags.CLIMBABLE));
        check(failures, "brew web holds like a cobweb", block("web") instanceof WebBlock);
        check(failures, "pit dirt and grass let you fall through", block("pitdirt").defaultBlockState().getCollisionShape(level, cactus).isEmpty()
                && block("pitgrass").defaultBlockState().getCollisionShape(level, cactus).isEmpty()
                && !block("pitgrass").defaultBlockState().getShape(level, cactus).isEmpty());
        check(failures, "perpetual ice never melts and is slippery", !block("perpetualice").defaultBlockState().isRandomlyTicking()
                && block("perpetualice").getFriction() > 0.97F);
    }

    private static void decor(ServerLevel level, List<String> failures, List<Entity> spawned) {
        // stockade joins its neighbours and the one above; its points hurt
        BlockPos a = spot(16).offset(0, 0, 4);
        level.setBlock(a.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(a.east().below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        FakePlayer player = new FakePlayer(level, OWNER);
        useOn(level, player, a.below(), new ItemStack(WitcheryItems.ALL.get("stockade").get()));
        useOn(level, player, a.east().below(), new ItemStack(WitcheryItems.ALL.get("stockade").get()));
        useOn(level, player, a, new ItemStack(WitcheryItems.ALL.get("stockade").get()));
        BlockState first = level.getBlockState(a);
        check(failures, "stockades join and stack", first.is(block("stockade")) && first.getValue(StockadeBlock.EAST) && first.getValue(StockadeBlock.UP));
        LivingEntity pig = spawn(level, EntityTypes.PIG, a.above(2), spawned);
        float health = pig.getHealth();
        first.getBlock().stepOn(level, a.above(), level.getBlockState(a.above()), pig);
        check(failures, "stockade points hurt", pig.getHealth() < health);

        check(failures, "glow globe and light shine without a body", block("glowglobe").defaultBlockState().getLightEmission() == 14
                && block("light").defaultBlockState().getLightEmission() == 15 && block("light").defaultBlockState().canBeReplaced()
                && block("light").defaultBlockState().getShape(level, a).isEmpty());

        // chalice and candelabra come from their ingredients
        BlockPos table = spot(20).offset(0, 0, 4);
        level.setBlock(table, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        boolean placed = useOn(level, player, table, new ItemStack(WitcheryItems.ALL.get("ingredient_chalicefull").get()));
        BlockState chalice = level.getBlockState(table.above());
        check(failures, "a full chalice is set down full", placed && chalice.is(block("chalice")) && chalice.getValue(AltarDecorBlock.FILLED));
        List<ItemStack> chaliceDrops = drops(level, table.above(), chalice, ItemStack.EMPTY);
        check(failures, "a full chalice drops as a full chalice", chaliceDrops.size() == 1
                && chaliceDrops.get(0).is(WitcheryItems.ALL.get("ingredient_chalicefull").get()));
        level.setBlock(table, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "a chalice needs a table", level.getBlockState(table.above()).isAir());
        check(failures, "candelabra drops the candelabra", drops(level, table, block("candelabra").defaultBlockState(), ItemStack.EMPTY).stream()
                .anyMatch(s -> s.is(WitcheryItems.ALL.get("ingredient_candelabra").get())));

        BlockPos heart = spot(24).offset(0, 0, 4);
        level.setBlock(heart, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        player.setShiftKeyDown(false);
        boolean standing = useOn(level, player, heart, new ItemStack(WitcheryItems.ALL.get("ingredient_demonheart").get()));
        player.setShiftKeyDown(true);
        boolean sneaking = useOn(level, player, heart, new ItemStack(WitcheryItems.ALL.get("ingredient_demonheart").get()));
        check(failures, "a demon heart is set down only when sneaking", !standing && sneaking && level.getBlockState(heart.above()).is(block("demonheart")));
        check(failures, "the demon heart block drops the heart", drops(level, heart.above(), level.getBlockState(heart.above()), ItemStack.EMPTY).stream()
                .anyMatch(s -> s.is(WitcheryItems.ALL.get("ingredient_demonheart").get())));
        player.setShiftKeyDown(false);

        // alluring skull: unbreakable, woken and knocked off by a necromancer's stone
        BlockPos skull = spot(28).offset(0, 0, 4);
        place(level, skull, Blocks.STONE, block("alluringskull").defaultBlockState());
        ItemStack stone = new ItemStack(WitcheryItems.ALL.get("ingredient_necrostone").get());
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(skull), Direction.UP, skull, false);
        check(failures, "alluring skull cannot be broken", level.getBlockState(skull).getDestroySpeed(level, skull) < 0);
        level.getBlockState(skull).useItemOn(stone, level, player, InteractionHand.MAIN_HAND, hit);
        check(failures, "necromancer's stone wakes the skull", level.getBlockState(skull).getValue(MountedHeadBlock.ACTIVE)
                && level.getBlockTicks().hasScheduledTick(skull, block("alluringskull")));
        level.getBlockState(skull).useItemOn(stone, level, player, InteractionHand.MAIN_HAND, hit);
        check(failures, "the stone knocks an awake skull off", level.getBlockState(skull).isAir()
                && !level.getEntitiesOfClass(ItemEntity.class, new AABB(skull).inflate(1), e -> e.getItem().is(WitcheryItems.ALL.get("alluringskull").get())).isEmpty());
        BlockState wallHead = block("wolfhead").defaultBlockState().setValue(MountedHeadBlock.WALL, true).setValue(MountedHeadBlock.FACING, Direction.NORTH);
        check(failures, "a wolf head on a wall hangs against it", wallHead.getShape(level, skull, CollisionContext.empty()).bounds().minZ >= 0.5);

        check(failures, "infinity egg falls like sand", block("infinityegg") instanceof FallingBlock);
    }

    /** Doors, ice pieces and plates have their vanilla-like properties; the legacy door placer items are gone. */
    private static void buildingBlocks(ServerLevel level, List<String> failures) {
        BlockPos pos = BASE.offset(0, 10, 0);
        for (String name : List.of("rowanwooddoor", "alderwooddoor", "icedoor", "iceslab", "icestairs", "icefence")) {
            check(failures, name + " does not hide its neighbours' faces",
                    !com.witcheryport.registry.WitcheryBlocks.ALL.get(name).get().defaultBlockState().canOcclude());
        }
        for (String name : List.of("icepressureplate", "snowpressureplate")) {
            check(failures, name + " is walked over, not into", com.witcheryport.registry.WitcheryBlocks.ALL.get(name).get()
                    .defaultBlockState().getCollisionShape(level, pos).isEmpty());
        }
        check(failures, "rowan door is as hard as legacy (5)", com.witcheryport.registry.WitcheryBlocks.ALL.get("rowanwooddoor").get()
                .defaultBlockState().getDestroySpeed(level, pos) == 5.0F);
        for (String gone : List.of("ingredient_doorrowan", "ingredient_dooralder", "ingredient_doorice")) {
            check(failures, gone + " is no longer a separate item", !com.witcheryport.registry.WitcheryItems.ALL.containsKey(gone));
        }
    }

    private static void iceFenceConnections(ServerLevel level, List<String> failures) {
        BlockPos center = BASE.offset(4, 10, 4);
        BlockPos east = center.east();
        BlockPos south = center.south();
        for (BlockPos pos : List.of(center, east, south)) {
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        }
        FakePlayer player = new FakePlayer(level, OWNER);
        player.snapTo(center.getX() + 0.5, center.getY(), center.getZ() - 2.5, 0.0F, 0.0F);
        for (BlockPos pos : List.of(center, east, south)) {
            useOn(level, player, pos.below(), new ItemStack(WitcheryItems.ALL.get("icefence").get()));
        }
        BlockState corner = level.getBlockState(center);
        check(failures, "ice fences meet at a corner and both sides of each joint connect",
                corner.is(block("icefence")) && corner.getValue(FenceBlock.EAST) && corner.getValue(FenceBlock.SOUTH)
                        && !corner.getValue(FenceBlock.WEST) && !corner.getValue(FenceBlock.NORTH)
                        && level.getBlockState(east).getValue(FenceBlock.WEST) && level.getBlockState(south).getValue(FenceBlock.NORTH));
        check(failures, "the fence rails block movement across the joint",
                corner.getCollisionShape(level, center).bounds().maxX == 1.0);

        level.setBlockAndUpdate(east, Blocks.AIR.defaultBlockState());
        check(failures, "the ice fence removes the rail when its neighbour is broken",
                !level.getBlockState(center).getValue(FenceBlock.EAST) && level.getBlockState(center).getValue(FenceBlock.SOUTH));
        level.setBlockAndUpdate(east, block("icefencegate").defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH));
        check(failures, "the ice fence joins an aligned ice gate", level.getBlockState(center).getValue(FenceBlock.EAST));
        level.setBlockAndUpdate(east, block("icefencegate").defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST));
        check(failures, "the ice fence leaves space in front of the ice gate", !level.getBlockState(center).getValue(FenceBlock.EAST));
    }

    private static void woodFenceConnections(ServerLevel level, List<String> failures) {
        BlockPos center = BASE.offset(10, 10, 4);
        BlockPos east = center.east();
        BlockPos south = center.south();
        FakePlayer player = new FakePlayer(level, OWNER);
        player.snapTo(center.getX() + 0.5, center.getY(), center.getZ() - 2.5, 0.0F, 0.0F);
        level.setBlockAndUpdate(east, Blocks.OAK_FENCE.defaultBlockState());
        level.setBlockAndUpdate(south, block("alder_fence").defaultBlockState());
        for (WitchWood wood : WitchWood.values()) {
            String species = wood.getSerializedName();
            level.setBlockAndUpdate(center, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(center.below(), Blocks.STONE.defaultBlockState());
            useOn(level, player, center.below(), new ItemStack(WitcheryItems.ALL.get(species + "_fence").get()));
            BlockState fence = level.getBlockState(center);
            check(failures, species + " rails connect both ways to vanilla and Witchery wooden fences",
                    fence.is(block(species + "_fence")) && fence.getValue(FenceBlock.EAST) && fence.getValue(FenceBlock.SOUTH)
                            && level.getBlockState(east).getValue(FenceBlock.WEST) && level.getBlockState(south).getValue(FenceBlock.NORTH));
        }
        level.setBlockAndUpdate(east, block("rowan_fence_gate").defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH));
        check(failures, "the wooden fence joins the side of a Witchery gate", level.getBlockState(center).getValue(FenceBlock.EAST));
        level.setBlockAndUpdate(east, block("rowan_fence_gate").defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST));
        check(failures, "the wooden fence leaves the entrance of a Witchery gate clear", !level.getBlockState(center).getValue(FenceBlock.EAST));
        level.setBlockAndUpdate(east, block("icefence").defaultBlockState());
        check(failures, "wooden and ice fences stay in separate connection groups", !level.getBlockState(center).getValue(FenceBlock.EAST));
    }

    private static void ritualBlockOcclusion(ServerLevel level, List<String> failures) {
        BlockPos pos = BASE.offset(12, 10, 4);
        FakePlayer placer = new FakePlayer(level, OWNER);
        for (String statue : List.of("decursedirected", "decurseteleport")) {
            var decoration = block(statue).defaultBlockState();
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            for (float yaw : new float[] {0, 90, 180, 270}) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                placer.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() - 2.5, yaw, 0);
                boolean placed = useOn(level, placer, pos.below(), new ItemStack(WitcheryItems.ALL.get(statue).get()));
                BlockState state = level.getBlockState(pos);
                var facing = net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
                check(failures, statue + " faces its placer at yaw " + yaw, placed && state.is(block(statue))
                        && state.hasProperty(facing) && state.getValue(facing) == placer.getDirection().getOpposite());
            }
            check(failures, statue + " allows light above its stone base",
                    decoration.getShadeBrightness(level, pos) == Blocks.AIR.defaultBlockState().getShadeBrightness(level, pos));
            for (Block support : List.of(Blocks.QUARTZ_BLOCK, Blocks.OBSIDIAN)) {
                check(failures, "the surface of " + support + " remains visible under " + statue,
                        Block.shouldRenderFace(level, BASE, support.defaultBlockState(), decoration, Direction.UP));
            }
        }
        var mirror = block("mirrorwall").defaultBlockState();
        check(failures, "two mirror wall cubes hide their shared face",
                !Block.shouldRenderFace(level, BASE, mirror, mirror, Direction.EAST));
    }

    /** Legacy double slab ids: the item places the slab's double state, the old block drops two slabs. */
    private static void doubleSlabs(ServerLevel level, List<String> failures) {
        BlockPos pos = BASE.offset(0, 10, 0);
        for (String kind : List.of("witchwood", "ice", "snow")) {
            Block slab = com.witcheryport.registry.WitcheryBlocks.ALL.get(kind + "slab").get();
            net.minecraft.world.item.Item slabItem = com.witcheryport.registry.WitcheryItems.ALL.get(kind + "slab").get();
            net.minecraft.world.item.ItemStack doubleItem = new net.minecraft.world.item.ItemStack(
                    com.witcheryport.registry.WitcheryItems.ALL.get(kind + "doubleslab").get());
            var stateProps = doubleItem.get(net.minecraft.core.component.DataComponents.BLOCK_STATE);
            check(failures, kind + " double slab item places the double slab",
                    doubleItem.getItem() instanceof net.minecraft.world.item.BlockItem blockItem && blockItem.getBlock() == slab
                            && stateProps != null && stateProps.apply(slab.defaultBlockState())
                                    .getValue(net.minecraft.world.level.block.SlabBlock.TYPE) == net.minecraft.world.level.block.state.properties.SlabType.DOUBLE);
            check(failures, kind + " slab still maps to the slab item", slab.asItem() == slabItem);
            Block oldBlock = com.witcheryport.registry.WitcheryBlocks.ALL.get(kind + "doubleslab").get();
            int slabs = Block.getDrops(oldBlock.defaultBlockState(), level, pos, null).stream()
                    .filter(stack -> stack.is(slabItem)).mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
            check(failures, "old " + kind + " double slab block drops 2 slabs (" + slabs + ")", slabs == 2);
        }
        for (String id : List.of("witchwoodslab", "witchwoodslab_alder", "witchwoodslab_hawthorn")) {
            Block slab = block(id);
            BlockState single = slab.defaultBlockState();
            BlockState doubled = single.setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.DOUBLE);
            var singleDrops = Block.getDrops(single, level, pos, null);
            var doubleDrops = Block.getDrops(doubled, level, pos, null);
            check(failures, id + " drops one slab of its wood from a half block and two from a double block",
                    singleDrops.size() == 1 && singleDrops.getFirst().is(slab.asItem()) && singleDrops.getFirst().getCount() == 1
                            && doubleDrops.size() == 1 && doubleDrops.getFirst().is(slab.asItem()) && doubleDrops.getFirst().getCount() == 2);
        }
    }

    private static void check(List<String> failures, String what, boolean ok) {
        if (!ok) {
            failures.add(what);
        }
    }
}
