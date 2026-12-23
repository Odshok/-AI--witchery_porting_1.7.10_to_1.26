package com.witcheryport.entity;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.WorshipStatueBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Exercises right-click, automatic pulse and atomic pair creation on a dedicated server. */
public final class GoblinGodsSelfTest {
    private static final UUID OWNER = UUID.fromString("65e01a5b-1c7d-4608-a683-3752f86ebc62");
    private static final String UUID_TAG = "witchery_gods_uuid_";
    private GoblinGodsSelfTest() {}

    public static int run(CommandSourceStack source, String mode) {
        Fixture fixture = new Fixture(source);
        try {
            if (mode.equals("resume")) fixture.resume();
            else {
                fixture.setup();
                if (mode.equals("save")) fixture.save();
                else fixture.verify();
            }
            Witchery.LOGGER.info("Goblin gods {} selftest passed", mode);
            source.sendSuccess(() -> Component.literal("Goblin gods " + mode + " selftest passed"), false);
            return 1;
        } finally {
            fixture.cleanup();
        }
    }

    private static final class Fixture {
        final ServerLevel level;
        final BlockPos pos;
        final Vec3 center;
        final AABB area;
        final ArrayList<BlockPos> blocks = new ArrayList<>();
        final ArrayList<Goblin> goblins = new ArrayList<>();
        final ArrayList<GoblinBoss> made = new ArrayList<>();
        final int originalChance = Config.HOBGOBLIN_GOD_SPAWN_CHANCE.get();
        FakePlayer owner, stranger;
        int smoke, flame, failures, successes, spawnSounds;
        WorshipStatueBlockEntity tile;
        boolean saved;

        Fixture(CommandSourceStack source) {
            level = source.getLevel();
            pos = BlockPos.containing(source.getPosition());
            center = Vec3.atCenterOf(pos);
            area = new AABB(center, center).inflate(65);
        }

        void setup() {
            check(level.hasChunksAt(pos.offset(-17, 0, -17), pos.offset(17, 0, 17)), "loaded fixture");
            check(bosses().isEmpty(), "no unrelated gods nearby");
            check(BlockPos.betweenClosedStream(pos.offset(-16, -1, -16), pos.offset(16, 3, 16)).allMatch(level::isEmptyBlock), "empty test platform");
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-16, -1, -16), pos.offset(16, -1, 16))) {
                blocks.add(block.immutable());
                level.setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
            }
            owner = player(OWNER, "GodsOwner");
            stranger = player(UUID.randomUUID(), "GodsStranger");
            var statue = WitcheryBlocks.ALL.get("statueofworship").get();
            blocks.add(pos);
            level.setBlockAndUpdate(pos, statue.defaultBlockState());
            tile = (WorshipStatueBlockEntity) level.getBlockEntity(pos);
            ItemStack bound = new ItemStack(statue);
            bound.set(WitcheryComponents.BOUND_ENTITY.get(), new WitcheryComponents.BoundEntity(OWNER, "GodsOwner"));
            tile.applyComponentsFromItemStack(bound);
        }

        FakePlayer player(UUID id, String name) {
            FakePlayer player = new FakePlayer(level, new GameProfile(id, name));
            player.setInvulnerable(false);
            player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player,
                    CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
                @Override public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundLevelParticlesPacket particles) {
                        if (particles.getParticle().getType() == ParticleTypes.SMOKE) smoke += particles.getCount();
                        if (particles.getParticle().getType() == ParticleTypes.FLAME) flame += particles.getCount();
                    }
                }
                @Override public void send(Packet<?> packet, io.netty.channel.ChannelFutureListener listener) { send(packet); }
                @Override public boolean hasChannel(net.minecraft.resources.Identifier payloadId) { return false; }
            };
            player.connection.markClientLoaded();
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            player.snapTo(center.add(0, 0, -2));
            level.addNewPlayer(player);
            return player;
        }

        void addWorshippers(int count) {
            for (int i = 0; i < count; i++) {
                Goblin goblin = WitcheryEntities.GOBLIN.get().create(level, EntitySpawnReason.COMMAND);
                check(goblin != null, "goblin created");
                goblin.snapTo(center.add(2 + i % 4, 0, 1 + i / 4));
                goblin.setNoGravity(true);
                goblin.setPersistenceRequired();
                check(level.addFreshEntity(goblin), "goblin joined");
                goblin.setWorshipping(true);
                goblins.add(goblin);
            }
        }

        int livingGoblins() { return (int) goblins.stream().filter(Goblin::isAlive).count(); }

        List<GoblinBoss> bosses() { return level.getEntitiesOfClass(GoblinBoss.class, area); }

        void click(FakePlayer user, ItemStack stack) {
            user.setItemInHand(InteractionHand.MAIN_HAND, stack);
            user.gameMode.useItemOn(user, level, stack, InteractionHand.MAIN_HAND,
                    new BlockHitResult(center, Direction.NORTH, pos, false));
        }

        void verify() {
            Consumer<PlayLevelSoundEvent.AtPosition> sounds = event -> {
                if (event.getLevel() == level && event.getSound() != null) {
                    var sound = event.getSound().value();
                    if (sound == SoundEvents.NOTE_BLOCK_SNARE.value()) failures++;
                    if (sound == SoundEvents.ENDER_DRAGON_GROWL) successes++;
                    if (sound == SoundEvents.WITHER_SPAWN) spawnSounds++;
                }
            };
            NeoForge.EVENT_BUS.addListener(sounds);
            try {
                verifySummons();
            } finally { NeoForge.EVENT_BUS.unregister(sounds); }
        }

        void verifySummons() {
            addWorshippers(4);
            ItemStack star = new ItemStack(Items.NETHER_STAR, 3);
            click(owner, star);
            check(star.getCount() == 3 && livingGoblins() == 4 && bosses().isEmpty(), "four worshippers refused");
            check(smoke >= 16 && failures == 1 && flame == 0 && spawnSounds == 0, "failure sound and smoke packet");
            addWorshippers(1);
            click(stranger, star);
            click(owner, new ItemStack(Items.DIAMOND));
            check(star.getCount() == 3 && livingGoblins() == 5 && bosses().isEmpty(), "stranger and wrong item refused");
            // Cancel the second join. The first boss must be rolled back, and the cost must remain.
            var cancelled = new java.util.concurrent.atomic.AtomicInteger();
            Consumer<EntityJoinLevelEvent> cancelGulg = event -> {
                if (event.getLevel() == level && event.getEntity() instanceof GoblinGulg) {
                    cancelled.incrementAndGet();
                    event.setCanceled(true);
                }
            };
            NeoForge.EVENT_BUS.addListener(cancelGulg);
            try {
                for (int tries = 0; tries < 40 && cancelled.get() == 0; tries++) click(owner, star);
                check(cancelled.get() > 0 && star.getCount() == 3 && livingGoblins() == 5 && bosses().isEmpty(), "cancelled second join is atomic");
            } finally { NeoForge.EVENT_BUS.unregister(cancelGulg); }
            // Solid columns through the original eight-block upward search, with the statue left intact.
            var obstruction = new ArrayList<BlockPos>();
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-8, 0, -8), pos.offset(8, 9, 8))) {
                if (block.equals(pos) || !level.isEmptyBlock(block)) continue;
                obstruction.add(block.immutable());
                level.setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
            }
            try {
                attempt(owner, star, false);
                check(star.getCount() == 3 && livingGoblins() == 5 && bosses().isEmpty(), "no spawn space refused");
            } finally { obstruction.forEach(at -> level.removeBlock(at, false)); }
            attempt(owner, star, true);
            check(star.getCount() == 2 && livingGoblins() == 0, "survival pays one star and five sacrifices");
            check(flame >= 32 && successes == 1 && spawnSounds == 1, "success sounds and flame packets");
            checkPair(8);
            click(owner, star);
            check(star.getCount() == 2 && bosses().size() == 2, "second click cannot pay again");
            clearPair();
            addWorshippers(15);
            Goblin outside = goblins.getLast();
            outside.snapTo(center.add(9, 0, 0));
            ItemStack extraStar = new ItemStack(Items.NETHER_STAR);
            attempt(owner, extraStar, true);
            check(extraStar.isEmpty() && livingGoblins() == 10 && outside.isAlive(), "sacrifices capped at five and inside cube");
            checkPair(8);
            clearPair();
            outside.snapTo(center.add(3, 0, 5));
            addWorshippers(5);
            owner.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            // A single god inside the manual radius blocks even a creative player.
            GoblinMog blocker = WitcheryEntities.GOBLINMOG.get().create(level, EntitySpawnReason.COMMAND);
            check(blocker != null, "blocker created");
            blocker.snapTo(center.add(15, 0, 0));
            check(level.addFreshEntity(blocker), "blocker joined");
            made.add(blocker);
            click(owner, star);
            check(bosses().size() == 1 && star.getCount() == 2 && livingGoblins() == 15, "one nearby god blocks manual summon");
            blocker.snapTo(center.add(25, 0, 0));
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(10);
            check(!tile.tryAutomaticSummon(level, owner, 15, 0.0), "one god in automatic radius blocks");
            attempt(owner, star, true);
            check(bosses().size() == 3 && star.getCount() == 2 && livingGoblins() == 15, "manual radius is distinct, creative free");
            click(owner, star);
            check(bosses().size() == 3 && star.getCount() == 2 && livingGoblins() == 15, "same-tick duplicate with fifteen worshippers refused");
            blocker.discard();
            checkPair(8);
            clearPair();
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(0);
            check(!tile.tryAutomaticSummon(level, owner, 15, 0.0), "zero chance disabled");
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(10);
            check(!tile.tryAutomaticSummon(level, owner, 14, 0.0), "14 cannot summon automatically");
            check(!tile.tryAutomaticSummon(level, owner, 15, 0.001), "exact threshold rejected");
            check(!tile.tryAutomaticSummon(level, owner, 15, 0.00101), "above threshold rejected");
            check(bosses().isEmpty(), "automatic refusals spawn nothing");
            int flamesBefore = flame;
            int spawnsBefore = spawnSounds;
            boolean success = false;
            for (int attempt = 0; attempt < 40 && !success; attempt++) success = tile.tryAutomaticSummon(level, owner, 15, Math.nextDown(0.001));
            check(success, "below threshold succeeds");
            checkPair(16);
            check(livingGoblins() == 15 && star.getCount() == 2, "automatic summon free");
            check(flame > flamesBefore && spawnSounds == spawnsBefore + 1, "automatic summon flame packet and spawn sound");
            clearPair();
            // The real 100-tick update must use the configured chance and online owner.
            long winningSeed = 0;
            while (net.minecraft.util.RandomSource.create(winningSeed).nextDouble() >= 0.001) winningSeed++;
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(0);
            pulse(winningSeed);
            check(bosses().isEmpty(), "real pulse disabled");
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(10);
            Goblin last = goblins.getLast();
            last.setWorshipping(false);
            pulse(winningSeed);
            check(bosses().isEmpty(), "real pulse with fourteen worshippers");
            last.setWorshipping(true);
            level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            pulse(winningSeed);
            check(bosses().isEmpty(), "real pulse with offline owner");
            owner = player(OWNER, "GodsOwner");
            for (int i = 0; i < 99; i++) WorshipStatueBlockEntity.serverTick(level, pos, tile.getBlockState(), tile);
            check(bosses().isEmpty(), "real pulse waits for tick 100");
            level.getRandom().setSeed(winningSeed);
            WorshipStatueBlockEntity.serverTick(level, pos, tile.getBlockState(), tile);
            if (bosses().isEmpty()) {
                // A randomly selected obstructed column is a normal failure. Try other winning seeds.
                for (int attempt = 0; attempt < 40 && bosses().isEmpty(); attempt++) {
                    do { winningSeed++; } while (net.minecraft.util.RandomSource.create(winningSeed).nextDouble() >= 0.001);
                    pulse(winningSeed);
                }
            }
            checkPair(16);
            check(livingGoblins() == 15, "real random pulse does not sacrifice goblins");
            clearPair();
            // An owner online in another dimension can trigger the pulse; it never becomes a cross-world AI target.
            level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            ServerLevel other = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
            check(other != null && other != level, "other dimension available");
            FakePlayer remote = new FakePlayer(other, new GameProfile(OWNER, "GodsOwner"));
            remote.connection.markClientLoaded();
            remote.setInvulnerable(false);
            remote.snapTo(center);
            other.addNewPlayer(remote);
            try {
                for (int attempt = 0; attempt < 40 && bosses().isEmpty(); attempt++) {
                    do { winningSeed++; } while (net.minecraft.util.RandomSource.create(winningSeed).nextDouble() >= 0.001);
                    pulse(winningSeed);
                }
                check(bosses().size() == 2 && bosses().stream().allMatch(boss -> boss.getTarget() == null && boss.isSpawnProtected()),
                        "remote owner pulse summons without invalid cross-world entity target");
            } finally { other.removePlayerImmediately(remote, Entity.RemovalReason.DISCARDED); }
            owner = player(OWNER, "GodsOwner");
            for (GoblinBoss boss : bosses()) {
                boss.customServerAiStep(level);
                check(boss.getTarget() == owner, "gods reacquire returning owner");
            }
            clearPair();
        }

        void pulse(long seed) {
            for (int i = 0; i < 99; i++) WorshipStatueBlockEntity.serverTick(level, pos, tile.getBlockState(), tile);
            level.getRandom().setSeed(seed);
            WorshipStatueBlockEntity.serverTick(level, pos, tile.getBlockState(), tile);
        }

        // The original checks one random column. Retry only when an occupied column is selected.
        void attempt(FakePlayer user, ItemStack stack, boolean expected) {
            if (!expected) { click(user, stack); return; }
            int before = bosses().size();
            for (int tries = 0; tries < 40 && bosses().size() == before; tries++) click(user, stack);
            check(bosses().size() == before + 2, "right-click spawned pair");
        }

        void checkPair(int radius) {
            List<GoblinBoss> pair = bosses();
            check(pair.size() == 2 && pair.stream().anyMatch(GoblinMog.class::isInstance)
                    && pair.stream().anyMatch(GoblinGulg.class::isInstance), "exactly Mog and Gulg");
            for (GoblinBoss boss : pair) {
                check(Math.abs(boss.getX() - center.x) <= radius && Math.abs(boss.getZ() - center.z) <= radius, "spawn range");
                check(owner.isCreative() ? boss.getTarget() == null : boss.getTarget() == owner, "owner target: " + boss.getTarget());
                check(boss.isSpawnProtected(), "spawn shield active");
                check(boss.getHealth() == boss.getMaxHealth() / 4, "initial health: " + boss.getHealth() + "/" + boss.getMaxHealth());
                check(!boss.hurtServer(level, boss.damageSources().generic(), 10), "shield prevents damage");
            }
            if (owner.isCreative()) {
                owner.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
                for (GoblinBoss boss : pair) {
                    boss.customServerAiStep(level);
                    check(boss.getTarget() == owner, "creative summoner is targeted when returning to survival");
                }
                owner.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            }
            check(pair.stream().filter(GoblinMog.class::isInstance).findFirst().orElseThrow().getMainHandItem().is(Items.BOW), "Mog has bow");
        }

        void clearPair() { bosses().forEach(Entity::discard); }

        void save() {
            addWorshippers(5);
            attempt(owner, new ItemStack(Items.NETHER_STAR), true);
            checkPair(8);
            for (GoblinBoss boss : bosses()) {
                boss.addTag(UUID_TAG + boss.getUUID());
                boss.setNoAi(true);
                boss.setNoGravity(true);
                Witchery.LOGGER.info("Goblin gods saved {} UUID={}", boss.getType(), boss.getUUID());
            }
            saved = true;
        }

        void resume() {
            check(level.getBlockEntity(pos) instanceof WorshipStatueBlockEntity statue && statue.owner() != null
                    && statue.owner().id().equals(OWNER), "saved bound statue");
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-16, -1, -16), pos.offset(16, -1, 16))) blocks.add(block.immutable());
            blocks.add(pos);
            owner = player(OWNER, "GodsOwner");
            check(bosses().size() == 2, "saved pair exists");
            for (GoblinBoss boss : bosses()) {
                made.add(boss);
                check(boss.entityTags().contains(UUID_TAG + boss.getUUID()), "saved UUID unchanged");
                check(boss.isSpawnProtected() && boss.getHealth() == 100, "spawn protection saved");
                boss.setNoAi(false);
                boss.customServerAiStep(level);
                check(boss.getTarget() == owner, "saved target restored");
                Witchery.LOGGER.info("Goblin gods resumed {} UUID={}", boss.getType(), boss.getUUID());
            }
        }

        void cleanup() {
            if (!saved) {
                made.forEach(Entity::discard);
                if (!blocks.isEmpty()) clearPair();
                blocks.forEach(at -> level.removeBlock(at, false));
            }
            goblins.forEach(Entity::discard);
            if (owner != null && !owner.isRemoved()) level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            if (stranger != null) level.removePlayerImmediately(stranger, Entity.RemovalReason.DISCARDED);
            if (Config.HOBGOBLIN_GOD_SPAWN_CHANCE.get() != originalChance) Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(originalChance);
            level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(9)).forEach(Entity::discard);
        }
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new IllegalStateException("Goblin gods selftest: " + label);
    }
}
