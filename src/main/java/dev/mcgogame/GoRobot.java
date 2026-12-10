package dev.mcgogame;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public final class GoRobot extends BlockEntity {
    public static final int RELEASE_TICK = 12;
    public static final int ANIMATION_TICKS = 23;
    private GoBoard board;
    private UUID player;
    private int difficulty, color, session;
    private long nextMove, playerSeen;
    private CompletableFuture<Integer> calculation;
    private boolean scoring;
    private int pendingPoint = -1;
    private Vec3 target;
    private long animationStart = -1000;
    private int animationColor;

    public GoRobot(BlockPos pos, BlockState state) { super(McGo.ROBOT, pos, state); }

    public Direction facing() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
    public Vec3 target() { return target; }
    public long animationStart() { return animationStart; }
    int humanColor() { return GoGame.opposite(color); }
    public int animationColor() { return animationColor; }

    GoRobotControl.Menu dialogue(ServerPlayer requester) {
        int status = board == null ? GoRobotControl.Menu.IDLE
            : requester.getUUID().equals(player) ? GoRobotControl.Menu.PLAYER : GoRobotControl.Menu.BUSY;
        return new GoRobotControl.Menu(worldPosition, session, status);
    }

    void control(ServerPlayer requester, int revision, int option) {
        if (session != revision) return;
        if (board == null) {
            if (option >= 0 && option <= 2) start(requester, option);
        } else if (requester.getUUID().equals(player)) {
            if (option == GoRobotControl.STOP) {
                announce("robot_stopped");
                end();
            } else if (!scoring && option == GoRobotControl.PASS && board.game().turn() != color) {
                board.game().pass(board.game().turn());
                board.sync();
                afterMove();
            }
        }
    }

    private void start(ServerPlayer requester, int selected) {
        var world = requester.level();
        Direction face = facing();
        GoBoard found = findBoard(world, face);
        if (found == null) {
            GoFurniture.message(requester, "robot_no_board");
            return;
        }
        if (found.robot() != null || found.elder() != null) {
            GoFurniture.message(requester, "robot_reserved");
            return;
        }
        found.clear();
        board = found;
        board.setRobot(this);
        player = requester.getUUID();
        difficulty = selected;
        color = world.getRandom().nextBoolean() ? GoGame.BLACK : GoGame.WHITE;
        session++;
        playerSeen = world.getGameTime();
        nextMove = playerSeen + 8;
        BlockPos bell = nearbyBell(world);
        if (bell != null) GoTurnBell.setTurn(world, bell, false, false);
        announce(color == GoGame.BLACK ? "robot_start_black" : "robot_start_white");
        announceTurn();
    }

    private GoBoard findBoard(ServerLevel world, Direction preferred) {
        GoBoard found = GoFurniture.boardAt(world, worldPosition.relative(preferred));
        if (found != null) return found;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (direction == preferred) continue;
            found = GoFurniture.boardAt(world, worldPosition.relative(direction));
            if (found != null) {
                world.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction));
                return found;
            }
        }
        return null;
    }

    boolean allows(ServerPlayer requester, int stoneColor) {
        if (!requester.getUUID().equals(player)) {
            GoFurniture.message(requester, "robot_reserved");
            return false;
        }
        if (scoring) {
            GoFurniture.message(requester, "score_analyzing");
            return false;
        }
        if (stoneColor != color && board.game().turn() == stoneColor) return true;
        GoFurniture.message(requester, "robot_wait");
        return false;
    }

    void afterMove() {
        if (!(level instanceof ServerLevel world) || board == null) return;
        if (board.game().passes() >= 2) {
            if (scoring) return;
            scoring = true;
            int match = session;
            GoScoring.settle(board.game()).thenAccept(result -> world.getServer().execute(() -> {
                if (session != match || isRemoved() || board == null || board.isRemoved() || board.robot() != this) return;
                announce("robot_result", result.settlement());
                end();
            }));
            return;
        }
        int turn = board.game().turn();
        BlockPos bell = nearbyBell(world);
        if (bell != null) GoTurnBell.setTurn(world, bell, turn == GoGame.WHITE, true);
        nextMove = world.getGameTime() + 8;
        announceTurn();
    }

    private BlockPos nearbyBell(ServerLevel world) {
        BlockPos anchor = board.getBlockPos();
        int span = board.span();
        double nearest = Double.POSITIVE_INFINITY;
        BlockPos chosen = null;
        for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-1, 0, -1), anchor.offset(span, 0, span))) {
            if (world.isLoaded(pos) && world.getBlockState(pos).getBlock() instanceof GoTurnBell) {
                double distance = worldPosition.distSqr(pos);
                if (distance < nearest) {
                    nearest = distance;
                    chosen = pos.immutable();
                }
            }
        }
        return chosen;
    }

    private void announceTurn() {
        boolean black = board.game().turn() == GoGame.BLACK;
        announce(black ? "robot_turn_black" : "robot_turn_white");
    }

    private void announce(String key, Object... args) {
        if (level instanceof ServerLevel world) {
            world.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("mcgogame." + key, args), false);
        }
    }

    static void tick(Level level, BlockPos pos, BlockState state, GoRobot robot) {
        if (level instanceof ServerLevel world) robot.tickServer(world);
    }

    private void tickServer(ServerLevel world) {
        if (board == null) return;
        if (board.isRemoved() || board.robot() != this) {
            end();
            return;
        }
        long now = world.getGameTime();
        var opponent = world.getPlayerByUUID(player);
        if (opponent != null && opponent.isAlive() && opponent.distanceToSqr(board.center()) < 32 * 32) playerSeen = now;
        else if (now - playerSeen > 600) {
            end();
            return;
        }
        if (scoring) return;
        if (pendingPoint >= 0) {
            if (now - animationStart >= RELEASE_TICK) {
                int point = pendingPoint;
                pendingPoint = -1;
                var result = board.game().play(point, (byte) color, color);
                if (result.accepted()) {
                    int[] captures = new int[GoGame.PALETTE_SIZE];
                    for (byte stone : result.captures()) captures[stone]++;
                    GoFurniture.dropStones(world, worldPosition, captures);
                    board.sync();
                    afterMove();
                }
            }
            return;
        }
        if (board.game().turn() != color || now < nextMove || now - animationStart < ANIMATION_TICKS) return;
        if (calculation == null) {
            calculation = GoRobotAi.request(board.game(), color, difficulty, world.getRandom().nextLong());
        } else if (calculation.isDone()) {
            int point = calculation.getNow(-1);
            calculation = null;
            if (point < 0) {
                board.game().pass(color);
                board.sync();
                announce("robot_pass");
                afterMove();
            } else if (board.game().preview(point, (byte) color, color).accepted()) {
                pendingPoint = point;
                target = board.surface(point, GoBoard.HEIGHT + .02);
                animationStart = now;
                animationColor = color;
                sync();
            }
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel) end();
        super.preRemoveSideEffects(pos, state);
    }

    private void end() {
        if (board != null && board.robot() == this) board.setRobot(null);
        board = null;
        player = null;
        scoring = false;
        session++;
        if (calculation != null) calculation.cancel(false);
        calculation = null;
        pendingPoint = -1;
        target = null;
        sync();
    }

    private void sync() {
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        target = input.read("arm_target", Vec3.CODEC).orElse(null);
        animationStart = input.getLongOr("arm_start", -1000);
        animationColor = input.getIntOr("arm_color", 0);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, lookup);
        if (target != null) output.store("arm_target", Vec3.CODEC, target);
        output.putLong("arm_start", animationStart);
        output.putInt("arm_color", animationColor);
        return output.buildResult();
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
