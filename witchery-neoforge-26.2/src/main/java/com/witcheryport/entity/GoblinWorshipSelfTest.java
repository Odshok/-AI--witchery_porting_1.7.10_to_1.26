package com.witcheryport.entity;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.Config;
import com.witcheryport.block.entity.WorshipStatueBlockEntity;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Exercises the statue's real pulse and worship goal with a controlled population. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class GoblinWorshipSelfTest {
    private static LiveRun live;
    private GoblinWorshipSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition());
        Vec3 center = Vec3.atCenterOf(pos);
        var statue = WitcheryBlocks.ALL.get("statueofworship").get();
        check(level.hasChunksAt(pos.offset(-10, -1, -10), pos.offset(10, 1, 10)), "loaded fixture");
        check(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.east()), "empty statue positions");
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WorshipOwner"));
        player.connection.markClientLoaded();
        var goblins = new ArrayList<Goblin>();
        var effect = WitcheryEffects.ALL.get("worship");
        FakePlayer remote = null;
        int chance = Config.HOBGOBLIN_GOD_SPAWN_CHANCE.get();
        try {
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(0);
            level.addNewPlayer(player);
            player.snapTo(center.add(64, 0, 0));
            Infusions.infuse(player, Infusions.OVERWORLD, 100);
            player.setData(Infusions.STATE.get(), new Infusions.State(Infusions.OVERWORLD, 0, 100));
            level.setBlockAndUpdate(pos, statue.defaultBlockState());
            var tile = (WorshipStatueBlockEntity) level.getBlockEntity(pos);
            for (int i = 0; i < 16; i++) {
                Goblin goblin = WitcheryEntities.GOBLIN.get().create(level, EntitySpawnReason.COMMAND);
                check(goblin != null, "goblin created");
                goblin.snapTo(center.add(i == 15 ? 9 : 7.8, 0, 0));
                goblin.setNoGravity(true);
                goblin.setPersistenceRequired();
                check(level.addFreshEntity(goblin), "goblin spawned");
                goblins.add(goblin);
            }
            pulse(level, tile);
            check(goblins.stream().noneMatch(g -> g.worshipGoal().canUse()), "unbound statue does not invite");
            var named = new ItemStack(statue);
            named.set(WitcheryComponents.BOUND_ENTITY.get(), new WitcheryComponents.BoundEntity(player.getUUID(), "WorshipOwner"));
            tile.applyComponentsFromItemStack(named);
            for (int i = 0; i < 99; i++) WorshipStatueBlockEntity.serverTick(level, pos, tile.getBlockState(), tile);
            check(goblins.stream().noneMatch(g -> g.worshipGoal().canUse()), "no premature pulse");
            WorshipStatueBlockEntity.serverTick(level, pos, tile.getBlockState(), tile);
            check(Infusions.charges(player) == 0 && !player.hasEffect(effect), "first pulse only invites");
            check(!goblins.getLast().worshipGoal().canUse(), "outside cube not invited");
            // Start the invitation through the ordinary goal; add participants one at a time.
            for (int i = 0; i < 15; i++) {
                Goblin goblin = goblins.get(i);
                var goal = goblin.worshipGoal();
                for (int attempt = 0; attempt < 100 && !goal.canUse(); attempt++) goblin.beginWorship(pos);
                check(goal.canUse(), "invitation accepted");
                goal.start();
                check(goblin.isWorshipping(), "goal displays worship");
                if (i == 3 || i == 4 || i == 8 || i == 9 || i == 13 || i == 14) {
                    player.setData(Infusions.STATE.get(), new Infusions.State(Infusions.OVERWORLD, 0, 100));
                    player.removeEffect(effect);
                    pulse(level, tile);
                    check(Infusions.charges(player) == (i >= 4 ? 30 : 0), "charge threshold " + (i + 1));
                    var active = player.getEffect(effect);
                    check(i < 9 ? active == null : active != null && active.getAmplifier() == (i == 14 ? 1 : 0)
                            && active.getDuration() == 1200, "effect threshold " + (i + 1));
                }
            }
            player.snapTo(center.add(64.01, 0, 0));
            player.setData(Infusions.STATE.get(), new Infusions.State(Infusions.OVERWORLD, 0, 100));
            pulse(level, tile);
            check(Infusions.charges(player) == 0 && player.getEffect(effect).getAmplifier() == 1, "effect beyond charge radius");
            player.snapTo(center);
            player.setData(Infusions.STATE.get(), new Infusions.State(Infusions.OVERWORLD, 95, 100));
            pulse(level, tile);
            pulse(level, tile);
            check(Infusions.charges(player) == 100, "capped/full recharge");
            player.setData(Infusions.STATE.get(), Infusions.State.EMPTY);
            player.removeEffect(effect);
            pulse(level, tile);
            check(Infusions.get(player).equals(Infusions.State.EMPTY) && player.hasEffect(effect), "owner without infusion");
            level.setBlockAndUpdate(pos.east(), statue.defaultBlockState());
            var second = (WorshipStatueBlockEntity)level.getBlockEntity(pos.east());
            second.applyComponentsFromItemStack(named);
            player.setData(Infusions.STATE.get(), new Infusions.State(Infusions.OVERWORLD, 0, 100));
            pulse(level, tile);
            pulse(level, second);
            check(Infusions.charges(player) == 60, "two statues count nearby worshippers independently");
            goblins.getFirst().worshipGoal().stop();
            pulse(level, second);
            check(player.getEffect(effect).getAmplifier() == 1, "weaker pulse preserves stronger effect");
            // An offline owner is skipped, and an online owner in another dimension still gets the effect.
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            player.setData(Infusions.STATE.get(), new Infusions.State(Infusions.OVERWORLD, 0, 100));
            player.removeEffect(effect);
            pulse(level, second);
            check(Infusions.charges(player) == 0 && !player.hasEffect(effect), "offline owner skipped");
            ServerLevel other = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
            check(other != null && other != level, "other dimension available");
            remote = new FakePlayer(other, new GameProfile(player.getUUID(), "WorshipOwner"));
            remote.connection.markClientLoaded();
            remote.snapTo(center);
            other.addNewPlayer(remote);
            remote.setData(Infusions.STATE.get(), new Infusions.State(Infusions.OVERWORLD, 0, 100));
            pulse(level, second);
            check(Infusions.charges(remote) == 0 && remote.getEffect(effect).getAmplifier() == 0, "cross-dimension Worship I without charge");
            level.removeBlock(pos, false);
            level.removeBlock(pos.east(), false);
            for (Goblin goblin : goblins) if (goblin.isWorshipping()) {
                check(!goblin.worshipGoal().canContinueToUse(), "removed statue cancels goal");
                goblin.worshipGoal().stop();
            }
            for (int i = 0; i < 1200; i++) remote.getEffect(effect).tickServer(other, remote, () -> {});
            // MobEffectInstance expires through the living entity's normal tick path; duration is observable here.
            check(remote.getEffect(effect).getDuration() == 0, "effect duration expires without a statue");
            Witchery.LOGGER.info("Goblin worship selftest passed");
            source.sendSuccess(() -> Component.literal("Goblin worship selftest passed"), false);
            return 1;
        } finally {
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(chance);
            goblins.forEach(Entity::discard);
            level.removeBlock(pos, false);
            level.removeBlock(pos.east(), false);
            if (!player.isRemoved()) level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            if (remote != null) ((ServerLevel)remote.level()).removePlayerImmediately(remote, Entity.RemovalReason.DISCARDED);
        }
    }

    public static int live(CommandSourceStack source) {
        check(live == null, "live test already running");
        live = new LiveRun(source);
        try {
            live.setup();
            source.sendSuccess(() -> Component.literal("Goblin worship live scheduled"), false);
            return 1;
        } catch (RuntimeException error) {
            live.finish(error);
            live = null;
            return 0;
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (live == null || live.level.getServer() != event.getServer()) return;
        try {
            if (!live.tick()) return;
            live.finish(null);
        } catch (RuntimeException error) {
            live.finish(error);
        }
        live = null;
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        if (live != null && live.level.getServer() == event.getServer()) {
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(live.chance);
            live = null;
        }
    }

    private static final class LiveRun {
        final CommandSourceStack source;
        final ServerLevel level;
        final BlockPos pos;
        final ArrayList<Goblin> goblins = new ArrayList<>();
        final ArrayList<BlockPos> blocks = new ArrayList<>();
        FakePlayer owner;
        int ticks;
        boolean removed;
        final int chance = Config.HOBGOBLIN_GOD_SPAWN_CHANCE.get();

        LiveRun(CommandSourceStack source) {
            this.source = source;
            level = source.getLevel();
            pos = BlockPos.containing(source.getPosition());
        }

        void setup() {
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(0);
            check(level.isPositionEntityTicking(pos) && level.hasChunksAt(pos.offset(-9, 0, -9), pos.offset(9, 0, 9)), "live loaded area");
            check(BlockPos.betweenClosedStream(pos.offset(-5, -1, -5), pos.offset(5, 2, 5)).allMatch(level::isEmptyBlock), "live empty platform");
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-5, -1, -5), pos.offset(5, -1, 5))) {
                blocks.add(block.immutable());
                level.setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
            }
            owner = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WorshipLive"));
            owner.connection.markClientLoaded();
            owner.setNoGravity(true);
            owner.snapTo(Vec3.atCenterOf(pos).add(0, 3, 0));
            level.addNewPlayer(owner);
            owner.setData(Infusions.STATE.get(), new Infusions.State(Infusions.OVERWORLD, 0, 100));
            var statue = WitcheryBlocks.ALL.get("statueofworship").get();
            blocks.add(pos);
            level.setBlockAndUpdate(pos, statue.defaultBlockState());
            ItemStack stack = new ItemStack(statue);
            stack.set(WitcheryComponents.BOUND_ENTITY.get(), new WitcheryComponents.BoundEntity(owner.getUUID(), "WorshipLive"));
            level.getBlockEntity(pos).applyComponentsFromItemStack(stack);
            for (int i = 0; i < 15; i++) {
                Goblin goblin = WitcheryEntities.GOBLIN.get().create(level, EntitySpawnReason.COMMAND);
                check(goblin != null, "live goblin created");
                goblin.snapTo(Vec3.atBottomCenterOf(pos.offset(i % 5 - 2, 0, i / 5 + 2)));
                goblin.setNoGravity(true);
                goblin.setPersistenceRequired();
                goblin.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
                check(level.addFreshEntity(goblin), "live goblin spawned");
                goblins.add(goblin);
            }
        }

        boolean tick() {
            ticks++;
            if (!removed && ticks < 100) check(Infusions.charges(owner) == 0 && goblins.stream().noneMatch(Goblin::isWorshipping), "live no premature pulse");
            if (!removed) {
                var effect = owner.getEffect(WitcheryEffects.ALL.get("worship"));
                if (effect != null && effect.getAmplifier() == 1) {
                    check(goblins.stream().allMatch(Goblin::isWorshipping) && Infusions.charges(owner) >= 30, "live active goal and recharge");
                    level.removeBlock(pos, false);
                    removed = true;
                    ticks = 0;
                } else check(ticks < 1500, "live groups never reached Worship II");
                return false;
            }
            if (ticks < 10) return false;
            check(goblins.stream().noneMatch(Goblin::isWorshipping), "live removed statue ends AI goal");
            return true;
        }

        void finish(@org.jspecify.annotations.Nullable RuntimeException error) {
            Config.HOBGOBLIN_GOD_SPAWN_CHANCE.set(chance);
            goblins.forEach(Entity::discard);
            blocks.forEach(pos -> level.removeBlock(pos, false));
            if (owner != null) level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            if (error == null) {
                Witchery.LOGGER.info("Goblin worship live selftest passed");
                source.sendSuccess(() -> Component.literal("Goblin worship live selftest passed"), false);
            } else {
                Witchery.LOGGER.error("Goblin worship live selftest failed", error);
                source.sendFailure(Component.literal(error.getMessage()));
            }
        }
    }
    private static void pulse(ServerLevel level, WorshipStatueBlockEntity tile) {
        for (int i = 0; i < 100; i++) WorshipStatueBlockEntity.serverTick(level, tile.getBlockPos(), tile.getBlockState(), tile);
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new IllegalStateException("Goblin worship selftest: " + label);
    }
}
