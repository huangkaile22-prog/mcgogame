package dev.mcgogame;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Geometry shared by Go and Gomoku stone rendering and animations. */
public interface GoStoneBoard {
    float STONE_SCALE = .047f;
    double STONE_MODEL_OFFSET = 7 / 16.0;

    BlockPos getBlockPos();
    Level getLevel();
    int roads();
    byte stoneAt(int point);
    Vec3 surface(int point, double height);

    default Direction face() { return Direction.UP; }
    default int span() { return 1; }
    default int points() { return roads() * roads(); }
    default float stoneScale() { return STONE_SCALE * span() * (GoGame.SIZE - 1) / (roads() - 1); }
}
