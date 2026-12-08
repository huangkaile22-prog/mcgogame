package dev.mcgogame;

import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

final class GoRobotAi {
    private static final java.util.concurrent.ExecutorService WORKERS = Executors.newFixedThreadPool(2,
        Thread.ofPlatform().daemon().name("mcgo-analysis-", 0).factory());

    private GoRobotAi() {}

    static CompletableFuture<Integer> requestSpiritHint(GoGame game, GoKifu record) {
        GoGame snapshot = game.forkForSearch();
        int color = game.turn();
        return CompletableFuture.supplyAsync(() -> GoKataGo.hint(snapshot, record, color), WORKERS)
            .exceptionally(failure -> GoKataGo.UNAVAILABLE);
    }

    static CompletableFuture<Integer> request(GoGame game, int color, int difficulty, long seed) {
        GoGame snapshot = game.forkForSearch();
        GoKifu record = game.kifu();
        return CompletableFuture.supplyAsync(() -> {
            if (difficulty == 0) return easy(snapshot, color, seed);
            int point = GoKataGo.move(record, color, difficulty);
            if (point == -1 || (point >= 0 && snapshot.preview(point, (byte) color, color).accepted())) return point;
            return GoElderAi.choose(snapshot, color, difficulty == 2 ? 5 : 4);
        }, WORKERS).exceptionally(failure -> -1);
    }

    static CompletableFuture<Integer> requestRank(GoGame game, int color, int rank, long seed) {
        // Ninth dan uses exactly the AlphaGo hard setting, including its fallback.
        if (rank == 9) return request(game, color, 2, seed);
        if (rank == 7) return request(game, color, 1, seed);
        GoGame snapshot = game.forkForSearch();
        GoKifu record = game.kifu();
        return CompletableFuture.supplyAsync(() -> {
            Random random = new Random(seed);
            if (rank == 1 || (rank <= 3 && random.nextDouble() < (rank == 2 ? .54 : .26)))
                return easy(snapshot, color, seed);
            if (rank >= 6) {
                int point = GoKataGo.move(record, color, rank == 8 ? 150 : 10, rank == 8 ? 2.5 : .45);
                if (point == -1 || (point >= 0 && snapshot.preview(point, (byte) color, color).accepted())) return point;
            }
            return GoElderAi.choose(snapshot, color, Math.clamp(rank - 2, 1, 4));
        }, WORKERS).exceptionally(failure -> -1);
    }

    static int easy(GoGame game, int color, long seed) {
        Random random = new Random(seed);
        int[] options = new int[GoGame.POINTS];
        int count = 0;
        var territory = game.territory(true);
        for (int point = 0; point < GoGame.POINTS; point++) {
            if (territory.ownerAt(point) != color && game.preview(point, (byte) color, color).accepted()) {
                options[count++] = point;
            }
        }
        return count == 0 ? -1 : options[random.nextInt(count)];
    }
}
