package com.witcheryport.dimension;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.DreamCatcherBlock;
import com.witcheryport.entity.Demon;
import com.witcheryport.entity.Nightmare;
import com.witcheryport.entity.SleepingBody;
import com.witcheryport.item.DreamWeaveItem;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.hurtingprojectile.Fireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;

public final class NightmareSelfTest {
    private static final BlockPos BASE = new BlockPos(104, 265, 8);
    private static final AABB AREA = new AABB(BASE).inflate(20);

    private NightmareSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel home = source.getServer().overworld();
        ServerLevel spirit = source.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        if (spirit == null || !ready(home) || !ready(spirit) || !spirit.players().isEmpty()) {
            source.sendFailure(Component.literal("Nightmare test needs empty loaded space around 104 265 8 in both worlds and no spirit-world players"));
            return 0;
        }
        FakePlayer first = player(home, "FirstDream", BASE);
        FakePlayer second = player(home, "SecondDream", BASE.east());
        try {
            for (BlockPos floor : BlockPos.betweenClosed(BASE.offset(-9, -1, -9), BASE.offset(9, -1, 9))) {
                put(spirit, floor, Blocks.GRASS_BLOCK.defaultBlockState());
                put(home, floor, Blocks.GRASS_BLOCK.defaultBlockState());
            }
            spirits(home, spirit);
            surroundings(home);
            DreamSelfTest.consume(first, "brewsleep");
            check(first.level() == spirit && Dreaming.kind(first) == 0, "protected sleep");
            DreamSelfTest.consume(second, "sleepingapple");
            check(Dreaming.kind(second) == 1, "apple bypasses protection");
            Nightmares.updateSky(spirit);
            check(spirit.environmentAttributes().getValue(EnvironmentAttributes.SUN_ANGLE, BASE) == 180f
                    && spirit.environmentAttributes().getValue(EnvironmentAttributes.FOG_COLOR, BASE) == 0xff000f00, "night sky");
            check(Block.getDrops(block("somniancotton"), spirit, BASE, null).getFirst()
                    .is(WitcheryItems.ALL.get("ingredient_disturbedcotton").get()), "nightmare cotton");
            long now = System.currentTimeMillis();
            Nightmares.pulse(first, now);
            Nightmares.pulse(second, now);
            Nightmares.pulse(second, now);
            check(stalkers(spirit, first).isEmpty() && stalkers(spirit, second).size() == 1, "personal nightmares");
            Nightmare stalker = stalkers(spirit, second).getFirst();
            stalker.setTarget(first);
            check(stalker.getTarget() != first && !stalker.canAttack(first), "wrong victim");
            stalker.setTarget(second);
            stalker.tickCount = 20;
            stalker.aiStep();
            check(stalker.isAlive() && stalker.getTarget() == second, "dream without waking curse");
            second.hasChangedDimension();
            second.connection.markClientLoaded();
            float hp = second.getHealth();
            stalker.doHurtTarget(spirit, second);
            float damage = switch (spirit.getDifficulty()) {
                case EASY -> 3;
                case HARD -> 6;
                default -> 4;
            };
            check(second.getHealth() == hp - damage, "dream damage " + (hp - second.getHealth()));
            stalker.setHealth(1);
            stalker.hurtServer(spirit, spirit.damageSources().playerAttack(second), 4);
            check(!stalker.isAlive() && spirit.getEntitiesOfClass(ItemEntity.class, AREA,
                    e -> e.getItem().is(WitcheryItems.ALL.get("ingredient_mellifluoushunger").get())).size() == 1, "kill drop");
            long killed = System.currentTimeMillis();
            Nightmares.pulse(second, killed + 29000);
            check(stalkers(spirit, second).isEmpty(), "premature respawn");
            Nightmares.pulse(second, killed + 30001);
            check(stalkers(spirit, second).size() == 1, "respawn after 30 seconds");
            wake(first);
            DreamSelfTest.consume(first, "sleepingapple");
            Nightmares.pulse(first, killed);
            check(stalkers(spirit, first).size() == 1 && stalkers(spirit, second).size() == 1, "two simultaneous victims");
            wake(first);
            wake(second);
            Nightmares.updateSky(spirit);
            for (Nightmare n : spirit.getEntitiesOfClass(Nightmare.class, AREA, Entity::isAlive)) {
                n.setNoAi(true);
                n.tickCount = 20;
                n.aiStep();
                check(n.isRemoved(), "nightmare after waking");
            }
            check(spirit.environmentAttributes().getValue(EnvironmentAttributes.SUN_ANGLE, BASE) == 0f, "day after waking");
            check(Block.getDrops(block("somniancotton"), spirit, BASE, null).getFirst()
                    .is(WitcheryItems.ALL.get("somniancotton").get()), "ordinary cotton");
            for (int i = 0; i < 2; i++) put(home, BASE.offset(i, 0, 3), block("demonheart"));
            for (int i = 0; i < 3; i++) put(home, BASE.offset(i, 0, 4), Blocks.FIRE.defaultBlockState());
            put(home, BASE.north(2), Blocks.AIR.defaultBlockState());
            DreamSelfTest.consume(first, "brewsleep");
            Nightmares.updateSky(spirit);
            check(Dreaming.kind(first) == 2 && spirit.environmentAttributes().getValue(EnvironmentAttributes.FOG_COLOR, BASE)
                    == 0xff0f0000, "demonic nightmare");
            Nightmares.hazard(first, 0.2);
            Nightmares.hazard(first, 0.5);
            Nightmares.hazard(first, 0.75);
            check(spirit.getEntitiesOfClass(SmallFireball.class, AREA).size() == 1
                    && spirit.getEntitiesOfClass(LargeFireball.class, AREA).size() == 1, "demonic fireballs");
            for (int i = 0; i < 6; i++) Nightmares.hazard(first, 0.7);
            check(spirit.getEntitiesOfClass(Demon.class, AREA).size() == 2, "demon limit");
            wake(first);
            for (Demon demon : spirit.getEntitiesOfClass(Demon.class, AREA)) {
                demon.setNoAi(true);
                demon.aiStep();
                check(demon.isRemoved(), "demon after waking");
            }
            source.sendSuccess(() -> Component.literal("Nightmare self-test passed"), true);
            return 1;
        } catch (RuntimeException ex) {
            Witchery.LOGGER.error("Nightmare self-test", ex);
            source.sendFailure(Component.literal("Nightmare self-test failed: " + ex));
            return 0;
        } finally {
            for (FakePlayer player : List.of(first, second)) {
                player.level().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            }
            Nightmares.updateSky(spirit);
            for (ServerLevel level : List.of(home, spirit)) {
                for (BlockPos pos : box()) if (!level.isEmptyBlock(pos)) put(level, pos, Blocks.AIR.defaultBlockState());
                level.getEntitiesOfClass(Entity.class, AREA, e -> e instanceof ItemEntity || e instanceof SleepingBody
                        || e instanceof Nightmare || e instanceof Demon || e instanceof ExperienceOrb
                        || e instanceof Fireball).forEach(Entity::discard);
            }
        }
    }

    private static void surroundings(ServerLevel home) {
        for (int i = 0; i < 4; i++) put(home, BASE.offset(i, 0, -4), block("spiritflowing"));
        for (int i = 0; i < 2; i++) put(home, BASE.offset(i, 0, -2), block("somniancotton"));
        check(Nightmares.select(home, BASE, false, 0.997, 0) == 1
                && Nightmares.select(home, BASE, false, 0.998, 0) == 0, "base chance without catcher");
        BlockState catcher = block("dreamcatcher").setValue(DreamCatcherBlock.WEAVE, DreamWeaveItem.Weave.NIGHTMARES);
        put(home, BASE.west(9), catcher);
        check(Nightmares.select(home, BASE, false, 0.5, 0) == 1, "catcher outside radius");
        put(home, BASE.west(8), catcher);
        check(Nightmares.select(home, BASE, false, 0, 0) == 0, "catcher, three sources and two cotton");
        for (int i = 2; i < 4; i++) put(home, BASE.offset(i, 0, -4), block("spiritflowing").setValue(LiquidBlock.LEVEL, 1));
        check(Nightmares.select(home, BASE, false, 0.097, 0) == 1
                && Nightmares.select(home, BASE, false, 0.099, 0) == 0, "flow is not a source");
        put(home, BASE.offset(2, 0, -4), block("spiritflowing"));
    }

    private static void spirits(ServerLevel home, ServerLevel spirit) {
        var entries = EventHooks.getPotentialSpawns(spirit, MobCategory.AMBIENT, BASE, WeightedList.of()).unwrap();
        check(entries.stream().anyMatch(e -> e.value().type() == WitcheryEntities.SPIRIT.get()
                && e.value().minCount() == 2 && e.value().maxCount() == 5), "ambient spirit group in plains");
        check(!eligible(home) && eligible(spirit), "spirit dimension and grass");
        put(spirit, BASE.below(), Blocks.STONE.defaultBlockState());
        check(!eligible(spirit), "stone spawn");
        put(spirit, BASE.below(), Blocks.SAND.defaultBlockState());
        check(eligible(spirit), "sand spawn");
    }

    private static boolean eligible(ServerLevel level) {
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < 100; i++) {
            if (SpawnPlacements.checkSpawnRules(WitcheryEntities.SPIRIT.get(), level, EntitySpawnReason.NATURAL, BASE, random)) return true;
        }
        return false;
    }

    private static List<Nightmare> stalkers(ServerLevel level, FakePlayer player) {
        return level.getEntitiesOfClass(Nightmare.class, AREA, n -> n.isAlive() && player.getUUID().equals(n.getVictim()));
    }

    private static FakePlayer player(ServerLevel level, String name, BlockPos pos) {
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), name));
        player.setInvulnerable(false);
        player.tickCount = 1;
        player.setPos(Vec3.atBottomCenterOf(pos));
        player.connection.markClientLoaded();
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return player;
    }

    private static void wake(FakePlayer user) {
        Dreaming.wake(user);
        DreamSelfTest.tick(user);
        check(user.level() == user.level().getServer().overworld(), "awakening");
    }

    private static BlockState block(String id) { return WitcheryBlocks.ALL.get(id).get().defaultBlockState(); }
    private static void put(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
    }
    private static Iterable<BlockPos> box() {
        return BlockPos.betweenClosed(BASE.offset(-9, -1, -9), BASE.offset(9, 3, 9));
    }
    private static boolean ready(ServerLevel level) {
        if (!level.hasChunksAt(BASE.offset(-20, 0, -20), BASE.offset(20, 0, 20))
                || !level.isPositionEntityTicking(BASE) || !level.getEntitiesOfClass(Entity.class, AREA).isEmpty()) return false;
        for (BlockPos pos : box()) if (!level.isEmptyBlock(pos)) return false;
        return true;
    }
    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }
}
