package dev.mcgogame.client;

import dev.mcgogame.GoRecorderMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class GoRecorderScreen extends AbstractContainerScreen<GoRecorderMenu> {
    private Button write;

    GoRecorderScreen(GoRecorderMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 176);
        inventoryLabelY = 82;
    }

    @Override
    protected void init() {
        super.init();
        write = addRenderableWidget(Button.builder(Component.translatable(menu.replayable() ? "mcgogame.kifu_write" : "mcgogame.snapshot_write"),
            button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, GoRecorderMenu.WRITE))
            .bounds(leftPos + 46, topPos + 47, 110, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        write.active = menu.canWrite();
        graphics.fill(leftPos, topPos, leftPos + 176, topPos + 176, 0xffdfcaa5);
        int accent = menu.replayable() ? 0xff226862 : 0xff96522f;
        graphics.fill(leftPos, topPos, leftPos + 176, topPos + 3, accent);
        graphics.fill(leftPos + 5, topPos + 39, leftPos + 171, topPos + 75, 0xffceb082);
        for (var slot : menu.slots) {
            int x = leftPos + slot.x, y = topPos + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, slot.index == 0 ? accent : 0xff876b4c);
            graphics.fill(x, y, x + 16, y + 16, 0xffb09670);
        }
        graphics.text(font, Component.translatable(menu.replayable()
                ? (menu.hasRecord() ? "mcgogame.kifu_ready" : "mcgogame.kifu_empty")
                : (menu.hasRecord() ? "mcgogame.snapshot_ready" : "mcgogame.snapshot_empty")),
            leftPos + 8, topPos + 25, 0xff574128, false);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
