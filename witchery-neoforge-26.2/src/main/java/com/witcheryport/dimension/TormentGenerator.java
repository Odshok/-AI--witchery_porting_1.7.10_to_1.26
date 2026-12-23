package com.witcheryport.dimension;

import java.util.ArrayDeque;
import java.util.Random;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

/** GenerateMaze on a void base. Each worker reconstructs the same layout and writes only its own chunk. */
public final class TormentGenerator extends FlatLevelSource {
    public static final MapCodec<TormentGenerator> CODEC = FlatLevelGeneratorSettings.CODEC.fieldOf("settings")
            .xmap(TormentGenerator::new, TormentGenerator::settings);
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, com.witcheryport.Witchery.MODID);

    static {
        GENERATORS.register("torment", () -> CODEC);
    }
    static final int FLOORS = 6;
    private static final int SIZE = 31;
    private static final int WIDTH = SIZE * 2 + 1;
    private static final int X0 = 8 - SIZE;
    private static final int Z0 = 6;

    public TormentGenerator(FlatLevelGeneratorSettings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    static int floorY(int slot) {
        return 10 + slot * 15;
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        var bounds = chunk.getPos();
        int left = Math.max(0, bounds.getMinBlockX() - X0);
        int right = Math.min(WIDTH - 1, bounds.getMaxBlockX() - X0);
        int front = Math.max(0, bounds.getMinBlockZ() - Z0);
        int back = Math.min(WIDTH, bounds.getMaxBlockZ() - Z0);
        if (left > right || front > back) return;
        var wall = block("force");
        var stone = block("tormentstone");
        var portal = block("tormentportal");
        var chest = block("refillingchest");
        for (int slot = 0; slot < FLOORS; slot++) {
            long seed = level.getSeed() + 0x9E3779B97F4A7C15L * (slot + 1);
            var layout = new Layout(new Random(seed));
            int y = floorY(slot);
            for (int x = left; x <= right; x++) {
                for (int z = front; z <= back; z++) {
                    var pos = new BlockPos(X0 + x, y, Z0 + z);
                    if (!layout.open[x][z]) {
                        if (z < WIDTH) {
                            for (int h = 0; h < 6; h++) level.setBlock(pos.above(h), wall, Block.UPDATE_CLIENTS);
                        }
                        continue;
                    }
                    level.setBlock(pos.below(), stone, Block.UPDATE_CLIENTS);
                    level.setBlock(pos, layout.chests[x][z] ? chest : layout.mycelium[x][z]
                            ? Blocks.MYCELIUM.defaultBlockState() : stone, Block.UPDATE_CLIENTS);
                    level.setBlock(pos.above(5), wall, Block.UPDATE_CLIENTS);
                    if (z == WIDTH - 1 && Math.abs(x - SIZE) <= 1) {
                        level.setBlock(pos.above(), x == SIZE ? portal : stone, Block.UPDATE_CLIENTS);
                        level.setBlock(pos.above(2), x == SIZE ? portal : stone, Block.UPDATE_CLIENTS);
                        level.setBlock(pos.above(3), stone, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    private static BlockState block(String id) {
        return WitcheryBlocks.ALL.get(id).get().defaultBlockState();
    }

    private static final class Layout {
        final boolean[][] open = new boolean[WIDTH][WIDTH + 1];
        final boolean[][] chests = new boolean[WIDTH][WIDTH + 1];
        final boolean[][] mycelium = new boolean[WIDTH][WIDTH + 1];

        Layout(Random random) {
            // Randomized depth-first traversal over odd coordinates. No recursive call stack on worldgen threads.
            var stack = new ArrayDeque<Integer>();
            stack.push(WIDTH + 1);
            open[1][1] = true;
            int[] neighbors = new int[4];
            while (!stack.isEmpty()) {
                int cell = stack.peek();
                int x = cell % WIDTH;
                int z = cell / WIDTH;
                int count = 0;
                if (x > 1 && !open[x - 2][z]) neighbors[count++] = cell - 2;
                if (x < WIDTH - 2 && !open[x + 2][z]) neighbors[count++] = cell + 2;
                if (z > 1 && !open[x][z - 2]) neighbors[count++] = cell - 2 * WIDTH;
                if (z < WIDTH - 2 && !open[x][z + 2]) neighbors[count++] = cell + 2 * WIDTH;
                if (count == 0) {
                    stack.pop();
                } else {
                    int next = neighbors[random.nextInt(count)];
                    int nx = next % WIDTH;
                    int nz = next / WIDTH;
                    open[(x + nx) / 2][(z + nz) / 2] = true;
                    open[nx][nz] = true;
                    stack.push(next);
                }
            }
            room(SIZE, 4, 3, 3);
            room(SIZE, WIDTH - 4, 3, 4);
            room(SIZE, SIZE, 3, 3);
            chests[SIZE][SIZE] = true;
            for (int x : new int[]{3, WIDTH - 4}) {
                int z = SIZE + random.nextInt(11) - 5;
                room(x, z, 2, 2);
                chests[x][z] = true;
            }
            for (int x = 0; x < WIDTH; x++) {
                for (int z = 0; z <= WIDTH; z++) mycelium[x][z] = random.nextInt(100) == 0;
            }
        }

        private void room(int cx, int cz, int rx, int rz) {
            for (int x = cx - rx; x <= cx + rx; x++) {
                for (int z = cz - rz; z <= cz + rz; z++) open[x][z] = true;
            }
        }
    }
}
