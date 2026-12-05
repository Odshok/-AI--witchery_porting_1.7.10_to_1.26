package com.witcheryport.ritual;

import com.witcheryport.block.GlyphBlock;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The layout of a ritual circle: three rings of glyphs (16, 28 and 40) around the circle block. A configuration packs the
 * glyph kind of each ring into three bits (0 none or mixed, 1 ritual, 2 otherwhere, 3 infernal; small ring lowest), the form a
 * circle talisman remembers.
 */
public final class CircleConfig {
    /** Row is the Z offset (north first), column the X offset; the digits 1, 2, 3 are the small, middle and large ring. */
    public static final String[] PATTERN = {
            ".................", ".....3333333.....", "....3.......3....", "...3..22222..3...", "..3..2.....2..3..", ".3..2..111..2..3.", ".3.2..1...1..2.3.", ".3.2.1.....1.2.3.",
            ".3.2.1.....1.2.3.", ".3.2.1.....1.2.3.", ".3.2..1...1..2.3.", ".3..2..111..2..3.", "..3..2.....2..3..", "...3..22222..3...", "....3.......3....", ".....3333333.....",
            "................." };

    private static final String[] KINDS = { "", "circleglyphritual", "circleglyphotherwhere", "circleglyphinfernal" };

    private CircleConfig() {
    }

    private static int kindOf(BlockState state) {
        for (int kind = 1; kind <= 3; kind++) {
            if (state.is(WitcheryBlocks.ALL.get(KINDS[kind]).get())) {
                return kind;
            }
        }
        return 0;
    }

    /** Reads the circle around {@code centre}: a ring that holds glyphs of exactly one kind (and no gaps) counts as that kind. */
    public static int read(ServerLevel level, BlockPos centre) {
        int[] kind = new int[4];
        int[] seen = new int[4];
        int[] total = new int[4];
        boolean[] mixed = new boolean[4];
        for (int row = 0; row < 17; row++) {
            for (int col = 0; col < 17; col++) {
                char c = PATTERN[row].charAt(col);
                if (c == '.') {
                    continue;
                }
                int ring = c - '0';
                total[ring]++;
                int found = kindOf(level.getBlockState(centre.offset(col - 8, 0, row - 8)));
                if (found == 0) {
                    continue;
                }
                seen[ring]++;
                if (kind[ring] == 0) {
                    kind[ring] = found;
                } else if (kind[ring] != found) {
                    mixed[ring] = true;
                }
            }
        }
        int config = 0;
        for (int ring = 1; ring <= 3; ring++) {
            if (seen[ring] == total[ring] && !mixed[ring]) {
                config |= kind[ring] << ((ring - 1) * 3);
            }
        }
        return config;
    }

    public static int ringKind(int config, int ring) {
        return config >> ((ring - 1) * 3) & 7;
    }

    /** Draws the circle block and the rings of a configuration around {@code centre}. */
    public static void draw(ServerLevel level, BlockPos centre, int config) {
        for (int row = 0; row < 17; row++) {
            for (int col = 0; col < 17; col++) {
                char c = PATTERN[row].charAt(col);
                if (c == '.') {
                    continue;
                }
                int kind = ringKind(config, c - '0');
                if (kind >= 1 && kind <= 3) {
                    BlockPos at = centre.offset(col - 8, 0, row - 8);
                    BlockState current = level.getBlockState(at);
                    if (current.isAir() || current.canBeReplaced() || current.getBlock() instanceof GlyphBlock) {
                        Block glyph = WitcheryBlocks.ALL.get(KINDS[kind]).get();
                        level.setBlock(at, ((GlyphBlock) glyph).randomVariant(level.getRandom()), 3);
                    }
                }
            }
        }
        level.setBlock(centre, WitcheryBlocks.ALL.get("circle").get().defaultBlockState(), 3);
    }

    /** Turns every glyph of one ring (1 small, 2 middle, 3 large) into another kind, keeping the glyph variants random. */
    public static void convertRing(ServerLevel level, BlockPos centre, int ring, int kind) {
        Block glyph = WitcheryBlocks.ALL.get(KINDS[kind]).get();
        for (int row = 0; row < 17; row++) {
            for (int col = 0; col < 17; col++) {
                if (PATTERN[row].charAt(col) - '0' == ring) {
                    BlockPos at = centre.offset(col - 8, 0, row - 8);
                    BlockState current = level.getBlockState(at);
                    if (current.getBlock() instanceof GlyphBlock && !current.is(glyph)) {
                        level.setBlock(at, ((GlyphBlock) glyph).randomVariant(level.getRandom()), 3);
                    }
                }
            }
        }
    }
}
