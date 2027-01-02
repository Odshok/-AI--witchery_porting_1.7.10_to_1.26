package com.witcheryport.client.screen;

import com.witcheryport.Witchery;
import com.witcheryport.block.entity.SpinningWheelBlockEntity;
import com.witcheryport.menu.SpinningWheelMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** The spinning wheel window: a progress arrow and a red marker when no altar powers it. */
public class SpinningWheelScreen extends AbstractContainerScreen<SpinningWheelMenu> {
    public static final ScreenRectangle PROGRESS_AREA = new ScreenRectangle(79, 20, 25, 16);
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/gui/spinningwheel.png");
    private static final int TEXTURE_SIZE = 256;

    public SpinningWheelScreen(SpinningWheelMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        int left = this.leftPos;
        int top = this.topPos;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left, top, 0.0F, 0.0F, 176, 166, TEXTURE_SIZE, TEXTURE_SIZE);
        if (this.menu.getPowerLevel() <= 0) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + 35, top + 58, 197.0F, 0.0F, 9, 9, TEXTURE_SIZE, TEXTURE_SIZE);
        }
        int progress = this.menu.getCookTime() * (PROGRESS_AREA.width() - 1) / SpinningWheelBlockEntity.TOTAL_COOK_TIME;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + PROGRESS_AREA.left(), top + PROGRESS_AREA.top(),
                176.0F, 14.0F, progress + 1, PROGRESS_AREA.height(), TEXTURE_SIZE, TEXTURE_SIZE);
    }
}
