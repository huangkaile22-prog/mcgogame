package dev.mcgogame.client;

import dev.mcgogame.GoScoring;
import dev.mcgogame.GoGame;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class GoGrid {
    private GoGrid() {}

    static void draw(GuiGraphicsExtractor g, GoGame board, int x, int y, int focus) {
        draw(g, board, x, y, focus, null);
    }

    static void draw(GuiGraphicsExtractor g, GoGame board, int x, int y, int focus, GoScoring.Evaluation evaluation) {
        int edge = 126;
        g.fill(x - 7, y - 7, x + edge + 8, y + edge + 8, 0xff966536);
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
            float bias = 0;
            if (evaluation != null) {
                int owner = evaluation.territory().ownerAt(point);
                bias = evaluation.exact() ? (owner == GoGame.BLACK ? 1 : owner == GoGame.WHITE ? -1 : 0)
                    : evaluation.analysis().biasAt(point);
            }
            if (color == 0) {
                if (visibleBias(bias)) marker(g, cx, cy, bias, board.size());
                continue;
            }
            int tone = color == GoGame.BLACK ? 0xff252932 : 0xfffcf5df;
            int radius = (edge / (board.size() - 1) - 1) / 2;
            int rim = color == GoGame.BLACK ? 0xff10141d : 0xffb59367;
            for (int dy = -radius; dy <= radius; dy++) {
                int dx = (int) Math.sqrt((radius + .35) * (radius + .35) - dy * dy);
                g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, dy == radius ? rim : tone);
            }
            g.fill(cx - radius / 2, cy - radius / 2, cx, cy - radius / 2 + 1,
                color == GoGame.BLACK ? 0xff60697a : 0xffffffff);
            if (board.dead(point) || point == focus) {
                g.fill(cx - 1, cy - 1, cx + 2, cy + 2, board.dead(point) ? 0xffc14c41 : 0xff439e87);
            } else if (visibleBias(bias) && (bias > 0 ? GoGame.BLACK : GoGame.WHITE) != color) {
                marker(g, cx, cy, bias, board.size());
            }
        }
    }

    private static int offset(int line, int size) { return Math.round(line * 126f / (size - 1)); }

    static boolean visibleBias(float bias) { return Math.abs(bias) >= .075f; }

    static float markerOpacity(float bias) { return .16f + .74f * Math.abs(bias); }

    static int markerColor(float bias) { return bias > 0 ? 0xff181717 : 0xfffffaf0; }

    private static void marker(GuiGraphicsExtractor g, int x, int y, float bias, int size) {
        int width = Math.max(2, Math.round(126f / (size - 1) * (.33f + .24f * Math.abs(bias))));
        int left = x - width / 2, top = y - width / 2;
        int alpha = Math.round(255 * markerOpacity(bias)) << 24;
        g.fill(left, top, left + width, top + width, alpha | (markerColor(bias) & 0xffffff));
    }
}
