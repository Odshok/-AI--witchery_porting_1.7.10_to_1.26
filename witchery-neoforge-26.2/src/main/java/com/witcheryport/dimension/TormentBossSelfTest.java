package com.witcheryport.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.entity.LordOfTorment;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class TormentBossSelfTest {
    private static final BlockPos SITE = new BlockPos(104, 285, 8);
    private static final AABB ARENA = new AABB(SITE).inflate(20);
    private static final AABB MAZE = new AABB(-24, 10, 5, 40, 92, 70);

    private TormentBossSelfTest() {}

    public static int cold(CommandSourceStack source) {
        var home = source.getServer().overworld();
        var maze = source.getServer().getLevel(WitcheryDimensions.TORMENT);
        if (maze == null || maze.areEntitiesLoaded(new ChunkPos(0, 2).pack())
                || !home.isPositionEntityTicking(SITE) || !home.getEntities((Entity) null, ARENA).isEmpty()) {
            source.sendFailure(Component.literal("Torment cold self-test needs an unloaded maze and empty ticking Overworld fixture"));
            return 0;
        }
        var players = new ArrayList<FakePlayer>();
        var bosses = new ArrayList<LordOfTorment>();
        var player = join(players, home, SITE.east(2));
        var phase = boss(bosses, home, 251);
        hit(phase, player, 5);
        TormentSelfTest.pulse(player);
        check(player.level() == home, "combat waits for maze entities to load");
        long start = home.getGameTime();
        NeoForge.EVENT_BUS.addListener(new Consumer<ServerTickEvent.Post>() {
            @Override
            public void accept(ServerTickEvent.Post event) {
                if (event.getServer() != source.getServer()) return;
                long elapsed = home.getGameTime() - start;
                if (elapsed % 20 != 0) return;
                TormentSelfTest.pulse(player);
                if (player.level() == home && elapsed < 400) return;
                try {
                    check(player.level() == maze, "timed out loading a cold Torment arena");
                    int floorY = player.getBlockY() - 2;
                    var spawned = maze.getEntitiesOfClass(LordOfTorment.class, MAZE);
                    check(spawned.size() == 1 && spawned.getFirst().position().equals(new Vec3(9, floorY + 1, 36)),
                            "first cold arrival gets its boss");
                    bosses.add(spawned.getFirst());
                    Witchery.LOGGER.info("Torment cold self-test passed after {} ticks", elapsed);
                    source.sendSuccess(() -> Component.literal("Torment cold self-test passed"), false);
                } catch (RuntimeException exception) {
                    Witchery.LOGGER.error("Torment cold self-test failed", exception);
                    source.sendFailure(Component.literal(exception.toString()));
                } finally {
                    TormentSelfTest.disconnect(player);
                    bosses.forEach(Entity::discard);
                    NeoForge.EVENT_BUS.unregister(this);
                }
            }
        });
        source.sendSuccess(() -> Component.literal("Torment cold self-test scheduled"), false);
        return 1;
    }

    public static int run(CommandSourceStack source) {
        var home = source.getServer().overworld();
        var other = source.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        var maze = source.getServer().getLevel(WitcheryDimensions.TORMENT);
        if (maze == null) return unavailable(source, home);
        if (other == null || !maze.hasChunksAt(new BlockPos(-24, 10, 5), new BlockPos(39, 90, 69))
                || !home.isPositionEntityTicking(SITE.east(24)) || !other.isPositionEntityTicking(SITE)
                || !home.getEntities((Entity) null, ARENA).isEmpty()
                || !maze.getEntitiesOfClass(LordOfTorment.class, MAZE).isEmpty()) {
            source.sendFailure(Component.literal("Torment boss self-test needs ticking Overworld and Spirit World fixtures and an empty loaded maze"));
            return 0;
        }
        var players = new ArrayList<FakePlayer>();
        var bosses = new ArrayList<LordOfTorment>();
        var drops = new ArrayList<ItemEntity>();
        var anchors = List.of(SITE.north(6), SITE.south(6));
        if (anchors.stream().anyMatch(pos -> !home.isEmptyBlock(pos.below())
                || !home.isEmptyBlock(pos) || !home.isEmptyBlock(pos.above()))) {
            source.sendFailure(Component.literal("Torment boss self-test needs clear return anchors"));
            return 0;
        }
        try {
            anchors.forEach(pos -> home.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState()));
            var attacker = join(players, home, SITE.east(2));
            attacker.setRespawnPosition(respawn(home, anchors.get(0)), false);
            // The witness's position is outside the box, but their hitbox intersects it.
            var witness = join(players, home, SITE.offset(-16, 31, 0));
            witness.snapTo(SITE.getX() - 15.7, SITE.getY() + 31, SITE.getZ() + 0.5);
            witness.setRespawnPosition(respawn(home, anchors.get(1)), false);
            var bystander = join(players, home, SITE.east(24));
            bystander.setRespawnPosition(respawn(home, anchors.get(0)), false);
            var elsewhere = join(players, other, SITE);
            verifyTransfers(home, maze, bystander);

            var first = boss(bosses, home, 256);
            hit(first, attacker, 50);
            check(first.isAlive() && first.getHealth() == 251, "ordinary damage cap and 251 health");
            TormentSelfTest.pulse(attacker);
            check(attacker.level() == home, "no transfer at 251 health");
            // Save and reconstruct the entity, then move the recorded attacker out of range.
            var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, home.registryAccess());
            first.saveWithoutId(output);
            first.discard();
            var restored = createBoss(bosses, home);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, home.registryAccess(), output.buildResult()));
            check(home.addFreshEntity(restored), "reload first phase");
            attacker.snapTo(Vec3.atBottomCenterOf(SITE.east(24)));
            restored.invulnerableTime = 0;
            restored.hurtServer(home, home.damageSources().generic(), 1);
            check(restored.isRemoved(), "first phase vanished at 250 health");
            check(home.getEntitiesOfClass(ItemEntity.class, ARENA).isEmpty()
                    && home.getEntitiesOfClass(ExperienceOrb.class, ARENA).isEmpty(), "first phase gave no loot or XP");
            TormentSelfTest.pulse(bystander);
            TormentSelfTest.pulse(elsewhere);
            check(bystander.level() == home && elsewhere.level() == other, "excluded distant and other-world players");

            // Reconnect before the pulse, including the queued boss flag.
            var playerData = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, home.registryAccess());
            attacker.saveWithoutId(playerData);
            TormentSelfTest.disconnect(attacker);
            players.remove(attacker);
            attacker = TormentSelfTest.player(home, attacker.getGameProfile());
            attacker.load(TagValueInput.create(ProblemReporter.DISCARDING, home.registryAccess(), playerData.buildResult()));
            register(players, home, attacker);
            check(!Torment.requestEntry(attacker, Optional.empty()), "competing request was refused");
            TormentSelfTest.pulse(attacker);
            check(attacker.level() == maze && attacker.getX() == 8 && attacker.getZ() == 8, "attack history and pending combat survived reconnect");
            int y = attacker.getBlockY() - 2;
            check(y >= 10 && y <= 85 && (y - 10) % 15 == 0, "valid floor");
            var active = maze.getEntitiesOfClass(LordOfTorment.class, MAZE);
            check(active.size() == 1, "one second phase");
            var second = active.getFirst();
            check(second.position().equals(new Vec3(9, y + 1, 36)) && second.getHealth() == 250
                    && second.getMaxHealth() == 500 && second.isPersistenceRequired(), "second phase spawn");
            hit(second, attacker, 5);
            TormentSelfTest.pulse(witness);
            check(witness.level() == maze && witness.getBlockY() == y + 2, "witness joined the same floor");
            check(second.isAlive() && second.getHealth() == 245
                    && maze.getEntitiesOfClass(LordOfTorment.class, MAZE).size() == 1, "second arrival preserves wounded boss");
            second.setHealth(5);
            second.invulnerableTime = 0;
            var existingDrops = maze.getEntitiesOfClass(ItemEntity.class, second.getBoundingBox().inflate(4));
            hit(second, attacker, 5);
            drops.addAll(maze.getEntitiesOfClass(ItemEntity.class, second.getBoundingBox().inflate(4),
                    item -> !existingDrops.contains(item)));
            check(!second.isAlive() && drops.stream().filter(
                    item -> item.getItem().is(WitcheryItems.ALL.get("ingredient_brewsoultorment").get())).count() == 1,
                    "second phase loot");

            var crossing = boss(bosses, home, 251);
            hit(crossing, bystander, 5);
            check(crossing.isRemoved() && crossing.getHealth() == 246, "crossing below half health triggers phase");
            // Leave no pending fixture transfer in the test world.
            for (var player : List.of(attacker, witness)) {
                var exit = new BlockPos(8, y + 1, 68);
                for (int attempt = 0; attempt < 12 && player.level() == maze; attempt++) {
                    player.snapTo(Vec3.atBottomCenterOf(exit));
                    TormentSelfTest.touch(player, exit);
                    TormentSelfTest.pulse(player);
                }
            }
            check(attacker.level() == home && attacker.blockPosition().equals(anchors.get(0))
                    && witness.level() == home && witness.blockPosition().equals(anchors.get(1)), "independent saved returns");
            String message = "Torment boss self-test passed";
            Witchery.LOGGER.info(message);
            source.sendSuccess(() -> Component.literal(message), false);
            return 1;
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Torment boss self-test failed", exception);
            source.sendFailure(Component.literal(exception.toString()));
            return 0;
        } finally {
            players.forEach(TormentSelfTest::disconnect);
            bosses.forEach(Entity::discard);
            maze.getEntitiesOfClass(LordOfTorment.class, MAZE).forEach(Entity::discard);
            drops.forEach(Entity::discard);
            anchors.forEach(pos -> home.removeBlock(pos.below(), false));
        }
    }

    private static int unavailable(CommandSourceStack source, ServerLevel home) {
        var player = TormentSelfTest.player(home, new GameProfile(UUID.randomUUID(), "TormentFixture"));
        try {
            check(!Torment.requestFight(player, 0) && !Torment.requestEntry(player, Optional.empty()),
                    "requests are refused without Torment");
            loadLegacyRequest(player, 3);
            TormentSelfTest.pulse(player);
            var data = save(player).getCompoundOrEmpty(AttachmentHolder.ATTACHMENTS_NBT_KEY);
            check(player.level() == home && !data.contains("witchery:torment_pending") && !data.contains("witchery:torment_home"),
                    "saved request fails safely without Torment");
            String message = "Torment boss self-test passed: unavailable dimension";
            Witchery.LOGGER.info(message);
            source.sendSuccess(() -> Component.literal(message), false);
            return 1;
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Torment unavailable self-test failed", exception);
            source.sendFailure(Component.literal(exception.toString()));
            return 0;
        } finally {
            player.discard();
        }
    }

    private static void verifyTransfers(ServerLevel home, ServerLevel maze, FakePlayer player) {
        Consumer<EntityTravelToDimensionEvent> deny = event -> {
            if (event.getEntity() == player && event.getDimension() == WitcheryDimensions.TORMENT) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(deny);
        try {
            check(Torment.requestFight(player, 0), "queue combat transfer before veto");
            TormentSelfTest.pulse(player);
            check(player.level() == home && maze.getEntitiesOfClass(LordOfTorment.class, MAZE).isEmpty()
                    && !save(player).getCompoundOrEmpty(AttachmentHolder.ATTACHMENTS_NBT_KEY).contains("witchery:torment_home"),
                    "refused teleport leaves no boss or home record");
        } finally {
            NeoForge.EVENT_BUS.unregister(deny);
        }
        var before = save(player);
        loadLegacyRequest(player, 4);
        TormentSelfTest.pulse(player);
        check(player.level() == maze && player.getBlockY() == 72 && maze.getEntitiesOfClass(LordOfTorment.class, MAZE).isEmpty(),
                "legacy floor-only request enters without a boss");
        loadLegacyRequest(player, -1);
        TormentSelfTest.pulse(player);
        check(player.level() == home, "legacy exit request returns");
        player.load(TagValueInput.create(ProblemReporter.DISCARDING, home.registryAccess(), before));
    }

    private static void loadLegacyRequest(FakePlayer player, int floor) {
        var data = save(player);
        var attachments = data.getCompoundOrEmpty(AttachmentHolder.ATTACHMENTS_NBT_KEY);
        var request = new CompoundTag();
        request.putInt("floor", floor);
        attachments.put("witchery:torment_pending", request);
        data.put(AttachmentHolder.ATTACHMENTS_NBT_KEY, attachments);
        player.load(TagValueInput.create(ProblemReporter.DISCARDING, player.level().registryAccess(), data));
    }

    private static CompoundTag save(FakePlayer player) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.level().registryAccess());
        player.saveWithoutId(output);
        return output.buildResult();
    }

    private static FakePlayer join(List<FakePlayer> players, ServerLevel level, BlockPos pos) {
        var player = TormentSelfTest.player(level, new GameProfile(UUID.randomUUID(), "TormentFixture"));
        player.snapTo(Vec3.atBottomCenterOf(pos));
        register(players, level, player);
        return player;
    }

    private static void register(List<FakePlayer> players, ServerLevel level, FakePlayer player) {
        player.connection.markClientLoaded();
        level.addNewPlayer(player);
        players.add(player);
    }

    private static FakePlayer.RespawnConfig respawn(ServerLevel level, BlockPos pos) {
        return new FakePlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), pos, 0, 0), true);
    }

    private static LordOfTorment createBoss(List<LordOfTorment> bosses, ServerLevel level) {
        var boss = WitcheryEntities.LORDOFTORMENT.get().create(level, EntitySpawnReason.COMMAND);
        if (boss == null) throw new IllegalStateException("Could not create Lord of Torment");
        bosses.add(boss);
        return boss;
    }

    private static LordOfTorment boss(List<LordOfTorment> bosses, ServerLevel level, float health) {
        var boss = createBoss(bosses, level);
        boss.setNoAi(true);
        boss.snapTo(Vec3.atBottomCenterOf(SITE));
        boss.setHealth(health);
        check(level.addFreshEntity(boss), "spawn first phase");
        return boss;
    }

    private static void hit(LordOfTorment boss, FakePlayer player, float health) {
        var level = (ServerLevel) boss.level();
        check(boss.hurtServer(level, level.damageSources().playerAttack(player), health), "accepted hit");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException("Torment boss: " + message);
    }
}
