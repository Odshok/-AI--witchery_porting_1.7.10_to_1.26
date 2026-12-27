package com.witcheryport.worldgen;

import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import static com.witcheryport.worldgen.VillageWallPlan.Kind.GATE;

/** Terrain is sampled before any writes. Each destination column belongs to one chunk's queue. */
public final class VillageWallConstruction {
    private static final int UNKNOWN = Integer.MIN_VALUE;
    private static final int NO_SUPPORT = Integer.MIN_VALUE + 1;
    private static final int SAMPLE_BUDGET = 32;
    private static final int BUILD_BUDGET = 64;
    private static final int SEARCH_BUDGET = 128;
    private static final int CELLS_PER_CHUNK = 256;
    private static final int GUARD_SPACING = 201;
    private static final int WRITE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final List<VillageWallPlan.Column> columns;
    private final Map<Long, Integer> indices = new HashMap<>();
    private final List<ChunkPos> chunks;
    private final BlockState base;
    private final BlockState fence;
    private final BlockState stairs;
    private final BlockPos marker;
    private final int[] bottoms;
    private final int[] gateFloors;
    private final int[] tops;
    private final int[] adjustedTops;
    private final int[] built;
    private final int[] posts;
    private int sampled;
    private int shaped;
    private int finishedChunks;
    private int finishedPosts;
    private int totalPosts;
    private int sampleCursor;
    private int chunkCursor;
    private int postCursor;
    private int guardDistance;

    public VillageWallConstruction(VillageWallSelection.Job job, BlockPos marker, ValueInput input) {
        this.marker = marker;
        columns = VillageWallPlan.calculate(job.roads()).columns();
        var touched = new LinkedHashSet<ChunkPos>();
        for (int i = 0; i < columns.size(); i++) {
            var column = columns.get(i);
            int x = column.x(), z = column.z();
            indices.put(key(x, z), i);
            for (int cx = (x - 2) >> 4; cx <= (x + 2) >> 4; cx++) {
                for (int cz = (z - 2) >> 4; cz <= (z + 2) >> 4; cz++) touched.add(new ChunkPos(cx, cz));
            }
        }
        chunks = List.copyOf(touched);
        base = paletteBase(job).defaultBlockState();
        fence = paletteFence(job).defaultBlockState();
        stairs = paletteStairs(job).defaultBlockState();

        bottoms = restored(input, "Bottoms", columns.size(), UNKNOWN);
        tops = restored(input, "Tops", columns.size(), UNKNOWN);
        adjustedTops = new int[columns.size()];
        Arrays.fill(adjustedTops, UNKNOWN);
        built = restored(input, "Built", chunks.size(), 0);
        posts = restored(input, "Posts", columns.size(), 0);
        gateFloors = restored(input, "GateFloors", columns.size(), NO_SUPPORT);
        if (input != null && input.getIntArray("GateFloors").isEmpty() && Arrays.stream(built).allMatch(count -> count == 0)) {
            // Before the first write, an older checkpoint can safely resample the newer gate profiles.
            Arrays.fill(bottoms, UNKNOWN);
            Arrays.fill(tops, UNKNOWN);
            Arrays.fill(posts, 0);
        }
        for (int bottom : bottoms) if (bottom != UNKNOWN) sampled++;
        while (shaped < tops.length && tops[shaped] != UNKNOWN) shaped++;
        for (int i = 0; i < shaped; i++) {
            if (posts[i] != 0) {
                totalPosts++;
                if (posts[i] == 2) finishedPosts++;
                guardDistance = 0;
            } else if (tops[i] != NO_SUPPORT) {
                guardDistance++;
            }
        }
        for (int progress : built) if (progress == CELLS_PER_CHUNK) finishedChunks++;
    }

    private static int[] restored(ValueInput input, String key, int size, int initial) {
        int[] values = input == null ? null : input.getIntArray(key).orElse(null);
        if (values != null && values.length == size) return values;
        values = new int[size];
        Arrays.fill(values, initial);
        return values;
    }

    public void save(ValueOutput out) {
        out.putIntArray("Bottoms", bottoms.clone());
        out.putIntArray("GateFloors", gateFloors.clone());
        out.putIntArray("Tops", tops.clone());
        out.putIntArray("Built", built.clone());
        out.putIntArray("Posts", posts.clone());
    }

    public enum Progress { WAITING, CHANGED, COMPLETE }

    public record Status(int sampled, int shaped, int columns, List<ChunkPos> completedChunks, int chunks, int posts, int finishedPosts) {}

    public Status status() {
        var completed = new ArrayList<ChunkPos>(finishedChunks);
        for (int i = 0; i < chunks.size(); i++) if (built[i] == CELLS_PER_CHUNK) completed.add(chunks.get(i));
        return new Status(sampled, shaped, columns.size(), List.copyOf(completed), chunks.size(), totalPosts, finishedPosts);
    }

    public Progress tick(ServerLevel level) {
        if (sampled < columns.size()) return sample(level);
        if (shaped < columns.size()) {
            int end = Math.min(shaped + SAMPLE_BUDGET, columns.size());
            while (shaped < end) shape(level, shaped++);
            return Progress.CHANGED;
        }
        if (finishedChunks < chunks.size()) return build(level);
        return finishPosts(level);
    }

    private Progress sample(ServerLevel level) {
        int before = sampled;
        for (int scans = 0; scans < Math.min(SEARCH_BUDGET, columns.size()) && sampled - before < SAMPLE_BUDGET; scans++) {
            int index = sampleCursor;
            sampleCursor = (sampleCursor + 1) % columns.size();
            if (bottoms[index] != UNKNOWN) continue;
            var column = columns.get(index);
            int x = column.x(), z = column.z();
            int reach = column.kind() == GATE ? 2 : 1;
            if (!level.hasChunksAt(x - reach, z - reach, x + reach, z + reach)) continue;
            bottoms[index] = sampleBottom(level, x, z);
            if (column.kind() == GATE) {
                for (var direction : column.passage()) for (int step = -2; step <= 2; step++) {
                    int floor = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + step * direction.dx, z + step * direction.dz) - 1;
                    gateFloors[index] = Math.max(gateFloors[index], floor);
                }
            }
            sampled++;
        }
        return sampled == before ? Progress.WAITING : Progress.CHANGED;
    }

    private int sampleBottom(ServerLevel level, int x, int z) {
        var pos = new BlockPos.MutableBlockPos();
        for (int y = marker.getY(); y >= level.getMinY(); y--) {
            boolean supported = true;
            for (int dx = -1; dx <= 1 && supported; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    pos.set(x + dx, y, z + dz);
                    BlockState state = level.getBlockState(pos);
                    if (replaceable(state) || !state.isFaceSturdy(level, pos, Direction.UP)) {
                        supported = false;
                        break;
                    }
                }
            }
            if (supported) return Math.max(level.getMinY() - 1, y - 1);
        }
        return NO_SUPPORT;
    }

    private void shape(ServerLevel level, int index) {
        int bottom = bottoms[index];
        if (bottom == NO_SUPPORT) {
            tops[index] = NO_SUPPORT;
            return;
        }
        var column = columns.get(index);
        int near = NO_SUPPORT;
        for (var direction : VillageWallPlan.Direction.values()) {
            int neighbor = indexAt(column.x() + direction.dx, column.z() + direction.dz);
            if (neighbor >= 0 && neighbor < index) near = Math.max(near, tops[neighbor]);
        }
        int top = bottom + 9;
        if (near != NO_SUPPORT) top = near + Integer.compare(top, near);
        top = Math.min(top, level.getMaxY());
        tops[index] = top > bottom ? top : NO_SUPPORT;
        if (tops[index] != NO_SUPPORT && ++guardDistance == GUARD_SPACING) {
            posts[index] = 1;
            totalPosts++;
            guardDistance = 0;
        }
    }

    private Progress build(ServerLevel level) {
        int budget = BUILD_BUDGET;
        for (int scans = 0; scans < Math.min(SEARCH_BUDGET, chunks.size()) && budget > 0; scans++) {
            int index = chunkCursor;
            chunkCursor = (chunkCursor + 1) % chunks.size();
            if (built[index] == CELLS_PER_CHUNK) continue;
            ChunkPos pos = chunks.get(index);
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk == null) continue;
            while (budget > 0 && built[index] < CELLS_PER_CHUNK) {
                int cell = built[index]++;
                placeColumn(level, chunk, pos.getMinBlockX() + (cell >> 4), pos.getMinBlockZ() + (cell & 15));
                budget--;
            }
            if (built[index] == CELLS_PER_CHUNK) finishedChunks++;
        }
        return budget == BUILD_BUDGET ? Progress.WAITING : Progress.CHANGED;
    }

    private record Span(int bottom, int top, BlockState state) {}

    private void placeColumn(ServerLevel level, LevelChunk chunk, int x, int z) {
        var spans = new ArrayList<Span>();
        int clearance = Integer.MAX_VALUE;
        int gateIndex = indexAt(x, z);
        // The three-wide opening extends through the shoulders of the wall.
        int ceiling = level.getMaxY();
        for (int sx = x - 2; sx <= x + 2; sx++) for (int sz = z - 2; sz <= z + 2; sz++) {
            int index = indexAt(sx, sz);
            if (!isGate(index)) continue;
            for (var dir : columns.get(index).passage()) {
                if ((dir.dx == 0 && sx == x) || (dir.dz == 0 && sz == z)) {
                    clearance = Math.min(clearance, top(index, ceiling) - 3);
                }
            }
        }
        if (isGate(gateIndex) && top(gateIndex, ceiling) - 3 == clearance) {
            spans.add(new Span(clearance, clearance, gateFence(x, z, clearance, ceiling)));
        }
        // Gate trim has priority over the body of adjoining columns.
        for (Direction across : Direction.Plane.HORIZONTAL) {
            Direction travel = across.getClockWise();
            for (Direction end : List.of(travel, travel.getOpposite())) {
                int gx = x + across.getStepX() + end.getStepX();
                int gz = z + across.getStepZ() + end.getStepZ();
                int edge = indexAt(gx, gz);
                int inside = indexAt(gx + across.getStepX(), gz + across.getStepZ());
                if (isGate(edge) && isGate(inside) && columns.get(edge).passage().stream()
                        .anyMatch(dir -> Math.abs(dir.dx) == Math.abs(end.getStepX()))) {
                    int height = top(edge, ceiling) - 3;
                    spans.add(new Span(height, height, stair(across.getOpposite(), Half.TOP)));
                }
            }
        }
        for (int sx = x - 2; sx <= x + 2; sx++) for (int sz = z - 2; sz <= z + 2; sz++) {
            int index = indexAt(sx, sz);
            if (index >= 0 && tops[index] != NO_SUPPORT) addWallSpans(spans, index, x - sx, z - sz, ceiling);
        }
        if (spans.isEmpty()) return;
        int low = Math.max(level.getMinY(), spans.stream().mapToInt(Span::bottom).min().orElseThrow());
        int high = Math.min(level.getMaxY(), spans.stream().mapToInt(Span::top).max().orElseThrow());
        if (low > high) return;
        var desired = new BlockState[high - low + 1];
        for (Span span : spans) {
            int from = Math.max(low, span.bottom());
            if (span.state().is(base.getBlock()) && clearance != Integer.MAX_VALUE) from = Math.max(from, clearance + 1);
            for (int y = from; y <= Math.min(high, span.top()); y++) {
                if (desired[y - low] == null) desired[y - low] = span.state();
            }
        }
        var pos = new BlockPos.MutableBlockPos();
        for (int y = low; y <= high; y++) {
            BlockState state = desired[y - low];
            if (state == null) continue;
            pos.set(x, y, z);
            BlockState old = chunk.getBlockState(pos);
            if (replaceable(old) && !old.hasBlockEntity() && chunk.getBlockEntity(pos) == null) {
                level.setBlock(pos, state, WRITE_FLAGS);
            }
        }
    }

    private void addWallSpans(List<Span> spans, int index, int dx, int dz, int ceiling) {
        var column = columns.get(index);
        int x = column.x(), z = column.z();
        int top = top(index, ceiling);
        int ax = Math.abs(dx), az = Math.abs(dz);
        if (ax <= 1 && az <= 1) {
            if (dx == 0 && dz == 0) spans.add(new Span(top, top, base));
            if ((dx == 0 || !gateAt(x + dx, z)) && (dz == 0 || !gateAt(x, z + dz))) {
                spans.add(new Span(bottoms[index] + 1, top - 1, base));
            }
            return;
        }
        int sideX = Integer.signum(dx), sideZ = Integer.signum(dz);
        if (dx != 0 && dz != 0 && !wallAt(x + sideX, z) && !wallAt(x, z + sideZ) && !wallAt(x + sideX, z + sideZ)) {
            spans.add(new Span(top, top + 1, base));
        } else if (dz == 0 && !wallAt(x + sideX, z) && !wallAt(x + sideX, z - 1) && !wallAt(x + sideX, z + 1)) {
            spans.add(new Span(top, top, base));
            spans.add(new Span(top + 1, top + 1, stair(Direction.SOUTH, Half.BOTTOM)));
        } else if (dx == 0 && !wallAt(x, z + sideZ) && !wallAt(x - 1, z + sideZ) && !wallAt(x + 1, z + sideZ)) {
            spans.add(new Span(top, top, base));
            spans.add(new Span(top + 1, top + 1, stair(Direction.EAST, Half.BOTTOM)));
        }
    }

    private BlockState gateFence(int x, int z, int y, int ceiling) {
        BlockState result = fence;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            int index = indexAt(x + direction.getStepX(), z + direction.getStepZ());
            boolean joins = index >= 0 && tops[index] != NO_SUPPORT
                    && (isGate(index) ? top(index, ceiling) - 3 == y : top(index, ceiling) >= y && bottoms[index] < y);
            result = result.setValue(FenceBlock.PROPERTY_BY_DIRECTION.get(direction), joins);
        }
        return result;
    }

    private BlockState stair(Direction facing, Half half) {
        return stairs.setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half);
    }

    private Progress finishPosts(ServerLevel level) {
        int before = finishedPosts;
        if (finishedPosts == totalPosts) return Progress.COMPLETE;
        for (int scans = 0; scans < Math.min(SEARCH_BUDGET, columns.size()); scans++) {
            int index = postCursor;
            postCursor = (postCursor + 1) % columns.size();
            if (posts[index] == 1 && placeGuard(level, index)) {
                posts[index] = 2;
                finishedPosts++;
            }
        }
        if (finishedPosts == totalPosts) return Progress.COMPLETE;
        return before == finishedPosts ? Progress.WAITING : Progress.CHANGED;
    }

    private boolean placeGuard(ServerLevel level, int index) {
        var column = columns.get(index);
        var pos = new BlockPos(column.x(), top(index, level.getMaxY()) + 1, column.z());
        if (pos.getY() + 1 > level.getMaxY()) return true;
        if (!level.isPositionEntityTicking(pos)) return false;
        UUID id = guardId(level, marker, index);
        if (level.getEntity(id) != null) return true;
        if (!level.getBlockState(pos.below()).is(base.getBlock()) || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) return true;
        var guard = WitcheryEntities.VILLAGEGUARD.get().create(level, EntitySpawnReason.STRUCTURE);
        if (guard == null) return true;
        guard.setUUID(id);
        guard.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        if (!level.noCollision(guard) || !level.getEntities(guard, guard.getBoundingBox()).isEmpty()) return true;
        guard.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);
        guard.setPersistenceRequired();
        level.addFreshEntity(guard);
        return true;
    }

    static UUID guardId(ServerLevel level, BlockPos marker, int column) {
        return UUID.nameUUIDFromBytes(("witchery:village_wall/" + level.dimension().identifier() + "/" + marker.asLong()
                + "/" + column).getBytes(StandardCharsets.UTF_8));
    }

    static Block paletteBase(VillageWallSelection.Job job) {
        return desert(job) ? Blocks.CUT_SANDSTONE : snowy(job) ? Blocks.SNOW_BLOCK : Blocks.STONE_BRICKS;
    }

    static Block paletteFence(VillageWallSelection.Job job) {
        return snowy(job) && !desert(job) ? WitcheryBlocks.ALL.get("icefence").get() : Blocks.OAK_FENCE;
    }

    static Block paletteStairs(VillageWallSelection.Job job) {
        return desert(job) ? Blocks.SANDSTONE_STAIRS : snowy(job) ? WitcheryBlocks.ALL.get("snowstairs").get() : Blocks.STONE_BRICK_STAIRS;
    }

    private static boolean desert(VillageWallSelection.Job job) {
        return job.type().equals("desert") || job.biome().equals("minecraft:desert");
    }

    private static boolean snowy(VillageWallSelection.Job job) {
        return job.type().equals("snowy") || job.biome().equals("minecraft:snowy_plains")
                || job.biome().equals("minecraft:snowy_taiga") || job.biome().equals("minecraft:ice_spikes");
    }

    private boolean isGate(int index) {
        return index >= 0 && tops[index] != NO_SUPPORT && columns.get(index).kind() == GATE;
    }

    private int top(int index, int ceiling) {
        if (adjustedTops[index] != UNKNOWN) return adjustedTops[index];
        var column = columns.get(index);
        int result = tops[index];
        for (var axis : List.of(VillageWallPlan.Direction.EAST, VillageWallPlan.Direction.SOUTH)) {
            for (int delta = -2; delta <= 2; delta++) {
                int near = indexAt(column.x() + delta * axis.dx, column.z() + delta * axis.dz);
                if (!isGate(near) || gateFloors[near] == NO_SUPPORT) continue;
                var gate = columns.get(near);
                if (gate.passage().stream().anyMatch(direction -> direction.dx * axis.dx + direction.dz * axis.dz == 0)) {
                    int rise = isGate(index) ? 6 : 6 - Math.abs(delta);
                    result = Math.max(result, gateFloors[near] + rise);
                }
            }
        }
        adjustedTops[index] = Math.min(result, ceiling);
        return adjustedTops[index];
    }

    private boolean gateAt(int x, int z) { return isGate(indexAt(x, z)); }
    private boolean wallAt(int x, int z) { return indexAt(x, z) >= 0; }
    private int indexAt(int x, int z) { return indices.getOrDefault(key(x, z), -1); }
    private static long key(int x, int z) { return BlockPos.asLong(x, 0, z); }

    private static boolean replaceable(BlockState state) {
        return state.canBeReplaced() || state.is(Blocks.WATER) || state.is(Blocks.LAVA)
                || state.is(BlockTags.LEAVES) && !state.getOptionalValue(LeavesBlock.PERSISTENT).orElse(true);
    }
}
