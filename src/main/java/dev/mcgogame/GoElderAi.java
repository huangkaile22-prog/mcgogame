package dev.mcgogame;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;

/** Tactical move reasons and a bounded alpha-beta search over the most promising moves. */
final class GoElderAi {
    private record Candidate(int point, double priority) {}
    private record StoneGroup(int color, GoGame.Group group) {}

    private GoElderAi() {}

    static int choose(GoGame game, int color) { return choose(game, color, 3); }

    static int choose(GoGame game, int color, int depth) {
        int point = -1;
        double best = Double.NEGATIVE_INFINITY;
        for (Candidate candidate : candidates(game, color, 12)) {
            GoGame next = play(game, candidate.point(), color);
            double value = -search(next, GoGame.opposite(color), depth - 1, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
            value += candidate.priority() * .08;
            if (value > best) {
                point = candidate.point();
                best = value;
            }
        }
        return point;
    }

    private static double search(GoGame game, int color, int depth, double alpha, double beta) {
        if (depth == 0) return evaluate(game, color);
        List<Candidate> options = candidates(game, color, depth >= 2 ? 6 : 4);
        if (options.isEmpty()) return evaluate(game, color);
        double best = Double.NEGATIVE_INFINITY;
        for (Candidate candidate : options) {
            GoGame next = play(game, candidate.point(), color);
            best = Math.max(best, -search(next, GoGame.opposite(color), depth - 1, -beta, -alpha));
            alpha = Math.max(alpha, best);
            if (alpha >= beta) break;
        }
        return best;
    }

    private static GoGame play(GoGame game, int point, int color) {
        GoGame child = game.forkForSearch();
        child.play(point, (byte) color, color);
        return child;
    }

    private static List<Candidate> candidates(GoGame game, int color, int limit) {
        double[] reasons = new double[game.points()];
        List<StoneGroup> groups = groups(game);
        for (StoneGroup info : groups) {
            int liberties = info.group().liberties().cardinality();
            if (liberties == 0 || liberties > 3) continue;
            int stones = info.group().members().length;
            double worth = Math.min(15, stones) * (liberties == 1 ? 3.2 : liberties == 2 ? 1.05 : .28);
            for (int point = info.group().liberties().nextSetBit(0); point >= 0;
                point = info.group().liberties().nextSetBit(point + 1)) {
                reasons[point] += worth * (info.color() == color ? 1 : 1.12);
            }
        }
        List<Candidate> ranked = new ArrayList<>();
        for (int point = 0; point < game.points(); point++) {
            if (game.at(point) != 0 || isEye(game, point, color)) continue;
            int column = point % game.size(), row = point / game.size();
            int x = Math.min(column, game.size() - 1 - column);
            int y = Math.min(row, game.size() - 1 - row);
            double opening = 2.6 - Math.abs(3 - Math.min(x, y)) * .65 - Math.max(0, Math.max(x, y) - 3) * .23;
            int own = 0, enemy = 0;
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    if (Math.abs(dx) + Math.abs(dz) > 3) continue;
                    int nx = column + dx, nz = row + dz;
                    if (nx < 0 || nx >= game.size() || nz < 0 || nz >= game.size()) continue;
                    int nearest = GoGame.color(game.at(nx + nz * game.size()));
                    if (nearest == color) own++;
                    else if (nearest != 0) enemy++;
                }
            }
            // Prefer open corners and extensions with room. Tactics can override the opening preference.
            double shape = own == 0 ? (enemy == 0 ? .7 : -.12 * enemy) : Math.min(own, 3) * .2 - Math.max(0, own - 3) * .22;
            ranked.add(new Candidate(point, reasons[point] + opening + shape));
        }
        ranked.sort(Comparator.comparingDouble(Candidate::priority).reversed());
        List<Candidate> legal = new ArrayList<>(limit);
        for (Candidate candidate : ranked) {
            if (game.preview(candidate.point(), (byte) color, color).accepted()) legal.add(candidate);
            if (legal.size() == limit) break;
        }
        return legal;
    }

    private static boolean isEye(GoGame game, int point, int color) {
        int[] neighbors = game.neighbors(point);
        for (int neighbor : neighbors) if (GoGame.color(game.at(neighbor)) != color) return false;
        int hostileDiagonals = 0;
        int x = point % game.size(), z = point / game.size();
        for (int dx : new int[] {-1, 1}) {
            for (int dz : new int[] {-1, 1}) {
                int nx = x + dx, nz = z + dz;
                if (nx >= 0 && nx < game.size() && nz >= 0 && nz < game.size()
                    && GoGame.color(game.at(nx + nz * game.size())) == GoGame.opposite(color)) hostileDiagonals++;
            }
        }
        return hostileDiagonals <= (neighbors.length == 4 ? 1 : 0);
    }

    private static List<StoneGroup> groups(GoGame game) {
        BitSet seen = new BitSet(game.points());
        List<StoneGroup> groups = new ArrayList<>();
        for (int point = 0; point < game.points(); point++) {
            if (seen.get(point) || game.at(point) == 0) continue;
            GoGame.Group group = game.groupAt(point);
            for (int member : group.members()) seen.set(member);
            groups.add(new StoneGroup(GoGame.color(game.at(point)), group));
        }
        return groups;
    }

    private static double evaluate(GoGame game, int color) {
        double value = .75 * (game.prisoners(color) - game.prisoners(GoGame.opposite(color)));
        for (StoneGroup info : groups(game)) {
            int liberties = info.group().liberties().cardinality();
            double safety = switch (liberties) {
                case 1 -> .18;
                case 2 -> .69;
                case 3 -> .91;
                default -> 1.13;
            };
            value += (info.color() == color ? 1 : -1) * safety * info.group().members().length;
        }
        GoGame.Score score = game.score(true);
        return value + (color == GoGame.BLACK ? 1 : -1) * .46 * (score.blackEmpty() - score.whiteEmpty());
    }
}
