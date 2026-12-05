package com.witcheryport.client.screen;

import com.witcheryport.Witchery;
import com.witcheryport.menu.LeonardsUrnMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Reuses the urn texture and draws only the sockets unlocked by its capacity. */
public final class LeonardsUrnScreen extends AbstractContainerScreen<LeonardsUrnMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/gui/urn.png");

    public LeonardsUrnScreen(LeonardsUrnMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 184);
        inventoryLabelY = 90;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, 256, 256);
        for (int i = 0; i < menu.capacity(); i++) {
            Slot slot = menu.getSlot(i);
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos + slot.x - 1, topPos + slot.y - 1, 176.0F, 0.0F, 18, 18, 256, 256);
        }
    }
}
