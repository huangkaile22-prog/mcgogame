package dev.mcgogame.client;

import dev.mcgogame.GoBoard;
import dev.mcgogame.GoFurniture;
import dev.mcgogame.GoGame;
import dev.mcgogame.McGo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class GoCursor {
    private GoCursor() {}

    static void draw(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        if (client.screen != null || player == null
            || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        GoBoard board = GoFurniture.boardAt(client.level, hit.getBlockPos());
        byte stone = McGo.stone(player.getMainHandItem());
        if (stone == 0 && player.getMainHandItem().isEmpty()) stone = McGo.stone(player.getOffhandItem());
        if (board == null || stone == 0 || hit.getDirection() != board.face()) return;
        int point = board.point(hit.getLocation());
        if (point < 0) return;

        Vec3 center = board.surface(point, GoBoard.HEIGHT + .001);
        Vec3 projected = client.gameRenderer.projectPointToScreen(center);
        if (!Double.isFinite(projected.z) || Math.abs(projected.z) > 1
            || Math.abs(projected.x) > 1 || Math.abs(projected.y) > 1) return;
        int x = (int) Math.round((projected.x + 1) * graphics.guiWidth() / 2);
        int y = (int) Math.round((1 - projected.y) * graphics.guiHeight() / 2);
        boolean legal = board.preview(point, stone, GoGame.color(stone)) == null;
        int color = legal ? 0xff83efbc : 0xffff786f;
        // GUI geometry stays visible after the world shader has composited the scene.
        graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xe622292b);
        graphics.fill(x, y, x + 1, y + 1, color);
    }
}
