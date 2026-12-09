package dev.mcgogame;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;
import net.fabricmc.loader.api.FabricLoader;

final class GoKataGo {
    static final int UNAVAILABLE = -2;
    private static final Pattern MOVE = Pattern.compile("(?m)^=975[ \t]+([A-Za-z][0-9]+|pass|resign)\\s*$",
        Pattern.CASE_INSENSITIVE);
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("mcgogame/KataGo");
    private static final java.util.concurrent.atomic.AtomicBoolean FIRST_MOVE = new java.util.concurrent.atomic.AtomicBoolean();
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows");
    private static final String EXECUTABLE = WINDOWS ? "katago.exe" : "katago";

    private GoKataGo() {}

    static int move(GoKifu record, int color, int difficulty) {
        return move(record, color, difficulty == 2 ? 420 : 38, difficulty == 2 ? 5 : 1.1);
    }

    static int move(GoKifu record, int color, int visits, double seconds) {
        return analyze(commands(record, color), record.size(), visits, seconds);
    }

    static int hint(GoGame game, GoKifu record, int color) {
        boolean needsSetup = record.initialPasses() != 0 || record.moves().stream().anyMatch(move -> move < 0 || move == 1)
            || (!record.initial().isEmpty() && !record.initial().equals(new GoGame(game.size()).boardData()));
        return analyze(needsSetup ? positionCommands(game, color) : commands(record, color), game.size(), 96, 2);
    }

    private static int analyze(String commands, int size, int visits, double seconds) {
        Process engine = null;
        try {
            Path dir = enginePath();
            if (dir == null) return UNAVAILABLE;
            String settings = "maxVisits=" + visits + ",maxTime=" + seconds
                + ",numSearchThreads=2,allowResignation=false,logToStderr=false";
            engine = new ProcessBuilder(dir.resolve(EXECUTABLE).toString(), "gtp", "-model",
                dir.resolve("weights.txt.gz").toString(), "-config", dir.resolve("mcgogame.cfg").toString(),
                "-override-config", settings).directory(dir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try (var output = engine.getOutputStream()) {
                output.write(commands.getBytes(StandardCharsets.UTF_8));
            }
            if (!engine.waitFor(18, TimeUnit.SECONDS) || engine.exitValue() != 0) return UNAVAILABLE;
            String response = new String(engine.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (response.contains("?974")) return UNAVAILABLE;
            var match = MOVE.matcher(response);
            int move = match.find() ? point(match.group(1), size) : UNAVAILABLE;
            if (move != UNAVAILABLE && FIRST_MOVE.compareAndSet(false, true)) {
                LOGGER.info("KataGo returned a move for a {}x{} match under Chinese rules", size, size);
            }
            return move;
        } catch (IOException failure) {
            return UNAVAILABLE;
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return UNAVAILABLE;
        } finally {
            if (engine != null && engine.isAlive()) engine.destroyForcibly();
        }
    }

    static String commands(GoKifu record, int color) {
        StringBuilder commands = new StringBuilder("boardsize " + record.size() + "\nclear_board\nkata-set-rules chinese\nkomi 7.5\n");
        int next = record.firstTurn();
        for (int move : record.moves()) {
            if (move == 0) {
                commands.append("play ").append(next == GoGame.BLACK ? 'B' : 'W').append(" pass\n");
                next = GoGame.opposite(next);
            } else if (move >= 2) {
                int encoded = move - 2;
                int placedColor = GoGame.color((byte) (encoded % GoGame.PALETTE_SIZE));
                commands.append("play ").append(placedColor == GoGame.BLACK ? 'B' : 'W').append(' ')
                    .append(coordinates(encoded / GoGame.PALETTE_SIZE, record.size())).append('\n');
                next = GoGame.opposite(placedColor);
            }
        }
        return commands.append("975 genmove ").append(color == GoGame.BLACK ? 'B' : 'W').append("\nquit\n").toString();
    }

    private static String positionCommands(GoGame game, int color) {
        StringBuilder out = new StringBuilder("boardsize " + game.size() + "\nclear_board\nkata-set-rules chinese\nkomi 7.5\n");
        out.append("974 set_position");
        for (int point = 0; point < game.points(); point++) {
            int stone = GoGame.color(game.at(point));
            if (stone != 0) out.append(stone == GoGame.BLACK ? " B " : " W ").append(coordinates(point, game.size()));
        }
        return out.append("\n975 genmove ").append(color == GoGame.BLACK ? 'B' : 'W').append("\nquit\n").toString();
    }

    private static String coordinates(int point, int size) {
        int column = point % size;
        char letter = (char) ('A' + column + (column >= 8 ? 1 : 0));
        return letter + Integer.toString(size - point / size);
    }

    private static int point(String text, int size) {
        if (text.equalsIgnoreCase("pass") || text.equalsIgnoreCase("resign")) return -1;
        char letter = Character.toUpperCase(text.charAt(0));
        int column = letter - 'A' - (letter > 'I' ? 1 : 0);
        int row = size - Integer.parseInt(text.substring(1));
        return letter == 'I' || column < 0 || column >= size || row < 0 || row >= size
            ? UNAVAILABLE : row * size + column;
    }

    private static synchronized Path enginePath() throws IOException {
        Path config = FabricLoader.getInstance().getConfigDir().resolve("mcgogame/katago").toAbsolutePath();
        if (Files.isRegularFile(config.resolve(EXECUTABLE)) && Files.isRegularFile(config.resolve("weights.txt.gz"))) {
            writeConfig(config);
            return config;
        }
        String arch = System.getProperty("os.arch", "");
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if ((!arch.equals("amd64") && !arch.equals("x86_64")) || (!WINDOWS && !os.contains("linux"))) return null;

        Path cache = config.resolve(WINDOWS ? "bundled-win-1.16.4" : "bundled-linux-1.16.4");
        if (!Files.isRegularFile(cache.resolve(".ready"))) {
            String archive = WINDOWS ? "windows.zip" : "linux.zip";
            try (InputStream bundle = GoKataGo.class.getResourceAsStream("/katago/" + archive);
                 InputStream weights = GoKataGo.class.getResourceAsStream("/katago/weights.txt.gz")) {
                if (bundle == null || weights == null) return null;
                Files.createDirectories(cache);
                try (var zip = new ZipInputStream(bundle)) {
                    for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                        String name = entry.getName();
                        if (!entry.isDirectory() && !name.contains("/") && !name.contains("\\")
                            && (name.equals(EXECUTABLE) || name.toLowerCase(Locale.ROOT).endsWith(".dll"))) {
                            Files.copy(zip, cache.resolve(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
                Files.copy(weights, cache.resolve("weights.txt.gz"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                if (!Files.isRegularFile(cache.resolve(EXECUTABLE))) return null;
                if (!WINDOWS && !cache.resolve(EXECUTABLE).toFile().setExecutable(true, true)) return null;
                Files.writeString(cache.resolve(".ready"), "1.16.4");
            }
        }
        writeConfig(cache);
        return cache;
    }

    private static void writeConfig(Path dir) throws IOException {
        Path config = dir.resolve("mcgogame.cfg");
        if (Files.exists(config)) return;
        try (InputStream template = GoKataGo.class.getResourceAsStream("/katago/default_gtp.cfg")) {
            if (template == null) throw new IOException("Missing KataGo configuration");
            Files.copy(template, config);
        }
    }
}
