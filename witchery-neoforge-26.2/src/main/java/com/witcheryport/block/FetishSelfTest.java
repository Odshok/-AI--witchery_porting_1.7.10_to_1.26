package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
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
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class FetishSelfTest {
    private FetishSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        AABB area = new AABB(pos).inflate(9);
        if (!level.hasChunksAt(pos.offset(-9, 0, -9), pos.offset(9, 0, 9))
                || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.below())
                || !level.getEntitiesOfClass(Entity.class, area).isEmpty()) {
            source.sendFailure(Component.literal("Fetish self-test needs loaded, empty test space"));
            return 0;
        }

        List<String> failures = new ArrayList<>();
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryFetish"));
        player.connection.markClientLoaded();
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        try {
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            roundTrip(level, pos, player, bind(level, pos, 84, "scarecrow", 1, new int[] {3, 5, 5, 5}, failures), 1, failures);
            roundTrip(level, pos, player, bind(level, pos, 85, "trent", 2, new int[] {3, 3, 2, 0}, failures), 2, failures);
            roundTrip(level, pos, player, bind(level, pos, 86, "witchsladder", 3, new int[] {3, 0, 2, 0}, failures), 3, failures);
            bind(level, pos, 84, "scarecrow", 4, new int[] {3, 0, 0, 2}, failures);
            bind(level, pos, 84, "scarecrow", 5, new int[] {3, 1, 1, 0}, failures);
            bind(level, pos, 86, "witchsladder", 0, new int[] {2, 0, 2, 0}, failures);
            bind(level, pos, 85, "trent", 6, new int[] {0, 5, 5, 5}, failures);
            roundTrip(level, pos, player, item("scarecrow"), 0, failures);
            deathPlayer(level, pos, failures);
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Fetish self-test exception", exception);
            failures.add(exception.toString());
        } finally {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            player.discard();
        }
        if (!failures.isEmpty()) {
            String message = "Fetish self-test FAILED: " + String.join("; ", failures);
            Witchery.LOGGER.error(message);
            source.sendFailure(Component.literal(message));
            return 0;
        }
        Witchery.LOGGER.info("Fetish self-test: all checks passed");
        source.sendSuccess(() -> Component.literal("Fetish self-test: all checks passed"), false);
        return 1;
    }

    private static ItemStack bind(ServerLevel level, BlockPos pos, int riteId, String name, int effect, int[] counts,
            List<String> failures) {
        return bind(level, pos, riteId, name, effect, counts, null, failures);
    }

    private static ItemStack bind(ServerLevel level, BlockPos pos, int riteId, String name, int effect, int[] counts,
            FakePlayer deathPlayer, List<String> failures) {
        var ritual = RiteRegistry.all().stream().filter(rite -> rite.id() == riteId).findFirst().orElseThrow();
        AABB area = new AABB(pos).inflate(8);
        var steps = ritual.createSteps(area);
        var active = new ActiveRitual(ritual, steps, null, 0);
        active.sacrificedItems().add(new RitualStep.SacrificedItem(item(name), pos));
        var types = List.of(WitcheryEntities.SPIRIT.get(), WitcheryEntities.SPECTRE.get(),
                WitcheryEntities.BANSHEE.get(), WitcheryEntities.POLTERGEIST.get());
        int[][] spent = {{0, 0, 0, 0}, {3, 1, 1, 1}, {3, 3, 0, 0}, {3, 0, 2, 0},
                {3, 0, 0, 2}, {3, 1, 1, 0}, {0, 5, 5, 5}};
        List<Mob> fixtures = new ArrayList<>();
        var existingDrops = level.getEntitiesOfClass(ItemEntity.class, area);
        var existingDeaths = level.getEntitiesOfClass(com.witcheryport.entity.Death.class, area);
        try {
            for (int type = 0; type < types.size(); type++) {
                for (int i = 0; i < counts[type]; i++) {
                    fixtures.add(spawn(level, pos, types.get(type), -2));
                }
            }
            Mob outside = spawn(level, pos, WitcheryEntities.SPIRIT.get(), 5);
            fixtures.add(outside);
            RitualStep bind = steps.getLast();
            check(failures, bind.run(level, pos, 19, active) == RitualStep.Result.STARTING
                    && fixtures.stream().noneMatch(Entity::isRemoved), "rite waits for its tick");
            var result = bind.run(level, pos, 20, active);
            check(failures, result == (effect == 0 ? RitualStep.Result.ABORTED_REFUND : RitualStep.Result.COMPLETED),
                    "rite " + riteId + " returns the expected result for effect " + effect);
            for (int type = 0; type < types.size(); type++) {
                EntityType<?> expected = types.get(type);
                long actual = fixtures.stream().filter(mob -> mob.getType() == expected && mob.isRemoved()).count();
                check(failures, actual == spent[effect][type], "effect " + effect + " consumes exactly the required " + expected);
            }
            check(failures, !outside.isRemoved(), "spirits outside the rite are untouched");
            var drops = level.getEntitiesOfClass(ItemEntity.class, area, drop -> !existingDrops.contains(drop));
            var deaths = level.getEntitiesOfClass(com.witcheryport.entity.Death.class, area, death -> !existingDeaths.contains(death));
            check(failures, deaths.size() == (effect == 6 && deathPlayer == null ? 1 : 0), "Death spawns only for the Death rite without a wearer");
            if (deathPlayer != null) {
                check(failures, deathPlayer.distanceToSqr(Vec3.atCenterOf(pos)) < 1, "the dressed player is called to the circle");
            }
            if (effect == 0 || effect == 6) {
                check(failures, drops.isEmpty(), "abort and Death produce no infused item");
                return ItemStack.EMPTY;
            }
            check(failures, drops.size() == 1 && drops.getFirst().getItem().getCount() == 1
                    && drops.getFirst().getItem().is(item(name).getItem())
                    && effect(drops.getFirst().getItem()) == effect, "rite " + riteId + " gives one " + name + " with effect " + effect);
            return drops.isEmpty() ? ItemStack.EMPTY : drops.getFirst().getItem().copy();
        } finally {
            fixtures.forEach(Entity::discard);
            level.getEntitiesOfClass(ItemEntity.class, area, drop -> !existingDrops.contains(drop)).forEach(Entity::discard);
            level.getEntitiesOfClass(com.witcheryport.entity.Death.class, area, death -> !existingDeaths.contains(death)).forEach(Entity::discard);
        }
    }

    private static Mob spawn(ServerLevel level, BlockPos pos, EntityType<? extends Mob> type, int offset) {
        Mob mob = type.create(level, EntitySpawnReason.TRIGGERED);
        if (mob == null) throw new IllegalStateException("Could not create " + type);
        mob.snapTo(Vec3.atBottomCenterOf(pos.east(offset)));
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        if (!level.addFreshEntity(mob)) throw new IllegalStateException("Could not spawn " + type);
        return mob;
    }

    private static void deathPlayer(ServerLevel level, BlockPos pos, List<String> failures) {
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryDeath")) {
            @Override
            public ServerPlayer teleport(TeleportTransition transition) {
                ServerPlayer result = super.teleport(transition);
                // The fake connection drops teleport packets and skips the accompanying position update.
                if (result != null && transition.newLevel() == level()) {
                    snapTo(transition.position());
                }
                return result;
            }
        };
        player.connection.markClientLoaded();
        player.snapTo(Vec3.atBottomCenterOf(pos.south(6)));
        player.setItemSlot(EquipmentSlot.HEAD, item("deathscowl"));
        player.setItemSlot(EquipmentSlot.CHEST, item("deathsrobe"));
        player.setItemSlot(EquipmentSlot.FEET, item("deathsfeet"));
        player.setItemSlot(EquipmentSlot.MAINHAND, item("deathshand"));
        level.addNewPlayer(player);
        try {
            bind(level, pos, 86, "witchsladder", 6, new int[] {0, 5, 5, 5}, player, failures);
        } finally {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
    }

    private static void roundTrip(ServerLevel level, BlockPos pos, FakePlayer player, ItemStack stack, int expected,
            List<String> failures) {
        if (stack.isEmpty()) return;
        player.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 180, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        var state = level.getBlockState(pos);
        var entity = level.getBlockEntity(pos);
        check(failures, entity != null && player.getMainHandItem().isEmpty(), "placement consumes one item and creates block data");
        if (entity == null) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            return;
        }
        check(failures, state.getValue(HorizontalDirectionalBlock.FACING) == Direction.SOUTH, "the fetish faces its placer");
        check(failures, state.getCollisionShape(level, pos).isEmpty() == stack.is(item("witchsladder").getItem()),
                "the ladder can be walked through while the effigies block movement");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DYE.pick(DyeColor.BLUE)));
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
        state = level.getBlockState(pos);
        check(failures, state.getValue(FetishBlock.COLOR) == DyeColor.BLUE && player.getMainHandItem().isEmpty(),
                "dye colors the placed fetish and spends one dye");
        var saved = entity.saveWithFullMetadata(level.registryAccess());
        var loaded = BlockEntity.loadStatic(pos, state, saved, level.registryAccess());
        if (loaded == null) throw new IllegalStateException("Could not reload placed fetish");
        level.removeBlockEntity(pos);
        level.setBlockEntity(loaded);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_AXE));
        player.gameMode.destroyBlock(pos);
        AABB area = new AABB(pos).inflate(1.0);
        var drops = level.getEntitiesOfClass(ItemEntity.class, area);
        ItemStack recovered = drops.size() == 1 ? drops.getFirst().getItem().copy() : ItemStack.EMPTY;
        var dyed = recovered.get(DataComponents.DYED_COLOR);
        check(failures, level.isEmptyBlock(pos) && recovered.getCount() == 1 && recovered.is(stack.getItem())
                && effect(recovered) == expected && recovered.has(WitcheryComponents.SPIRIT_EFFECT.get()) == (expected != 0)
                && recovered.getHoverName().equals(stack.getHoverName())
                && dyed != null && dyed.rgb() == (DyeColor.BLUE.getTextureDiffuseColor() & 0xFFFFFF),
                "after reload, survival breaking drops the same dyed fetish with effect " + expected);
        drops.forEach(Entity::discard);
        player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND, recovered.isEmpty() ? stack.copy() : recovered);
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        check(failures, level.getBlockState(pos).getValue(FetishBlock.COLOR) == DyeColor.BLUE, "replacing the drop restores its color");
        player.gameMode.destroyBlock(pos);
        check(failures, level.isEmptyBlock(pos) && level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(),
                "creative breaking drops nothing");
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
    }

    private static ItemStack item(String name) {
        return new ItemStack(WitcheryItems.ALL.get(name).get());
    }

    private static int effect(ItemStack stack) {
        return stack.getOrDefault(WitcheryComponents.SPIRIT_EFFECT.get(), 0);
    }

    private static void check(List<String> failures, boolean passed, String message) {
        if (!passed) failures.add(message);
    }
}
