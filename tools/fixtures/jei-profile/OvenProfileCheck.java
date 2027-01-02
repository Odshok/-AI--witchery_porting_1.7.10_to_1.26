package com.witcheryport;

import com.witcheryport.client.screen.WitchesOvenScreen;
import com.witcheryport.menu.WitchesOvenMenu;
import com.witcheryport.registry.WitcheryBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Development client for the JEI attachment and persistence check. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class OvenProfileCheck {
    private static final BlockPos TABLE = new BlockPos(0, 200, 1);
    private static final BlockPos OVEN = new BlockPos(1, 200, 1);
    private static final int[] GRID = {1, 3, 4, 5, 6, 7, 8};
    private static int stage;
    private static int age;
    private static int delay = 40;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (stage < 0) return;
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || !player.getGameProfile().name().equals("OvenProfile")) return;
        String profile = System.getProperty("witchery.profileCheck");
        if (profile == null) return;
        if (++age > 1200) throw new IllegalStateException("Profile " + profile + " timed out at stage " + stage);
        if (delay-- > 0) return;
        var oven = WitcheryBlocks.ALL.get("witchesovenidle").get();
        var crafting = player.containerMenu instanceof CraftingMenu menu ? menu : null;
        switch (stage) {
            case 0 -> {
                if (!mc.level.getBlockState(TABLE).is(Blocks.CRAFTING_TABLE)
                        || player.distanceToSqr(Vec3.atCenterOf(TABLE)) > 16) return;
                if (ModList.get().isLoaded("jei") != profile.equals("jei")) {
                    throw new IllegalStateException("Unexpected JEI presence in " + profile);
                }
                if (profile.equals("baseline")) {
                    finish(mc, profile);
                    return;
                }
                if (!profile.equals("plain")) {
                    stage = 12;
                    return;
                }
                if (!player.getMainHandItem().is(Items.IRON_BARS)) return;
                use(mc, TABLE);
            }
            case 1, 2, 3, 4, 5, 6, 7 -> {
                if (crafting == null) return;
                int input = stage - 1;
                mc.gameMode.handleContainerInput(crafting.containerId,
                        crafting.getInputGridSlots().get(GRID[input]).index, input, ContainerInput.SWAP, player);
            }
            case 8 -> {
                if (crafting == null || !crafting.getSlot(0).getItem().is(oven.asItem())) return;
                mc.gameMode.handleContainerInput(crafting.containerId, 0, 0, ContainerInput.SWAP, player);
            }
            case 9 -> {
                if (!player.getMainHandItem().is(oven.asItem())) return;
                if (crafting == null || crafting.getInputGridSlots().stream().anyMatch(slot -> !slot.getItem().isEmpty())) {
                    throw new IllegalStateException("Oven recipe left ingredients behind");
                }
                player.closeContainer();
            }
            case 10 -> use(mc, OVEN.below());
            case 11 -> {
                if (!mc.level.getBlockState(OVEN).is(oven)) return;
            }
            case 12 -> use(mc, OVEN);
            case 13 -> {
                if (!(player.containerMenu instanceof WitchesOvenMenu menu)) return;
                if (profile.equals("plain")) {
                    mc.gameMode.handleContainerInput(menu.containerId, 0, 7, ContainerInput.SWAP, player);
                }
            }
            case 14 -> {
                if (!(player.containerMenu instanceof WitchesOvenMenu menu)
                        || !(mc.gui.screen() instanceof WitchesOvenScreen)) return;
                var input = menu.getSlot(0).getItem();
                if (!input.is(Items.POTATO) || input.getCount() != 1) {
                    throw new IllegalStateException("Oven input has changed: " + input);
                }
                stage = -1;
                Screenshot.grab(mc.gameDirectory, "oven.png", mc.gameRenderer.mainRenderTarget(), 1,
                        message -> mc.execute(() -> {
                            Witchery.LOGGER.info("{}", message.getString());
                            finish(mc, profile);
                        }));
                return;
            }
        }
        stage++;
        delay = 10;
    }

    private static void use(Minecraft mc, BlockPos pos) {
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false));
    }

    private static void finish(Minecraft mc, String profile) {
        Witchery.LOGGER.info("Oven profile passed {} mods={}", profile,
                ModList.get().getMods().stream().map(mod -> mod.getModId() + "@" + mod.getVersion()).toList());
        stage = -1;
        mc.stop();
    }
}
