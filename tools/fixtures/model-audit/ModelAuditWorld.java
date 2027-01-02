package com.witcheryport;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
final class ModelAuditWorld {
    private static final BlockPos MARKER = new BlockPos(656, 218, 747);
    private static final List<String> FLUIDS = List.of("brew", "disease", "hollowtears", "spiritflowing");
    private static String last;
    private static int age;

    @SubscribeEvent
    static void afterTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.gui.screen() != null
                || client.player.blockPosition().distSqr(MARKER) > 2500) return;
        var stage = client.level.getBlockState(MARKER);
        String title = stage.is(Blocks.IRON_BLOCK) ? "fluids-level-0-7" : stage.is(Blocks.GOLD_BLOCK) ? "fluids-level-8-15"
                : stage.is(Blocks.EMERALD_BLOCK) ? "brew-clouds" : null;
        if (title == null || !title.equals(last)) {
            age = 0;
            last = title;
        }
        if (title == null || ++age != 45) return;
        List<String> rows = new ArrayList<>();
        rows.add("id\tvariant\tscene\tstate observed");
        if (stage.is(Blocks.EMERALD_BLOCK)) {
            check(client, rows, "brewgas", new BlockPos(661, 220, 738), -1, title);
            check(client, rows, "brewliquid", new BlockPos(670, 220, 739), -1, title);
        } else {
            int offset = stage.is(Blocks.GOLD_BLOCK) ? 8 : 0;
            for (int z = 0; z < FLUIDS.size(); z++) {
                for (int x = 0; x < 8; x++) {
                    check(client, rows, FLUIDS.get(z), new BlockPos(658 + 2 * x, 220, 735 + 3 * z), offset + x, title);
                }
            }
        }
        Screenshot.grab(client.gameDirectory, title + ".png", client.gameRenderer.mainRenderTarget(), 1, result -> {
            try {
                Files.write(client.gameDirectory.toPath().resolve("coverage").resolve(title + ".tsv"), rows);
                Witchery.LOGGER.info("MODEL AUDIT world {}: {}", title, result.getString());
            } catch (java.io.IOException error) {
                Witchery.LOGGER.error("MODEL AUDIT could not record {}", title, error);
            }
        });
    }

    private static void check(Minecraft client, List<String> rows, String path, BlockPos at, int level, String stage) {
        var id = Identifier.fromNamespaceAndPath(Witchery.MODID, path);
        var block = BuiltInRegistries.BLOCK.getValue(id);
        var state = client.level.getBlockState(at);
        boolean observed = state.is(block) && (level < 0 || state.getValue(LiquidBlock.LEVEL) == level);
        rows.add(id + "\t" + (level < 0 ? "particles" : "level=" + level) + "\t" + stage + ".png\t" + observed);
    }
}
