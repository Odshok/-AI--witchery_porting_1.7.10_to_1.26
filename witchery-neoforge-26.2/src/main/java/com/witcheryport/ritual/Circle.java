package com.witcheryport.ritual;

import net.minecraft.world.level.block.state.BlockState;

import com.witcheryport.registry.WitcheryBlocks;

/**
 * A ring of chalk glyphs around the circle block. Rings come in three sizes (16, 28 and 40 glyphs) and each glyph is
 * ritual (white), otherwhere (blue) or infernal (red); a ritual asks for rings with particular glyph mixes.
 */
public class Circle {
    int ritualGlyphs;
    int otherwhereGlyphs;
    int infernalGlyphs;
    final int requiredGlyphs;

    /** A ring to be filled with whatever glyphs are found. */
    public Circle(int requiredGlyphs) {
        this.requiredGlyphs = requiredGlyphs;
    }

    /** A ring a ritual asks for: this many glyphs of each kind. */
    public Circle(int ritualGlyphs, int otherwhereGlyphs, int infernalGlyphs) {
        this.requiredGlyphs = ritualGlyphs + otherwhereGlyphs + infernalGlyphs;
        this.ritualGlyphs = ritualGlyphs;
        this.otherwhereGlyphs = otherwhereGlyphs;
        this.infernalGlyphs = infernalGlyphs;
    }

    /** Counts one position of the ring if it holds a glyph. Returns true when it did. */
    public boolean addGlyph(BlockState state) {
        if (requiredGlyphs <= 0) {
            return false;
        }
        if (state.is(WitcheryBlocks.ALL.get("circleglyphritual").get())) {
            ritualGlyphs++;
            return true;
        }
        if (state.is(WitcheryBlocks.ALL.get("circleglyphotherwhere").get())) {
            otherwhereGlyphs++;
            return true;
        }
        if (state.is(WitcheryBlocks.ALL.get("circleglyphinfernal").get())) {
            infernalGlyphs++;
            return true;
        }
        return false;
    }

    public int size() { return requiredGlyphs; }
    public int white() { return ritualGlyphs; }
    public int blue() { return otherwhereGlyphs; }
    public int red() { return infernalGlyphs; }

    public boolean isComplete() {
        return requiredGlyphs == glyphCount();
    }

    private int glyphCount() {
        return ritualGlyphs + otherwhereGlyphs + infernalGlyphs;
    }

    /** True if this found ring has exactly the glyph mix of the ring a ritual wants. */
    public boolean isMatch(Circle wanted) {
        return ritualGlyphs == wanted.ritualGlyphs && otherwhereGlyphs == wanted.otherwhereGlyphs && infernalGlyphs == wanted.infernalGlyphs;
    }

    /** Radius in blocks of the area a ring of this size covers: 4, 6 or 8. */
    public int getRadius() {
        return (requiredGlyphs + 2) / 6 + 1;
    }
}
