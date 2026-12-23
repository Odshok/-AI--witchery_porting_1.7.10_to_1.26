package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class WitchHunterSelfTest {
    private WitchHunterSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 28);
        BlockPos bell = at.south(3);
        List<BlockPos> pads = List.of(at.offset(-8, -1, -8), at.offset(8, -1, -8), at.offset(-8, -1, 8));
        AABB area = new AABB(at).inflate(65, 17, 65);
        if (!pads.stream().allMatch(pos -> level.isPositionEntityTicking(pos) && level.isEmptyBlock(pos))
                || !level.isEmptyBlock(bell) || !level.isEmptyBlock(bell.below())
                || level.getPoiManager().exists(bell, type -> true)
                || !level.getEntitiesOfClass(WitchHunter.class, area).isEmpty()) {
            source.sendFailure(Component.literal("Witch hunter self-test needs empty, entity-ticking sky at " + at.toShortString()));
            return 0;
        }

        Quarry vampire = new Quarry(level, "HunterVampire", at);
        Quarry werewolf = new Quarry(level, "HunterWerewolf", at.west(7).north(8));
        Villager witness = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        List<WitchHunter> hunters = new ArrayList<>();
        try {
            checkBlackMagic(level, at, pads, area);
            check(witness != null, "the village witness can be created");
            witness.snapTo(Vec3.atBottomCenterOf(bell.south()));
            witness.setNoAi(true);
            witness.setNoGravity(true);
            witness.setPersistenceRequired();
            level.addFreshEntity(witness);
            witness.getGossips().add(vampire.getUUID(), GossipType.MINOR_NEGATIVE, 25);
            Vampirism.setLevel(vampire, 10);
            check(tryVampireAmbush(vampire, 1) == 0, "bad gossip without a village does not call hunters");

            level.setBlockAndUpdate(bell.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
            if (!level.getPoiManager().exists(bell, type -> type.is(PoiTypes.MEETING))) {
                var bellType = level.registryAccess().lookupOrThrow(Registries.POINT_OF_INTEREST_TYPE).getOrThrow(PoiTypes.MEETING);
                level.getPoiManager().add(bell, bellType);
            }
            pads.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
            check(tryVampireAmbush(vampire, 0) == 0, "zero spawn chance disables an otherwise eligible ambush");
            Vampirism.setLevel(vampire, 9);
            check(tryVampireAmbush(vampire, 1) == 0, "a level-nine vampire does not call hunters");
            Vampirism.setLevel(vampire, 10);
            vampire.setGameMode(GameType.CREATIVE);
            check(tryVampireAmbush(vampire, 1) == 0, "a creative vampire does not call hunters");
            vampire.setGameMode(GameType.SURVIVAL);
            witness.getGossips().remove(vampire.getUUID(), GossipType.MINOR_NEGATIVE);
            check(tryVampireAmbush(vampire, 1) == 0, "a neutral village does not call hunters");
            witness.getGossips().add(vampire.getUUID(), GossipType.MINOR_NEGATIVE, 25);
            pads.forEach(pos -> level.removeBlock(pos, false));
            check(tryVampireAmbush(vampire, 1) == 0, "hunters do not appear without solid floor");
            pads.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));

            level.addNewPlayer(vampire);
            level.addNewPlayer(werewolf);
            WerewolfPlayer.setLevel(werewolf, 5);
            WerewolfPlayer.setForm(werewolf, WerewolfPlayer.FORM_WOLF);
            check(tryVampireAmbush(werewolf, 1) == 0, "a transformed werewolf does not trigger a village ambush");
            check(tryVampireAmbush(vampire, 1) == 2, "a hostile village can call two hunters");
            hunters.addAll(level.getEntitiesOfClass(WitchHunter.class, area));
            check(hunters.size() == 2 && hunters.stream().allMatch(hunter -> pads.contains(hunter.blockPosition().below())),
                    "both hunters spawn on valid floor");
            check(hunters.stream().allMatch(hunter -> hunter.getMainHandItem().is(WitcheryItems.ALL.get("handbow").get())),
                    "both hunters spawn armed with a handbow");
            check(hunters.stream().allMatch(hunter -> hunter.getTarget() == vampire),
                    "both hunters target the vampire as soon as they appear");
            check(tryVampireAmbush(vampire, 1) == 0, "a nearby hunter prevents another ambush");
            WitchHunter assigned = hunters.getFirst();
            assigned.targetSelector.tick();
            check(assigned.getTarget() == vampire, "an assigned hunter keeps the vampire over a closer transformed werewolf");
            vampire.snapTo(Vec3.atBottomCenterOf(at.east(60)));
            assigned.targetSelector.tick();
            check(assigned.getTarget() != vampire, "the assigned hunter stops when the vampire leaves follow range");
            vampire.snapTo(Vec3.atBottomCenterOf(at));
            assigned.targetSelector.tick();
            check(assigned.getTarget() == vampire, "an assigned hunter can resume pursuit when the vampire returns");
            ServerLevel otherLevel = level.getServer().getLevel(level.dimension() == Level.OVERWORLD ? Level.NETHER : Level.OVERWORLD);
            if (otherLevel != null) {
                vampire.setServerLevel(otherLevel);
                try {
                    assigned.targetSelector.tick();
                    check(assigned.getTarget() != vampire, "an assigned hunter stops when the vampire changes dimension");
                } finally {
                    vampire.setServerLevel(level);
                }
                assigned.targetSelector.tick();
                check(assigned.getTarget() == vampire, "a hunter can reacquire its quarry in the same dimension");
            }
            vampire.setGameMode(GameType.CREATIVE);
            assigned.targetSelector.tick();
            check(assigned.getTarget() != vampire, "an assigned hunter stops attacking a creative player");

            hunters.forEach(Entity::discard);
            WitchHunter ordinary = WitcheryEntities.WITCHHUNTER.get().create(level, EntitySpawnReason.COMMAND);
            check(ordinary != null, "a regular hunter can be created");
            hunters.add(ordinary);
            ordinary.snapTo(Vec3.atBottomCenterOf(at.west(8).north(8)));
            WerewolfPlayer.setForm(werewolf, WerewolfPlayer.FORM_NONE);
            ordinary.targetSelector.tick();
            check(ordinary.getTarget() == null, "a werewolf in human form is not recognized");
            WerewolfPlayer.setForm(werewolf, WerewolfPlayer.FORM_WOLFMAN);
            ordinary.targetSelector.tick();
            check(ordinary.getTarget() == werewolf, "a regular hunter recognizes a wolfman player");
            WerewolfPlayer.setForm(werewolf, WerewolfPlayer.FORM_WOLF);
            ordinary.targetSelector.tick();
            check(ordinary.getTarget() == werewolf, "an ordinary hunter still recognizes the wolf form");
            WerewolfPlayer.setForm(werewolf, WerewolfPlayer.FORM_NONE);
            ordinary.targetSelector.tick();
            check(ordinary.getTarget() == null, "returning to human form ends an ordinary hunt");
            ordinary.snapTo(Vec3.atBottomCenterOf(at.north()));
            vampire.snapTo(Vec3.atBottomCenterOf(at));
            vampire.setGameMode(GameType.SURVIVAL);
            Vampirism.setLevel(vampire, 1);
            ordinary.targetSelector.tick();
            check(ordinary.getTarget() == vampire, "even a level-one vampire is a target for a hunter already present");

            Witchery.LOGGER.info("Witch hunter self-test passed in {}", level.dimension().identifier());
            source.sendSuccess(() -> Component.literal("Witch hunter self-test passed"), false);
            return 1;
        } catch (IllegalStateException failure) {
            source.sendFailure(Component.literal("Witch hunter self-test failed: " + failure.getMessage()));
            return 0;
        } finally {
            hunters.forEach(Entity::discard);
            level.getEntitiesOfClass(WitchHunter.class, new AABB(at).inflate(10)).forEach(Entity::discard);
            vampire.discard();
            werewolf.discard();
            if (witness != null) witness.discard();
            level.getPoiManager().remove(bell);
            level.removeBlock(bell, false);
            level.removeBlock(bell.below(), false);
            pads.forEach(pos -> level.removeBlock(pos, false));
        }
    }

    private static void checkBlackMagic(ServerLevel level, BlockPos at, List<BlockPos> pads, AABB area) {
        Quarry caster = new Quarry(level, "HunterCaster", at);
        WitchHunter nearby = WitcheryEntities.WITCHHUNTER.get().create(level, EntitySpawnReason.COMMAND);
        check(nearby != null, "the nearby hunter can be created");
        try {
            pads.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
            caster.roll = 0.1;
            WitchHunter.blackMagicPerformed(caster);
            check(!caster.getData(WitchHunter.HUNTER_TRIGGER).isPending(), "a missed notice roll leaves the caster unmarked");
            caster.roll = 0.0;
            check(WitchHunterPursuit.tryAmbush(caster, 0, 100_000) == 0, "an unmarked human does not summon hunters");
            WitchHunter.blackMagicPerformed(caster);
            var trigger = caster.getData(WitchHunter.HUNTER_TRIGGER);
            check(trigger.isPending(), "a successful notice roll marks the caster");

            var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            caster.saveWithoutId(saved);
            Quarry restored = new Quarry(level, "HunterReloaded", at);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult()));
            restored.roll = 0.0;
            long due = trigger.serverTime() + 2_400;
            check(WitchHunterPursuit.tryAmbush(restored, 0, due - 1) == 0, "reloading preserves the waiting period");
            restored.roll = 0.01;
            check(WitchHunterPursuit.tryAmbush(restored, 0, due) == 0
                    && restored.getData(WitchHunter.HUNTER_TRIGGER).isPending(), "a missed response roll leaves the mark pending");
            restored.roll = 0.0;
            nearby.snapTo(Vec3.atBottomCenterOf(at.south(2)));
            level.addFreshEntity(nearby);
            check(WitchHunterPursuit.tryAmbush(restored, 0, due) == 2, "black magic calls hunters without a village even if a hunter is nearby");
            var spawned = level.getEntitiesOfClass(WitchHunter.class, area, hunter -> hunter != nearby);
            check(spawned.size() == 2 && spawned.stream().allMatch(hunter -> hunter.getTarget() == restored),
                    "the squad pursues the marked caster");
            check(WitchHunterPursuit.tryAmbush(restored, 0, due + 100) == 0
                    && !restored.getData(WitchHunter.HUNTER_TRIGGER).isPending(), "a consumed mark cannot call a second squad");
            spawned.forEach(Entity::discard);
            nearby.discard();

            pads.forEach(pos -> level.removeBlock(pos, false));
            check(WitchHunterPursuit.tryAmbush(caster, 0, due) == 0
                    && !caster.getData(WitchHunter.HUNTER_TRIGGER).isPending(), "a successful response consumes the mark even without safe ground");

            CompoundTag oldTag = new CompoundTag();
            oldTag.putLong("time", 100);
            var oldTrigger = WitchHunter.HunterTrigger.CODEC.codec().parse(NbtOps.INSTANCE, oldTag).getOrThrow();
            check(oldTrigger.isPending() && !oldTrigger.isReady(2_499, due) && oldTrigger.isReady(2_500, due),
                    "existing game-time marks remain valid and keep their original delay");
        } finally {
            nearby.discard();
            caster.discard();
            level.getEntitiesOfClass(WitchHunter.class, new AABB(at).inflate(10)).forEach(Entity::discard);
            pads.forEach(pos -> level.removeBlock(pos, false));
        }
    }

    private static int tryVampireAmbush(Quarry player, double chance) {
        return WitchHunterPursuit.tryAmbush(player, chance, 100_000);
    }

    private static void check(boolean passed, String behavior) {
        if (!passed) throw new IllegalStateException(behavior);
    }

    private static final class Quarry extends FakePlayer {
        private double roll = 0.0;
        private final RandomSource ambushRandom = new LegacyRandomSource(0) {
            private final int[] offsets = {0, 0, 10, 0, 0, 10};
            private int index;

            @Override
            public int nextInt(int bound) {
                return bound == 11 ? offsets[index++ % offsets.length] : super.nextInt(bound);
            }

            @Override
            public double nextDouble() {
                return roll;
            }
        };

        private Quarry(ServerLevel level, String name, BlockPos at) {
            super(level, new GameProfile(UUID.randomUUID(), name));
            connection.markClientLoaded();
            setGameMode(GameType.SURVIVAL);
            setInvulnerable(false);
            snapTo(Vec3.atBottomCenterOf(at));
        }

        @Override
        public RandomSource getRandom() {
            return ambushRandom != null ? ambushRandom : super.getRandom();
        }
    }
}
