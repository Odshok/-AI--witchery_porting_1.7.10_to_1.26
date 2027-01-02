package com.witcheryport.client.screen;

import com.witcheryport.Witchery;
import com.witcheryport.menu.WitchesOvenMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** The witches' oven window: a burning flame and a progress arrow, like a furnace. */
public class WitchesOvenScreen extends AbstractContainerScreen<WitchesOvenMenu> {
    public static final ScreenRectangle PROGRESS_AREA = new ScreenRectangle(79, 20, 25, 16);
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/gui/witchesoven.png");
    private static final int TEXTURE_SIZE = 256;

    public WitchesOvenScreen(WitchesOvenMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        int left = this.leftPos;
        int top = this.topPos;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left, top, 0.0F, 0.0F, 176, 166, TEXTURE_SIZE, TEXTURE_SIZE);

        if (this.menu.getBurnTime() > 0) {
            int duration = this.menu.getBurnDuration() == 0 ? 200 : this.menu.getBurnDuration();
            int flame = this.menu.getBurnTime() * 12 / duration;
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + 56, top + 36 + 12 - flame, 176.0F, (float) (12 - flame), 14, flame + 2,
                    TEXTURE_SIZE, TEXTURE_SIZE);
        }
        int total = Math.max(1, this.menu.getCookTotal());
        int progress = this.menu.getCookTime() * (PROGRESS_AREA.width() - 1) / total;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left + PROGRESS_AREA.left(), top + PROGRESS_AREA.top(),
                176.0F, 14.0F, progress + 1, PROGRESS_AREA.height(), TEXTURE_SIZE, TEXTURE_SIZE);
    }
}
