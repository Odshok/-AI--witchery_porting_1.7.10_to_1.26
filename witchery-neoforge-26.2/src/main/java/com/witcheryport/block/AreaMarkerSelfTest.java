package com.witcheryport.block;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.curse.Curses;
import com.witcheryport.registry.WitcheryBlocks;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.witcheryport.block.AreaMarkers.Cause.DIRECTED_BREW;
import static com.witcheryport.block.AreaMarkers.Cause.DIRECTED_CURSE;
import static com.witcheryport.block.AreaMarkers.Cause.TELEPORT_PULL;

/** Exercises area queries, the real player death entry point and chunk/player-independent persistence. */
public final class AreaMarkerSelfTest {
    private static final UUID SAVED_KILLER = new UUID(0x1207, 1);
    private static final String DIRECTED_ID = "decursedirected";
    private static final String TELEPORT_ID = "decurseteleport";

    private AreaMarkerSelfTest() {}

    /** Admin diagnostic for checking the protection of an actual player or mob before the rituals use it. */
    public static int checkTarget(CommandSourceStack source, Entity target) {
        if (!(target instanceof LivingEntity living)) {
            source.sendFailure(Component.literal("Marker protection requires a living target"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Marker protection for " + living.getPlainTextName()
                + ": directed curse=" + AreaMarkers.isProtected(living, DIRECTED_CURSE)
                + ", teleport pull=" + AreaMarkers.isProtected(living, TELEPORT_PULL)
                + ", directed brew=" + AreaMarkers.isProtected(living, DIRECTED_BREW)), false);
        return 1;
    }

    public static int run(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-25);
        Settings original = Settings.current();
        List<BlockPos> created = new ArrayList<>();
        ServerLevel other = level.getServer().getLevel(Level.NETHER);
        BlockPos otherPos = other == null ? at : at.atY(other.getMaxY()-25);
        boolean keep = false;
        boolean otherCreated = false;
        try {
            check(!Config.DECURSE_DIRECTED_ENABLED.getDefault() && !Config.DECURSE_TELEPORT_PULL_ENABLED.getDefault()
                    && Config.DECURSE_DIRECTED_PROTECT_RADIUS.getDefault() == 32
                    && Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.getDefault() == 32, "legacy configuration defaults");
            new Settings(true, true, 32, 32).apply();
            if (mode.equals("unloaded")) {
                var target = player(level, SAVED_KILLER, "MarkerUnloaded", at);
                var stranger = player(level, UUID.randomUUID(), "MarkerUnloadedOther", at);
                check(!level.hasChunkAt(at), "fixture chunk actually unloaded");
                check(!AreaMarkers.isProtected(stranger, DIRECTED_BREW) && !AreaMarkers.isProtected(target, DIRECTED_BREW),
                        "unloaded markers do not protect");
                check(!level.hasChunkAt(at), "search must not load the chunk");
            } else if (mode.equals("reload") || mode.equals("resume")) {
                check(level.hasChunkAt(at) && level.hasChunkAt(at.east()), "loaded saved fixture");
                check(level.getBlockState(at).is(block(DIRECTED_ID)) && level.getBlockState(at.east()).is(block(TELEPORT_ID))
                        && level.getBlockState(at.east(4)).is(block(DIRECTED_ID)), "saved marker blocks exist");
                new Settings(true, true, 1, 1).apply();
                persisted(level, at);
                new Settings(true, true, 0, 0).apply();
                var legacyUser = player(level, SAVED_KILLER, "MarkerLegacyUser", at.east(4));
                check(AreaMarkers.isProtected(legacyUser, DIRECTED_CURSE) && killers(level, at.east(4)).isEmpty(),
                        "loaded legacy block without saved block entity protects");
                if (mode.equals("resume")) {
                    level.removeBlock(at, false);
                    level.removeBlock(at.east(), false);
                    level.removeBlock(at.east(4), false);
                    check(!AreaMarkers.isProtected(player(level, UUID.randomUUID(), "MarkerRemoved", at), DIRECTED_BREW),
                            "removed saved markers stop protecting");
                }
            } else if (mode.equals("save")) {
                place(level, at, DIRECTED_ID, created);
                place(level, at.east(), TELEPORT_ID, created);
                var killer = player(level, SAVED_KILLER, "MarkerSavedKiller", at);
                check(AreaMarkers.isProtected(killer, DIRECTED_CURSE) && AreaMarkers.isProtected(killer, TELEPORT_PULL),
                        "initial saved marker protection");
                death(level, at.above(3), level.damageSources().playerAttack(killer), false);
                persisted(level, at);
                // Simulate a pre-12.5 world whose marker had no block entity at all.
                place(level, at.east(4), DIRECTED_ID, created);
                level.removeBlockEntity(at.east(4));
                var chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
                check(chunk != null && !chunk.getBlockEntitiesPos().contains(at.east(4)), "legacy state without block entity");
                keep = true;
            } else {
                check(level.dimension().equals(Level.OVERWORLD) && other != null
                        && other.hasChunkAt(otherPos) && other.isEmptyBlock(otherPos), "loaded empty Nether fixture required");
                BlockPos teleport = at.north(16);
                BlockPos second = at.east(48);
                place(level, at, DIRECTED_ID, created);
                place(level, teleport, TELEPORT_ID, created);
                place(level, second, DIRECTED_ID, created);
                other.setBlockAndUpdate(otherPos, block(TELEPORT_ID).defaultBlockState());
                otherCreated = true;
                geometry(level, at, teleport, other, otherPos);
                deaths(level, at, teleport, second, other, otherPos);
            }
            Witchery.LOGGER.info("Area markers {} selftest passed at {}", mode, at);
            source.sendSuccess(() -> Component.literal("Area markers " + mode + " selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Area markers {} selftest failed", mode, error);
            source.sendFailure(Component.literal("Area markers " + mode + " failed: " + error.getMessage()));
            return 0;
        } finally {
            original.apply();
            if (!keep) created.forEach(pos -> level.removeBlock(pos, false));
            if (otherCreated) other.removeBlock(otherPos, false);
        }
    }

    private static void geometry(ServerLevel level, BlockPos at, BlockPos teleport, ServerLevel other, BlockPos otherPos) {
        var target = player(level, UUID.randomUUID(), "MarkerGeometry", at);
        var otherTarget = player(other, target.getUUID(), "MarkerOtherWorld", otherPos);
        var mob = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        check(mob != null, "living mob fixture");

        new Settings(false, false, 32, 32).apply();
        check(!AreaMarkers.isProtected(target, DIRECTED_BREW), "both disabled");
        new Settings(true, false, 32, 32).apply();
        check(AreaMarkers.isProtected(target, DIRECTED_CURSE) && AreaMarkers.isProtected(target, DIRECTED_BREW)
                && !AreaMarkers.isProtected(target, TELEPORT_PULL), "directed flag independently protects");
        new Settings(false, true, 32, 32).apply();
        check(!AreaMarkers.isProtected(target, DIRECTED_CURSE) && AreaMarkers.isProtected(target, TELEPORT_PULL)
                && AreaMarkers.isProtected(target, DIRECTED_BREW), "teleport flag independently protects");

        for (int radius : new int[] {0, 32, 128}) {
            new Settings(true, true, radius, radius).apply();
            boundary(target, at, DIRECTED_CURSE, radius, -1, 0);
            boundary(target, teleport, TELEPORT_PULL, radius, 0, -1);
        }
        new Settings(true, true, 32, 0).apply();
        move(target, at, -24, 0, 24);
        check(!AreaMarkers.isProtected(target, DIRECTED_CURSE), "circle excludes square corner");
        move(mob, at, -32, -130, 0);
        check(AreaMarkers.isProtected(mob, DIRECTED_CURSE), "living mob protected at different height and neighboring chunk");
        move(mob, at, -32.01, 0, 0);
        check(!AreaMarkers.isProtected(mob, DIRECTED_CURSE), "mob outside");
        move(target, at, 0, 0, 0);
        check(AreaMarkers.isProtected(target, DIRECTED_CURSE) && !AreaMarkers.isProtected(target, TELEPORT_PULL),
                "Overworld marker types separate at the same X/Z");
        check(!AreaMarkers.isProtected(otherTarget, DIRECTED_CURSE) && AreaMarkers.isProtected(otherTarget, TELEPORT_PULL),
                "Nether marker at the same X/Z uses only its own dimension");
        Curses.set(target, Curses.CURSED, 3);
        level.getBlockState(at).useWithoutItem(level, target, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        level.getBlockState(teleport).useWithoutItem(level, target, new BlockHitResult(Vec3.atCenterOf(teleport), Direction.UP, teleport, false));
        check(Curses.level(target, Curses.CURSED) == 3, "marker clicks do not cure");
        mob.discard();
    }

    private static void boundary(LivingEntity target, BlockPos at, AreaMarkers.Cause cause, int radius, int dx, int dz) {
        move(target, at, dx * radius, -120, dz * radius);
        check(AreaMarkers.isProtected(target, cause), cause + " exact radius " + radius);
        move(target, at, dx * (radius + 0.01), 0, dz * (radius + 0.01));
        check(!AreaMarkers.isProtected(target, cause), cause + " just outside " + radius);
    }

    private static void deaths(ServerLevel level, BlockPos at, BlockPos teleport, BlockPos second, ServerLevel other, BlockPos otherPos) {
        new Settings(true, true, 32, 32).apply();
        var outsider = player(level, UUID.randomUUID(), "MarkerOutside", at.east(90));
        death(level, at, level.damageSources().playerAttack(outsider), false);
        move(outsider, at, 0, 0, 0);
        check(AreaMarkers.isProtected(outsider, DIRECTED_CURSE) && AreaMarkers.isProtected(outsider, TELEPORT_PULL),
                "killer outside, victim inside");

        var canceled = player(level, UUID.randomUUID(), "MarkerCanceled", at);
        death(level, at.east(70), level.damageSources().playerAttack(canceled), true);
        check(AreaMarkers.isProtected(canceled, DIRECTED_CURSE) && AreaMarkers.isProtected(canceled, TELEPORT_PULL),
                "canceled death does not record a killer");
        TestVictim self = new TestVictim(level, at);
        self.die(level.damageSources().playerAttack(self));
        check(AreaMarkers.isProtected(self, DIRECTED_CURSE) && AreaMarkers.isProtected(self, TELEPORT_PULL),
                "self-inflicted death does not record a killer");

        var killer = player(level, UUID.randomUUID(), "MarkerDirectKiller", at);
        new Settings(false, false, 32, 32).apply();
        death(level, at.east(70), level.damageSources().playerAttack(killer), false);
        new Settings(true, true, 32, 32).apply();
        check(!AreaMarkers.isProtected(killer, DIRECTED_CURSE) && !AreaMarkers.isProtected(killer, TELEPORT_PULL)
                && !AreaMarkers.isProtected(killer, DIRECTED_BREW), "kill while disabled excludes from both nearby markers");
        death(level, at.east(70), level.damageSources().playerAttack(killer), false);
        var archer = player(level, UUID.randomUUID(), "MarkerArcher", at);
        Arrow arrow = new Arrow(EntityTypes.ARROW, level);
        arrow.setOwner(archer);
        death(level, at.east(70), level.damageSources().arrow(arrow, archer), false);
        arrow.discard();
        check(!AreaMarkers.isProtected(archer, DIRECTED_CURSE) && !AreaMarkers.isProtected(archer, TELEPORT_PULL),
                "indirect arrow kill records the shooter");
        check(sameKillers(level, at, killer.getUUID(), archer.getUUID())
                && sameKillers(level, teleport, killer.getUUID(), archer.getUUID())
                && killers(level, second).isEmpty(), "unique exclusions on all nearby markers only");
        var renamed = player(level, killer.getUUID(), "MarkerNewName", at);
        var sameName = player(level, UUID.randomUUID(), "MarkerDirectKiller", at);
        check(!AreaMarkers.isProtected(renamed, DIRECTED_BREW) && AreaMarkers.isProtected(sameName, DIRECTED_BREW),
                "exclusion follows UUID across names");
        move(killer, at, 24, 0, 0);
        check(AreaMarkers.isProtected(killer, DIRECTED_CURSE) && AreaMarkers.isProtected(killer, DIRECTED_BREW),
                "overlap with unmarked second marker restores protection");
        move(killer, second, 0, 0, 0);
        check(AreaMarkers.isProtected(killer, DIRECTED_CURSE), "second marker remains available");
        var otherKiller = player(other, killer.getUUID(), "MarkerDirectKiller", otherPos);
        check(AreaMarkers.isProtected(otherKiller, TELEPORT_PULL), "kill did not mark other dimension");

        move(killer, at, 0, 0, 0);
        level.removeBlock(at, false);
        check(!AreaMarkers.isProtected(sameName, DIRECTED_CURSE), "removal unregisters marker immediately");
        level.setBlockAndUpdate(at, block(DIRECTED_ID).defaultBlockState());
        check(AreaMarkers.isProtected(killer, DIRECTED_CURSE) && killers(level, at).isEmpty(),
                "replacement is a new marker with no inherited killers");
        check(!AreaMarkers.isProtected(killer, TELEPORT_PULL), "replacement leaves other marker's exclusions");
    }

    private static void persisted(ServerLevel level, BlockPos at) {
        var killer = player(level, SAVED_KILLER, "MarkerRenamedAfterSave", at);
        var other = player(level, UUID.randomUUID(), "MarkerSavedKiller", at);
        check(!AreaMarkers.isProtected(killer, DIRECTED_CURSE) && !AreaMarkers.isProtected(killer, TELEPORT_PULL)
                && !AreaMarkers.isProtected(killer, DIRECTED_BREW), "saved killer remains excluded");
        check(AreaMarkers.isProtected(other, DIRECTED_CURSE) && AreaMarkers.isProtected(other, TELEPORT_PULL)
                && AreaMarkers.isProtected(other, DIRECTED_BREW), "saved markers still protect another UUID");
        check(killers(level, at).equals(List.of(SAVED_KILLER)) && killers(level, at.east()).equals(List.of(SAVED_KILLER)),
                "saved markers each have one killer");
    }

    private static List<UUID> killers(ServerLevel level, BlockPos pos) {
        var data = level.getBlockEntity(pos).saveWithoutMetadata(level.registryAccess());
        return data.read("KillerUUIDs", UUIDUtil.CODEC.listOf()).orElse(List.of());
    }

    private static boolean sameKillers(ServerLevel level, BlockPos pos, UUID first, UUID second) {
        var stored = killers(level, pos);
        return stored.size() == 2 && stored.contains(first) && stored.contains(second);
    }

    private static void death(ServerLevel level, BlockPos pos, DamageSource source, boolean cancel) {
        TestVictim victim = new TestVictim(level, pos);
        Consumer<LivingDeathEvent> cancellation = event -> {
            if (event.getEntity() == victim && cancel) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancellation);
        try {
            victim.setHealth(0);
            victim.die(source);
            check(victim.getLastDeathLocation().isPresent() != cancel, "death respects final event cancellation");
        } finally {
            NeoForge.EVENT_BUS.unregister(cancellation);
        }
    }

    private static Block block(String id) { return WitcheryBlocks.ALL.get(id).get(); }

    private static void place(ServerLevel level, BlockPos pos, String id, List<BlockPos> created) {
        check(level.hasChunkAt(pos) && level.isEmptyBlock(pos), "loaded empty marker fixture at " + pos);
        check(level.setBlockAndUpdate(pos, block(id).defaultBlockState()), "placed " + id);
        created.add(pos);
    }

    private static FakePlayer player(ServerLevel level, UUID id, String name, BlockPos at) {
        var player = new FakePlayer(level, new GameProfile(id, name));
        move(player, at, 0, 0, 0);
        return player;
    }

    private static void move(LivingEntity target, BlockPos at, double dx, double dy, double dz) {
        target.snapTo(at.getX()+dx, at.getY()+dy, at.getZ()+dz);
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new IllegalStateException(label);
    }

    private record Settings(boolean directed, boolean teleport, int directedRadius, int teleportRadius) {
        static Settings current() {
            return new Settings(Config.DECURSE_DIRECTED_ENABLED.get(), Config.DECURSE_TELEPORT_PULL_ENABLED.get(),
                    Config.DECURSE_DIRECTED_PROTECT_RADIUS.get(), Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.get());
        }

        void apply() {
            Config.DECURSE_DIRECTED_ENABLED.set(directed);
            Config.DECURSE_TELEPORT_PULL_ENABLED.set(teleport);
            Config.DECURSE_DIRECTED_PROTECT_RADIUS.set(directedRadius);
            Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.set(teleportRadius);
        }
    }

    private static final class TestVictim extends ServerPlayer {
        TestVictim(ServerLevel level, BlockPos at) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "MarkerVictim"), ClientInformation.createDefault());
            connection = new FakePlayer(level, getGameProfile()).connection;
            AreaMarkerSelfTest.move(this, at, 0, 0, 0);
        }

        @Override public void awardStat(Stat<?> stat, int amount) {}
        @Override public void resetStat(Stat<?> stat) {}
    }
}
