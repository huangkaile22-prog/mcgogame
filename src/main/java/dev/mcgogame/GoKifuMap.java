package dev.mcgogame;

import java.util.Base64;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

final class GoKifuMap {
    private static final int MAP_SIZE = 128;
    private static final byte PAPER = shade(MapColor.TERRACOTTA_YELLOW);
    private static final byte BORDER = shade(MapColor.WOOD);
    private static final byte LINE = shade(MapColor.COLOR_BROWN);
    private static final byte BLACK = shade(MapColor.COLOR_BLACK);
    private static final byte WHITE = shade(MapColor.QUARTZ);

    private GoKifuMap() {}

    static GoKifu snapshot(GoGame game, int tile) {
        if (tile == 0) return new GoKifu(game.boardData(), game.turn(), 0, List.of(), 0, game.size());
        return quarter(game, tile);
    }

    static GoKifu quarter(GoGame game, int tile) {
        int left = offsetX(tile), top = offsetZ(tile);
        byte[] stones = new byte[game.points()];
        int radius = 3 * span(tile);
        for (int p = 0; p < stones.length; p++) {
            int x = pixel(GoBoard.x(p, game.size()), span(tile) * MAP_SIZE);
            int z = pixel(GoBoard.z(p, game.size()), span(tile) * MAP_SIZE);
            // Both adjacent tiles need the visible edge of a stone drawn over a seam.
            if (x + radius >= left && x - radius < left + MAP_SIZE && z + radius >= top && z - radius < top + MAP_SIZE) {
                stones[p] = game.at(p);
            }
        }
        return new GoKifu(Base64.getEncoder().encodeToString(stones), game.turn(), 0, List.of(), tile, game.size());
    }

    static void attach(ServerLevel world, ItemStack stack, GoKifu record) {
        var id = world.getFreeMapId();
        var data = MapItemSavedData.createFresh(0, 0, (byte) 0, false, false, world.dimension()).locked();
        byte[] colors = pixels(record);
        for (int z = 0; z < MAP_SIZE; z++) {
            for (int x = 0; x < MAP_SIZE; x++) data.setColor(x, z, colors[z * MAP_SIZE + x]);
        }
        world.setMapData(id, data);
        stack.set(DataComponents.MAP_ID, id);
    }

    static byte[] pixels(GoKifu record) {
        GoGame board = record.lastPosition();
        int tile = record.tile();
        int size = span(tile) * MAP_SIZE;
        int left = offsetX(tile), top = offsetZ(tile);
        byte[] image = new byte[MAP_SIZE * MAP_SIZE];
        for (int z = 0; z < MAP_SIZE; z++) {
            for (int x = 0; x < MAP_SIZE; x++) {
                int gx = left + x, gz = top + z;
                image[z * MAP_SIZE + x] = Math.min(Math.min(gx, gz), Math.min(size - 1 - gx, size - 1 - gz)) < 3
                    ? BORDER : PAPER;
            }
        }
        int low = pixel(GoBoard.MARGIN, size), high = pixel(1 - GoBoard.MARGIN, size);
        for (int i = 0; i < board.size(); i++) {
            int line = pixel(GoBoard.x(i, board.size()), size);
            for (int n = low; n <= high; n++) {
                plot(image, line - left, n - top, LINE);
                plot(image, n - left, line - top, LINE);
                if (tile != 0) {
                    plot(image, line + 1 - left, n - top, LINE);
                    plot(image, n - left, line + 1 - top, LINE);
                }
            }
        }
        for (int z = 0; z < board.size(); z++) {
            for (int x = 0; x < board.size(); x++) {
                if (!GoGame.isStar(x, z, board.size())) continue;
                int point = x + z * board.size();
                disk(image, pixel(GoBoard.x(point, board.size()), size) - left, pixel(GoBoard.z(point, board.size()), size) - top,
                    tile == 0 ? 1 : 2, LINE);
            }
        }
        for (int point = 0; point < board.points(); point++) {
            int color = GoGame.color(board.at(point));
            if (color != 0) disk(image, pixel(GoBoard.x(point, board.size()), size) - left,
                pixel(GoBoard.z(point, board.size()), size) - top, 3 * span(tile), color == GoGame.BLACK ? BLACK : WHITE);
        }
        return image;
    }

    static int firstTile(int span) {
        return switch (span) {
            case 2 -> 1;
            case 3 -> 5;
            case 5 -> 14;
            default -> 0;
        };
    }
    private static int span(int tile) { return tile >= 14 ? 5 : tile >= 5 ? 3 : tile >= 1 ? 2 : 1; }
    private static int index(int tile) { return tile - firstTile(span(tile)); }
    private static int offsetX(int tile) { return index(tile) % span(tile) * MAP_SIZE; }
    private static int offsetZ(int tile) { return index(tile) / span(tile) * MAP_SIZE; }
    private static int pixel(double position, int size) { return (int) Math.round(position * size); }
    private static byte shade(MapColor color) { return color.getPackedId(MapColor.Brightness.NORMAL); }

    private static void disk(byte[] image, int cx, int cz, int radius, byte color) {
        for (int z = -radius; z <= radius; z++) {
            for (int x = -radius; x <= radius; x++) {
                if (x * x + z * z <= radius * radius) plot(image, cx + x, cz + z, color);
            }
        }
    }

    private static void plot(byte[] image, int x, int z, byte color) {
        if (x >= 0 && x < MAP_SIZE && z >= 0 && z < MAP_SIZE) image[z * MAP_SIZE + x] = color;
    }
}
