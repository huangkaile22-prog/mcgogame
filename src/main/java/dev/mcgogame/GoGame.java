package dev.mcgogame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Server-side rules. A stone's palette index preserves its material through captures. */
public final class GoGame {
    public static final int SIZE = 19;
    public static final int POINTS = SIZE * SIZE;
    public static final int BLACK = 1;
    public static final int WHITE = 2;
    public static final int PALETTE_SIZE = 31;

    private static final int[][] NEIGHBORS_9 = buildNeighbors(9);
    private static final int[][] NEIGHBORS_13 = buildNeighbors(13);
    private static final int[][] NEIGHBORS_19 = buildNeighbors(19);

    private static int[][] buildNeighbors(int size) {
        int points = size * size;
        int[][] neighbors = new int[points][];
        for (int point = 0; point < points; point++) {
            int[] adjacent = new int[4];
            int count = 0;
            if (point % size > 0) adjacent[count++] = point - 1;
            if (point % size < size - 1) adjacent[count++] = point + 1;
            if (point >= size) adjacent[count++] = point - size;
            if (point < points - size) adjacent[count++] = point + size;
            neighbors[point] = Arrays.copyOf(adjacent, count);
        }
        return neighbors;
    }

    public enum Phase { PLAY, SCORING, FINISHED }
    public enum Rejection { PHASE, TURN, OCCUPIED, SUICIDE, REPEAT }
    public record Move(Rejection rejection, List<Byte> captures) {
        public boolean accepted() {
            return rejection == null;
        }
    }
    public record Score(int blackStones, int whiteStones, int blackEmpty, int whiteEmpty, int unassigned) {
        public int black() { return blackStones + blackEmpty; }
        public int white() { return whiteStones + whiteEmpty; }

        public int blackTerritoryWithSharedInHalves() {
            return 2 * black() + unassigned;
        }

        public int whiteTerritoryWithSharedInHalves() {
            return 2 * white() + unassigned;
        }

        // Black's area above half the board, minus the 3.75-stone komi, in quarter stones.
        public int blackMarginQuarters() {
            return 2 * (black() - white()) - 15;
        }
    }

    private final int size;
    private final int points;
    private final int[][] neighbors;
    private final byte[] board;
    private final Set<String> history = new HashSet<>();
    private final BitSet dead = new BitSet();
    private final List<Integer> moves = new ArrayList<>();
    private final int[] prisoners = new int[3];
    private String initialBoard = "";
    private int initialTurn = BLACK;
    private int initialPasses;
    private int turn = BLACK;
    private int lastPlacedPoint = -1;
    private int passes;
    private int confirmed;
    private Phase phase = Phase.PLAY;

    public GoGame() { this(SIZE); }

    public GoGame(int size) {
        neighbors = switch (size) {
            case 9 -> NEIGHBORS_9;
            case 13 -> NEIGHBORS_13;
            case 19 -> NEIGHBORS_19;
            default -> throw new IllegalArgumentException("Unsupported Go board size: " + size);
        };
        this.size = size;
        this.points = size * size;
        this.board = new byte[points];
        history.add(position(board, turn));
    }

    public static int color(byte stone) {
        return stone == 0 ? 0 : 1 + (stone - 1) % 2;
    }

    public static boolean doubleConvex(byte stone) { return stone >= 21 && stone < PALETTE_SIZE; }

    public static int opposite(int color) {
        return 3 - color;
    }

    public int size() { return size; }
    public int points() { return points; }

    public static boolean isStar(int x, int z, int size) {
        int center = size / 2;
        if (x == center && z == center) return true;
        int a = size == 9 ? 2 : 3;
        int b = size - 1 - a;
        boolean cornerX = x == a || x == b;
        boolean cornerZ = z == a || z == b;
        return (cornerX && cornerZ) || (size == 19 && ((cornerX && z == center) || (cornerZ && x == center)));
    }

    public int turn() { return turn; }
    public int lastPlacedPoint() { return lastPlacedPoint; }
    public Phase phase() { return phase; }
    public int passes() { return passes; }
    public int confirmed() { return confirmed; }
    public byte at(int point) { return board[point]; }
    public boolean dead(int point) { return dead.get(point); }
    public int prisoners(int color) { return prisoners[color]; }
    public void restorePrisoners(int black, int white) {
        prisoners[BLACK] = black;
        prisoners[WHITE] = white;
    }

    GoGame forkForSearch() {
        GoGame copy = new GoGame(size);
        System.arraycopy(board, 0, copy.board, 0, points);
        copy.history.clear();
        copy.history.addAll(history);
        copy.turn = turn;
        System.arraycopy(prisoners, 0, copy.prisoners, 0, prisoners.length);
        return copy;
    }

    int[] neighbors(int point) { return neighbors[point]; }

    Group groupAt(int point) { return group(board, point); }

    public Move preview(int point, byte stone, int playerColor) {
        return play(point, stone, playerColor, false);
    }

    public Move play(int point, byte stone, int playerColor) {
        return play(point, stone, playerColor, true);
    }

    private Move play(int point, byte stone, int playerColor, boolean commit) {
        if (playerColor == 0 || playerColor != color(stone)) return rejected(Rejection.TURN);
        if (point < 0 || point >= points || board[point] != 0) return rejected(Rejection.OCCUPIED);

        byte[] next = board.clone();
        next[point] = stone;
        ArrayList<Byte> captured = new ArrayList<>();
        for (int neighbor : neighbors[point]) {
            if (color(next[neighbor]) == opposite(playerColor)) {
                Group enemy = group(next, neighbor);
                if (enemy.liberties.isEmpty()) {
                    for (int member : enemy.members) {
                        captured.add(next[member]);
                        next[member] = 0;
                    }
                }
            }
        }

        if (group(next, point).liberties.isEmpty()) return rejected(Rejection.SUICIDE);
        int nextTurn = opposite(playerColor);
        String key = position(next, nextTurn);
        if (history.contains(key)) return rejected(Rejection.REPEAT);
        if (commit) {
            history.add(position(board, playerColor));
            System.arraycopy(next, 0, board, 0, points);
            history.add(key);
            dead.clear();
            phase = Phase.PLAY;
            confirmed = 0;
            prisoners[playerColor] += captured.size();
            turn = nextTurn;
            passes = 0;
            lastPlacedPoint = point;
            moves.add(GoKifu.placement(point, stone));
        }
        return new Move(null, List.copyOf(captured));
    }

    public byte take(int point) {
        if (point < 0 || point >= points || board[point] == 0) return 0;
        byte stone = board[point];
        board[point] = 0;
        if (lastPlacedPoint == point) lastPlacedPoint = -1;
        dead.clear();
        phase = Phase.PLAY;
        passes = confirmed = 0;
        history.clear();
        history.add(position(board, turn));
        moves.add(-1 - point);
        return stone;
    }

    private static Move rejected(Rejection rejection) {
        return new Move(rejection, List.of());
    }

    public boolean pass(int playerColor) {
        if (phase != Phase.PLAY || playerColor != turn) return false;
        turn = opposite(turn);
        history.add(position(board, turn));
        moves.add(0);
        if (++passes == 2) phase = Phase.SCORING;
        return true;
    }

    public boolean toggleDead(int point, int playerColor) {
        if (phase != Phase.SCORING || playerColor == 0 || point < 0 || point >= points || board[point] == 0) {
            return false;
        }
        markForCounting(point);
        confirmed = 0;
        return true;
    }

    public boolean markForCounting(int point) {
        if (point < 0 || point >= points || board[point] == 0) return false;
        boolean mark = !dead.get(point);
        for (int member : group(board, point).members) dead.set(member, mark);
        return true;
    }

    public boolean confirm(int playerColor) {
        if (phase != Phase.SCORING || playerColor == 0) return false;
        confirmed |= playerColor;
        if (confirmed == 3) phase = Phase.FINISHED;
        return true;
    }

    public boolean resume(int playerColor) {
        if (phase != Phase.SCORING || playerColor == 0) return false;
        phase = Phase.PLAY;
        passes = 0;
        confirmed = 0;
        dead.clear();
        moves.add(1);
        return true;
    }

    public Score score() {
        return score(phase == Phase.PLAY);
    }

    public Score score(boolean provisional) {
        return territory(provisional).score();
    }

    public record Territory(Score score, byte[] owners) {
        public int ownerAt(int point) { return owners[point]; }
    }

    public Territory territory(boolean provisional) {
        byte[] position = board.clone();
        byte[] owners = new byte[points];
        for (int point = dead.nextSetBit(0); point >= 0; point = dead.nextSetBit(point + 1)) {
            position[point] = 0;
        }
        // During play, only estimate fully enclosed interior regions. The outer region is still open to play.
        BitSet visited = new BitSet(points);
        int[] counts = new int[3];
        int[] stones = new int[3];
        int[] queue = new int[points];
        for (int point = 0; point < points; point++) {
            int stoneColor = color(position[point]);
            if (stoneColor != 0) {
                stones[stoneColor]++;
                owners[point] = (byte) stoneColor;
            } else if (!visited.get(point)) {
                int border = 0;
                boolean touchesEdge = false;
                int length = 1;
                queue[0] = point;
                visited.set(point);
                for (int index = 0; index < length; index++) {
                    int member = queue[index];
                    touchesEdge |= neighbors[member].length < 4;
                    for (int neighbor : neighbors[member]) {
                        int adjacentColor = color(position[neighbor]);
                        border |= adjacentColor;
                        if (adjacentColor == 0 && !visited.get(neighbor)) {
                            queue[length++] = neighbor;
                            visited.set(neighbor);
                        }
                    }
                }
                int owner = border == 3 || (provisional && touchesEdge) ? 0 : border;
                counts[owner] += length;
                for (int index = 0; index < length; index++) owners[queue[index]] = (byte) owner;
            }
        }
        return new Territory(new Score(stones[BLACK], stones[WHITE], counts[BLACK], counts[WHITE], counts[0]), owners);
    }

    GoGame withoutDeadForCounting() {
        var position = new GoGame(size);
        for (int point = 0; point < points; point++) {
            if (!dead.get(point)) position.board[point] = board[point];
        }
        return position;
    }

    boolean canFillDame(int point, int color) {
        byte[] filling = board.clone();
        filling[point] = (byte) color;
        // Shared liberties in seki can be unplayable or immediately put the filling chain in atari.
        for (int neighbor : neighbors[point]) {
            if (color(filling[neighbor]) == opposite(color) && group(filling, neighbor).liberties.isEmpty()) return true;
        }
        return group(filling, point).liberties.cardinality() > 1;
    }

    record Group(int[] members, BitSet liberties) {}

    private Group group(byte[] state, int start) {
        int groupColor = color(state[start]);
        int[] queue = new int[points];
        BitSet included = new BitSet(points);
        int length = 1;
        BitSet liberties = new BitSet(points);
        queue[0] = start;
        included.set(start);
        for (int index = 0; index < length; index++) {
            for (int neighbor : neighbors[queue[index]]) {
                int adjacentColor = color(state[neighbor]);
                if (adjacentColor == 0) liberties.set(neighbor);
                if (adjacentColor == groupColor && !included.get(neighbor)) {
                    queue[length++] = neighbor;
                    included.set(neighbor);
                }
            }
        }
        return new Group(Arrays.copyOf(queue, length), liberties);
    }

    private String position(byte[] state, int nextTurn) {
        // Pack four colors per byte. Material and move order do not affect positional equality.
        byte[] packed = new byte[(points + 3) / 4];
        for (int point = 0; point < points; point++) {
            packed[point / 4] |= (byte) (color(state[point]) << (2 * (point % 4)));
        }
        packed[packed.length - 1] |= (byte) (nextTurn << 2);
        return Base64.getEncoder().encodeToString(packed);
    }

    public String boardData() { return Base64.getEncoder().encodeToString(board); }
    public List<String> historyData() { return List.copyOf(history); }
    public String deadData() { return Base64.getEncoder().encodeToString(dead.toByteArray()); }
    public GoKifu kifu() { return new GoKifu(initialBoard, initialTurn, initialPasses, List.copyOf(moves), 0, size); }

    boolean isUnplayed() {
        if (!moves.isEmpty() || passes != 0) return false;
        for (byte stone : board) if (stone != 0) return false;
        return true;
    }

    public void restoreKifu(GoKifu recording) {
        initialBoard = recording.initial();
        initialTurn = recording.firstTurn();
        initialPasses = recording.initialPasses();
        moves.clear();
        moves.addAll(recording.moves());
        int latest = -1;
        for (int entry : moves) {
            if (entry >= 2) latest = GoKifu.point(entry);
            else if (entry < 0 && entry == -1 - latest) latest = -1;
        }
        restoreLastPlacedPoint(latest);
    }

    void restoreLastPlacedPoint(int point) {
        lastPlacedPoint = point >= 0 && point < points && board[point] != 0 ? point : -1;
    }

    public void load(String stones, List<String> positions, String deadStones, int nextTurn,
                     Phase savedPhase, int savedPasses, int savedConfirmed) {
        byte[] decoded = Base64.getDecoder().decode(stones);
        Arrays.fill(board, (byte) 0);
        for (int i = 0; i < Math.min(decoded.length, points); i++) {
            if (decoded[i] >= 0 && decoded[i] < PALETTE_SIZE) board[i] = decoded[i];
        }
        turn = nextTurn == WHITE ? WHITE : BLACK;
        restorePrisoners(0, 0);
        phase = savedPhase;
        passes = savedPasses;
        confirmed = savedConfirmed;
        dead.clear();
        dead.or(BitSet.valueOf(Base64.getDecoder().decode(deadStones)));
        history.clear();
        history.addAll(positions);
        history.add(position(board, turn));
        // Old worlds have a saved position but no ordered moves.
        restoreKifu(new GoKifu(stones, turn, Math.clamp(savedPasses, 0, 2), List.of(), 0, size));
    }
}
