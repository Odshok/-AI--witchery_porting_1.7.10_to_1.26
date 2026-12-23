package com.witcheryport.entity;

import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(modid = Witchery.MODID)
final class WitchHunterPursuit {
    private static final int MAX_SPAWN_HEIGHT_OFFSET = 8;
    private static final SoundEvent WARNING = SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath(Witchery.MODID, "random.theycome"));

    private WitchHunterPursuit() {}

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.level().getGameTime() % 100 == 1) {
            tryAmbush(player, Config.VAMPIRE_HUNTER_SPAWN_CHANCE.get(), WitchHunter.wallClockTicks());
        }
    }

    static int tryAmbush(ServerPlayer player, double vampireChance, long serverTime) {
        ServerLevel level = player.level();
        if (!player.canBeSeenAsEnemy() || level.getDifficulty() == Difficulty.PEACEFUL || !level.isSpawningMonsters()) {
            return 0;
        }
        var trigger = player.getExistingDataOrNull(WitchHunter.HUNTER_TRIGGER);
        boolean answeringBlackMagic = trigger != null && trigger.isReady(level.getServer().overworld().getGameTime(), serverTime)
                && player.getRandom().nextDouble() < 0.01;
        if (!answeringBlackMagic && !isVampireAmbushDue(level, player, vampireChance)) {
            return 0;
        }
        // The legacy event spends the mark as soon as the ambush is attempted.
        player.removeData(WitchHunter.HUNTER_TRIGGER);
        return spawnHunters(player);
    }

    private static boolean isVampireAmbushDue(ServerLevel level, ServerPlayer player, double chance) {
        return chance > 0.0 && Vampirism.level(player) >= 10 && player.getRandom().nextDouble() < chance
                && hasHostileVillage(level, player)
                && level.getEntitiesOfClass(WitchHunter.class, player.getBoundingBox().inflate(64, 16, 64),
                        LivingEntity::isAlive).isEmpty();
    }

    /** A meeting point locates the modern village, whose nearby villagers keep the reputation in their gossip. */
    private static boolean hasHostileVillage(ServerLevel level, ServerPlayer player) {
        var bell = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), level::hasChunkAt,
                player.blockPosition(), 128, PoiManager.Occupancy.ANY);
        return bell.isPresent() && !level.getEntitiesOfClass(Villager.class, new AABB(bell.get()).inflate(32),
                villager -> villager.isAlive() && villager.getPlayerReputation(player) < -1).isEmpty();
    }

    private static int spawnHunters(ServerPlayer player) {
        ServerLevel level = player.level();
        int spawned = 0;
        for (int attempt = 0; attempt < 3 && spawned < 2; attempt++) {
            WitchHunter hunter = WitcheryEntities.WITCHHUNTER.get().create(level, EntitySpawnReason.TRIGGERED);
            if (hunter == null) {
                break;
            }
            BlockPos pos = findSpawnPosition(level, player, hunter);
            if (pos == null) {
                hunter.discard();
                continue;
            }
            hunter.snapTo(Vec3.atBottomCenterOf(pos));
            hunter.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.TRIGGERED, null);
            hunter.setTargetPlayer(player.getUUID());
            if (!level.addFreshEntity(hunter)) {
                hunter.discard();
                continue;
            }
            hunter.setTarget(player);
            level.sendParticles(ParticleTypes.SMOKE, hunter.getX(), hunter.getY() + 0.9, hunter.getZ(),
                    16, 0.4, 0.8, 0.4, 0.0);
            spawned++;
        }
        if (spawned > 0) {
            player.connection.send(new ClientboundSoundPacket(Holder.direct(WARNING), SoundSource.HOSTILE,
                    player.getX(), player.getY(), player.getZ(), 1.0F, 1.0F, player.getRandom().nextLong()));
        }
        return spawned;
    }

    private static @Nullable BlockPos findSpawnPosition(ServerLevel level, ServerPlayer player, WitchHunter hunter) {
        RandomSource random = player.getRandom();
        BlockPos column = player.blockPosition().offset(ambushOffset(random), 0, ambushOffset(random));
        if (!level.isPositionEntityTicking(column) || !level.getWorldBorder().isWithinBounds(column)) {
            return null;
        }
        for (int dy = 0; dy <= MAX_SPAWN_HEIGHT_OFFSET; dy++) {
            BlockPos above = column.above(dy);
            if (canSpawnAt(level, hunter, above)) {
                return above;
            }
            if (dy > 0) {
                BlockPos below = column.below(dy);
                if (canSpawnAt(level, hunter, below)) {
                    return below;
                }
            }
        }
        return null;
    }

    private static int ambushOffset(RandomSource random) {
        int offset = random.nextInt(11) - 8;
        return offset <= -3 ? offset : offset + 6;
    }

    private static boolean canSpawnAt(ServerLevel level, WitchHunter hunter, BlockPos pos) {
        BlockPos support = pos.below();
        if (level.isOutsideBuildHeight(support) || level.isOutsideBuildHeight(pos.above())
                || !level.getBlockState(support).isFaceSturdy(level, support, Direction.UP)) {
            return false;
        }
        AABB bounds = hunter.getDimensions(hunter.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(pos));
        return level.noCollision(hunter, bounds, true)
                && level.getEntitiesOfClass(LivingEntity.class, bounds, entity -> entity.isAlive() && !entity.isSpectator()).isEmpty();
    }
}
