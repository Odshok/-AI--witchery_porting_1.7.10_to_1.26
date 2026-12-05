package com.witcheryport.item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.entity.SummonedUndead;
import com.witcheryport.infusion.InfernalPowers;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryFluids;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Exercises stone release, paired mirror placement and the vanilla bucket interaction. */
public final class SpiritItemsSelfTest {
    private SpiritItemsSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        if (!level.hasChunksAt(pos.offset(-4, -2, -4), pos.offset(5, 3, 9))) {
            source.sendFailure(Component.literal("Spirit items self-test needs loaded chunks"));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        Map<BlockPos, BlockState> original = new HashMap<>();
        AABB area = new AABB(Vec3.atLowerCornerOf(pos.offset(-4, -2, -4)), Vec3.atLowerCornerOf(pos.offset(6, 4, 10)));
        var existing = level.getEntitiesOfClass(ItemEntity.class, area);
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcherySpirit"));
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.connection.markClientLoaded();
        try {
            stone(level, pos, player, original, area, failures);
            mirror(level, pos, player, original, area, failures);
            BlockPos basin = pos.north(2).west(2);
            swim(level, basin, player, original, failures, "water", Fluids.WATER, Fluids.FLOWING_WATER);
            for (var def : WitcheryFluids.DEFS.values()) {
                if (def.bucket() == null) continue;
                swim(level, basin, player, original, failures, def.fluid(), WitcheryFluids.SOURCES.get(def.fluid()).get(),
                        WitcheryFluids.FLOWING.get(def.fluid()).get());
                bucket(level, pos, player, original, failures, def);
            }
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Spirit items self-test exception", exception);
            failures.add(exception.toString());
        } finally {
            released(level, area, player).forEach(Entity::discard);
            level.getEntitiesOfClass(ItemEntity.class, area, item -> !existing.contains(item)).forEach(Entity::discard);
            original.forEach((at, state) -> level.setBlock(at, state, Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS));
            player.discard();
        }
        String summary = failures.isEmpty() ? "Spirit items self-test: all checks passed"
                : "Spirit items self-test FAILED: " + String.join("; ", failures);
        if (failures.isEmpty()) {
            Witchery.LOGGER.info(summary);
            source.sendSuccess(() -> Component.literal(summary), false);
            return 1;
        }
        Witchery.LOGGER.error(summary);
        source.sendFailure(Component.literal(summary));
        return 0;
    }

    private static void stone(ServerLevel level, BlockPos pos, FakePlayer player, Map<BlockPos, BlockState> original,
            AABB area, List<String> failures) {
        BlockPos target = pos.south(6);
        fixture(level, original, target, Blocks.STONE);
        fixture(level, original, target.north(), Blocks.AIR);
        fixture(level, original, target.north().above(), Blocks.AIR);
        player.snapTo(pos.getX() + 0.5, pos.getY() - 1, pos.getZ() + 0.5, 0, 0);
        ItemStack charged = bind(level, pos, player, failures);
        if (charged.isEmpty()) return;
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        charged = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, charged).getOrThrow()).getOrThrow();
        player.setItemInHand(InteractionHand.MAIN_HAND, charged);
        check(failures, !release(level, player, 39) && released(level, area, player).isEmpty()
                && player.getMainHandItem() == charged, "early release leaves the charged stone intact");
        player.setYRot(180);
        check(failures, !release(level, player, 40) && released(level, area, player).isEmpty()
                && player.getMainHandItem() == charged, "a ray that misses spends no stone");
        player.setYRot(0);
        fixture(level, original, target.north().above(), Blocks.STONE);
        check(failures, !release(level, player, 40) && released(level, area, player).isEmpty()
                && player.getMainHandItem() == charged, "an obstructed arrival spends no stone");
        fixture(level, original, target.north().above(), Blocks.AIR);
        check(failures, release(level, player, 40) && player.getMainHandItem().is(item("spectralstone").getItem()),
                "successful release gives back one empty stone");
        var ghosts = released(level, area, player);
        check(failures, ghosts.size() == 3 && ghosts.stream().allMatch(ghost -> ghost.getType() == WitcheryEntities.SPECTRE.get()
                && InfernalPowers.isEnslavedBy(ghost, player) && ghost.blockPosition().equals(target.north())),
                "one saved three-charge stone releases three spectres controlled by its user");
        ghosts.forEach(Entity::discard);
        for (EntityType<?> type : List.of(WitcheryEntities.BANSHEE.get(), WitcheryEntities.POLTERGEIST.get())) {
            ItemStack previousSave = item("spectralstone_" + EntityType.getKey(type).getPath()).copyWithCount(2);
            player.setItemInHand(InteractionHand.MAIN_HAND, previousSave);
            check(failures, release(level, player, 40) && player.getMainHandItem().getCount() == 1,
                    "an older untagged stack spends exactly one stone");
            ghosts = released(level, area, player);
            check(failures, ghosts.size() == 1 && ghosts.getFirst().getType() == type, "an older stone releases its own ghost type");
            ghosts.forEach(Entity::discard);
        }
    }

    private static ItemStack bind(ServerLevel level, BlockPos pos, FakePlayer player, List<String> failures) {
        var ritual = RiteRegistry.all().stream().filter(rite -> rite.id() == 83).findFirst().orElseThrow();
        AABB circle = new AABB(pos).inflate(5);
        var steps = ritual.createSteps(circle);
        var active = new ActiveRitual(ritual, steps, player.getUUID(), 0);
        List<SummonedUndead> candidates = new ArrayList<>();
        try {
            for (int i = 0; i < 4; i++) {
                var ghost = WitcheryEntities.SPECTRE.get().create(level, EntitySpawnReason.TRIGGERED);
                if (ghost == null) throw new IllegalStateException("Could not create a spectre fixture");
                candidates.add(ghost);
                ghost.snapTo(pos.getX() + i * 0.5, pos.getY(), pos.getZ() - 1, 0, 0);
                ghost.setNoAi(true);
                ghost.setNoGravity(true);
                ghost.setSummoner(player.getUUID());
                if (!level.addFreshEntity(ghost)) throw new IllegalStateException("Could not spawn a spectre fixture");
            }
            var existing = level.getEntitiesOfClass(ItemEntity.class, circle);
            check(failures, steps.getLast().run(level, pos, 20, active) == RitualStep.Result.COMPLETED,
                    "the binding rite succeeds with eligible spectres");
            var outputs = level.getEntitiesOfClass(ItemEntity.class, circle, entity -> !existing.contains(entity));
            check(failures, outputs.size() == 1 && outputs.getFirst().getItem().getCount() == 1
                    && candidates.stream().filter(Entity::isRemoved).count() == 3, "the binding rite yields one stone for three spectres");
            ItemStack stone = outputs.isEmpty() ? ItemStack.EMPTY : outputs.getFirst().getItem().copy();
            outputs.forEach(Entity::discard);
            return stone;
        } finally {
            candidates.forEach(Entity::discard);
        }
    }

    private static boolean release(ServerLevel level, FakePlayer player, int ticks) {
        ItemStack stack = player.getMainHandItem();
        stack.getItem().use(level, player, InteractionHand.MAIN_HAND);
        try {
            return stack.getItem().releaseUsing(stack, level, player, stack.getUseDuration(player) - ticks);
        } finally {
            player.stopUsingItem();
        }
    }

    private static List<SummonedUndead> released(ServerLevel level, AABB area, FakePlayer player) {
        return level.getEntitiesOfClass(SummonedUndead.class, area, ghost -> player.getUUID().equals(ghost.getSummoner()));
    }

    private static void mirror(ServerLevel level, BlockPos pos, FakePlayer player, Map<BlockPos, BlockState> original,
            AABB area, List<String> failures) {
        ItemStack mirror = item("mirror");
        Block mirrorBlock = com.witcheryport.registry.WitcheryBlocks.ALL.get("mirrorblock").get();
        BlockPos upper = pos.east(2).above();
        BlockPos lower = upper.below();
        for (Direction face : Direction.Plane.HORIZONTAL) {
            BlockPos wall = upper.relative(face.getOpposite());
            fixture(level, original, wall, Blocks.STONE);
            fixture(level, original, upper, Blocks.AIR);
            fixture(level, original, lower, Blocks.STONE);
            player.setItemInHand(InteractionHand.MAIN_HAND, mirror.copy());
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(wall).relative(face, 0.5), face, wall, false);
            player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            check(failures, level.isEmptyBlock(upper) && level.getBlockState(lower).is(Blocks.STONE)
                    && player.getMainHandItem().getCount() == 1, "blocked bottom leaves the mirror in hand");
            fixture(level, original, lower, Blocks.AIR);
            player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            BlockState bottom = level.getBlockState(lower);
            BlockState top = level.getBlockState(upper);
            check(failures, bottom.is(mirrorBlock) && top.is(mirrorBlock) && player.getMainHandItem().isEmpty()
                    && bottom.getShape(level, lower).max(face.getAxis()) - bottom.getShape(level, lower).min(face.getAxis()) < 0.2
                    && bottom.getShape(level, lower).bounds().getCenter().get(face.getAxis())
                            * face.getAxisDirection().getStep() < 0.5 * face.getAxisDirection().getStep(),
                    "one item places two correctly oriented thin halves on " + face);
            player.gameMode.destroyBlock(face.getAxis() == Direction.Axis.X ? lower : upper);
            var drops = level.getEntitiesOfClass(ItemEntity.class, area, drop -> drop.getItem().is(mirror.getItem()));
            check(failures, level.isEmptyBlock(lower) && level.isEmptyBlock(upper)
                    && drops.stream().mapToInt(drop -> drop.getItem().getCount()).sum() == 1,
                    "breaking either half removes the whole mirror and drops it once");
            drops.forEach(Entity::discard);
            fixture(level, original, wall, Blocks.AIR);
        }
    }

    private static void swim(ServerLevel level, BlockPos pos, FakePlayer player, Map<BlockPos, BlockState> original,
            List<String> failures, String name, FlowingFluid source, FlowingFluid flowing) {
        for (var state : List.of(source.defaultFluidState(), flowing.getFlowing(4, false))) {
            String label = name + (state.isSource() ? " source" : " flow");
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 4; z++) {
                    BlockPos at = pos.offset(x, 0, z);
                    fixture(level, original, at.below(), Blocks.STONE);
                    fixture(level, original, at, z >= 2 ? Blocks.STONE : Blocks.AIR);
                    fixture(level, original, at.above(), Blocks.AIR);
                    fixture(level, original, at.above(2), Blocks.AIR);
                    if (z < 2) level.setBlockAndUpdate(at, state.createLegacyBlock());
                }
            }
            Vec3 start = Vec3.atBottomCenterOf(pos).add(0, 0.08, 0);
            player.snapTo(start.x, start.y, start.z, 0, 0);
            player.setOnGround(false);
            player.setDeltaMovement(Vec3.ZERO);
            player.baseTick();
            player.setDeltaMovement(Vec3.ZERO);
            player.travel(new Vec3(0, 0, 1));
            check(failures, player.getZ() > start.z + 0.01, label + ": forward input moves the player in the fluid");
            player.jumpInFluid(state.getFluidType());
            double before = player.getY();
            player.travel(Vec3.ZERO);
            check(failures, player.getY() > before, label + ": swim input raises the player");
            for (int tick = 0; tick < 40 && player.getZ() < pos.getZ() + 2.3; tick++) {
                player.baseTick();
                if (player.isInWater()) player.jumpInFluid(state.getFluidType());
                player.travel(new Vec3(0, 0, 1));
            }
            check(failures, player.getZ() >= pos.getZ() + 2.3 && player.getY() >= pos.getY() + 1,
                    label + ": the player can climb out onto the bank");
        }
    }

    private static void bucket(ServerLevel level, BlockPos pos, FakePlayer player, Map<BlockPos, BlockState> original,
            List<String> failures, WitcheryFluids.Def def) {
        BlockPos source = pos.south(3);
        BlockPos wall = source.south();
        var fluid = WitcheryFluids.SOURCES.get(def.fluid()).get();
        var fullBucket = item(def.bucket());
        player.snapTo(pos.getX() + 0.5, pos.getY() - 1, pos.getZ() + 0.5, 0, 0);
        fixture(level, original, wall, Blocks.STONE);
        fixture(level, original, source, Blocks.AIR);
        level.setBlockAndUpdate(source, WitcheryFluids.FLOWING.get(def.fluid()).get().getFlowing(4, false).createLegacyBlock());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        useBucket(level, player);
        check(failures, player.getMainHandItem().is(Items.BUCKET) && !level.getFluidState(source).isSource(),
                def.bucket() + ": an empty bucket does not drain a flow");
        level.setBlockAndUpdate(source, fluid.defaultFluidState().createLegacyBlock());
        useBucket(level, player);
        check(failures, player.getMainHandItem().is(fullBucket.getItem()) && level.isEmptyBlock(source),
                def.bucket() + ": an empty bucket picks up exactly one source");
        useBucket(level, player);
        check(failures, player.getMainHandItem().is(Items.BUCKET) && level.getFluidState(source).is(fluid)
                && level.getFluidState(source).isSource(), def.bucket() + ": pouring restores the source and returns an empty bucket");
        level.setBlockAndUpdate(source, Blocks.STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, fullBucket);
        check(failures, !((net.minecraft.world.item.BucketItem) player.getMainHandItem().getItem())
                .emptyContents(player, level, source, null, player.getMainHandItem())
                && level.getBlockState(source).is(Blocks.STONE), def.bucket() + ": a solid block refuses the fluid");
    }

    private static void useBucket(ServerLevel level, FakePlayer player) {
        player.gameMode.useItem(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    private static ItemStack item(String name) {
        return new ItemStack(WitcheryItems.ALL.get(name).get());
    }

    private static void fixture(ServerLevel level, Map<BlockPos, BlockState> original, BlockPos pos, Block block) {
        original.putIfAbsent(pos, level.getBlockState(pos));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private static void check(List<String> failures, boolean passed, String message) {
        if (!passed) failures.add(message);
    }
}
