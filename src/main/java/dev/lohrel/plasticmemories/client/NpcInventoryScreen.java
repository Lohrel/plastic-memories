package dev.lohrel.plasticmemories.client;

import dev.lohrel.plasticmemories.inventory.NpcInventoryMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * Her inventory as a player's (ADR 027 §1): what she wears and her off hand in a column at the left, her
 * pack's three rows and hotbar, and the player's own inventory below. Drawn with the game's chest art.
 */
final class NpcInventoryScreen extends AbstractContainerScreen<NpcInventoryMenu> {
    private static final ResourceLocation CHEST = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    /** Her pack: three rows and a hotbar, drawn as a chest of four rows is. */
    private static final int ROWS = 4;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int EDGE = 0xFF555555;

    NpcInventoryScreen(NpcInventoryMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageHeight = 114 + ROWS * 18;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    /** The column of what she wears is outside the chest art: a click there is not a throw out of the window. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        boolean onColumn = mouseX >= left - 26 && mouseX < left && mouseY >= top + 11
                && mouseY < top + 17 + NpcInventoryMenu.EQUIPMENT * 18 + 10;
        return !onColumn && super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(CHEST, leftPos, topPos, 0, 0, imageWidth, ROWS * 18 + 17);
        graphics.blit(CHEST, leftPos, topPos + ROWS * 18 + 17, 0, 126, imageWidth, 96);
        // The column of what she wears, beside the chest's left edge.
        int top = topPos + 11;
        int bottom = topPos + 17 + NpcInventoryMenu.EQUIPMENT * 18 + 4 + 6;
        graphics.fill(leftPos - 26, top, leftPos + 1, bottom, EDGE);
        graphics.fill(leftPos - 25, top + 1, leftPos + 1, bottom - 1, PANEL);
        for (int index = 0; index < NpcInventoryMenu.EQUIPMENT; index++) {
            var slot = menu.getSlot(index);
            // A slot's frame, from the chest art's first slot.
            graphics.blit(CHEST, leftPos + slot.x - 1, topPos + slot.y - 1, 7, 17, 18, 18);
        }
    }
}
