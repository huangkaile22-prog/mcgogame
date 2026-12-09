package dev.mcgogame;

import java.util.Arrays;
import java.util.Base64;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class GoGomoku extends BlockEntity implements GoStoneBoard {
    public static final int SIZE = 15;
    public static final int POINTS = SIZE * SIZE;
    private static final int[][] AXES = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private final byte[] stones = new byte[POINTS];
    private int turn = GoGame.BLACK;
    private int winner;
    private int occupied;

    GoGomoku(BlockPos pos, BlockState state) { super(McGo.GOMOKU, pos, state); }

    @Override
    public int roads() { return SIZE; }

    @Override
    public Vec3 surface(int point, double height) {
        return Vec3.atLowerCornerOf(worldPosition).add(GoBoard.x(point, SIZE), height, GoBoard.z(point, SIZE));
    }

    int point(Vec3 hit) {
        int x = GoBoard.snap(hit.x - worldPosition.getX(), SIZE);
        int z = GoBoard.snap(hit.z - worldPosition.getZ(), SIZE);
        return x + z * SIZE;
    }

    @Override
    public byte stoneAt(int point) { return stones[point]; }
    public int turn() { return turn; }
    public int winner() { return winner; }
    public boolean finished() { return winner != 0 || occupied == POINTS; }

    boolean place(int point, byte stone) {
        if (finished() || point < 0 || point >= POINTS || stones[point] != 0
            || stone <= 0 || stone >= GoGame.PALETTE_SIZE || GoGame.color(stone) != turn) return false;
        stones[point] = stone;
        occupied++;
        if (hasFive(point, turn)) winner = turn;
        turn = GoGame.opposite(turn);
        sync();
        return true;
    }

    byte take(int point) {
        byte stone = stones[point];
        if (stone == 0) return 0;
        stones[point] = 0;
        occupied--;
        turn = occupied == 0 ? GoGame.BLACK : GoGame.color(stone);
        if (winner == GoGame.color(stone)) {
            int winningColor = winner;
            winner = 0;
            for (int i = 0; i < POINTS; i++) {
                if (GoGame.color(stones[i]) == winningColor && hasFive(i, winningColor)) {
                    winner = winningColor;
                    break;
                }
            }
        }
        sync();
        return stone;
    }

    private boolean hasFive(int point, int color) {
        int x = point % SIZE, z = point / SIZE;
        for (int[] axis : AXES) {
            if (1 + count(x, z, axis[0], axis[1], color) + count(x, z, -axis[0], -axis[1], color) >= 5) return true;
        }
        return false;
    }

    private int count(int x, int z, int dx, int dz, int color) {
        int length = 0;
        for (x += dx, z += dz; x >= 0 && x < SIZE && z >= 0 && z < SIZE; x += dx, z += dz) {
            if (GoGame.color(stones[x + z * SIZE]) != color) break;
            length++;
        }
        return length;
    }

    void reset(ServerLevel world) {
        dropStones(world);
        Arrays.fill(stones, (byte) 0);
        turn = GoGame.BLACK;
        winner = 0;
        occupied = 0;
        sync();
    }

    private void dropStones(ServerLevel world) {
        int[] counts = new int[GoGame.PALETTE_SIZE];
        for (byte stone : stones) counts[stone]++;
        GoFurniture.dropStones(world, worldPosition, counts);
    }

    private void sync() {
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel world) dropStones(world);
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("stones", Base64.getEncoder().encodeToString(stones));
        output.putInt("turn", turn);
        output.putInt("winner", winner);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        byte[] saved = Base64.getDecoder().decode(input.getStringOr("stones", ""));
        Arrays.fill(stones, (byte) 0);
        occupied = 0;
        for (int i = 0; i < Math.min(saved.length, POINTS); i++) {
            if (saved[i] > 0 && saved[i] < GoGame.PALETTE_SIZE) {
                stones[i] = saved[i];
                occupied++;
            }
        }
        turn = Math.clamp(input.getIntOr("turn", GoGame.BLACK), GoGame.BLACK, GoGame.WHITE);
        winner = Math.clamp(input.getIntOr("winner", 0), 0, GoGame.WHITE);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, lookup);
        saveAdditional(output);
        return output.buildResult();
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
