package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.FetishBlockEntity;
import com.witcheryport.entity.Spectre;
import com.witcheryport.infusion.FetishAlarm;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.RiteState;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class FetishEffectsSelfTest {
    private FetishEffectsSelfTest() {
    }

    public static int spectral(CommandSourceStack source) {
        ServerLevel spirit = source.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        ServerLevel home = source.getServer().overworld();
        BlockPos pos = new BlockPos(104, 285, 8);
        AABB area = new AABB(pos).inflate(18);
        if (spirit == null || !free(spirit, pos, area) || !free(home, pos, area)) {
            source.sendFailure(Component.literal("Load and clear both worlds around 104 285 8"));
            return 0;
        }
        var failures = new ArrayList<String>();
        var fixtures = new ArrayList<Entity>();
        FakePlayer user = new FakePlayer(spirit, new GameProfile(UUID.randomUUID(), "SpiritBuilder"));
        FakePlayer visitor = new FakePlayer(home, new GameProfile(UUID.randomUUID(), "FetishVisitor"));
        user.connection.markClientLoaded();
        user.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        user.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 180, 0);
        try {
            spirit.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            var pig = spawn(home, pos.east(3), EntityTypes.PIG, fixtures);
            for (String id : List.of("scarecrow", "trent", "witchsladder")) {
                var stack = item(id);
                stack.set(WitcheryComponents.SPIRIT_EFFECT.get(), 3);
                stack.set(WitcheryComponents.FETISH_ALARM.get(), FetishAlarm.EMPTY.cycle().cycle().cycle());
                build(spirit, pos, user, stack);
                var original = spirit.getBlockState(pos);
                var copy = home.getBlockState(pos);
                if (!(copy.getBlock() instanceof FetishBlock)) throw new IllegalStateException("Missing copy of " + id);
                check(failures, copy.is(original.getBlock()) && copy.getValue(HorizontalDirectionalBlock.FACING)
                        == original.getValue(HorizontalDirectionalBlock.FACING), id + " orientation");
                check(failures, copy.getCollisionShape(home, pos).isEmpty()
                        && copy.getDestroyProgress(visitor, home, pos) == 0
                        && Block.getDrops(copy, home, pos, home.getBlockEntity(pos)).isEmpty(), id + " intangible, no loot");
                sample(home, pos);
                sample(spirit, pos);
                check(failures, power(home, pos) == 15 && power(spirit, pos) == 0, id + " independent alarm");
                use(spirit, pos, user, new ItemStack(Items.DYE.pick(DyeColor.BLUE)));
                bind(spirit, pos, user, pig, failures);
                reload(spirit, pos);
                reload(home, pos);
                sample(home, pos);
                check(failures, power(home, pos) == 0 && home.getBlockState(pos).getValue(FetishBlock.COLOR) == DyeColor.BLUE,
                        id + " binding and color after reload");
                use(home, pos, visitor, new ItemStack(Items.DYE.pick(DyeColor.RED)));
                use(home, pos, visitor, new ItemStack(Items.WATER_BUCKET));
                var taglock = item("taglockkit");
                taglock.set(WitcheryComponents.BOUND_ENTITY.get(), new WitcheryComponents.BoundEntity(pig.getUUID(), "Pig"));
                taglock.set(WitcheryComponents.TAGLOCK_CREATURE_TYPE.get(), EntityType.getKey(pig.getType()));
                use(home, pos, visitor, taglock);
                check(failures, !visitor.getMainHandItem().isEmpty(), id + " inspecting a copy preserves taglock");
                cycle(home, pos, visitor, 1);
                sample(home, pos);
                check(failures, power(home, pos) == 0 && home.getBlockState(pos).getValue(FetishBlock.COLOR) == DyeColor.BLUE,
                        id + " copy is read-only");
                use(spirit, pos, user, new ItemStack(Items.WATER_BUCKET));
                sample(home, pos);
                check(failures, power(home, pos) == 15, id + " cleared bindings");
                cycle(spirit, pos, user, 3);
                sample(home, pos);
                check(failures, power(home, pos) == 0, id + " disabled from source");
                spirit.destroyBlock(pos, true);
                check(failures, home.isEmptyBlock(pos) && home.getEntitiesOfClass(ItemEntity.class, area).isEmpty(),
                        id + " removal without duplicate");
                var drops = spirit.getEntitiesOfClass(ItemEntity.class, area);
                check(failures, drops.size() == 1 && drops.getFirst().getItem().is(stack.getItem()), id + " original drops");
                drops.forEach(Entity::discard);
            }
            for (var occupied : List.of(Blocks.STONE.defaultBlockState(), WitcheryBlocks.ALL.get("trent").get().defaultBlockState())) {
                home.setBlockAndUpdate(pos, occupied);
                build(spirit, pos, user, item("trent"));
                use(spirit, pos, user, new ItemStack(Items.DYE.pick(DyeColor.RED)));
                spirit.removeBlock(pos, false);
                check(failures, home.getBlockState(pos) == occupied, "occupied cell preserved");
            }
        } finally {
            fixtures.forEach(Entity::discard);
            spirit.removeBlock(pos, false);
            spirit.removeBlock(pos.below(), false);
            home.removeBlock(pos, false);
            for (var level : List.of(spirit, home)) level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
        }
        if (!failures.isEmpty()) throw new IllegalStateException(String.join("; ", failures));
        Witchery.LOGGER.info("Spectral fetish self-test passed");
        source.sendSuccess(() -> Component.literal("Spectral fetish self-test passed"), false);
        return 1;
    }

    private static boolean free(ServerLevel level, BlockPos pos, AABB area) {
        return level.hasChunksAt(pos.offset(-18, 0, -18), pos.offset(18, 0, 18))
                && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.below())
                && level.getEntitiesOfClass(Entity.class, area).isEmpty();
    }

    private static void build(ServerLevel level, BlockPos pos, FakePlayer user, ItemStack stack) {
        user.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        user.gameMode.useItemOn(user, level, user.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        if (!(level.getBlockState(pos).getBlock() instanceof FetishBlock)) throw new IllegalStateException("Placement failed");
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        AABB area = new AABB(pos).inflate(18);
        if (!level.hasChunksAt(pos.offset(-18, 0, -18), pos.offset(18, 0, 18))
                || !level.getEntitiesOfClass(Entity.class, area).isEmpty()
                || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.offset(2, -1, -1))
                || !level.isEmptyBlock(pos.offset(4, -1, -1))) {
            source.sendFailure(Component.literal("Fetish effects self-test needs loaded, empty test space"));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        List<Entity> fixtures = new ArrayList<>();
        FakePlayer user = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "FetishTester"));
        user.connection.markClientLoaded();
        user.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        try {
            var pig = spawn(level, pos.east(3), EntityTypes.PIG, fixtures);
            var second = spawn(level, pos.east(5), EntityTypes.PIG, fixtures);
            var zombie = spawn(level, pos.east(2), EntityTypes.ZOMBIE, fixtures);

            place(level, pos, "scarecrow", 3);
            sample(level, pos);
            check(failures, power(level, pos) == 0, "an untouched fetish starts disabled");
            cycle(level, pos, user, 3);
            bind(level, pos, user, pig, failures);
            sample(level, pos);
            check(failures, power(level, pos) == 15
                    && level.getBlockState(pos).getDirectSignal(level, pos, Direction.UP) == 15
                    && level.getBlockState(pos).getDirectSignal(level, pos, Direction.EAST) == 0,
                    "an unlisted mob triggers full weak power and upward strong power");
            zombie.snapTo(Vec3.atBottomCenterOf(pos).add(16.8, 0, 0));
            sample(level, pos);
            check(failures, power(level, pos) == 0, "the alarm turns off beyond the 16-block box");
            zombie.snapTo(Vec3.atBottomCenterOf(pos).add(15.7, 0, 15.7));
            sample(level, pos);
            check(failures, power(level, pos) == 15, "the screamer scans the corners of its box");
            var reloaded = reload(level, pos);
            sample(level, pos);
            check(failures, level.getBlockEntity(pos) == reloaded && power(level, pos) == 15, "a loaded screamer resumes its alarm");
            zombie.snapTo(Vec3.atBottomCenterOf(pos.east(17)));
            spawn(level, pos.north(3), WitcheryEntities.SPIRIT.get(), fixtures);
            spawn(level, pos.north(4), WitcheryEntities.ILLUSION_ZOMBIE.get(), fixtures);
            sample(level, pos);
            check(failures, power(level, pos) == 0, "a loaded screamer remembers the pig type whitelist and ignores spirits and illusions");
            cycle(level, pos, user, 1);
            sample(level, pos);
            check(failures, power(level, pos) == 0, "required pig type counts as present with multiple pigs");
            pig.snapTo(Vec3.atBottomCenterOf(pos.west(17)));
            second.snapTo(Vec3.atBottomCenterOf(pos.east(17)));
            sample(level, pos);
            check(failures, power(level, pos) == 15, "required pig type reports absence");
            use(level, pos, user, new ItemStack(Items.WATER_BUCKET));
            sample(level, pos);
            check(failures, power(level, pos) == 0 && user.getMainHandItem().is(Items.BUCKET), "water clears the bindings and returns a bucket");
            cycle(level, pos, user, 1);
            sample(level, pos);
            check(failures, power(level, pos) == 15, "none-found mode alarms with an empty list");

            place(level, pos, "trent", 2);
            level.setBlockAndUpdate(pos.offset(2, -1, -1), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.offset(4, -1, -1), Blocks.STONE.defaultBlockState());
            pig.snapTo(Vec3.atBottomCenterOf(pos.east(3)));
            cycle(level, pos, user, 3);
            sample(level, pos);
            var sentinels = level.getEntitiesOfClass(Spectre.class, area);
            check(failures, sentinels.size() == 2 && sentinels.stream().allMatch(spectre -> spectre.getTarget() == pig),
                    "one intruder inside eight blocks attracts two sentinel spectres");
            sentinels.forEach(Entity::discard);
            reload(level, pos);
            sample(level, pos);
            check(failures, level.getEntitiesOfClass(Spectre.class, area).isEmpty(), "sentinel cooldown survives reload");
            place(level, pos, "trent", 2);
            cycle(level, pos, user, 3);
            second.snapTo(Vec3.atBottomCenterOf(pos.east(5)));
            sample(level, pos);
            sentinels = level.getEntitiesOfClass(Spectre.class, area);
            check(failures, sentinels.size() == 2 && sentinels.stream().anyMatch(spectre -> spectre.getTarget() == pig)
                    && sentinels.stream().anyMatch(spectre -> spectre.getTarget() == second), "two intruders attract one sentinel each");
            sentinels.forEach(Entity::discard);

            pig.snapTo(Vec3.atBottomCenterOf(pos.west(17)));
            second.snapTo(Vec3.atBottomCenterOf(pos.east(17)));
            user.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 3.5, 180, 22);
            level.addNewPlayer(user);
            testPlayerEffects(level, pos, user, pig, zombie, failures);
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Fetish effects self-test exception", exception);
            failures.add(exception.toString());
        } finally {
            level.getEntitiesOfClass(Spectre.class, area).forEach(Entity::discard);
            fixtures.forEach(Entity::discard);
            if (level.players().contains(user)) level.removePlayerImmediately(user, Entity.RemovalReason.DISCARDED);
            user.discard();
            for (BlockPos at : List.of(pos, pos.offset(2, -1, -1), pos.offset(4, -1, -1))) {
                level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        if (!failures.isEmpty()) {
            String message = "Fetish effects self-test FAILED: " + String.join("; ", failures);
            Witchery.LOGGER.error(message);
            source.sendFailure(Component.literal(message));
            return 0;
        }
        Witchery.LOGGER.info("Fetish effects self-test: all checks passed");
        source.sendSuccess(() -> Component.literal("Fetish effects self-test: all checks passed"), false);
        return 1;
    }

    private static void testPlayerEffects(ServerLevel level, BlockPos pos, FakePlayer user, Mob pig, Mob zombie, List<String> failures) {
        place(level, pos, "scarecrow", 3);
        cycle(level, pos, user, 2);
        sample(level, pos);
        check(failures, power(level, pos) == 0, "an unlisted player does not trigger blacklist mode");
        bind(level, pos, user, user, failures);
        sample(level, pos);
        check(failures, power(level, pos) == 15, "a listed player triggers blacklist mode");
        bind(level, pos, user, user, failures);
        sample(level, pos);
        check(failures, power(level, pos) == 0, "a second taglock removes the player from the list");

        place(level, pos, "scarecrow", 4);
        cycle(level, pos, user, 1);
        user.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        sample(level, pos);
        check(failures, Math.abs(user.getYRot()) == 180, "unarmed unarmoured players are not turned");
        place(level, pos, "scarecrow", 4);
        cycle(level, pos, user, 1);
        user.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        user.setYRot(110);
        sample(level, pos);
        check(failures, user.getYRot() == 110, "the twister leaves an equipped player looking away from it alone");
        place(level, pos, "scarecrow", 4);
        cycle(level, pos, user, 1);
        user.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        user.setYRot(180);
        sample(level, pos);
        check(failures, Math.abs(user.getYRot()) < 0.01 && user.getXRot() == 22,
                "twister turns an equipped player looking directly at it without changing pitch");
        place(level, pos, "scarecrow", 4);
        cycle(level, pos, user, 3);
        zombie.snapTo(Vec3.atBottomCenterOf(pos.east(3)));
        zombie.setTarget(user);
        user.snapTo(Vec3.atBottomCenterOf(pos.south(9)));
        sample(level, pos);
        check(failures, zombie.getTarget() == null, "an affected mob loses its attack target if alone");
        place(level, pos, "scarecrow", 4);
        cycle(level, pos, user, 3);
        pig.snapTo(Vec3.atBottomCenterOf(pos.west(7)));
        sample(level, pos);
        check(failures, zombie.getTarget() == pig, "a mob picks the other intruder when both are inside");

        place(level, pos, "witchsladder", 5);
        cycle(level, pos, user, 1);
        user.setData(RiteState.MANIFEST.get(), 35);
        user.setData(RiteState.MANIFEST_GHOST.get(), true);
        sample(level, pos);
        RiteState.reduceManifestation(user);
        check(failures, user.getData(RiteState.MANIFEST.get()) == 30, "ghost outside eight blocks loses manifestation time");
        user.snapTo(Vec3.atBottomCenterOf(pos.south(7)));
        sample(level, pos);
        RiteState.reduceManifestation(user);
        check(failures, user.getData(RiteState.MANIFEST.get()) == 30, "ghost in the alarm target list skips one reduction");
        RiteState.reduceManifestation(user);
        check(failures, user.getData(RiteState.MANIFEST.get()) == 25, "one pulse grants only one skip");
    }

    private static Mob spawn(ServerLevel level, BlockPos pos, EntityType<? extends Mob> type, List<Entity> fixtures) {
        Mob mob = type.create(level, EntitySpawnReason.TRIGGERED);
        if (mob == null) throw new IllegalStateException("Could not create " + type);
        fixtures.add(mob);
        mob.snapTo(Vec3.atBottomCenterOf(pos));
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        if (!level.addFreshEntity(mob)) throw new IllegalStateException("Could not spawn " + type);
        return mob;
    }

    private static void place(ServerLevel level, BlockPos pos, String name, int effect) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        level.setBlockAndUpdate(pos, WitcheryBlocks.ALL.get(name).get().defaultBlockState());
        ItemStack stack = item(name);
        stack.set(WitcheryComponents.SPIRIT_EFFECT.get(), effect);
        level.getBlockEntity(pos).applyComponentsFromItemStack(stack);
    }

    private static void cycle(ServerLevel level, BlockPos pos, FakePlayer user, int count) {
        for (int i = 0; i < count; i++) use(level, pos, user, item("boline"));
    }

    private static void bind(ServerLevel level, BlockPos pos, FakePlayer user, LivingEntity target, List<String> failures) {
        ItemStack taglock = item("taglockkit");
        user.setItemInHand(InteractionHand.MAIN_HAND, taglock);
        taglock.getItem().interactLivingEntity(taglock, user, target, InteractionHand.MAIN_HAND);
        use(level, pos, user, user.getMainHandItem());
        check(failures, user.getMainHandItem().isEmpty(), "registering a filled taglock spends it");
    }

    private static void use(ServerLevel level, BlockPos pos, FakePlayer user, ItemStack stack) {
        user.setItemInHand(InteractionHand.MAIN_HAND, stack);
        level.getBlockState(pos).useItemOn(stack, level, user, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static int power(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getSignal(level, pos, Direction.EAST);
    }

    private static BlockEntity reload(ServerLevel level, BlockPos pos) {
        var old = level.getBlockEntity(pos);
        var state = level.getBlockState(pos);
        var loaded = BlockEntity.loadStatic(pos, state, old.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        if (loaded == null) throw new IllegalStateException("Could not reload fetish");
        level.removeBlockEntity(pos);
        level.setBlockEntity(loaded);
        return loaded;
    }

    private static void sample(ServerLevel level, BlockPos pos) {
        var entity = (FetishBlockEntity) level.getBlockEntity(pos);
        for (int i = 0; i < 20; i++) FetishBlockEntity.serverTick(level, pos, level.getBlockState(pos), entity);
    }

    private static ItemStack item(String name) {
        return new ItemStack(WitcheryItems.ALL.get(name).get());
    }

    private static void check(List<String> failures, boolean passed, String message) {
        if (!passed) failures.add(message);
    }
}
