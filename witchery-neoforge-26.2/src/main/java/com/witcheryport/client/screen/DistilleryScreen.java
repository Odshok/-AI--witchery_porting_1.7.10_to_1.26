package com.witcheryport.client.screen;

import com.witcheryport.Witchery;
import com.witcheryport.block.entity.DistilleryBlockEntity;
import com.witcheryport.menu.DistilleryMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** The distillery window: a progress arrow, rising bubbles while it cooks and a red marker when no altar powers it. */
public class DistilleryScreen extends AbstractContainerScreen<DistilleryMenu> {
    public static final ScreenRectangle PROGRESS_AREA = new ScreenRectangle(68, 14, 38, 35);
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/gui/distiller.png");
    private static final int TEXTURE_SIZE = 256;
    /** bubble height per animation step, as in the legacy screen */
    private static final int[] BUBBLES = {29, 24, 20, 16, 11, 6, 0};

    public DistilleryScreen(DistilleryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        int left = this.leftPos;
        int top = this.topPos;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left, top, 0.0F, 0.0F, 176, 166, TEXTURE_SIZE, TEXTURE_SIZE);

        int cookTime = this.menu.getCookTime();
        if (this.menu.getPowerLevel() <= 0) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + 35, top + 58, 197.0F, 0.0F, 9, 9, TEXTURE_SIZE, TEXTURE_SIZE);
        }
        int progress = cookTime * PROGRESS_AREA.width() / DistilleryBlockEntity.COOK_TIME;
        if (progress > 0) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + PROGRESS_AREA.left(), top + PROGRESS_AREA.top(),
                    176.0F, 29.0F, progress, PROGRESS_AREA.height(), TEXTURE_SIZE, TEXTURE_SIZE);
            int bubbles = BUBBLES[(DistilleryBlockEntity.COOK_TIME - cookTime) / 2 % 7];
            if (bubbles > 0) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + 33, top + 20 + 29 - bubbles, 185.0F, (float) (29 - bubbles), 12, bubbles,
                        TEXTURE_SIZE, TEXTURE_SIZE);
            }
        }
    }
}
