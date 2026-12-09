package dev.mcgogame;

/** Local, deterministic influence estimate for unfinished positions. */
public final class GoInfluence {
    private static final int RANGE = 7;

    private GoInfluence() {}

    public static GoGame.Territory estimate(GoGame board) {
        var exact = board.territory(false);
        var solid = exact.score();
        byte[] owners = new byte[board.points()];
        int[] counts = new int[3];
        boolean bothColors = solid.blackStones() > 0 && solid.whiteStones() > 0;
        for (int point = 0; point < owners.length; point++) {
            int owner = exact.ownerAt(point);
            if (board.at(point) != 0 && !board.dead(point)) {
                owners[point] = (byte) owner;
                continue;
            }
            // A single color on the board does not give that color the entire open board.
            if (!bothColors || owner == 0) owner = influenceAt(board, point);
            owners[point] = (byte) owner;
            counts[owner]++;
        }
        return new GoGame.Territory(new GoGame.Score(solid.blackStones(), solid.whiteStones(),
            counts[GoGame.BLACK], counts[GoGame.WHITE], counts[0]), owners);
    }

    private static int influenceAt(GoGame board, int point) {
        int x = point % board.size(), z = point / board.size();
        int[] strength = new int[3];
        for (int dz = -RANGE; dz <= RANGE; dz++) {
            int row = z + dz;
            if (row < 0 || row >= board.size()) continue;
            int remaining = RANGE - Math.abs(dz);
            for (int dx = -remaining; dx <= remaining; dx++) {
                int column = x + dx;
                if (column < 0 || column >= board.size()) continue;
                int neighbor = column + row * board.size();
                int color = GoGame.color(board.at(neighbor));
                if (color == 0 || board.dead(neighbor)) continue;
                int distance = Math.abs(dx) + Math.abs(dz);
                int weight = RANGE + 1 - distance;
                strength[color] += weight * weight;
            }
        }
        int black = strength[GoGame.BLACK], white = strength[GoGame.WHITE];
        // Keep weak or closely contested points unassigned.
        if (Math.max(black, white) < 16 || 3 * Math.abs(black - white) < black + white) return 0;
        return black > white ? GoGame.BLACK : GoGame.WHITE;
    }
}
