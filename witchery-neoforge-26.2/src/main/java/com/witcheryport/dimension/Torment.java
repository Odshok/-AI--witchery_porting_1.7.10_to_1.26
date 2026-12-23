package com.witcheryport.dimension;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.entity.LordOfTorment;
import com.witcheryport.infusion.SpellKnowledge;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@EventBusSubscriber(modid = Witchery.MODID)
public final class Torment {
    private static final int EXIT = -1;
    private static final ChunkPos MAZE_CENTER = new ChunkPos(0, 2);
    private static final int MAZE_RADIUS = 2;
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);
    private static final Supplier<AttachmentType<Transfer>> PENDING = ATTACHMENTS.register("torment_pending",
            () -> AttachmentType.builder(() -> new Transfer(EXIT, false, Optional.empty())).serialize(Transfer.CODEC).build());
    private static final Supplier<AttachmentType<BlockPos>> HOME = ATTACHMENTS.register("torment_home",
            () -> AttachmentType.<BlockPos>builder(() -> BlockPos.ZERO).serialize(BlockPos.CODEC.fieldOf("pos")).build());

    private Torment() {}

    private record Transfer(int floor, boolean withBoss, Optional<SpellKnowledge.TormentCast> cast) {
        private static final MapCodec<Transfer> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.intRange(EXIT, TormentGenerator.FLOORS - 1).fieldOf("floor").forGetter(Transfer::floor),
                Codec.BOOL.optionalFieldOf("with_boss", false).forGetter(Transfer::withBoss),
                SpellKnowledge.TormentCast.CODEC.optionalFieldOf("cast").forGetter(Transfer::cast)
        ).apply(instance, Transfer::new));
    }

    public static void portal(ServerPlayer player) {
        if (!player.isAlive() || player.isPassenger() || player.isVehicle() || player.hasData(PENDING)) return;
        if (player.level().dimension() == WitcheryDimensions.TORMENT && player.getRandom().nextDouble() >= 0.05) {
            player.setData(PENDING, new Transfer(EXIT, false, Optional.empty()));
        } else {
            requestEntry(player, Optional.empty());
        }
    }

    public static int randomFloor(ServerLevel level) {
        return level.getRandom().nextInt(TormentGenerator.FLOORS);
    }

    public static boolean requestFight(ServerPlayer player, int floor) {
        return request(player, new Transfer(floor, true, Optional.empty()));
    }

    public static boolean requestEntry(ServerPlayer player, Optional<SpellKnowledge.TormentCast> cast) {
        return request(player, new Transfer(player.getRandom().nextInt(TormentGenerator.FLOORS), false, cast));
    }

    private static boolean request(ServerPlayer player, Transfer transfer) {
        if (!player.isAlive() || player.hasData(PENDING)
                || player.level().getServer().getLevel(WitcheryDimensions.TORMENT) == null) return false;
        player.setData(PENDING, transfer);
        return true;
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()
                || player.tickCount % 20 != 0 || !player.hasData(PENDING)) return;
        Transfer transfer = player.getData(PENDING);
        int floor = transfer.floor();
        var server = player.level().getServer();
        var home = server.overworld();
        var maze = server.getLevel(WitcheryDimensions.TORMENT);
        if (floor != EXIT && maze != null && transfer.withBoss() && !prepareArena(maze)) return;
        if (floor == EXIT) {
            player.removeData(PENDING);
            if (player.level().dimension() != WitcheryDimensions.TORMENT) return;
            var anchor = player.hasData(HOME) ? player.getData(HOME) : returnAnchor(player);
            BlockPos safe = safeReturn(home, anchor);
            if (safe == null) safe = safeReturn(home, home.getRespawnData().pos());
            if (safe != null && move(player, home, Vec3.atBottomCenterOf(safe))) player.removeData(HOME);
            return;
        }

        if (maze == null) {
            player.removeData(PENDING);
            return;
        }
        BlockPos arrival = new BlockPos(8, TormentGenerator.floorY(floor) + 2, 8);
        for (BlockPos pos : BlockPos.betweenClosed(arrival.offset(-1, 0, -1), arrival.offset(1, 1, 1))) {
            if (!maze.isEmptyBlock(pos)) maze.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        // A second trip from an exit portal must keep the original Overworld destination.
        boolean entering = player.level() != maze;
        BlockPos anchor = returnAnchor(player);
        boolean arrived = move(player, maze, Vec3.atLowerCornerOf(arrival));
        player.removeData(PENDING);
        if (!arrived) return;
        if (entering) player.setData(HOME, anchor);
        if (transfer.withBoss()) spawnBoss(maze, floor);
        transfer.cast().ifPresent(cast -> SpellKnowledge.cooldown(server, cast));
    }

    private static boolean prepareArena(ServerLevel maze) {
        // Wait for the entities as well as terrain, including a boss saved away from the central room.
        maze.getChunkSource().addTicketWithRadius(TicketType.PORTAL, MAZE_CENTER, MAZE_RADIUS);
        return ChunkPos.rangeClosed(MAZE_CENTER, MAZE_RADIUS).allMatch(chunk -> maze.areEntitiesLoaded(chunk.pack()));
    }

    private static void spawnBoss(ServerLevel maze, int floor) {
        int y = TormentGenerator.floorY(floor);
        var bounds = new AABB(-24, y - 1, 5, 40, y + 7, 70);
        if (!maze.getEntitiesOfClass(LordOfTorment.class, bounds,
                boss -> boss.isAlive() && boss.getY() >= y && boss.getY() <= y + 6).isEmpty()) return;
        var boss = WitcheryEntities.LORDOFTORMENT.get().create(maze, EntitySpawnReason.TRIGGERED);
        if (boss == null) return;
        boss.snapTo(9, y + 1, 36, 0, 0);
        boss.setHealth(boss.getMaxHealth() * 0.5F);
        maze.addFreshEntity(boss);
    }

    private static BlockPos returnAnchor(ServerPlayer player) {
        var config = player.getRespawnConfig();
        return config != null && config.respawnData().dimension() == Level.OVERWORLD
                ? config.respawnData().pos() : player.level().getServer().overworld().getRespawnData().pos();
    }

    private static BlockPos safeReturn(ServerLevel level, BlockPos anchor) {
        if (!level.getWorldBorder().isWithinBounds(anchor)) return null;
        for (int i = 0; i < level.getHeight() * 2; i++) {
            BlockPos base = anchor.above((i & 1) == 0 ? -i / 2 : (i + 1) / 2);
            if (base.getY() < level.getMinY() || base.getY() + 2 > level.getMaxY()) continue;
            var state = level.getBlockState(base);
            if ((state.isSolidRender() || state.getBlock() instanceof BedBlock)
                    && level.isEmptyBlock(base.above()) && level.isEmptyBlock(base.above(2))) return base.above();
        }
        return null;
    }

    private static boolean move(ServerPlayer player, ServerLevel target, Vec3 pos) {
        player.stopRiding();
        var origin = player.level();
        var start = player.position();
        if (!player.teleportTo(target, pos.x, pos.y, pos.z, Set.of(), player.getYRot(), player.getXRot(), true)) return false;
        player.fallDistance = 0;
        effects(origin, start);
        effects(target, pos);
        return true;
    }

    public static void effects(ServerLevel level, Vec3 pos) {
        level.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 1, pos.z, 16, 0.5, 1, 0.5, 0.2);
        level.playSound(null, BlockPos.containing(pos), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 1);
    }
}
