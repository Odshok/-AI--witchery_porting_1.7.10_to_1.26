package com.witcheryport.worldgen;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** A bounded, world-independent footprint for a procedural village enclosure. */
public final class VillageWallPlan {
    private static final int MAX_SIDE = 2048;
    private static final long MAX_CELLS = 1_048_576;
    private static final int MAX_ROADS = 512;

    public record Road(int minX, int minZ, int maxX, int maxZ) {
        public static final com.mojang.serialization.Codec<Road> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                com.mojang.serialization.Codec.INT.fieldOf("minX").forGetter(Road::minX),
                com.mojang.serialization.Codec.INT.fieldOf("minZ").forGetter(Road::minZ),
                com.mojang.serialization.Codec.INT.fieldOf("maxX").forGetter(Road::maxX),
                com.mojang.serialization.Codec.INT.fieldOf("maxZ").forGetter(Road::maxZ)).apply(i, Road::new));
        public Road {
            if (minX > maxX || minZ > maxZ) throw new IllegalArgumentException("Inverted road bounds");
        }
    }

    public enum Direction {
        NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);
        public final int dx, dz;
        Direction(int dx, int dz) { this.dx = dx; this.dz = dz; }
    }
    public enum Kind { EMPTY, INTERIOR, WALL, GATE }
    private static final Kind[] KINDS = Kind.values();
    /** Road-end midpoint, outward travel direction, and whether it forms a supported opening. */
    public record GateCandidate(int x, int z, Direction outward, boolean accepted) {}
    public record Column(int x, int z, Kind kind, Set<Direction> outside, Set<Direction> neighbors,
                         Set<Direction> passage) {
        public Column {
            outside = Set.copyOf(outside);
            neighbors = Set.copyOf(neighbors);
            passage = Set.copyOf(passage);
        }
    }
    private record Plot(long minX, long minZ, long maxX, long maxZ, boolean eastWest) {}
    private record Mouth(int x, int z, Direction outward) {}

    private final int originX, originZ, width, depth;
    private final byte[] cells;
    private final List<Column> columns;
    private final List<GateCandidate> gateCandidates;

    private VillageWallPlan(int originX, int originZ, int width, int depth, byte[] cells, List<Column> columns, List<GateCandidate> gateCandidates) {
        this.originX = originX;
        this.originZ = originZ;
        this.width = width;
        this.depth = depth;
        this.cells = cells;
        this.columns = List.copyOf(columns);
        this.gateCandidates = List.copyOf(gateCandidates);
    }

    public List<Column> columns() { return columns; }
    public List<GateCandidate> gateCandidates() { return gateCandidates; }
    public Kind kindAt(int x, int z) {
        long i = (long)x - originX, j = (long)z - originZ;
        return i < 0 || j < 0 || i >= width || j >= depth ? Kind.EMPTY : KINDS[cells[(int)i * depth + (int)j]];
    }

    public static VillageWallPlan calculate(List<Road> roads) {
        if (roads.isEmpty()) return new VillageWallPlan(0, 0, 0, 0, new byte[0], List.of(), List.of());
        if (roads.size() > MAX_ROADS) throw new IllegalArgumentException("Too many road pieces");
        var plots = new ArrayList<Plot>();
        long minX = Long.MAX_VALUE, minZ = Long.MAX_VALUE, maxX = Long.MIN_VALUE, maxZ = Long.MIN_VALUE;
        for (Road road : roads) {
            boolean ew = (long)road.maxX - road.minX > (long)road.maxZ - road.minZ;
            int dx = ew ? 7 : 20, dz = ew ? 20 : 7;
            var plot = new Plot((long)road.minX - dx, (long)road.minZ - dz,
                    (long)road.maxX + dx, (long)road.maxZ + dz, ew);
            plots.add(plot);
            minX = Math.min(minX, plot.minX - 1); minZ = Math.min(minZ, plot.minZ - 1);
            maxX = Math.max(maxX, plot.maxX + 1); maxZ = Math.max(maxZ, plot.maxZ + 1);
        }
        long w = maxX - minX + 1, d = maxZ - minZ + 1;
        if (minX < Integer.MIN_VALUE || minZ < Integer.MIN_VALUE || maxX > Integer.MAX_VALUE || maxZ > Integer.MAX_VALUE
                || w > MAX_SIDE || d > MAX_SIDE || w * d > MAX_CELLS)
            throw new IllegalArgumentException("Village footprint is too large or outside integer coordinates");
        int width = (int)w, depth = (int)d;
        boolean[] occupied = new boolean[width * depth];
        var mouths = new ArrayList<Mouth>();
        for (Plot plot : plots) {
            int x0 = (int)(plot.minX - minX), x1 = (int)(plot.maxX - minX);
            int z0 = (int)(plot.minZ - minZ), z1 = (int)(plot.maxZ - minZ);
            for (int x = x0; x <= x1; x++) java.util.Arrays.fill(occupied, x * depth + z0, x * depth + z1 + 1, true);
            // Preserve the lower-biased legacy road midpoint (including even widths).
            int cx = x0 + (x1 - x0 + 1) / 2 - 1, cz = z0 + (z1 - z0 + 1) / 2 - 1;
            if (plot.eastWest) {
                mouths.add(new Mouth(x0, cz, Direction.WEST)); mouths.add(new Mouth(x1, cz, Direction.EAST));
            } else {
                mouths.add(new Mouth(cx, z0, Direction.NORTH)); mouths.add(new Mouth(cx, z1, Direction.SOUTH));
            }
        }
        // Bridge short axial breaks on the original union, independently of input order.
        boolean[] joined = occupied.clone();
        for (int x = 1; x < width - 1; x++) for (int z = 1; z < depth - 1; z++) {
            if (!occupied[x * depth + z]) continue;
            for (Direction dir : List.of(Direction.EAST, Direction.SOUTH)) {
                for (int distance = 1; distance < 7; distance++) {
                    int nx = x + dir.dx * distance, nz = z + dir.dz * distance;
                    if (nx >= width - 1 || nz >= depth - 1) break;
                    if (!occupied[nx * depth + nz]) continue;
                    for (int p = 1; p < distance; p++) joined[(x + dir.dx * p) * depth + z + dir.dz * p] = true;
                    break;
                }
            }
        }
        byte[] kinds = new byte[joined.length];
        for (int x = 1; x < width - 1; x++) for (int z = 1; z < depth - 1; z++) {
            if (!joined[x * depth + z]) continue;
            boolean edge = false;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                if (!joined[(x + dx) * depth + z + dz]) edge = true;
            kinds[x * depth + z] = (byte)(edge ? Kind.WALL.ordinal() : Kind.INTERIOR.ordinal());
        }
        // A whole three-column opening must be exposed and supported by its wall on both sides.
        byte[] passages = new byte[kinds.length];
        var candidates = new ArrayList<GateCandidate>();
        mouths = new ArrayList<>(mouths.stream().distinct().sorted(java.util.Comparator.comparingInt(Mouth::x)
                .thenComparingInt(Mouth::z).thenComparing(Mouth::outward)).toList());
        for (Mouth mouth : mouths) {
            Direction dir = mouth.outward;
            int tx = dir.dz, tz = dir.dx;
            boolean valid = true;
            for (int s : new int[]{-4, -1, 0, 1, 4}) {
                int x = mouth.x + tx * s, z = mouth.z + tz * s;
                if (x < 1 || z < 1 || x >= width - 1 || z >= depth - 1 ||
                        kinds[x * depth + z] != Kind.WALL.ordinal() || joined[(x + dir.dx) * depth + z + dir.dz]) {
                    valid = false; break;
                }
            }
            candidates.add(new GateCandidate((int)(minX + mouth.x), (int)(minZ + mouth.z), dir, valid));
            if (valid) for (int s = -1; s <= 1; s++)
                passages[(mouth.x + tx * s) * depth + mouth.z + tz * s] |= (byte)(1 << dir.ordinal());
        }
        for (int i = 0; i < kinds.length; i++) if (passages[i] != 0) kinds[i] = (byte)Kind.GATE.ordinal();
        var columns = new ArrayList<Column>();
        for (int x = 1; x < width - 1; x++) for (int z = 1; z < depth - 1; z++) {
            int index = x * depth + z;
            if (kinds[index] < Kind.WALL.ordinal()) continue;
            var outside = EnumSet.noneOf(Direction.class);
            var neighbors = EnumSet.noneOf(Direction.class);
            var passage = EnumSet.noneOf(Direction.class);
            for (Direction dir : Direction.values()) {
                int near = (x + dir.dx) * depth + z + dir.dz;
                if (!joined[near]) outside.add(dir);
                if (kinds[near] >= Kind.WALL.ordinal()) neighbors.add(dir);
                if ((passages[index] & (1 << dir.ordinal())) != 0) passage.add(dir);
            }
            columns.add(new Column((int)(minX + x), (int)(minZ + z), KINDS[kinds[index]], outside, neighbors, passage));
        }
        return new VillageWallPlan((int)minX, (int)minZ, width, depth, kinds, columns, candidates);
    }
}
