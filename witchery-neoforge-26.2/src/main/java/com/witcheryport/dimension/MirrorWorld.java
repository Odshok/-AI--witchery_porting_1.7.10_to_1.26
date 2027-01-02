package com.witcheryport.dimension;

import com.witcheryport.registry.WitcherySounds;
import net.minecraft.sounds.SoundEvent;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.block.MirrorBlock;
import com.witcheryport.block.entity.MirrorBlockEntity;
import com.witcheryport.block.entity.MirrorBlockEntity.Link;
import com.witcheryport.entity.MirrorFace;
import com.witcheryport.entity.Reflection;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(modid = Witchery.MODID)
public final class MirrorWorld {
    private static final SoundEvent SPLASH = WitcherySounds.event("random.splash");
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);
    private static final Supplier<AttachmentType<Traveller>> TRAVELLER = ATTACHMENTS.register("mirror_traveller",
            () -> AttachmentType.builder(() -> new Traveller(Optional.empty(), Optional.empty(), 0, 0))
                    .serialize(Traveller.CODEC).copyOnDeath().build());
    private static final Supplier<AttachmentType<Integer>> LAST_TOUCH = ATTACHMENTS.register("mirror_last_touch",
            () -> AttachmentType.builder(() -> -1).build());

    private record Traveller(Optional<BlockPos> entry, Optional<BlockPos> overworldBed, long homeReady, long escapeReady) {
        private static final MapCodec<Traveller> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                BlockPos.CODEC.optionalFieldOf("entry").forGetter(Traveller::entry),
                BlockPos.CODEC.optionalFieldOf("overworld_bed").forGetter(Traveller::overworldBed),
                Codec.LONG.optionalFieldOf("home_ready", 0L).forGetter(Traveller::homeReady),
                Codec.LONG.optionalFieldOf("escape_ready", 0L).forGetter(Traveller::escapeReady)
        ).apply(instance, Traveller::new));
    }

    private MirrorWorld() {}

    /** Use the upper half as the address, even when the lower half was touched. */
    private static @Nullable MirrorBlockEntity mirrorAt(ServerLevel level, BlockPos upper) {
        var top = level.getBlockState(upper);
        if (!(top.getBlock() instanceof MirrorBlock) || top.getValue(MirrorBlock.PART) != MirrorBlock.Part.UPPER) return null;
        var bottom = level.getBlockState(upper.below());
        if (bottom != top.setValue(MirrorBlock.PART, MirrorBlock.Part.LOWER)) return null;
        return level.getBlockEntity(upper) instanceof MirrorBlockEntity mirror ? mirror : null;
    }

    private static boolean inner(MirrorBlockEntity mirror) {
        return ((MirrorBlock) mirror.getBlockState().getBlock()).isInner();
    }

    private static Direction facing(MirrorBlockEntity mirror) {
        return mirror.getBlockState().getValue(MirrorBlock.FACING);
    }

    private static boolean matches(@Nullable MirrorBlockEntity mirror, UUID id) {
        return mirror != null && mirror.link() != null && mirror.link().id().equals(id);
    }

    private static void setPair(ServerLevel level, MirrorBlockEntity mirror, Link link) {
        mirror.setLink(link);
        // The lower half is the loot source regardless of which half was broken.
        if (level.getBlockEntity(mirror.getBlockPos().below()) instanceof MirrorBlockEntity lower) lower.setLink(link);
    }

    private static @Nullable MirrorBlockEntity linked(ServerLevel level, Link link) {
        var target = level.getServer().getLevel(link.destination().dimension());
        var mirror = target == null ? null : mirrorAt(target, link.destination().pos());
        return matches(mirror, link.id()) ? mirror : null;
    }

    public static void disconnect(ServerLevel level, BlockPos upper, Link link) {
        if (link.destination().dimension() != WitcheryDimensions.MIRROR) return;
        var room = linked(level, link);
        if (room != null && inner(room)) {
            var back = room.link();
            if (back.destination().equals(GlobalPos.of(level.dimension(), upper))) {
                setPair((ServerLevel) room.getLevel(), room, new Link(back.id(), back.destination(), false, back.demonKilled()));
            }
        }
    }

    public static void reconnect(ServerLevel level, BlockPos upper, Link link) {
        if (link.destination().dimension() != WitcheryDimensions.MIRROR) return;
        var outside = mirrorAt(level, upper);
        if (outside == null || inner(outside)) return;
        var stored = new Link(link.id(), link.destination(), false, link.demonKilled());
        if (level.dimension() == WitcheryDimensions.MIRROR) {
            setPair(level, outside, stored);
            return;
        }
        var room = linked(level, link);
        if (room == null || !inner(room)) {
            setPair(level, outside, stored);
            return;
        }
        var back = room.link();
        var address = GlobalPos.of(level.dimension(), upper);
        if (back.connected() && !back.destination().equals(address) && linked(level, back) != null) return;
        boolean won = back.demonKilled() || link.demonKilled();
        setPair((ServerLevel) room.getLevel(), room, new Link(link.id(), address, true, won));
        setPair(level, outside, new Link(link.id(), link.destination(), true, won));
    }

    public static boolean victorious(ServerLevel level, BlockPos upper) {
        var mirror = mirrorAt(level, upper);
        if (mirror == null || mirror.link() == null) return false;
        if (mirror.link().demonKilled()) return true;
        var other = linked(level, mirror.link());
        return other != null && other.link().demonKilled();
    }

    private static @Nullable MirrorBlockEntity allocate(ServerLevel maze, ServerLevel outside, MirrorBlockEntity source) {
        int x = 0;
        int z = 0;
        int step = 1;
        for (int ring = 0; ring < 256; ring++, step = -step) {
            for (int spin = 0; spin <= ring; spin++) {
                for (int axis = 0; axis < 2; axis++) {
                    if (ring > 0) {
                        if (axis == 0) z += step;
                        else x += step;
                    } else if (axis == 1) {
                        continue;
                    }
                    for (int floor = 0; floor < MirrorGenerator.roomLevels(); floor++) {
                        var pos = new BlockPos((x << 4) + 4, (floor << 4) + 8, (z << 4) + 8);
                        var room = claim(maze, pos);
                        if (room == null) continue;
                        var id = UUID.randomUUID();
                        setPair(maze, room, new Link(id, GlobalPos.of(outside.dimension(), source.getBlockPos()), true, false));
                        setPair(outside, source, new Link(id, GlobalPos.of(maze.dimension(), pos), true, false));
                        return room;
                    }
                }
            }
        }
        return null;
    }

    private static @Nullable MirrorBlockEntity claim(ServerLevel level, BlockPos pos) {
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.getWorldBorder().isWithinBounds(pos.offset(8, 6, 4))
                || !level.getWorldBorder().isWithinBounds(pos.offset(0, -1, -4))) return null;
        if (!level.getBlockState(pos.below(3)).is(WitcheryBlocks.ALL.get("mirrorwall").get())
                || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.below())
                || !BlockPos.betweenClosedStream(pos.offset(0, -1, -4), pos.offset(8, 6, 4)).allMatch(level::isEmptyBlock)) return null;
        var top = WitcheryBlocks.ALL.get("mirrorblock2").get().defaultBlockState()
                .setValue(MirrorBlock.PART, MirrorBlock.Part.UPPER).setValue(MirrorBlock.FACING, Direction.EAST);
        var lower = top.setValue(MirrorBlock.PART, MirrorBlock.Part.LOWER);
        if (level.setBlock(pos.below(), lower, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)
                && level.setBlockAndUpdate(pos, top)) {
            var room = mirrorAt(level, pos);
            if (room != null) return room;
        }
        if (level.getBlockState(pos) == top) level.removeBlock(pos, false);
        if (level.getBlockState(pos.below()) == lower) level.removeBlock(pos.below(), false);
        return null;
    }

    public static void touch(ServerLevel level, BlockPos upper, Entity entity) {
        if (!entity.isAlive() || entity instanceof MirrorFace
                || !(entity instanceof LivingEntity || entity instanceof ItemEntity)
                || entity.getData(LAST_TOUCH) == entity.tickCount) return;
        var mirror = mirrorAt(level, upper);
        if (mirror == null || (entity instanceof LivingEntity && entity.getDirection() != facing(mirror).getOpposite())) return;
        entity.setData(LAST_TOUCH, entity.tickCount);
        boolean inside = level.dimension() == WitcheryDimensions.MIRROR;
        if (!inner(mirror) && (inside || victorious(level, upper))) {
            if (localMirrors(level, mirror, entity, inside)) return;
            if (inside) {
                crossRoom(level, mirror, entity);
                return;
            }
        }
        if (!(entity instanceof ServerPlayer player) || inside != inner(mirror)) return;
        if (inside) {
            if (ownEntry(player, upper)) leave(level, mirror, player);
        } else {
            enter(level, mirror, player);
        }
    }

    private static boolean ownEntry(ServerPlayer player, BlockPos upper) {
        return player.getData(TRAVELLER).entry().map(upper::equals).orElse(true);
    }

    private static boolean localMirrors(ServerLevel level, MirrorBlockEntity source, Entity entity, boolean inside) {
        var pos = source.getBlockPos();
        var face = facing(source);
        for (int step = 1; step <= 31; step++) {
            if (localTarget(level, pos.relative(face.getOpposite(), step), face.getOpposite(), entity)) return true;
        }
        if (!inside) {
            for (int sign : new int[]{1, -1}) {
                for (int step = 2; step <= 15; step++) {
                    if (localTarget(level, pos.above(step * sign), face, entity)) return true;
                }
            }
        }
        return false;
    }

    private static boolean localTarget(ServerLevel level, BlockPos pos, Direction face, Entity entity) {
        var target = mirrorAt(level, pos);
        if (target == null || inner(target) || facing(target) != face) return false;
        arrive(level, target, entity);
        return true;
    }

    private static void crossRoom(ServerLevel level, MirrorBlockEntity source, Entity entity) {
        var pos = source.getBlockPos();
        var face = facing(source);
        for (int step = 1; step <= 9; step++) {
            var feet = pos.relative(face.getOpposite(), step).below();
            if (!level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())) continue;
            var cell = MirrorGenerator.entryInSection(feet);
            var entry = mirrorAt(level, cell);
            if (entry != null && inner(entry) && (!(entity instanceof ServerPlayer player) || !ownEntry(player, cell))) return;
            var target = Vec3.atBottomCenterOf(feet);
            if (!clear(level, target, entity)) return;
            for (var altar : PowerSources.inRange(level, pos)) {
                if (altar.getPower() >= 3000) {
                    if (move(level, target, face.getOpposite().toYRot(), entity)) altar.consumePower(3000);
                    return;
                }
            }
            return;
        }
    }

    private static void enter(ServerLevel level, MirrorBlockEntity source, ServerPlayer player) {
        var maze = level.getServer().getLevel(WitcheryDimensions.MIRROR);
        if (maze == null) return;
        if (source.link() != null && !source.link().connected()) reconnect(level, source.getBlockPos(), source.link());
        var room = source.link() == null ? allocate(maze, level, source) : linked(level, source.link());
        if (room == null || !inner(room) || !room.link().connected()
                || !room.link().destination().equals(GlobalPos.of(level.dimension(), source.getBlockPos()))) return;
        if (arrive(maze, room, player)) {
            var data = player.getData(TRAVELLER);
            var spawn = player.getRespawnConfig();
            var bed = spawn != null && spawn.respawnData().dimension() == Level.OVERWORLD
                    ? Optional.of(spawn.respawnData().pos()) : data.overworldBed();
            player.setData(TRAVELLER, new Traveller(Optional.of(room.getBlockPos()), bed, data.homeReady(), data.escapeReady()));
            ensureReflection(maze, room, player);
        }
    }

    private static void leave(ServerLevel maze, MirrorBlockEntity room, ServerPlayer player) {
        var link = room.link();
        if (link == null) return;
        var outside = link.connected() ? linked(maze, link) : null;
        if (outside != null) {
            if (!inner(outside) && outside.link().destination().equals(GlobalPos.of(maze.dimension(), room.getBlockPos()))) {
                arrive((ServerLevel) outside.getLevel(), outside, player);
            }
            return;
        }
        for (var level : maze.getServer().getAllLevels()) {
            if (level == maze) continue;
            for (var carrier : level.players()) {
                if (!carrier.isAlive() || !carries(carrier, link.id())) continue;
                if (clear(level, carrier.position(), player) && move(level, carrier.position(), carrier.getYRot(), player)) return;
                if (moveNear(level, carrier.blockPosition(), player)) return;
            }
        }
        var lastLevel = maze.getServer().getLevel(link.destination().dimension());
        if (lastLevel != null && lastLevel != maze) moveNear(lastLevel, link.destination().pos().below(), player);
    }

    private static boolean carries(ServerPlayer player, UUID id) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            var link = stack.get(WitcheryComponents.MIRROR_LINK.get());
            if (stack.is(WitcheryItems.ALL.get("mirror").get()) && link != null && link.id().equals(id)) return true;
        }
        return false;
    }

    private static Vec3 front(MirrorBlockEntity mirror) {
        return Vec3.atBottomCenterOf(mirror.getBlockPos().below().relative(facing(mirror)));
    }

    private static boolean arrive(ServerLevel level, MirrorBlockEntity mirror, Entity entity) {
        var target = front(mirror);
        long time = level.getGameTime();
        if (!mirror.ready(time) || !clear(level, target, entity)) return false;
        if (entity.level() != level) level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(mirror.getBlockPos()), 2);
        if (!move(level, target, facing(mirror).toYRot(), entity)) return false;
        mirror.delay(time);
        return true;
    }

    private static boolean clear(ServerLevel level, Vec3 target, Entity entity) {
        var feet = BlockPos.containing(target);
        if (level.isOutsideBuildHeight(feet) || level.isOutsideBuildHeight(feet.above())
                || !level.getWorldBorder().isWithinBounds(feet) || !level.getFluidState(feet).isEmpty()
                || !level.getFluidState(feet.above()).isEmpty()) return false;
        AABB hitbox = entity.getBoundingBox().move(target.subtract(entity.position()));
        return !level.getBlockCollisions(entity, hitbox).iterator().hasNext();
    }

    private static boolean move(ServerLevel level, Vec3 to, float yaw, Entity entity) {
        var from = (ServerLevel) entity.level();
        var start = entity.position();
        if (!entity.teleportTo(level, to.x, to.y, to.z, Set.of(), yaw, entity.getXRot(), true)) return false;
        entity.fallDistance = 0;
        if (from != level || !BlockPos.containing(start).equals(BlockPos.containing(to))) splash(from, start);
        splash(level, to);
        return true;
    }

    private static void splash(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.8, at.z, 16, 0.35, 0.6, 0.35, 0.15);
        level.playSound(null, at.x, at.y, at.z, SPLASH, SoundSource.BLOCKS, 0.8F, 1.0F);
    }

    private static boolean moveNear(ServerLevel level, BlockPos anchor, Entity entity) {
        for (var column : BlockPos.spiralAround(anchor, 4, Direction.EAST, Direction.SOUTH)) {
            for (int i = 0; i <= 24; i++) {
                var feet = column.above(i % 2 == 0 ? i / 2 : -(i + 1) / 2);
                var target = Vec3.atBottomCenterOf(feet);
                if (level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                        && clear(level, target, entity) && move(level, target, entity.getYRot(), entity)) return true;
            }
        }
        return false;
    }

    private static AABB reflectionBounds(BlockPos entry) {
        var center = Vec3.atLowerCornerOf(entry.east(4));
        return new AABB(center, center).inflate(7, 6, 7);
    }

    private static void ensureReflection(ServerLevel maze, MirrorBlockEntity room, ServerPlayer player) {
        var entry = room.getBlockPos();
        if (room.link() == null || room.link().demonKilled() || maze.getDifficulty() == Difficulty.PEACEFUL
                || !maze.areEntitiesLoaded(ChunkPos.pack(entry))
                || !maze.getEntitiesOfClass(Reflection.class, reflectionBounds(entry), Entity::isAlive).isEmpty()) return;
        var reflection = WitcheryEntities.REFLECTION.get().create(maze, EntitySpawnReason.TRIGGERED);
        if (reflection != null) {
            reflection.bindMirrorRoom(entry);
            reflection.setOwner(player);
            reflection.snapTo(Vec3.atBottomCenterOf(entry.east(4)).add(0, 1.1, 0));
            maze.addFreshEntity(reflection);
        }
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 5 == 1 && player.isAlive()
                && player.level().dimension() == WitcheryDimensions.MIRROR) {
            var entry = player.getData(TRAVELLER).entry().orElse(null);
            if (entry != null && entry.equals(MirrorGenerator.entryInSection(player.blockPosition()))) {
                var room = mirrorAt(player.level(), entry);
                if (room != null && inner(room)) ensureReflection(player.level(), room, player);
            }
        }
    }

    public static void reflectionSlain(ServerLevel maze, @Nullable BlockPos boundRoom, BlockPos death) {
        var entry = boundRoom == null ? MirrorGenerator.entryInSection(death) : boundRoom;
        if (maze.dimension() != WitcheryDimensions.MIRROR
                || !maze.getEntitiesOfClass(Reflection.class, reflectionBounds(entry), Entity::isAlive).isEmpty()) return;
        var room = mirrorAt(maze, entry);
        if (room == null || !inner(room) || room.link() == null) return;
        var link = room.link();
        setPair(maze, room, new Link(link.id(), link.destination(), link.connected(), true));
        var outside = link.connected() ? linked(maze, link) : null;
        if (outside != null && !inner(outside)) {
            var back = outside.link();
            setPair((ServerLevel) outside.getLevel(), outside, new Link(back.id(), back.destination(), true, true));
        }
    }

    public static boolean chant(ServerPlayer player, boolean giveUp) {
        var maze = player.level();
        if (maze.dimension() != WitcheryDimensions.MIRROR) return false;
        var data = player.getData(TRAVELLER);
        long time = maze.getServer().overworld().getGameTime();
        long remaining = (giveUp ? data.escapeReady() : data.homeReady()) - time;
        if (remaining > 0) {
            player.sendSystemMessage(Component.translatable("message.witchery.mirror.cooldown", (remaining + 19) / 20));
            return false;
        }
        if (giveUp) {
            if (!escape(player, data)) return false;
            player.setData(TRAVELLER, new Traveller(data.entry(), data.overworldBed(), data.homeReady(), time + 72_000));
        } else {
            var entry = data.entry().orElse(null);
            if (entry == null) return false;
            var mirror = mirrorAt(maze, entry);
            var target = mirror == null ? Vec3.atBottomCenterOf(entry.east().below()) : front(mirror);
            if (!clear(maze, target, player) || !move(maze, target, Direction.EAST.toYRot(), player)) return false;
            player.setData(TRAVELLER, new Traveller(data.entry(), data.overworldBed(), time + 6_000, data.escapeReady()));
        }
        return true;
    }

    private static boolean escape(ServerPlayer player, Traveller traveller) {
        var maze = player.level();
        var home = maze.getServer().overworld();
        var config = player.getRespawnConfig();
        if (config != null) {
            var address = config.respawnData();
            if (address.dimension() == maze.dimension() && useBed(maze, address.pos(), player)) return true;
            if (address.dimension() == home.dimension() && useBed(home, address.pos(), player)) return true;
        }
        if (traveller.overworldBed().isPresent() && useBed(home, traveller.overworldBed().get(), player)) return true;
        return moveNear(home, player.adjustSpawnLocation(home, home.getRespawnData().pos()), player);
    }

    private static boolean useBed(ServerLevel level, BlockPos pos, ServerPlayer player) {
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock)) return false;
        var target = BedBlock.findStandUpPosition(EntityTypes.PLAYER, level, pos, state.getValue(BedBlock.FACING), player.getYRot());
        return target.isPresent() && clear(level, target.get(), player) && move(level, target.get(), player.getYRot(), player);
    }
}
