package dev.mcgogame;

import com.mojang.serialization.Codec;
import java.util.BitSet;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.phys.Vec3;

public final class GoBoard extends BlockEntity {
    public static final double HEIGHT = 3 / 16.0;
    public static final double MARGIN = 1 / 16.0;
    public static final int RELEASE_TICK = 8;
    public static final int ANIMATION_TICKS = 15;

    private GoGame game;
    private UUID lastPlayer;
    private GoElder elder;
    private boolean hallBoard;
    private GoRobot robot;

    GoElder elder() {
        if (elder != null && (elder.isRemoved() || !elder.isAlive())) elder = null;
        return elder;
    }

    GoRobot robot() {
        if (robot != null && robot.isRemoved()) robot = null;
        return robot;
    }

    void setRobot(GoRobot robot) { this.robot = robot; }

    void setElder(GoElder elder) { this.elder = elder; }
    private BitSet repeats = new BitSet();
    private int animatedPoint = -1;
    private long moveTime = -100;
    public GoBoard(BlockPos pos, BlockState state) {
        super(McGo.BOARD, pos, state);
        game = new GoGame(GoFurniture.boardRoads(state));
    }

    public boolean isHallBoard() { return hallBoard; }

    public GoGame game() { return game; }
    public int animatedPoint() { return animatedPoint; }
    public long moveTime() { return moveTime; }
    public UUID lastPlayer() { return lastPlayer; }

    public static double x(int point) { return x(point, GoGame.SIZE); }
    public static double z(int point) { return z(point, GoGame.SIZE); }
    public static double x(int point, int size) { return MARGIN + point % size * step(size); }
    public static double z(int point, int size) { return MARGIN + point / size * step(size); }
    private static double step(int size) { return (1 - 2 * MARGIN) / (size - 1); }
    static int snap(double value, int size) {
        return Math.clamp((int) Math.round((value - MARGIN) / step(size)), 0, size - 1);
    }
    public int span() { return GoFurniture.boardSpan(getBlockState()); }

    public Direction face() { return GoFurniture.boardFace(getBlockState()); }

    public Vec3 center() { return surface(game.points() / 2, HEIGHT); }

    public Vec3 surface(int point, double height) {
        if (face() == Direction.UP)
            return Vec3.atLowerCornerOf(worldPosition).add(x(point, game.size()) * span(), height, z(point, game.size()) * span());
        return worldPosition.getCenter().add(0, .5 - z(point, game.size()), 0)
            .relative(face(), height - .5).relative(face().getCounterClockWise(), x(point, game.size()) - .5);
    }

    public int point(Vec3 hit) {
        double x = (hit.x - worldPosition.getX()) / span();
        double z = (hit.z - worldPosition.getZ()) / span();
        if (face() != Direction.UP) {
            var right = face().getCounterClockWise();
            Vec3 delta = hit.subtract(worldPosition.getCenter());
            x = .5 + delta.x * right.getStepX() + delta.z * right.getStepZ();
            z = .5 - delta.y;
        }
        if (x < 0 || x > 1 || z < 0 || z > 1) return -1;
        int size = game.size();
        return snap(z, size) * size + snap(x, size);
    }

    public GoGame.Rejection preview(int point, byte stone, int color) {
        GoGame.Rejection rejection = game.preview(point, stone, color).rejection();
        if (rejection == null && repeats.get(point + (color - 1) * game.points())) return GoGame.Rejection.REPEAT;
        return rejection;
    }

    public void play(ServerPlayer player, ItemStack stack, int point, net.minecraft.world.InteractionHand hand) {
        long now = level.getGameTime();
        byte stone = McGo.stone(stack);
        if (robot() != null && !robot.allows(player, GoGame.color(stone))) return;
        if (elder() != null && !elder.allows(player, GoGame.color(stone))) return;
        GoGame.Move move = game.play(point, stone, GoGame.color(stone));
        if (!move.accepted()) {
            GoFurniture.message(player, move.rejection().name().toLowerCase(java.util.Locale.ROOT));
            return;
        }
        if (elder() != null) elder.playerMoved(move.captures().size());
        if (robot() != null) robot.afterMove();
        stack.shrink(1);
        int[] captured = new int[GoGame.PALETTE_SIZE];
        for (byte taken : move.captures()) captured[taken]++;
        giveStones(player, captured);
        animatedPoint = point;
        moveTime = now;
        lastPlayer = player.getUUID();
        player.swing(hand, true);
        sync();
        GoStonePlacement.send(player, this, point, stone, hand);
    }

    static void giveStones(ServerPlayer player, int[] captured) {
        for (byte stone = 1; stone < captured.length; stone++) {
            int count = captured[stone];
            while (count > 0) {
                int amount = Math.min(count, 64);
                count -= amount;
                ItemStack reward = new ItemStack(McGo.stoneItem(stone), amount);
                insertCaptured(player, reward);
                if (!reward.isEmpty()) player.drop(reward, false);
            }
        }
    }

    private static void insertCaptured(ServerPlayer player, ItemStack reward) {
        var inventory = player.getInventory();
        while (!reward.isEmpty()) {
            int slot = inventory.getSlotWithRemainingSpace(reward);
            if (slot < 0) {
                slot = inventory.getFreeSlot();
                if (slot < 0) return;
                inventory.setItem(slot, reward.split(reward.getCount()));
            } else {
                ItemStack existing = inventory.getItem(slot);
                int amount = Math.min(existing.getMaxStackSize() - existing.getCount(), reward.getCount());
                if (amount <= 0) return;
                existing.grow(amount);
                reward.shrink(amount);
            }
        }
        inventory.setChanged();
    }

    public void take(ServerPlayer player, int point) {
        if (robot() != null) { GoFurniture.message(player, "robot_reserved"); return; }
        if (elder() != null) {
            elder.tellCheating(player);
            return;
        }
        byte stone = game.take(point);
        if (stone == 0) return;
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(McGo.stoneItem(stone)));
        animatedPoint = -1;
        sync();
        GoPickup.animate(player, surface(point, HEIGHT + .013),
            stone, .047f * span());
    }

    public void clear() {
        if (!(level instanceof ServerLevel world)) return;
        // Clear the board without duplicating captured stones.
        dropContents(world);
        game = new GoGame(game.size());
        animatedPoint = -1;
        moveTime = -100;
        sync();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel world) {
            dropContents(world);
        }
        super.preRemoveSideEffects(pos, state);
    }

    private void dropContents(ServerLevel world) {
        int[] counts = new int[GoGame.PALETTE_SIZE];
        for (int point = 0; point < game.points(); point++) counts[game.at(point)]++;
        GoFurniture.dropStones(world, worldPosition, counts);
    }

    public void sync() {
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    private void writeVisible(ValueOutput output) {
        output.putString("stones", game.boardData());
        output.putString("dead", game.deadData());
        output.putInt("turn", game.turn());
        output.putInt("last_placed_point", game.lastPlacedPoint());
        output.putInt("phase", game.phase().ordinal());
        output.putInt("passes", game.passes());
        output.putInt("confirmed", game.confirmed());
        output.putInt("black_prisoners", game.prisoners(GoGame.BLACK));
        output.putInt("white_prisoners", game.prisoners(GoGame.WHITE));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        writeVisible(output);
        if (hallBoard) output.putBoolean("hall_board", true);
        output.store("history", Codec.STRING.listOf(), game.historyData());
        output.store("kifu", GoKifu.CODEC, game.kifu());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        if (level == null || !level.isClientSide()) hallBoard = input.getBooleanOr("hall_board", false);
        game.load(input.getStringOr("stones", ""), input.read("history", Codec.STRING.listOf()).orElse(List.of()),
            input.getStringOr("dead", ""), input.getIntOr("turn", 1),
            GoGame.Phase.values()[Math.clamp(input.getIntOr("phase", 0), 0, 2)],
            input.getIntOr("passes", 0), input.getIntOr("confirmed", 0));
        var recording = input.read("kifu", GoKifu.CODEC).filter(kifu -> kifu.size() == game.size());
        recording.ifPresent(game::restoreKifu);
        input.getInt("last_placed_point").ifPresent(game::restoreLastPlacedPoint);
        int blackPrisoners = input.getIntOr("black_prisoners", -1);
        int whitePrisoners = input.getIntOr("white_prisoners", -1);
        if (blackPrisoners >= 0 && whitePrisoners >= 0) {
            game.restorePrisoners(blackPrisoners, whitePrisoners);
        } else if (recording.isPresent()) {
            GoGame replay = recording.get().lastPosition();
            game.restorePrisoners(replay.prisoners(GoGame.BLACK), replay.prisoners(GoGame.WHITE));
        }
        lastPlayer = input.getString("last_player").map(UUID::fromString).orElse(null);
        animatedPoint = input.getIntOr("animated_point", -1);
        moveTime = input.getLongOr("move_time", -100);
        repeats = BitSet.valueOf(Base64.getDecoder().decode(input.getStringOr("repeats", "")));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, lookup);
        writeVisible(output);
        output.putInt("animated_point", animatedPoint);
        output.putLong("move_time", moveTime);
        if (lastPlayer != null) output.putString("last_player", lastPlayer.toString());
        BitSet forbidden = new BitSet();
        for (int color = 1; color <= 2; color++) {
            for (int point = 0; point < game.points(); point++) {
                if (game.preview(point, (byte) color, color).rejection() == GoGame.Rejection.REPEAT)
                    forbidden.set(point + (color - 1) * game.points());
            }
        }
        output.putString("repeats", Base64.getEncoder().encodeToString(forbidden.toByteArray()));
        return output.buildResult();
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
