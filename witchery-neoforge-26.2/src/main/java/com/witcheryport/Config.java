package com.witcheryport;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Common options; names follow the legacy witchery.cfg "general" section where an option existed there. */
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.push("general");
    }

    /** Legacy MutandisAdditionalBlocks ("witchery:glintweed,0", "tallgrass,2"): more plants Mutandis can turn into and out of. */
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MUTANDIS_ADDITIONAL_BLOCKS = BUILDER
            .comment("Block ids that Mutandis can mutate plants into (and that it can mutate further)")
            .defineListAllowEmpty("mutandisAdditionalBlocks", List.of("witchery:glintweed", "minecraft:fern"), () -> "", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue ALLOW_PLAYER_TO_PLAYER_WOLF_INFECTION = BUILDER
            .comment("A level 10 werewolf in wolfman form can pass lycanthropy to the players it mauls")
            .define("allowPlayerToPlayerWolfInfection", true);

    public static final ModConfigSpec.BooleanValue ALLOW_DEATHS_HOOD_TO_FREEZE_VICTIMS = BUILDER
            .comment("The Death hood may freeze a visible creature the wearer looks at")
            .define("allowDeathsHoodToFreezeVictims", true);

    public static final ModConfigSpec.BooleanValue RESTRICT_POPPET_SHELVES_TO_VANILLA_AND_SPIRIT_DIMENSIONS = BUILDER
            .comment("Poppets on shelves only protect their owner from shelves in the Overworld, the Nether, the End and the spirit world")
            .define("restrictPoppetShelvesToVanillaAndSpiritDimensions", true);

    public static final ModConfigSpec.IntValue PERCENTAGE_OF_PLAYERS_SLEEPING_FOR_BUFF = BUILDER
            .comment("Percentage of the players in a dimension that must be asleep for dream catchers to give their effects")
            .defineInRange("percentageOfPlayersSleepingForBuff", 100, 1, 100);

    /** Not in legacy: there the needle only found creatures the client had loaded. */
    public static final ModConfigSpec.IntValue PLAYER_COMPASS_RANGE = BUILDER
            .comment("Blocks within which a player compass finds the creature it is bound to (same dimension only)")
            .defineInRange("playerCompassRange", 512, 16, 30000000);

    static {
        BUILDER.pop();
    }

    static final ModConfigSpec SPEC = BUILDER.build();
}
