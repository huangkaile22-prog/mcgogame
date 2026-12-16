package dev.mcgogame.client;

import dev.mcgogame.GoGame;
import dev.mcgogame.GoKifu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.input.MouseButtonEvent;

final class GoKifuScreen extends Screen {
    private final GoKifu kifu;
    private GoGame board;
    private int frame;

    GoKifuScreen(GoKifu kifu) {
        super(Component.translatable("mcgogame.kifu_written"));
        this.kifu = kifu;
        board = kifu.start();
        seek(kifu.moves().size());
    }

    private void seek(int target) {
        if (target < frame) {
            board = kifu.start();
            frame = 0;
        }
        while (frame < target) GoKifu.replay(board, kifu.moves().get(frame++));
    }

    @Override
    protected void init() {
        int x = width / 2, y = height / 2 + 82;
        addRenderableWidget(Button.builder(Component.literal("|<"), button -> seek(0)).bounds(x - 84, y, 34, 18).build());
        addRenderableWidget(Button.builder(Component.literal("<"), button -> seek(Math.max(0, frame - 1))).bounds(x - 42, y, 34, 18).build());
        addRenderableWidget(Button.builder(Component.literal(">"), button -> seek(Math.min(kifu.moves().size(), frame + 1)))
            .bounds(x + 8, y, 34, 18).build());
        addRenderableWidget(Button.builder(Component.literal(">|"), button -> seek(kifu.moves().size())).bounds(x + 50, y, 34, 18).build());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - width / 2 + 75;
        double y = event.y() - height / 2;
        if (event.button() == 0 && x >= 0 && x <= 150 && y >= 71 && y < 81) {
            seek((int) Math.round(kifu.moves().size() * x / 150));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = width / 2, y = height / 2;
        graphics.fill(x - 91, y - 108, x + 91, y + 107, 0xff527069);
        graphics.fill(x - 88, y - 106, x + 89, y + 105, 0xff111e23);
        int entry = frame == 0 ? 0 : kifu.moves().get(frame - 1);
        int focus = entry < 2 ? -1 : GoKifu.point(entry);
        GoGrid.draw(graphics, board, x - 63, y - 73, focus);
        graphics.centeredText(font, title, x, y - 99, 0xfff1d399);
        graphics.centeredText(font, Component.translatable("mcgogame.kifu_frame", frame, kifu.moves().size()), x, y + 62, 0xfff1d399);
        int cursor = x - 75 + (int) Math.round(150.0 * frame / Math.max(1, kifu.moves().size()));
        graphics.fill(x - 75, y + 75, x + 76, y + 77, 0xff486064);
        graphics.fill(x - 75, y + 75, cursor, y + 77, 0xff78c6ac);
        graphics.fill(cursor - 2, y + 73, cursor + 3, y + 79, 0xfff1d399);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
