package dev.mcgogame;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import net.minecraft.network.chat.Component;

public final class GoScoring {
    private static final Cache<String, CompletableFuture<GoAnalysis>> ANALYSES = CacheBuilder.newBuilder()
        .maximumSize(128).expireAfterWrite(2, TimeUnit.MINUTES).build();
    private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(8), Thread.ofPlatform().daemon().name("mcgo-ownership").factory());

    private GoScoring() {}

    static CompletableFuture<GoAnalysis> analysis(GoGame game) {
        String query = GoKataGo.ownershipQuery(game);
        int points = game.points();
        return ANALYSES.asMap().computeIfAbsent(query, key -> {
            try {
                return CompletableFuture.supplyAsync(() -> GoKataGo.ownership(key, points), WORKER)
                    .exceptionally(failure -> GoAnalysis.UNAVAILABLE);
            } catch (java.util.concurrent.RejectedExecutionException busy) {
                return null;
            }
        });
    }

    static CompletableFuture<GoAnalysis> request(GoGame game) {
        var analysis = analysis(game);
        return analysis == null ? CompletableFuture.completedFuture(GoAnalysis.UNAVAILABLE) : analysis;
    }

    static CompletableFuture<Evaluation> settle(GoGame game) {
        var exact = exact(game, GoAnalysis.PENDING);
        if (exact != null) return CompletableFuture.completedFuture(exact);
        var position = copy(game, game.deadData());
        return request(game).thenApply(analysis -> count(position, analysis));
    }

    static GoGame copy(GoGame original, String dead) {
        var copy = new GoGame(original.size());
        copy.load(original.boardData(), List.of(), dead, original.turn(), original.phase(), original.passes(), 0);
        copy.restoreKifu(original.kifu());
        copy.restorePrisoners(original.prisoners(GoGame.BLACK), original.prisoners(GoGame.WHITE));
        return copy;
    }

    public static Evaluation count(GoGame game, GoAnalysis analysis) {
        var exact = exact(game, analysis);
        return exact == null ? estimate(game, analysis) : exact;
    }

    static Evaluation exact(GoGame game, GoAnalysis analysis) {
        var territory = game.territory(false);
        var score = territory.score();
        if (score.blackStones() == 0 || score.whiteStones() == 0) {
            if (!analysis.ready() || score.blackStones() + score.whiteStones() == 0) return null;
            int color = score.blackStones() == 0 ? GoGame.WHITE : GoGame.BLACK;
            // A one-color opening has the same flood-fill boundaries as a completed sweep.
            for (int point = 0; point < game.points(); point++) {
                if (analysis.ownerAt(point) != color) return null;
            }
        } else if (score.unassigned() > 0 && hasPlayableDame(game, territory)) {
            return null;
        }
        return new Evaluation(territory, true, analysis);
    }

    private static boolean hasPlayableDame(GoGame game, GoGame.Territory territory) {
        var position = game.withoutDeadForCounting();
        for (int point = 0; point < game.points(); point++) {
            if (territory.ownerAt(point) == 0 && (position.canFillDame(point, GoGame.BLACK)
                || position.canFillDame(point, GoGame.WHITE))) return true;
        }
        return false;
    }

    public static Evaluation estimate(GoGame game, GoAnalysis analysis) {
        byte[] owners = new byte[game.points()];
        int[] stones = new int[3];
        int[] empty = new int[3];
        for (int point = 0; point < owners.length; point++) {
            int stone = game.dead(point) ? 0 : GoGame.color(game.at(point));
            int owner = analysis.ready() ? analysis.ownerAt(point) : 0;
            if (stone != 0 && (owner == 0 || owner == stone)) stones[stone]++;
            else empty[owner]++;
            owners[point] = (byte) owner;
        }
        var score = new GoGame.Score(stones[GoGame.BLACK], stones[GoGame.WHITE],
            empty[GoGame.BLACK], empty[GoGame.WHITE], empty[0]);
        return new Evaluation(new GoGame.Territory(score, owners), false, analysis);
    }

    public record Evaluation(GoGame.Territory territory, boolean exact, GoAnalysis analysis) {
        public boolean ready() { return exact || analysis.ready(); }

        public int blackMarginTenths() {
            return exact ? 5 * territory.score().blackMarginQuarters() : analysis.blackLeadTenths();
        }

        public double blackArea() {
            var score = territory.score();
            return exact ? score.blackTerritoryWithSharedInHalves() / 2.0 : score.black();
        }

        public double whiteArea() {
            var score = territory.score();
            return exact ? score.whiteTerritoryWithSharedInHalves() / 2.0 : score.white();
        }

        public Component result() {
            if (!ready()) return Component.translatable(analysis.pending()
                ? "mcgogame.score_analyzing" : "mcgogame.score_unavailable");
            int margin = blackMarginTenths();
            if (margin == 0) return Component.translatable("mcgogame.draw");
            if (exact) return Component.translatable(margin > 0 ? "mcgogame.score_black_win"
                : "mcgogame.score_white_win", Math.abs(margin) / 20.0);
            return Component.translatable(margin > 0 ? "mcgogame.score_black_lead_points"
                : "mcgogame.score_white_lead_points", Math.abs(margin) / 10.0);
        }

        Component settlement() {
            return exact || !ready() ? result() : Component.translatable("mcgogame.score_early_result", result());
        }
    }
}
