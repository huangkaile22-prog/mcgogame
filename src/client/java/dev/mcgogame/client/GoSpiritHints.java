package dev.mcgogame.client;

import dev.mcgogame.GoBoard;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoSpiritHint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class GoSpiritHints {
    private static ClientLevel level;
    private static GoSpiritHint hint;
    private static long started;

    private GoSpiritHints() {}

    static void receive(Minecraft client, GoSpiritHint packet) {
        level = client.level;
        if (level != null && packet.point() >= 0 && packet.point() < GoGame.POINTS) {
            hint = packet;
            started = level.getGameTime();
        }
    }

    static void tick(Minecraft client) {
        if (level != client.level || (level != null && level.getGameTime() - started >= 44)) {
            level = null;
            hint = null;
        }
    }

    public static GoSpiritHint visible(GoBoard board) {
        if (hint == null || level == null || board.getLevel() != level || !hint.board().equals(board.getBlockPos())
            || hint.point() >= board.game().points() || board.game().at(hint.point()) != 0) return null;
        long age = level.getGameTime() - started;
        return age >= 0 && age < 44 && age % 9 < 6 ? hint : null;
    }
}
