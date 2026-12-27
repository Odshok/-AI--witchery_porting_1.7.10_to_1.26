package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.BrambleBlock;
import com.witcheryport.block.CritterSnareBlock;
import com.witcheryport.block.CritterSnareBlock.Critter;
import com.witcheryport.block.WitchWood;
import com.witcheryport.block.WoodTypedBlock;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.GrassperBlockEntity;
import com.witcheryport.entity.DuplicationGrenade;
import com.witcheryport.entity.Follower;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Runs the normal item and block interactions against real blocks, containers and projectiles. */
public final class MutationSelfTest {
    private MutationSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 25);
        if (BlockPos.betweenClosedStream(pos.offset(-16, 0, -16), pos.offset(28, 0, 16)).anyMatch(p -> !level.isLoaded(p))) {
            source.sendFailure(Component.literal("Mutation self-test needs loaded chunks around " + pos));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        try (Fixture fixture = new Fixture(level, pos, failures)) {
            fixture.testSoil(pos);
            fixture.testChests(pos.offset(6, 0, 0));
            fixture.testPlants(pos.offset(12, 0, 0));
            fixture.testCreatures(pos.offset(18, 0, 0));
            fixture.testStaff(pos.offset(0, 0, 6));
            fixture.testGrenade(pos.offset(0, 0, -8));
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Mutation self-test exception", exception);
            failures.add(exception.toString());
        }
        String result = failures.isEmpty() ? "Mutation self-test: all checks passed"
                : "Mutation self-test FAILED: " + String.join("; ", failures);
        if (failures.isEmpty()) {
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        }
        Witchery.LOGGER.error(result);
        source.sendFailure(Component.literal(result));
        return 0;
    }

    private static final class Fixture implements AutoCloseable {
        private final ServerLevel level;
        private final FakePlayer player;
        private final List<String> failures;
        private final Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
        private final AABB area;
        private final List<Entity> existing;

        Fixture(ServerLevel level, BlockPos pos, List<String> failures) {
            this.level = level;
            this.failures = failures;
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "MutationTest"));
            player.connection.markClientLoaded();
            player.setInvulnerable(false);
            area = new AABB(Vec3.atLowerCornerOf(pos.offset(-3, -4, -12)), Vec3.atLowerCornerOf(pos.offset(26, 9, 15)));
            existing = level.getEntitiesOfClass(Entity.class, area);
        }

        void testSoil(BlockPos pos) {
            ItemStack sprig = hold("mutator");
            set(pos, Blocks.GRASS_BLOCK);
            click(pos);
            check(is(pos, Blocks.MYCELIUM) && sprig.getDamageValue() == 1, "grass becomes mycelium and costs one charge");
            click(pos);
            check(is(pos, Blocks.GRASS_BLOCK) && sprig.getDamageValue() == 2, "mycelium becomes grass");
            set(pos, Blocks.DIRT);
            click(pos);
            check(is(pos, Blocks.DIRT) && sprig.getDamageValue() == 2, "dry dirt is unchanged");
            set(pos.above(), Blocks.WATER);
            set(pos.east(), Blocks.DIRT);
            set(pos.east().above(), Blocks.WATER);
            set(pos.west(), Blocks.DIRT);
            click(pos);
            check(is(pos, Blocks.CLAY) && is(pos.east(), Blocks.CLAY) && is(pos.west(), Blocks.DIRT)
                    && sprig.getDamageValue() == 3, "only submerged dirt in the cross becomes clay");
            set(pos, Blocks.GRASS_BLOCK);
            sprig.setDamageValue(14);
            click(pos);
            check(is(pos, Blocks.MYCELIUM) && player.getMainHandItem().isEmpty(), "the fifteenth use breaks the sprig after the mutation");
        }

        void testChests(BlockPos pos) {
            ItemStack sprig = hold("mutator");
            set(pos, Blocks.CHEST);
            set(pos.below(), Blocks.WATER);
            for (BlockPos side : sides(pos)) {
                set(side.below(), Blocks.DIRT);
                set(side, Blocks.SHORT_GRASS);
            }
            var chest = (ChestBlockEntity) level.getBlockEntity(pos);
            chest.setItem(0, new ItemStack(Items.EMERALD, 3));
            click(pos);
            check(is(pos, Blocks.CHEST) && chest.getItem(0).getCount() == 3 && sprig.getDamageValue() == 0,
                    "a full chest keeps all items and the sprig stays intact");
            chest.clearContent();
            click(pos);
            check(level.isEmptyBlock(pos) && all(pos, block("grassper")) && sprig.getDamageValue() == 1,
                    "an empty chest with grass and water creates four grasspers");

            set(pos, Blocks.TRAPPED_CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.WEST));
            for (BlockPos side : sides(pos)) {
                set(side.below(), Blocks.WATER);
                set(side, Blocks.VINE);
            }
            var trapped = (ChestBlockEntity) level.getBlockEntity(pos);
            trapped.setItem(26, new ItemStack(Items.DIAMOND));
            click(pos);
            check(is(pos, Blocks.TRAPPED_CHEST) && all(pos, Blocks.VINE) && trapped.getItem(26).is(Items.DIAMOND) && sprig.getDamageValue() == 1, "occupied trapped chest refuses mutation");
            trapped.clearContent();
            click(pos);
            check(is(pos, block("leechchest")) && all(pos, Blocks.AIR) && sprig.getDamageValue() == 2,
                    "an empty trapped chest with vines creates a leech chest");
            check(level.getBlockState(pos).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.WEST, "mutation preserves facing");
            var leech = (net.minecraft.world.Container) level.getBlockEntity(pos);
            for (BlockPos side : sides(pos)) {
                set(side.below(), Blocks.DIRT);
                set(side, Blocks.POPPY);
            }
            leech.setItem(26, new ItemStack(Items.DIAMOND, 2));
            click(pos);
            check(is(pos, block("leechchest")) && all(pos, Blocks.POPPY) && leech.getItem(26).getCount() == 2 && sprig.getDamageValue() == 2, "occupied leech chest rejects mutation without damage");
            leech.clearContent();
            click(pos);
            check(level.isEmptyBlock(pos) && all(pos, block("bloodrose")) && sprig.getDamageValue() == 3,
                    "an empty leech chest with poppies creates four blood roses");
        }

        void testPlants(BlockPos pos) {
            ItemStack sprig = hold("mutator");
            set(pos.below(), Blocks.FARMLAND);
            set(pos, Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
            for (BlockPos side : sides(pos)) {
                set(side.below(), Blocks.DIRT);
                set(side, block("somniancotton"));
            }
            for (BlockPos corner : corners(pos)) set(corner.below(), Blocks.WATER);
            click(pos);
            check(is(pos, block("wormwood")) && all(pos, Blocks.AIR) && sprig.getDamageValue() == 1,
                    "mature wheat with cotton and water becomes wormwood");

            for (boolean cactus : new boolean[] {false, true}) {
                Block plant = cactus ? Blocks.CACTUS : Blocks.SUGAR_CANE;
                set(pos.below(), cactus ? Blocks.SAND : Blocks.DIRT);
                set(pos, plant);
                set(pos.above(), plant);
                for (BlockPos side : sides(pos)) {
                    set(side.below(), Blocks.WATER);
                    set(side, block("spanishmoss"));
                }
                for (int i = 0; i < 4; i++) {
                    holdIngredient(corners(pos).get(i), new ItemStack(cactus ? i < 2 ? Items.BONE_MEAL : Items.BLAZE_POWDER : Items.ENDER_PEARL));
                }
                click(pos);
                check(is(pos, block("bramble")) && is(pos.above(), block("bramble"))
                        && level.getBlockState(pos).getValue(BrambleBlock.WILD) == cactus && all(pos, Blocks.AIR)
                        && corners(pos).stream().allMatch(p -> ((GrassperBlockEntity) level.getBlockEntity(p)).getStack().isEmpty()),
                        cactus ? "cactus and reagents become wild bramble" : "sugar cane and pearls become ender bramble");
            }
            check(sprig.getDamageValue() == 3, "each successful plant pattern costs one use");
        }

        void testCreatures(BlockPos pos) {
            ItemStack sprig = hold("mutator");
            set(pos.below(), Blocks.WATER);
            var alder = block("witchsapling").defaultBlockState().setValue(WoodTypedBlock.WOOD_TYPE, WitchWood.ALDER);
            for (BlockPos side : sides(pos)) {
                set(side.below(), Blocks.DIRT);
                set(side, alder);
            }
            set(pos, Blocks.LILY_PAD);
            click(pos);
            check(is(pos, Blocks.LILY_PAD) && sprig.getDamageValue() == 0, "the alder pattern requires a zombie");
            Mob zombie = mob(EntityTypes.ZOMBIE, pos);
            click(pos);
            check(zombie.isRemoved() && all(pos, block("crittersnare")) && sprig.getDamageValue() == 1,
                    "alder, lily and zombie create four new snares");
            for (Critter critter : List.of(Critter.BAT, Critter.SLIME)) {
                set(pos, Blocks.LILY_PAD);
                var loaded = block("crittersnare").defaultBlockState().setValue(CritterSnareBlock.CRITTER, critter);
                for (BlockPos side : sides(pos)) set(side, loaded);
                for (int i = 0; i < 4; i++) holdIngredient(corners(pos).get(i),
                        item(i < 3 ? "ingredient_mutandisextremis" : "ingredient_attunedstonecharged"));
                Mob sacrifice = mob(critter == Critter.BAT ? EntityTypes.WOLF : EntityTypes.OCELOT, pos);
                if (critter == Critter.BAT) {
                    sacrifice.setCustomName(Component.literal("Named wolf"));
                    click(pos);
                    check(sacrifice.isAlive() && is(pos, Blocks.LILY_PAD) && sprig.getDamageValue() == 1, "named creatures are protected");
                    sacrifice.setCustomName(null);
                }
                click(pos);
                var type = critter == Critter.BAT ? WitcheryEntities.OWL.get() : WitcheryEntities.TOAD.get();
                var results = level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(3), m -> m.getType() == type);
                check(sacrifice.isRemoved() && results.size() == 4 && all(pos, Blocks.AIR), "mutation frees four " + critter + " transformations");
                results.forEach(Entity::discard);
            }

            set(pos, block("crittersnare").defaultBlockState().setValue(CritterSnareBlock.CRITTER, Critter.SILVERFISH));
            for (BlockPos side : sides(pos)) {
                set(side.below(), Blocks.WATER);
                set(side, Blocks.LILY_PAD);
            }
            ingredients(pos, item("ingredient_mutandis"), item("ingredient_mutandis"),
                    item("ingredient_attunedstonecharged"), item("ingredient_dogtongue"));
            click(pos);
            check(level.isEmptyBlock(pos) && all(pos, Blocks.AIR)
                    && level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(3), m -> m.getType() == WitcheryEntities.LOUSE.get()).size() == 1,
                    "silverfish snare mutates into a parasitic louse");

            set(pos, Blocks.LILY_PAD);
            for (BlockPos side : sides(pos)) {
                set(side.below(), Blocks.FARMLAND);
                set(side, block("mandrake").defaultBlockState().setValue(BlockStateProperties.AGE_7, 4));
            }
            ingredients(pos, item("ingredient_mutandisextremis"), item("ingredient_mutandisextremis"),
                    item("ingredient_attunedstonecharged"), item("ingredient_focusedwill"));
            Mob creeper = mob(EntityTypes.CREEPER, pos);
            Mob mandrake = mob(WitcheryEntities.MANDRAKE.get(), pos);
            click(pos);
            check(creeper.isRemoved() && mandrake.isRemoved() && all(pos, block("mindrake")),
                    "creeper and mandrake produce four mindrake seedlings");

            set(pos, Blocks.LILY_PAD);
            for (BlockPos side : sides(pos)) set(side, Blocks.COCOA.defaultBlockState().setValue(BlockStateProperties.AGE_2, 2));
            ingredients(pos, item("ingredient_mutandisextremis"), item("ingredient_mutandisextremis"),
                    item("ingredient_attunedstonecharged"), new ItemStack(Items.POPPY));
            Mob owl = mob(WitcheryEntities.OWL.get(), pos);
            Mob wolf = mob(EntityTypes.WOLF, pos);
            click(pos);
            check(owl.isRemoved() && wolf.isRemoved() && all(pos, Blocks.AIR)
                    && level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(3), m -> m.getType() == WitcheryEntities.WINGEDMONKEY.get()).size() == 1,
                    "owl and wolf combine into one winged monkey");
            check(sprig.getDamageValue() == 6, "six successful creature patterns consume six uses");
        }

        void testStaff(BlockPos pos) {
            BlockPos opposite = pos.offset(3, 2, 2);
            BlockPos from = pos.offset(1, 1, 1);
            BlockPos target = pos.offset(8, 0, 0);
            set(pos, Blocks.STONE);
            set(opposite, Blocks.STONE);
            set(target, Blocks.STONE);
            set(target.east(), Blocks.STONE);
            set(target.south(), Blocks.STONE);
            BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
            set(from, stairs);
            set(from.east(), Blocks.CHEST);
            var chest = (ChestBlockEntity) level.getBlockEntity(from.east());
            chest.setItem(0, new ItemStack(Items.DIAMOND));
            hold("dupstaff");
            click(pos);
            check(!click(opposite).consumesAction() && chest.getItem(0).is(Items.DIAMOND), "staff refuses to capture a chest without touching its contents");
            set(from.east(), Blocks.AIR);
            click(opposite);
            ItemStack loaded = roundTrip(player.getMainHandItem());
            player.setItemInHand(InteractionHand.MAIN_HAND, loaded);
            // Track destination states for restoring the test fixture.
            set(target.above(), Blocks.AIR);
            set(target.east().above(), Blocks.CHEST);
            set(target.south().above(), Blocks.AIR);
            var protectedChest = (ChestBlockEntity) level.getBlockEntity(target.east().above());
            protectedChest.setItem(0, new ItemStack(Items.EMERALD));
            player.setShiftKeyDown(true);
            click(target);
            check(level.isEmptyBlock(target.above()) && protectedChest.getItem(0).is(Items.EMERALD),
                    "a target containing a chest rejects the entire paste");
            set(target.east().above(), Blocks.COBBLESTONE);
            click(target);
            check(is(target.above(), Blocks.OAK_STAIRS) && level.getBlockState(target.above()).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST
                    && level.isEmptyBlock(target.east().above()) && is(from, Blocks.OAK_STAIRS),
                    "a saved staff pastes oriented blocks and air without altering the source");
            player.setShiftKeyDown(false);
            click(target);
            check(is(target.south().above(), Blocks.OAK_STAIRS)
                    && level.getBlockState(target.south().above()).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.NORTH,
                    "the next paste rotates both positions and stairs");
            player.setShiftKeyDown(true);
            player.snapTo(target.getX() + 0.5, target.getY() + 1.0, target.getZ() + 0.5, 0, -90);
            loaded.use(level, player, InteractionHand.MAIN_HAND);
            player.setShiftKeyDown(false);
            set(target.south().above(), Blocks.AIR);
            click(target);
            check(level.isEmptyBlock(target.south().above()), "sneak-use in air clears the saved schematic");
        }

        void testGrenade(BlockPos pos) {
            BlockPos mirror = pos.west(3);
            BlockPos altar = pos.west(5);
            set(mirror, block("mirrorblock"));
            ItemStack quartz = hold("ingredient_quartzsphere");
            click(mirror);
            check(player.getMainHandItem() == quartz && quartz.getCount() == 1, "unpowered mirror keeps the quartz sphere");
            set(altar, block("altar"));
            var core = (AltarBlockEntity) level.getBlockEntity(altar);
            core.chargeForTest(2500);
            click(mirror);
            ItemStack charge = player.getMainHandItem();
            var profile = charge.get(DataComponents.PROFILE);
            check(charge.is(item("dupgrenade").getItem()) && core.getPower() == 500 && profile != null
                    && profile.partialProfile().id().equals(player.getUUID()), "mirror binds a quartz sphere for 2000 altar power");

            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            player.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 0, 0);
            BlockPos impact = pos.south(4);
            set(impact, Blocks.STONE);
            Mob pursuer = mob(EntityTypes.ZOMBIE, pos.east(2).south(3).above());
            pursuer.setTarget(player);
            charge.use(level, player, InteractionHand.MAIN_HAND);
            var thrown = level.getEntitiesOfClass(DuplicationGrenade.class, area);
            check(player.getMainHandItem().isEmpty() && thrown.size() == 1, "throwing consumes one grenade and spawns one projectile");
            if (thrown.size() != 1) return;
            DuplicationGrenade grenade = thrown.getFirst();
            grenade.snapTo(impact.getX() + 0.5, impact.getY() + 3, impact.getZ() + 0.5, 0, 0);
            grenade.setDeltaMovement(0, -0.65, 0);
            for (int i = 0; i < 12 && !grenade.isRemoved(); i++) grenade.tick();
            var decoys = level.getEntitiesOfClass(Follower.class, area, Follower::isDecoy);
            int shells = level.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(quartz.getItem())).size();
            check(grenade.isRemoved() && decoys.size() == 1 && shells == 1, "impact produces one decoy and returns one quartz sphere");
            if (decoys.size() != 1) return;
            Follower decoy = decoys.getFirst();
            check(pursuer.getTarget() == decoy, "decoy draws the enemy already targeting the bound player");
            check(decoy.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                    && decoy.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD), "decoy mirrors the bound player's equipment");
            decoy.setNoAi(true);
            decoy.setNoGravity(true);
            for (int i = 0; i < 40; i++) decoy.tick();
            TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            decoy.saveWithoutId(output);
            decoy.discard();
            Follower restored = WitcheryEntities.FOLLOWER.get().create(level, EntitySpawnReason.LOAD);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()));
            check(restored.isDecoy() && restored.decoyProfile().partialProfile().id().equals(player.getUUID())
                    && restored.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "reload preserves decoy's owner and gear");
            for (int i = 0; i < 159; i++) restored.tick();
            check(restored.isAlive(), "reloaded decoy remains until 10 seconds have elapsed");
            restored.tick();
            check(restored.isRemoved(), "decoy expires after its saved remaining lifetime with AI disabled");

            Follower killed = WitcheryEntities.FOLLOWER.get().create(level, EntitySpawnReason.LOAD);
            killed.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()));
            killed.hurtServer(level, level.damageSources().genericKill(), 1000);
            check(!killed.isAlive() && level.getEntitiesOfClass(ItemEntity.class, area,
                    e -> e.getItem().is(Items.IRON_HELMET) || e.getItem().is(Items.SHIELD)).isEmpty(),
                    "killing the decoy does not drop its copied gear");
            killed.discard();

            BlockPos dispenser = pos.east(4);
            set(dispenser, Blocks.DISPENSER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
            var dispenserInventory = (net.minecraft.world.level.block.entity.DispenserBlockEntity) level.getBlockEntity(dispenser);
            ItemStack loadedCharge = item("dupgrenade");
            loadedCharge.set(DataComponents.PROFILE, profile);
            dispenserInventory.setItem(0, loadedCharge);
            level.getBlockState(dispenser).tick(level, dispenser, level.getRandom());
            var dispensed = level.getEntitiesOfClass(DuplicationGrenade.class, area);
            check(dispenserInventory.isEmpty() && dispensed.size() == 1
                    && profile.equals(dispensed.getFirst().getItem().get(DataComponents.PROFILE)),
                    "dispenser launches the bound grenade and preserves its imprint");
        }

        private ItemStack roundTrip(ItemStack stack) {
            var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            return ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, stack).getOrThrow()).getOrThrow();
        }

        private void ingredients(BlockPos center, ItemStack... stacks) {
            for (int i = 0; i < stacks.length; i++) holdIngredient(corners(center).get(i), stacks[i]);
        }

        private void holdIngredient(BlockPos pos, ItemStack stack) {
            set(pos, block("grassper"));
            ((GrassperBlockEntity) level.getBlockEntity(pos)).setStack(stack);
        }

        private Mob mob(EntityType<? extends Mob> type, BlockPos pos) {
            Mob mob = type.create(level, EntitySpawnReason.COMMAND);
            mob.snapTo(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 0, 0);
            mob.setNoAi(true);
            mob.setNoGravity(true);
            mob.setPersistenceRequired();
            level.addFreshEntity(mob);
            return mob;
        }

        private ItemStack hold(String name) {
            ItemStack stack = item(name);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            return stack;
        }

        private net.minecraft.world.InteractionResult click(BlockPos pos) {
            player.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 2.5, 180, 25);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
            return player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        }

        private void set(BlockPos pos, Block block) {
            set(pos, block.defaultBlockState());
        }

        private void set(BlockPos pos, BlockState state) {
            if (!originals.containsKey(pos) && level.getBlockEntity(pos) != null) {
                throw new IllegalStateException("Pre-existing block entity in mutation test area at " + pos);
            }
            originals.putIfAbsent(pos, level.getBlockState(pos));
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) chest.clearContent();
            level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        private boolean is(BlockPos pos, Block block) {
            return level.getBlockState(pos).is(block);
        }

        private boolean all(BlockPos pos, Block block) {
            return sides(pos).stream().allMatch(p -> is(p, block));
        }

        private void check(boolean condition, String message) {
            if (!condition) failures.add(message);
        }

        @Override
        public void close() {
            originals.forEach((pos, state) -> set(pos, state));
            level.getEntitiesOfClass(Entity.class, area, e -> !existing.contains(e) && !(e instanceof net.minecraft.world.entity.player.Player))
                    .forEach(Entity::discard);
            player.discard();
        }
    }

    private static Block block(String name) {
        return WitcheryBlocks.ALL.get(name).get();
    }

    private static ItemStack item(String name) {
        return new ItemStack(WitcheryItems.ALL.get(name).get());
    }

    private static List<BlockPos> sides(BlockPos pos) {
        return List.of(pos.east(), pos.west(), pos.north(), pos.south());
    }

    private static List<BlockPos> corners(BlockPos pos) {
        return List.of(pos.offset(1, 0, 1), pos.offset(1, 0, -1), pos.offset(-1, 0, 1), pos.offset(-1, 0, -1));
    }
}
