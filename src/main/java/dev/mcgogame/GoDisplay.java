package dev.mcgogame;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class GoDisplay extends BlockEntity {
    private BlockPos source;
    private int width, height;
    private GoReading reading;
    private GoKifu observedRecord;
    private CompletableFuture<GoAnalysis> pending;

    public GoDisplay(BlockPos pos, BlockState state) { super(McGo.DISPLAY, pos, state); }

    public Direction front() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
    public int width() { return width; }
    public int height() { return height; }
    public GoReading reading() { return reading; }

    public static boolean link(Level level, BlockPos clicked, GoBoard board) {
        if (!(level.getBlockEntity(clicked) instanceof GoDisplay panel)) return false;
        Direction front = panel.front(), right = front.getCounterClockWise();
        BlockPos corner = clicked;
        // An interior click can reach the lower left through the connected rectangle.
        while (same(level, corner.below(), front)) corner = corner.below();
        while (same(level, corner.relative(right.getOpposite()), front)) corner = corner.relative(right.getOpposite());
        int width = 1, height = 1;
        while (same(level, corner.relative(right, width), front)) width++;
        while (same(level, corner.above(height), front)) height++;
        if (width * 3L != height * 4L || !(level.getBlockEntity(corner) instanceof GoDisplay anchor)
            || anchor.checkWall(width, height) != Wall.COMPLETE) return false;
        anchor.source = board.getBlockPos().immutable();
        anchor.width = width;
        anchor.height = height;
        anchor.reading = GoReading.from(board.game(), false);
        anchor.observedRecord = null;
        anchor.sync();
        return true;
    }

    private enum Wall { COMPLETE, MISSING, UNLOADED }

    private Wall checkWall(int width, int height) {
        Direction front = front(), right = front.getCounterClockWise();
        boolean unloaded = false;
        for (int y = -1; y <= height; y++) {
            for (int x = -1; x <= width; x++) {
                boolean horizontalEdge = x == -1 || x == width;
                boolean verticalEdge = y == -1 || y == height;
                if (horizontalEdge && verticalEdge) continue;
                BlockPos pos = worldPosition.relative(right, x).above(y);
                if (!level.isLoaded(pos) && level.isInWorldBounds(pos)) unloaded = true;
                else if (same(level, pos, front) == (horizontalEdge || verticalEdge)) return Wall.MISSING;
            }
        }
        return unloaded ? Wall.UNLOADED : Wall.COMPLETE;
    }

    private static boolean same(Level level, BlockPos pos, Direction front) {
        if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        return state.is(McGo.DISPLAY_BLOCK) && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == front;
    }

    static void tick(Level level, BlockPos pos, BlockState state, GoDisplay panel) {
        if (panel.source == null || (level.getGameTime() + pos.asLong()) % 10 != 0) return;
        Wall wall = panel.checkWall(panel.width, panel.height);
        if (wall == Wall.MISSING || (level.isLoaded(panel.source) && GoFurniture.boardAt(level, panel.source) == null)) {
            panel.source = null;
            panel.reading = null;
            panel.observedRecord = null;
            panel.pending = null;
            panel.sync();
            return;
        }
        if (wall != Wall.COMPLETE || !level.isLoaded(panel.source)) return;
        GoBoard board = GoFurniture.boardAt(level, panel.source);
        GoReading current = GoReading.from(board.game(), false);
        GoKifu record = board.game().kifu();
        if (panel.reading == null || !current.equals(panel.reading.withAnalysis(GoAnalysis.PENDING))
            || !record.equals(panel.observedRecord)) {
            panel.observedRecord = record;
            panel.reading = current;
            // The old result belongs to the previous board and will never be displayed.
            panel.sync();
        }
        if (!panel.reading.analysis().pending() || panel.pending != null && !panel.pending.isDone()) return;
        panel.pending = GoScoring.analysis(board.game());
        if (panel.pending != null && panel.pending.isDone()) {
            panel.reading = current.withAnalysis(panel.pending.join());
            panel.pending = null;
            panel.sync();
        }
    }

    private void sync() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (source != null) output.store("source", BlockPos.CODEC, source);
        output.putInt("width", width);
        output.putInt("height", height);
        if (reading != null) {
            output.putString("stones", reading.stones());
            output.putString("dead", reading.dead());
            output.putInt("black", reading.blackPrisoners());
            output.putInt("white", reading.whitePrisoners());
            output.putString("ownership_strength", reading.analysis().ownership());
            output.putInt("black_lead_tenths", reading.analysis().blackLeadTenths());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        source = input.read("source", BlockPos.CODEC).orElse(null);
        width = input.getIntOr("width", 0);
        height = input.getIntOr("height", 0);
        reading = input.getString("stones").map(stones -> new GoReading(stones, input.getStringOr("dead", ""),
            false, BlockPos.ZERO, input.getIntOr("black", 0), input.getIntOr("white", 0),
            input.getString("ownership_strength").map(ownership ->
                new GoAnalysis(ownership, input.getIntOr("black_lead_tenths", 0))).orElse(GoAnalysis.PENDING))).orElse(null);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) { return saveWithoutMetadata(lookup); }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
