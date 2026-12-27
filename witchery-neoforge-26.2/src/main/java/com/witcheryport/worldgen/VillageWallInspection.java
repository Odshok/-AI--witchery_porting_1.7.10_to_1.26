package com.witcheryport.worldgen;

import com.witcheryport.block.entity.WallGeneratorBlockEntity;
import com.witcheryport.entity.VillageGuard;
import com.witcheryport.registry.WitcheryBlocks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

/** Surveys the generated world and checkpoints the test across a full server restart. */
public final class VillageWallInspection {
    private VillageWallInspection() {}

    public static int run(CommandSourceStack source, String mode) {
        try {
            var village = findVillage(source);
            say(source, village.description());
            if (mode.equals("inspect")) return 1;
            if (village.piece == null) {
                check(mode.equals("verify"), "checkpoint requires a village with a wall");
                village.verifyControl(source);
                return 1;
            }
            if (mode.equals("save")) village.saveCheckpoint(source);
            else if (mode.equals("resume")) village.resumeCheckpoint(source);
            else say(source, "Village wall verify PASSED " + village.verify());
            return 1;
        } catch (IOException | RuntimeException error) {
            source.sendFailure(Component.literal("Village wall " + mode + " FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static Site findVillage(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        ChunkPos origin = ChunkPos.containing(BlockPos.containing(source.getPosition()));
        LevelChunk chunk = level.getChunkSource().getChunkNow(origin.x(), origin.z());
        check(chunk != null, "load village start chunk " + origin);
        var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for (var entry : chunk.getAllStarts().entrySet()) {
            String type = VillageWallSelection.typeFor(registry.getKey(entry.getKey()));
            if (!type.isEmpty() && entry.getValue().isValid()) return new Site(level, entry.getValue(), origin, type);
        }
        throw new IllegalStateException("no ordinary village structure start in " + origin);
    }

    private record Survey(long hash, int count) {
        @Override public String toString() { return count + "/" + Long.toUnsignedString(hash, 16); }
    }

    private record Result(Survey wall, Survey buildings, List<String> gates, List<String> posts, List<String> uuids) {
        String layout() { return "wall=" + wall + " buildings=" + buildings + " gates=" + gates + " posts=" + posts; }
        @Override public String toString() { return layout() + " guards=" + uuids.size() + " UUIDs=" + uuids; }
    }

    private static final class Site {
        private final ServerLevel level;
        private final StructureStart start;
        private final ChunkPos origin;
        private final String type;
        private final VillageWallSelection.Piece piece;
        private final VillageWallPlan plan;
        private final Map<ChunkPos, Set<BlockPos>> columnsByChunk = new LinkedHashMap<>();
        private final BlockPos min;
        private final BlockPos max;

        Site(ServerLevel level, StructureStart start, ChunkPos origin, String type) {
            this.level = level;
            this.start = start;
            this.origin = origin;
            this.type = type;
            var pieces = start.getPieces().stream().filter(VillageWallSelection.Piece.class::isInstance)
                    .map(VillageWallSelection.Piece.class::cast).toList();
            check(pieces.size() <= 1, "duplicate service pieces in " + origin);
            piece = pieces.isEmpty() ? null : pieces.getFirst();
            plan = VillageWallPlan.calculate(piece == null ? List.of() : piece.job().roads());
            var bounds = start.getBoundingBox();
            int minX = bounds.minX(), maxX = bounds.maxX(), minZ = bounds.minZ(), maxZ = bounds.maxZ();
            for (var column : plan.columns()) {
                minX = Math.min(minX, column.x() - 2);
                maxX = Math.max(maxX, column.x() + 2);
                minZ = Math.min(minZ, column.z() - 2);
                maxZ = Math.max(maxZ, column.z() + 2);
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    var pos = new BlockPos(column.x() + dx, 0, column.z() + dz);
                    columnsByChunk.computeIfAbsent(ChunkPos.containing(pos), ignored -> new LinkedHashSet<>()).add(pos);
                }
            }
            min = new BlockPos(minX, bounds.minY(), minZ);
            max = new BlockPos(maxX, bounds.maxY(), maxZ);
        }

        String description() {
            String info = "seed=" + level.getSeed() + " village=" + type + " start=" + origin.x() + "," + origin.z()
                    + " load=" + min.getX() + " " + min.getZ() + " " + max.getX() + " " + max.getZ();
            if (piece == null) return info + " wall=none";
            BlockPos marker = piece.marker();
            LevelChunk chunk = loadedChunk(ChunkPos.containing(marker));
            BlockEntity entity = chunk == null ? null : chunk.getBlockEntity(marker);
            String state = chunk == null ? "marker chunk unloaded" : "marker absent";
            if (entity instanceof WallGeneratorBlockEntity generator) {
                var p = generator.progress();
                state = p == null ? generator.status() + " activeDelayRemaining=" + Math.max(0, 41 - generator.activeTicks())
                        : "sampled=" + p.sampled() + "/" + p.columns() + " shaped=" + p.shaped() + "/" + p.columns()
                                + " builtChunks=" + p.completedChunks().size() + "/" + p.chunks() + " posts=" + p.finishedPosts() + "/" + p.posts();
            }
            return info + " center=" + piece.job().village().toShortString() + " biome=" + piece.job().biome()
                    + " marker=" + marker.getX() + " " + marker.getY() + " " + marker.getZ() + " columns=" + plan.columns().size()
                    + " chunks=" + columnsByChunk.size() + " loaded=" + columnsByChunk.keySet().stream().filter(c -> loadedChunk(c) != null).count()
                    + " gateMouths=" + plan.gateCandidates().stream().filter(VillageWallPlan.GateCandidate::accepted).count() + " delay=41 " + state;
        }

        void verifyControl(CommandSourceStack source) {
            requireLoaded();
            check(noServiceBlocks(), "unexpected service block in village without a wall");
            Survey buildings = buildings();
            check(buildings.count() > 0, "no village doors or containers found");
            say(source, "Village wall verify PASSED control wall=none buildings=" + buildings);
        }

        Result verify() {
            requireLoaded();
            check(noServiceBlocks(), "construction is still active or a service block remains");
            Survey wall = survey(columnsByChunk.keySet());
            check(wall.count() >= plan.columns().size(), "expected wall courses at " + piece.marker().toShortString() + ", found " + wall.count() + " palette blocks");
            var gates = inspectGates();
            Survey buildings = buildings();
            check(buildings.count() > 0, "no village doors or containers found");
            var posts = new ArrayList<String>();
            var ids = new ArrayList<String>();
            var expected = new HashMap<UUID, VillageWallPlan.Column>();
            for (int i = 0; i < plan.columns().size(); i++) expected.put(VillageWallConstruction.guardId(level, piece.marker(), i), plan.columns().get(i));
            for (ChunkPos chunk : columnsByChunk.keySet()) check(level.areEntitiesLoaded(chunk.pack()), "wait for entity loading at " + chunk);
            var guards = level.getEntitiesOfClass(VillageGuard.class, new AABB(min.getX(), level.getMinY(), min.getZ(),
                    max.getX() + 1, level.getMaxY() + 1, max.getZ() + 1).inflate(33, 0, 33));
            for (VillageGuard guard : guards) {
                var column = expected.get(guard.getUUID());
                if (column == null) continue;
                var home = guard.getHomePosition();
                check(guard.isAlive() && guard.hasHome() && guard.isPersistenceRequired() && home.getX() == column.x() && home.getZ() == column.z(),
                        "wall guard missing home or persistence at " + home.toShortString());
                check(guards.stream().filter(other -> other.hasHome() && home.equals(other.getHomePosition())).count() == 1, "duplicate guard at " + home.toShortString());
                posts.add(home.toShortString());
                ids.add(guard.getUUID().toString());
            }
            return new Result(wall, buildings, gates, posts.stream().sorted().toList(), ids.stream().sorted().toList());
        }

        private List<String> inspectGates() {
            var gates = new ArrayList<String>();
            for (var gate : plan.gateCandidates()) {
                if (!gate.accepted()) continue;
                int clear = 0;
                for (int lane = -1; lane <= 1; lane++) {
                    int x = gate.x() + lane * gate.outward().dz;
                    int z = gate.z() - lane * gate.outward().dx;
                    var pos = new BlockPos.MutableBlockPos();
                    for (int y = level.getMaxY() - 1; y >= level.getMinY() + 2; y--) {
                        pos.set(x, y, z);
                        if (!level.getBlockState(pos).is(VillageWallConstruction.paletteFence(piece.job()))
                                || !level.getBlockState(pos.above()).is(VillageWallConstruction.paletteBase(piece.job()))) continue;
                        boolean passable = true;
                        for (int distance = -2; distance <= 2; distance++) {
                            pos.set(x + distance * gate.outward().dx, y - 2, z + distance * gate.outward().dz);
                            passable &= level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                                    && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
                        }
                        if (passable) clear++;
                        break;
                    }
                }
                gates.add(gate.x() + "," + gate.z() + "/" + gate.outward() + ":" + clear);
            }
            check(gates.stream().noneMatch(gate -> gate.endsWith(":0")), "blocked gate " + gates);
            return List.copyOf(gates);
        }

        private Survey buildings() {
            long hash = 1;
            int count = 0;
            for (var structurePiece : start.getPieces()) {
                if (!(structurePiece instanceof PoolElementStructurePiece pool)) continue;
                String template = VillageHutSelfTest.location(pool);
                if (template.contains("/streets/") || template.contains("/decor/")) continue;
                var box = pool.getBoundingBox();
                for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                    var state = level.getBlockState(pos);
                    if (!(state.getBlock() instanceof DoorBlock)
                            && !(state.hasBlockEntity() && level.getBlockEntity(pos) instanceof net.minecraft.world.Container)) continue;
                    hash = hash * 31 + pos.asLong();
                    // Doors can be opened by villagers. Compare identity and location.
                    hash = hash * 31 + state.getBlock().toString().hashCode();
                    count++;
                }
            }
            return new Survey(hash, count);
        }

        private Survey survey(Set<ChunkPos> chunks) {
            long hash = 1;
            int count = 0;
            var base = VillageWallConstruction.paletteBase(piece.job());
            var fence = VillageWallConstruction.paletteFence(piece.job());
            var stairs = VillageWallConstruction.paletteStairs(piece.job());
            var pos = new BlockPos.MutableBlockPos();
            int ceiling = level.getMaxY();
            for (var entry : columnsByChunk.entrySet()) {
                if (!chunks.contains(entry.getKey())) continue;
                var chunk = loadedChunk(entry.getKey());
                check(chunk != null, "load survey chunk " + entry.getKey());
                for (BlockPos column : entry.getValue()) for (int y = level.getMinY(); y <= ceiling; y++) {
                    pos.set(column.getX(), y, column.getZ());
                    var state = chunk.getBlockState(pos);
                    if (!state.is(base) && !state.is(fence) && !state.is(stairs)) continue;
                    hash = (hash * 31 + pos.asLong()) * 31 + state.toString().hashCode();
                    count++;
                }
            }
            return new Survey(hash, count);
        }

        private boolean noServiceBlocks() {
            var marker = WitcheryBlocks.ALL.get("wallgen").get();
            for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                var chunk = loadedChunk(new ChunkPos(cx, cz));
                for (var section : chunk.getSections()) if (section.maybeHas(state -> state.is(marker))) {
                    for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                        if (section.getBlockState(x, y, z).is(marker)) return false;
                    }
                }
            }
            return true;
        }

        private void saveCheckpoint(CommandSourceStack source) throws IOException {
            requireLoaded();
            var generator = generator();
            var progress = generator == null ? null : generator.progress();
            check(progress != null && !progress.completedChunks().isEmpty() && progress.completedChunks().size() < progress.chunks(),
                    "save between completed chunks while the marker is still building");
            Set<ChunkPos> complete = Set.copyOf(progress.completedChunks());
            var data = new Properties();
            data.setProperty("job", jobIdentity());
            data.setProperty("chunks", String.join(" ", complete.stream().map(c -> c.x() + ":" + c.z()).sorted().toList()));
            data.setProperty("partial", survey(complete).toString());
            data.setProperty("buildings", buildings().toString());
            writeCheckpoint(data);
            say(source, "Village wall save PASSED completedChunks=" + complete.size() + "/" + progress.chunks() + " partial=" + data.getProperty("partial"));
        }

        private void resumeCheckpoint(CommandSourceStack source) throws IOException {
            requireLoaded();
            var data = new Properties();
            try (var reader = Files.newBufferedReader(checkpoint())) { data.load(reader); }
            check(jobIdentity().equals(data.getProperty("job")), "checkpoint belongs to a different seed or wall job");
            check(buildings().toString().equals(data.getProperty("buildings")), "village doors or containers changed");
            Set<ChunkPos> complete = new LinkedHashSet<>();
            for (String pair : data.getProperty("chunks").split(" ")) {
                String[] xy = pair.split(":");
                complete.add(new ChunkPos(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])));
            }
            check(survey(complete).toString().equals(data.getProperty("partial")), "a previously completed wall section changed");
            var generator = generator();
            if (generator != null) {
                var progress = generator.progress();
                check(progress != null && progress.completedChunks().containsAll(complete), "completed chunk queue was lost on reload");
                say(source, "Village wall resume READY persistedChunks=" + complete.size() + " completedChunks=" + progress.completedChunks().size());
                return;
            }
            String result = verify().toString();
            if (data.containsKey("finished")) check(result.equals(data.getProperty("finished")), "wall, gates or guard UUIDs changed after completion");
            else {
                data.setProperty("finished", result);
                writeCheckpoint(data);
            }
            say(source, "Village wall resume PASSED " + result);
        }

        private WallGeneratorBlockEntity generator() {
            return level.getBlockEntity(piece.marker()) instanceof WallGeneratorBlockEntity entity ? entity : null;
        }

        private String jobIdentity() {
            return level.getSeed() + "/" + origin.x() + "/" + origin.z() + "/" + piece.marker().toShortString() + "/" + piece.job();
        }

        private Path checkpoint() {
            String dimension = level.dimension().identifier().toString().replace(':', '_').replace('/', '_');
            return level.getServer().getWorldPath(LevelResource.ROOT).resolve("witchery-wall-selftest-" + dimension + "-" + origin.x() + "-" + origin.z() + ".properties");
        }

        private void writeCheckpoint(Properties data) throws IOException {
            Path file = checkpoint();
            Path temporary = Files.createTempFile(file.getParent(), "witchery-wall-selftest-", ".tmp");
            try {
                try (var writer = Files.newBufferedWriter(temporary)) { data.store(writer, "Witchery village wall selftest"); }
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }

        private void requireLoaded() {
            check(level.hasChunksAt(min, max), "load all survey chunks in " + min.toShortString() + " through " + max.toShortString());
        }

        private LevelChunk loadedChunk(ChunkPos pos) { return level.getChunkSource().getChunkNow(pos.x(), pos.z()); }
    }

    private static void say(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), true);
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new IllegalStateException(reason);
    }
}
