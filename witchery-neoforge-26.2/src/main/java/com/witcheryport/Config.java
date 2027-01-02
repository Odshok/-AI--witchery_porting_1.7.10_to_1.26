package com.witcheryport;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Common options; names follow the legacy witchery.cfg "general" section where an option existed there. */
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.push("general");
    }

    public static final ModConfigSpec.IntValue WORLD_GEN_FREQUENCY = BUILDER
            .comment("Independent structure grid spacing is 8 plus this value, in chunks. Reload the world after changing it.")
            .worldRestart()
            .defineInRange("worldGenFrequency", 12, 1, 64);
    public static final ModConfigSpec.BooleanValue GENERATE_WICKER_MEN = BUILDER
            .worldRestart().define("generateWickerMen", true);
    public static final ModConfigSpec.BooleanValue GENERATE_COVENS = BUILDER
            .worldRestart().define("generateCovens", true);
    public static final ModConfigSpec.BooleanValue GENERATE_SHACKS = BUILDER
            .worldRestart().define("generateShacks", true);
    public static final ModConfigSpec.BooleanValue HOBGOBLIN_DESPAWN_BLOCK = BUILDER
            .comment("Prevent natural despawning of hobgoblins.").define("hobgoblinDespawnBlock", true);
    public static final ModConfigSpec.IntValue HOBGOBLIN_GOD_SPAWN_CHANCE = BUILDER
            .comment("Chance per five seconds at a statue with fifteen worshippers, in ten-thousandths (10 = 0.1%).")
            .defineInRange("hobgoblinGodSpawnChance", 10, 0, 100);
    public static final ModConfigSpec.BooleanValue GENERATE_HOBGOBLIN_HUTS = BUILDER
            .worldRestart().define("generateHobgoblinHuts", true);
    public static final ModConfigSpec.BooleanValue GENERATE_APOTHECARIES = BUILDER
            .worldRestart().define("generateApothecaries", true);
    public static final ModConfigSpec.BooleanValue GENERATE_BOOK_SHOPS = BUILDER
            .worldRestart().define("generateBookShops", true);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> TOWN_BOOKSHOP_ALLOWED_BOOKS = BUILDER
            .comment("Additional bookshop items. Repeated entries increase weight; missing items are skipped.")
            .defineListAllowEmpty("townBookshopAllowedBooks", List.of("minecraft:book", "witchery:ingredient_bookoven",
                    "witchery:ingredient_bookdistilling", "witchery:ingredient_bookcirclemagic", "witchery:ingredient_bookinfusions",
                    "witchery:ingredient_bookherbology", "witchery:ingredient_bookbiomes", "witchery:ingredient_bookwands",
                    "witchery:ingredient_bookburning", "witchery:bookbiomes2", "witchery:cauldronbook",
                    "Thaumcraft:ItemThaumonomicon", "TConstruct:manualBook", "TConstruct:manualBook,1",
                    "TConstruct:manualBook,2", "TConstruct:manualBook,3"), () -> "", o -> o instanceof String);
    public static final ModConfigSpec.IntValue TOWN_WALL_MODE = BUILDER
            .comment("Village wall allowance: 0 disabled, 1 random (0-1), 2 always eligible (one per village).")
            .worldRestart().defineInRange("townWallMode", 1, 0, 2);
    public static final ModConfigSpec.IntValue TOWN_WALL_WEIGHT = BUILDER
            .worldRestart().defineInRange("townWallWeight", 100, 0, 1000);
    public static final ModConfigSpec.IntValue TOWN_KEEP_MODE = BUILDER
            .comment("Village keep allowance: 0 disabled, 1 random (0–1), 2 always eligible (one per village).")
            .worldRestart().defineInRange("townKeepMode", 1, 0, 2);
    public static final ModConfigSpec.IntValue TOWN_KEEP_WEIGHT = BUILDER
            .worldRestart().defineInRange("townKeepWeight", 100, 0, 1000);
    public static final ModConfigSpec.BooleanValue GENERATE_WITCH_HUTS = BUILDER
            .worldRestart().define("generateWitchHuts", true);
    public static final ModConfigSpec.BooleanValue WORLD_GEN_IN_TWILIGHT_FOREST = BUILDER
            .worldRestart().define("worldGenInTwilightForest", true);

    /** Repeated entries are weights, as in the original StrawmanSpawnerRules. */
    public static final ModConfigSpec.ConfigValue<List<? extends String>> STRAWMAN_SPAWNER_RULES = BUILDER
            .comment("Mob ids for wicker man spawners; repeated entries increase weight. Empty lists use zombies.")
            .defineListAllowEmpty("strawmanSpawnerRules", List.of("minecraft:zombie", "minecraft:zombie", "minecraft:skeleton"), () -> "", o -> o instanceof String);

    /** Legacy MutandisAdditionalBlocks ("witchery:glintweed,0", "tallgrass,2"): more plants Mutandis can turn into and out of. */
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MUTANDIS_ADDITIONAL_BLOCKS = BUILDER
            .comment("Block ids that Mutandis can mutate plants into (and that it can mutate further)")
            .defineListAllowEmpty("mutandisAdditionalBlocks", List.of("witchery:glintweed", "minecraft:fern"), () -> "", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue ALLOW_PLAYER_TO_PLAYER_WOLF_INFECTION = BUILDER
            .comment("A level 10 werewolf in wolfman form can pass lycanthropy to the players it mauls")
            .define("allowPlayerToPlayerWolfInfection", true);

    public static final ModConfigSpec.BooleanValue ALLOW_DEATH_ITEM_RECOVERY_RITE = BUILDER
            .define("allowDeathItemRecoveryRite", true);
    public static final ModConfigSpec.BooleanValue ALLOW_STATUE_GODDESS_RECIPE = BUILDER
            .comment("Enable crafting the Statue of the Goddess. Restart the world to apply.")
            .worldRestart().define("allowStatueGoddessRecipe", false);
    public static final ModConfigSpec.BooleanValue DOUBLE_FUME_FILTER_CHANCE = BUILDER
            .comment("Filtered side funnels add 80 instead of 30 percentage points to the oven's fume chance.")
            .define("doubleFumeFilterChance", false);
    public static final ModConfigSpec.BooleanValue ALLOW_VOID_BRAMBLE_RECIPE = BUILDER
            .comment("Enable crafting void bramble. Restart the world to apply.")
            .worldRestart().define("allowVoidBrambleRecipe", true);
    public static final ModConfigSpec.BooleanValue ALLOW_BIOME_MODIFICATION_RITUALS = BUILDER
            .comment("Allow the climate change rite to change biomes.")
            .define("allowBiomeModificationRituals", true);
    public static final ModConfigSpec.IntValue RITE_OF_ECLIPSE_COOLDOWN_SECONDS = BUILDER
            .comment("Seconds between eclipses in a dimension with multiple players. Zero disables the cooldown.")
            .defineInRange("riteOfEclipseCooldownInSecs", 0, 0, 3600);
    public static final ModConfigSpec.BooleanValue RESTRICT_TAGLOCK_COLLECTION_ON_NON_PVP_SERVERS = BUILDER
            .define("restrictTaglockCollectionOnNonPVPServers", false);
    public static final ModConfigSpec.BooleanValue RESTRICT_TAGLOCK_COLLECTION_FOR_OPS = BUILDER
            .define("restrictTaglockCollectionForOPs", false);
    public static final ModConfigSpec.BooleanValue ALLOW_VAMPIRE_QUESTS = BUILDER
            .comment("Allow progression through vampire level quests.")
            .define("allowVampireQuests", true);
    public static final ModConfigSpec.BooleanValue ALLOW_VAMPIRE_RITUAL = BUILDER
            .comment("Allow summoning Elle with a goblet of chicken blood at the birth rite.")
            .define("allowVampireRitual", true);
    public static final ModConfigSpec.IntValue COVEN_WITCH_SPAWN_WEIGHT = BUILDER
            .comment("One in this many valid coven witch spawn attempts can succeed.")
            .defineInRange("covenWitchSpawnWeight", 1, 1, 1000);
    public static final ModConfigSpec.IntValue HOBGOBLIN_SPAWN_WEIGHT = BUILDER
            .comment("Relative weight of hobgoblins in natural spawn lists.")
            .defineInRange("hobgoblinSpawnWeight", 3, 1, 1000);
    public static final ModConfigSpec.BooleanValue DECURSE_DIRECTED_ENABLED = BUILDER
            .define("decurseDirectedEnabled", false);
    public static final ModConfigSpec.BooleanValue DECURSE_TELEPORT_PULL_ENABLED = BUILDER
            .define("decurseTeleportPullEnabled", false);
    public static final ModConfigSpec.IntValue DECURSE_DIRECTED_PROTECT_RADIUS = BUILDER
            .defineInRange("decurseDirectedProtectRadius", 32, 0, 128);
    public static final ModConfigSpec.IntValue DECURSE_TELEPORT_PULL_PROTECT_RADIUS = BUILDER
            .defineInRange("decurseTeleportPullProtectRadius", 32, 0, 128);

    public static final ModConfigSpec.BooleanValue RESPECT_OTHER_DEATH_CHEST_MODS = BUILDER
            .define("respectOtherDeathChestMods", true);

    public static final ModConfigSpec.IntValue SPIRIT_SPAWN_WEIGHT = BUILDER
            .comment("Ambient spawn weight of spirits in the Spirit World")
            .defineInRange("spiritSpawnWeight", 1, 1, 1000);

    public static final ModConfigSpec.DoubleValue VAMPIRE_HUNTER_SPAWN_CHANCE = BUILDER
            .comment("Chance every five seconds that a hostile village sends hunters after a nearby level 10 vampire")
            .defineInRange("vampireHunterSpawnChance", 0.01, 0.0, 1.0);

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
            .comment("Player compass range in blocks, including Overworld targets seen from the Spirit World")
            .defineInRange("playerCompassRange", 512, 16, 30000000);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec.BooleanValue SHRINK_MIRROR_WORLD = BUILDER
            .comment("Generate eight room levels instead of fifteen in new Mirror World chunks. Set before creating the world.")
            .define("shrinkMirrorWorld", false);

    static final ModConfigSpec SPEC = BUILDER.build();
}
