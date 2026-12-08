package dev.mcgogame.client;

import dev.mcgogame.GoGame;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class GoGrid {
    private GoGrid() {}

    static void draw(GuiGraphicsExtractor g, GoGame board, int x, int y, int step, int focus) {
        draw(g, board, x, y, step, focus, null);
    }

    static void draw(GuiGraphicsExtractor g, GoGame board, int x, int y, int step, int focus, GoGame.Territory territory) {
        int edge = (GoGame.SIZE - 1) * step;
        g.fill(x - 6, y - 6, x + edge + 7, y + edge + 7, 0xffe4bd7b);
        for (int i = 0; i < GoGame.SIZE; i++) {
            g.horizontalLine(x, x + edge, y + i * step, 0xff77603f);
            g.verticalLine(x + i * step, y, y + edge, 0xff77603f);
        }
        for (int i = 3; i <= 15; i += 6) {
            for (int j = 3; j <= 15; j += 6) {
                g.fill(x + i * step - 1, y + j * step - 1, x + i * step + 2, y + j * step + 2, 0xff6e5333);
            }
        }
        for (int point = 0; point < GoGame.POINTS; point++) {
            int color = GoGame.color(board.at(point));
            int cx = x + point % GoGame.SIZE * step;
            int cy = y + point / GoGame.SIZE * step;
            if (color == 0) {
                if (territory != null && territory.ownerAt(point) != 0) marker(g, cx, cy, territory.ownerAt(point));
                continue;
            }
            int tone = color == GoGame.BLACK ? 0xff252932 : 0xfffcf5df;
            int radius = (step - 1) / 2;
            g.fill(cx - radius, cy - radius + 1, cx + radius + 1, cy + radius, tone);
            g.fill(cx - radius + 1, cy - radius, cx + radius, cy + radius + 1, tone);
            if (board.dead(point) || point == focus) {
                g.fill(cx - 1, cy - 1, cx + 2, cy + 2, board.dead(point) ? 0xffc14c41 : 0xff439e87);
            }
        }
    }

    private static void marker(GuiGraphicsExtractor g, int x, int y, int owner) {
        boolean black = owner == GoGame.BLACK;
        g.fill(x - 2, y - 2, x + 2, y + 2, black ? 0xfffaead2 : 0xff494238);
        g.fill(x - 1, y - 1, x + 1, y + 1, black ? 0xff171920 : 0xfffcfbf4);
    }
}
