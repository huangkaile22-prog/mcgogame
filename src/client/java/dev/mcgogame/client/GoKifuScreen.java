package dev.mcgogame.client;

import dev.mcgogame.GoGame;
import dev.mcgogame.GoKifu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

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
        int x = width / 2, y = height / 2 + 75;
        addRenderableWidget(Button.builder(Component.literal("|<"), button -> seek(0)).bounds(x - 84, y, 34, 18).build());
        addRenderableWidget(Button.builder(Component.literal("<"), button -> seek(Math.max(0, frame - 1))).bounds(x - 42, y, 34, 18).build());
        addRenderableWidget(Button.builder(Component.literal(">"), button -> seek(Math.min(kifu.moves().size(), frame + 1)))
            .bounds(x + 8, y, 34, 18).build());
        addRenderableWidget(Button.builder(Component.literal(">|"), button -> seek(kifu.moves().size())).bounds(x + 50, y, 34, 18).build());
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = width / 2, y = height / 2;
        graphics.fill(x - 91, y - 104, x + 91, y + 100, 0xffc89e63);
        graphics.fill(x - 88, y - 101, x + 88, y + 97, 0xffedd2a0);
        int entry = frame == 0 ? 0 : kifu.moves().get(frame - 1);
        int focus = entry < 2 ? -1 : (entry - 2) / GoGame.PALETTE_SIZE;
        GoGrid.draw(graphics, board, x - 63, y - 73, 7, focus);
        graphics.centeredText(font, title, x, y - 92, 0xff3a271b);
        graphics.centeredText(font, Component.translatable("mcgogame.kifu_frame", frame, kifu.moves().size()), x, y + 60, 0xff57412c);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
