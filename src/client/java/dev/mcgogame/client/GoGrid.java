package dev.mcgogame.client;

import dev.mcgogame.GoGame;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class GoGrid {
    private GoGrid() {}

    static void draw(GuiGraphicsExtractor g, GoGame board, int x, int y, int focus) {
        draw(g, board, x, y, focus, null);
    }

    static void draw(GuiGraphicsExtractor g, GoGame board, int x, int y, int focus, GoGame.Territory territory) {
        int edge = 126;
        g.fill(x - 6, y - 6, x + edge + 7, y + edge + 7, 0xffe4bd7b);
        for (int i = 0; i < board.size(); i++) {
            g.horizontalLine(x, x + edge, y + offset(i, board.size()), 0xff77603f);
            g.verticalLine(x + offset(i, board.size()), y, y + edge, 0xff77603f);
        }
        for (int i = 0; i < board.size(); i++) {
            for (int j = 0; j < board.size(); j++) {
                if (!GoGame.isStar(i, j, board.size())) continue;
                g.fill(x + offset(i, board.size()) - 1, y + offset(j, board.size()) - 1, x + offset(i, board.size()) + 2, y + offset(j, board.size()) + 2, 0xff6e5333);
            }
        }
        for (int point = 0; point < board.points(); point++) {
            int color = GoGame.color(board.at(point));
            int cx = x + offset(point % board.size(), board.size());
            int cy = y + offset(point / board.size(), board.size());
            if (color == 0) {
                if (territory != null && territory.ownerAt(point) != 0) marker(g, cx, cy, territory.ownerAt(point));
                continue;
            }
            int tone = color == GoGame.BLACK ? 0xff252932 : 0xfffcf5df;
            int radius = (edge / (board.size() - 1) - 1) / 2;
            g.fill(cx - radius, cy - radius + 1, cx + radius + 1, cy + radius, tone);
            g.fill(cx - radius + 1, cy - radius, cx + radius, cy + radius + 1, tone);
            if (board.dead(point) || point == focus) {
                g.fill(cx - 1, cy - 1, cx + 2, cy + 2, board.dead(point) ? 0xffc14c41 : 0xff439e87);
            } else if (territory != null && territory.ownerAt(point) != 0 && territory.ownerAt(point) != color) {
                marker(g, cx, cy, territory.ownerAt(point));
            }
        }
    }

    private static int offset(int line, int size) { return Math.round(line * 126f / (size - 1)); }

    private static void marker(GuiGraphicsExtractor g, int x, int y, int owner) {
        boolean black = owner == GoGame.BLACK;
        g.fill(x - 2, y - 2, x + 2, y + 2, black ? 0xfffaead2 : 0xff494238);
        g.fill(x - 1, y - 1, x + 1, y + 1, black ? 0xff171920 : 0xfffcfbf4);
    }
}
