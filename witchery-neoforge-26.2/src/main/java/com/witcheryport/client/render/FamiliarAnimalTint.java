package com.witcheryport.client.render;

import net.minecraft.util.ARGB;

/** Dye variants used by both familiar animals, in DyeColor ID order. */
final class FamiliarAnimalTint {
    private static final int[] DYES = {
            0xFFFFFF, 0xD98033, 0xB34DD9, 0x6699D9, 0xE6E633, 0x80CC1A, 0xF280A6, 0x4D4D4D,
            0x999999, 0x4D8099, 0x8040B3, 0x334DB3, 0x664D33, 0x668033, 0x993333, 0x1A1A1A
    };

    private FamiliarAnimalTint() {
    }

    static int owl(int variant) {
        if (variant == 0) {
            return -1;
        }
        int dye = DYES[variant];
        return ARGB.color(106 + ARGB.red(dye) * 40 / 255, 80 + ARGB.green(dye) * 40 / 255, 62 + ARGB.blue(dye) * 40 / 255);
    }

    static int toad(int variant) {
        if (variant == 0) {
            return -1;
        }
        int dye = DYES[variant];
        return ARGB.color(ARGB.red(dye) + 17, ARGB.green(dye) + 13, ARGB.blue(dye) + 10);
    }
}
