package dev.mcgogame.client;

import dev.mcgogame.GoBoard;
import dev.mcgogame.GoGame;
import net.minecraft.world.phys.Vec3;

public final class GoHandMotionTest {
    private GoHandMotionTest() {}

    public static void check() {
        Vec3 rest = GoHandMotion.rest(true);
        if (!GoHandMotion.rest(false).equals(rest.multiply(-1, 1, 1))) {
            throw new AssertionError("Left and right grips must mirror one another");
        }
        Vec3 contact = new Vec3(0, 0, -.65);
        for (int i = 0; i <= GoBoard.ANIMATION_TICKS * 8; i++) {
            double t = i / 8.0;
            var put = GoHandMotion.phase(t, false);
            var take = GoHandMotion.phase(GoBoard.ANIMATION_TICKS - t, true);
            if (put.carrying() != (t < GoBoard.RELEASE_TICK) || take.carrying() != (t <= GoBoard.RELEASE_TICK)) {
                throw new AssertionError("Wrong owner of the stone at " + t);
            }
            if (put.open() != take.open() || put.slide() != take.slide() || put.arc() != take.arc()
                || put.reach() != take.reach() || put.reach() < 0 || put.reach() > 1) {
                throw new AssertionError("Grip paths differ at " + t);
            }
            for (Vec3 normal : new Vec3[]{new Vec3(0,1,0), new Vec3(0,0,1)}) {
                Vec3 grip = put.position(rest, contact, normal, .06);
                if (t == GoBoard.RELEASE_TICK && grip.distanceTo(contact) > .000001) {
                    throw new AssertionError("Stone moves on contact");
                }
            }
        }
        checkCapture();
    }

    private static void checkCapture() {
        var motion = new GoCaptureMotion();
        var state = new GoBoardRenderer.State();
        var game = new GoGame(9);
        game.play(0, (byte) 24, GoGame.WHITE);
        game.play(1, (byte) 23, GoGame.BLACK);
        long time = 100_000_000L;
        motion.extract(game, time, 0, state);
        game.play(9, (byte) 23, GoGame.BLACK);
        state.hidden.set(9);
        motion.extract(game, time + 1, .5f, state);
        if (state.stones[0] != 24 || state.lift != 0 || game.at(0) != 0) {
            throw new AssertionError("Retain captured stones visually until release, without editing the game");
        }
        state.hidden.clear();
        state.lifted.clear();
        state.stones[0] = 0;
        motion.extract(game, time + 9, .5f, state);
        if (!state.lifted.get(0) || !(state.lift > 0 && state.lift < 1)) {
            throw new AssertionError("Captured stones should lift after contact");
        }
        state.lifted.clear();
        state.stones[0] = 0;
        motion.extract(game, time + 14, 0, state);
        if (!state.lifted.isEmpty()) throw new AssertionError("Capture remained visible");
        game.take(1);
        motion.extract(game, time + 15, 0, state);
        if (!state.lifted.isEmpty()) throw new AssertionError("Manual pickup was counted as a capture");
    }
}
