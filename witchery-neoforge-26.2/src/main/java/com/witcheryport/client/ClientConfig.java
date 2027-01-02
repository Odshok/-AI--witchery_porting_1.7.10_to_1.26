package com.witcheryport.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Local display preferences. The server never uses these values to resolve a gesture or an effect. */
public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.push("display");
    }

    public static final ModConfigSpec.BooleanValue GUI_ON_LEFT = BUILDER
            .comment("Place Witchery's status bars on the left of the hotbar.")
            .define("guiOnLeft", false);
    public static final ModConfigSpec.IntValue BRANCH_GLYPH_SET = BUILDER
            .comment("Glyph set used while drawing a branch gesture.")
            .defineInRange("branchGlyphSet", 0, 0, 1);
    public static final ModConfigSpec.BooleanValue RENDER_3D_GLINT_EFFECT = BUILDER
            .comment("Show glint on held and placed Witchery weapons and branches.")
            .define("render3dGlintEffect", true);
    public static final ModConfigSpec.BooleanValue RENDER_HUNTSMAN_GLINT_EFFECT = BUILDER
            .comment("Show the magical sheen on the Horned Huntsman, Mog and Gulg.")
            .define("renderHuntsmanGlintEffect", false);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {}
}
