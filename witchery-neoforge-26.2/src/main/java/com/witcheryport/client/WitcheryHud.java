package com.witcheryport.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.witcheryport.item.MysticBranchItem;
import com.witcheryport.Witchery;
import com.witcheryport.infusion.InfernalPowers;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.network.CyclePowerPayload;
import com.witcheryport.network.WerewolfActionPayload;
import com.witcheryport.werewolf.WerewolfPlayer;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * What the player sees of their own magic: the infusion's charge bar (coloured by the infusion), the creature power's
 * charges under it, the vampire's blood bar and selected power, and the key that cycles the vampire power.
 */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class WitcheryHud {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(Witchery.MODID, "witchery"));
    private static final KeyMapping CYCLE_POWER = new KeyMapping("key.witchery.cyclepower", InputConstants.Type.KEYSYM, InputConstants.KEY_V, CATEGORY);

    private static final KeyMapping WEREWOLF_SHIFT = new KeyMapping("key.witchery.werewolfshift", InputConstants.Type.KEYSYM, InputConstants.KEY_G, CATEGORY);
    private static final KeyMapping WEREWOLF_HOWL = new KeyMapping("key.witchery.werewolfhowl", InputConstants.Type.KEYSYM, InputConstants.KEY_H, CATEGORY);

    private static final KeyMapping VAMPIRE_USE = new KeyMapping("key.witchery.vampireuse", InputConstants.Type.KEYSYM, InputConstants.KEY_X, CATEGORY);

    private static final int BAR_WIDTH = 80;
    private static final int BAR_HEIGHT = 6;
    private static final int GLYPH_SIZE = 16;
    private static final Identifier BRANCH_GLYPHS = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/gui/grid.png");

    private WitcheryHud() {
    }

    @SubscribeEvent
    static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(CYCLE_POWER);
        event.register(WEREWOLF_SHIFT);
        event.register(WEREWOLF_HOWL);
        event.register(VAMPIRE_USE);
    }

    @SubscribeEvent
    static void onRegisterLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(Witchery.MODID, "magic_bars"), WitcheryHud::render);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (CYCLE_POWER.consumeClick()) {
            if (minecraft.player != null && Vampirism.isVampire(minecraft.player)) {
                ClientPacketDistributor.sendToServer(new CyclePowerPayload());
            }
        }
        while (VAMPIRE_USE.consumeClick()) {
            if (minecraft.player != null && Vampirism.isVampire(minecraft.player)) {
                ClientPacketDistributor.sendToServer(new WerewolfActionPayload(WerewolfActionPayload.VAMPIRE_USE));
            }
        }
        while (WEREWOLF_SHIFT.consumeClick()) {
            if (minecraft.player != null && WerewolfPlayer.isWerewolf(minecraft.player)) {
                ClientPacketDistributor.sendToServer(new WerewolfActionPayload(WerewolfActionPayload.SHIFT));
            }
        }
        while (WEREWOLF_HOWL.consumeClick()) {
            if (minecraft.player != null && WerewolfPlayer.isWerewolf(minecraft.player)) {
                ClientPacketDistributor.sendToServer(new WerewolfActionPayload(WerewolfActionPayload.HOWL));
            }
        }
    }

    private static int infusionColor(int id) {
        return switch (id) {
            case Infusions.LIGHT -> 0xFFF5F5C8;
            case Infusions.OVERWORLD -> 0xFF4FB84F;
            case Infusions.OTHERWHERE -> 0xFF9A4FD6;
            case Infusions.INFERNAL -> 0xFFD63A2A;
            default -> 0xFF888888;
        };
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null) {
            return;
        }
        int width = minecraft.getWindow().getGuiScaledWidth();
        int x = ClientConfig.GUI_ON_LEFT.get() ? Math.max(8, width / 2 - 100 - BAR_WIDTH)
                : Math.max(8, Math.min(width / 2 + 100, width - BAR_WIDTH - 80));
        int y = minecraft.getWindow().getGuiScaledHeight() - 54;
        var infusion = Infusions.get(player);
        if (infusion.id() != Infusions.NONE && infusion.max() > 0) {
            bar(graphics, x, y, infusion.charges(), infusion.max(), infusionColor(infusion.id()), Component.translatable("witchery.hud.infusion", infusion.charges(), infusion.max()));
            y -= 14;
            var beast = player.getData(InfernalPowers.BEAST.get());
            if (infusion.id() == Infusions.INFERNAL && beast.id() > 0) {
                bar(graphics, x, y, beast.charges(), 20, 0xFFE0A030, Component.translatable("witchery.hud.beast", beast.charges()));
                y -= 14;
            }
        }
        var wolf = WerewolfPlayer.get(player);
        if (wolf.level() > 0) {
            graphics.text(minecraft.font, Component.translatable("witchery.hud.werewolf", wolf.level(), Component.translatable("witchery.werewolf.form." + wolf.form())),
                    x, y, 0xFFE0C080, true);
            y -= 10;
        }
        var vampire = Vampirism.get(player);
        if (vampire.level() > 0) {
            bar(graphics, x, y, vampire.blood(), Vampirism.maxBlood(vampire.level()), 0xFFAA1111, Component.translatable("witchery.hud.blood", vampire.blood(), Vampirism.maxBlood(vampire.level())));
            if (vampire.ultimate() != Vampirism.ULTIMATE_NONE) {
                graphics.text(minecraft.font, Component.translatable("witchery.hud.ultimate", Component.translatable("witchery.vampire.ultimate." + vampire.ultimate()), vampire.charges()),
                        x, y - 10, 0xFFFF8080, true);
            }
            if (vampire.bat()) {
                graphics.text(minecraft.font, Component.translatable("witchery.hud.bat"), x, y - 20, 0xFFB0B0FF, true);
            }
            y -= 10;
            graphics.text(minecraft.font, Component.translatable("witchery.hud.power", Component.translatable("witchery.vampire.power." + Vampirism.power(player).name().toLowerCase(java.util.Locale.ROOT))),
                    x, y, 0xFFFFFFFF, true);
        }
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof MysticBranchItem) {
            drawBranchGlyphs(graphics, minecraft, MysticBranchItem.drawnStrokes(player));
        }
    }

    private static void drawBranchGlyphs(GuiGraphicsExtractor graphics, Minecraft minecraft, String strokes) {
        int x = (minecraft.getWindow().getGuiScaledWidth() - strokes.length() * GLYPH_SIZE) / 2;
        int y = minecraft.getWindow().getGuiScaledHeight() / 2 + GLYPH_SIZE;
        int setOffset = ClientConfig.BRANCH_GLYPH_SET.get() * 4;
        for (int i = 0; i < strokes.length(); i++) {
            int column = "UDRL".indexOf(strokes.charAt(i));
            if (column >= 0) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, BRANCH_GLYPHS, x, y,
                        (column + setOffset) * GLYPH_SIZE, 64, GLYPH_SIZE, GLYPH_SIZE, 256, 256);
            }
            x += GLYPH_SIZE;
        }
    }

    private static void bar(GuiGraphicsExtractor graphics, int x, int y, int value, int max, int color, Component label) {
        graphics.fill(x - 1, y - 1, x + BAR_WIDTH + 1, y + BAR_HEIGHT + 1, 0xFF101010);
        graphics.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, 0xFF404040);
        int filled = max <= 0 ? 0 : Math.min(BAR_WIDTH, BAR_WIDTH * value / max);
        graphics.fill(x, y, x + filled, y + BAR_HEIGHT, color);
        graphics.text(Minecraft.getInstance().font, label, x + BAR_WIDTH + 4, y - 1, 0xFFFFFFFF, true);
    }
}
