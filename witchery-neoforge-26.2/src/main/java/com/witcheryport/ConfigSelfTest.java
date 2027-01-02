package com.witcheryport;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.nio.file.Files;
import java.util.List;
import java.util.Objects;

public final class ConfigSelfTest {
    private ConfigSelfTest() {}

    public static int run(CommandSourceStack source) {
        try {
            var parser = new TomlParser();
            var path = FMLPaths.CONFIGDIR.get().resolve("witchery-common.toml");
            var config = parser.parse(Files.readString(path));
            check(config.contains("shrinkMirrorWorld") && !config.contains("general.shrinkMirrorWorld"),
                    "the mirror option must remain at the TOML root");
            verifyLoaded(Config.SPEC.getValues(), config);

            var weighted = List.of("minecraft:skeleton", "minecraft:zombie", "minecraft:skeleton");
            config.set("general.strawmanSpawnerRules", weighted);
            config.set("general.townBookshopAllowedBooks", List.of());
            config.set("general.worldGenFrequency", 0);
            config.set("general.townKeepWeight", 1001);
            config.set("general.riteOfEclipseCooldownInSecs", 3601);
            config.set("general.covenWitchSpawnWeight", 0);
            config.set("general.hobgoblinSpawnWeight", 1001);
            check(!Config.SPEC.isCorrect(config), "out-of-range values are invalid");
            Config.SPEC.correct(config);
            var reloaded = parser.parse(new TomlWriter().writeToString(config));
            check(Config.SPEC.isCorrect(reloaded), "saved TOML satisfies the specification");
            check(reloaded.<Integer>get("general.worldGenFrequency") == 1, "frequency clamps to one chunk unit");
            check(reloaded.<Integer>get("general.townKeepWeight") == 1000, "weight clamps to 1000");
            check(reloaded.<Integer>get("general.riteOfEclipseCooldownInSecs") == 3600, "eclipse cooldown clamps to one hour");
            check(reloaded.<Integer>get("general.covenWitchSpawnWeight") == 1, "coven chance divisor stays positive");
            check(reloaded.<Integer>get("general.hobgoblinSpawnWeight") == 1000, "hobgoblin weight clamps to 1000");
            check(weighted.equals(reloaded.get("general.strawmanSpawnerRules")), "spawner weights and order survive");
            check(List.of().equals(reloaded.get("general.townBookshopAllowedBooks")), "empty book list survives");
            check(Objects.equals(Config.SHRINK_MIRROR_WORLD.get(), reloaded.get("shrinkMirrorWorld")),
                    "root mirror setting survives");

            String result = "Config selftest passed: loaded TOML, number bounds and list round-trip";
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (Exception error) {
            Witchery.LOGGER.error("Config selftest failed", error);
            source.sendFailure(Component.literal("Config selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private static void verifyLoaded(UnmodifiableConfig values, UnmodifiableConfig file) {
        for (var entry : values.entrySet()) {
            if (entry.getRawValue() instanceof UnmodifiableConfig section) {
                verifyLoaded(section, file);
            } else if (entry.getRawValue() instanceof ModConfigSpec.ConfigValue<?> value) {
                check(Objects.equals(value.get(), file.get(value.getPath())),
                        "effective value differs from " + String.join(".", value.getPath()));
            }
        }
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
