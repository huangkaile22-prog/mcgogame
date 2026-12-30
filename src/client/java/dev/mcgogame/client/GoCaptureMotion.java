package dev.mcgogame.client;

import dev.mcgogame.GoGame;
import java.util.BitSet;

/** Visual-only capture history. Neither pickups nor clearing the board award prisoners. */
final class GoCaptureMotion {
    private final byte[] previous = new byte[GoGame.POINTS];
    private final byte[] removed = new byte[GoGame.POINTS];
    private final BitSet captured = new BitSet(GoGame.POINTS);
    private int prisoners = -1;
    private int move = -1;
    private long start;
    private boolean waiting;

    void extract(GoGame game, long tick, float partialTick, GoBoardRenderer.State state) {
        int total = game.prisoners(GoGame.BLACK) + game.prisoners(GoGame.WHITE);
        int last = game.lastPlacedPoint();
        if (total != prisoners || move != last) {
            captured.clear();
            if (prisoners >= 0 && total > prisoners && last >= 0 && previous[last] == 0) {
                int enemy = GoGame.opposite(GoGame.color(game.at(last)));
                for (int i = 0; i < game.points(); i++) {
                    if (game.at(i) == 0 && GoGame.color(previous[i]) == enemy) {
                        captured.set(i);
                        removed[i] = previous[i];
                    }
                }
                // If we missed an intervening update, skip the effect rather than guessing.
                if (captured.cardinality() != total - prisoners) captured.clear();
                start = tick;
                waiting = state.hidden.get(last);
            }
            prisoners = total;
            move = last;
        }
        for (int i = 0; i < game.points(); i++) previous[i] = game.at(i);
        if (captured.isEmpty()) return;
        if (waiting && !state.hidden.get(last)) {
            waiting = false;
            start = tick;
        }
        if (tick - start >= (waiting ? 10 : 5)) {
            captured.clear();
            return;
        }
        state.lift = waiting ? 0 : GoGeometry.ease(((tick - start) + (double)partialTick) / 5);
        for (int i = captured.nextSetBit(0); i >= 0; i = captured.nextSetBit(i + 1)) {
            if (state.stones[i] != 0) continue;
            state.stones[i] = removed[i];
            state.lifted.set(i);
        }
    }
}
