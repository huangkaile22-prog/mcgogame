package dev.mcgogame.client;

import dev.mcgogame.GoBoardMakerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class GoBoardMakerScreen extends AbstractContainerScreen<GoBoardMakerMenu> {
    private static final int WIDTH = 248, HEIGHT = 236;
    private static final int PAPER = 0xffebd8b4, FRAME = 0xff483b32, INK = 0xff30271e;
    private static final String[] DESIGNS = {"9", "13", "19", "gomoku"};
    private static final String[] SIZES = {"1", "2", "3", "5", "wall"};
    private static final String[] INPUTS = {"material", "ink", "water"};
    private final Button[] designs = new Button[DESIGNS.length];
    private final Button[] sizes = new Button[SIZES.length];
    private Button craft;

    GoBoardMakerScreen(GoBoardMakerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
        titleLabelX = 9;
        titleLabelY = 8;
        inventoryLabelX = 36;
        inventoryLabelY = 148;
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < designs.length; i++) {
            designs[i] = button(label("design_" + DESIGNS[i]), i, 9 + i * 58, 28, 55);
        }
        for (int i = 0; i < sizes.length; i++) {
            sizes[i] = button(label("size_" + SIZES[i]), GoBoardMakerMenu.SIZE_BUTTON + i, 9 + i * 46, 58, 43);
        }
        craft = button(label("craft"), GoBoardMakerMenu.CRAFT, 159, 125, 80);
    }

    private Button button(Component text, int action, int x, int y, int width) {
        return addRenderableWidget(Button.builder(text,
            ignored -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action))
            .bounds(leftPos + x, topPos + y, width, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        for (int i = 0; i < designs.length; i++) designs[i].active = i != menu.design();
        for (int i = 0; i < sizes.length; i++) sizes[i].active = menu.sizeAllowed(i) && i != menu.size();
        craft.active = menu.canCraft();
        graphics.fill(leftPos, topPos, leftPos + WIDTH, topPos + HEIGHT, FRAME);
        graphics.fill(leftPos + 3, topPos + 3, leftPos + WIDTH - 3, topPos + HEIGHT - 3, PAPER);
        highlight(graphics, menu.design(), 49, 58, 55);
        highlight(graphics, menu.size(), 79, 46, 43);
        graphics.fill(leftPos + 8, topPos + 83, leftPos + WIDTH - 8, topPos + 120, 0xffd9bd90);
        var output = menu.preview();
        int[] required = {menu.materialCost(), menu.inkCost(), 1};
        for (var slot : menu.slots) {
            int x = leftPos + slot.x, y = topPos + slot.y;
            int border = 0xff756754;
            if (slot.index < required.length) {
                boolean enough = slot.getItem().getCount() >= required[slot.index] && (slot.index != 0 || !output.isEmpty());
                border = enough ? 0xff19766a : 0xffa04532;
                graphics.text(font, "×" + required[slot.index], x + 21, y + 4, border, false);
            }
            graphics.fill(x - 1, y - 1, x + 17, y + 17, border);
            graphics.fill(x, y, x + 16, y + 16, 0xffbca682);
        }
        for (int i = 0; i < INPUTS.length; i++) {
            Component text = label(INPUTS[i]);
            graphics.text(font, text, leftPos + 50 + i * 74 - font.width(text) / 2, topPos + 88, INK, false);
        }
        if (!output.isEmpty()) {
            graphics.item(output, leftPos + 10, topPos + 126);
            graphics.text(font, font.plainSubstrByWidth(output.getHoverName().getString(), 121),
                leftPos + 31, topPos + 123, INK, false);
            graphics.text(font, label("cost", menu.materialCost(), menu.inkCost()), leftPos + 31, topPos + 137, INK, false);
        } else {
            var hint = label(menu.design() == GoBoardMakerMenu.GOMOKU ? "needs_oak" : "needs_material");
            int y = topPos + 124;
            for (var line : font.split(hint, 145)) {
                graphics.text(font, line, leftPos + 10, y, INK, false);
                y += 11;
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (!output.isEmpty() && mouseX >= leftPos + 9 && mouseX < leftPos + 27
            && mouseY >= topPos + 125 && mouseY < topPos + 143) {
            graphics.setTooltipForNextFrame(font, output.getHoverName(), mouseX, mouseY);
        }
    }

    private void highlight(GuiGraphicsExtractor graphics, int selected, int y, int spacing, int width) {
        int x = leftPos + 9 + selected * spacing;
        graphics.fill(x, topPos + y, x + width, topPos + y + 2, 0xff19766a);
    }

    private static Component label(String key, Object... arguments) {
        return Component.translatable("mcgogame.board_maker." + key, arguments);
    }
}
