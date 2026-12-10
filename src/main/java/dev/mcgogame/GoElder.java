package dev.mcgogame;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public final class GoElder extends Villager {
    private static final EntityDataAccessor<Integer> RANK = SynchedEntityData.defineId(GoElder.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Component> MATCH_SIDE = SynchedEntityData.defineId(
        GoElder.class, EntityDataSerializers.COMPONENT);
    private static final EntityDataAccessor<Component> MATCH_OPPONENT = SynchedEntityData.defineId(
        GoElder.class, EntityDataSerializers.COMPONENT);
    private static final EntityDataAccessor<BlockPos> ANIMATION_BOARD = SynchedEntityData.defineId(
        GoElder.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> ANIMATION_POINT = SynchedEntityData.defineId(
        GoElder.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANIMATION_COLOR = SynchedEntityData.defineId(
        GoElder.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> ANIMATION_START = SynchedEntityData.defineId(
        GoElder.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> LAST_PLACEMENT = SynchedEntityData.defineId(
        GoElder.class, EntityDataSerializers.LONG);
    public static final int PLACE_RELEASE_TICK = 12, PLACE_ANIMATION_TICKS = 22;
    private static final int REST_TICKS = 20 * 60 * 10;
    private static final int[] RANK_WEIGHTS = {25, 21, 17, 12, 9, 7, 5, 3, 1};
    private GoBoard board;
    private GoElder guest, host;
    private UUID opponent;
    private boolean hallMember, playing, scoring;
    private long nextMove, seenAt, readyAt, nextExhibition, angerUntil;
    private int revision, strikes;
    private CompletableFuture<Integer> pendingMove;
    private BlockPos matchCushion;
    private int plannedPoint = -1;
    private long releaseAt;

    public GoElder(EntityType<? extends Villager> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RANK, 1);
        builder.define(MATCH_SIDE, Component.empty());
        builder.define(MATCH_OPPONENT, Component.empty());
        builder.define(ANIMATION_BOARD, BlockPos.ZERO);
        builder.define(ANIMATION_POINT, -1);
        builder.define(ANIMATION_COLOR, 0);
        builder.define(ANIMATION_START, -100L);
        builder.define(LAST_PLACEMENT, -100L);
    }

    public int rank() { return entityData.get(RANK); }
    public Component matchSide() { return entityData.get(MATCH_SIDE); }
    public Component matchOpponent() { return entityData.get(MATCH_OPPONENT); }
    public BlockPos animationBoard() { return entityData.get(ANIMATION_BOARD); }
    public int animationPoint() { return entityData.get(ANIMATION_POINT); }
    public int animationColor() { return entityData.get(ANIMATION_COLOR); }
    public long animationStart() { return entityData.get(ANIMATION_START); }
    public long lastPlacement() { return entityData.get(LAST_PLACEMENT); }

    public void setRank(int rank) {
        int newRank = Math.clamp(rank, 1, 9);
        entityData.set(RANK, newRank);
        setItemSlot(EquipmentSlot.HEAD, new ItemStack(McGo.headband(newRank)));
        setDropChance(EquipmentSlot.HEAD, 0);
    }

    static int randomRank(net.minecraft.util.RandomSource random) {
        int roll = random.nextInt(100);
        for (int i = 0; i < RANK_WEIGHTS.length; i++) {
            roll -= RANK_WEIGHTS[i];
            if (roll < 0) return i + 1;
        }
        return 1;
    }

    public static Component rankTitle(int rank) {
        String tier = rank <= 3 ? "player" : rank <= 7 ? "expert" : "master";
        return Component.translatable("mcgogame.rank_" + tier, rank);
    }

    @Override
    protected Component getTypeName() { return rankTitle(rank()); }

    @Override
    protected void registerGoals() { goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.05, true)); }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        long now = level.getGameTime();
        if (getTarget() != null) {
            if (now < angerUntil && getTarget().isAlive() && distanceToSqr(getTarget()) < 32 * 32) return;
            setTarget(null);
            getNavigation().stop();
        }
        if (plannedPoint >= 0 && now >= releaseAt && board != null && !board.isRemoved() && board.elder() == this
            && (guest == null || guest.isAlive() && !guest.isRemoved())) {
            placePlannedMove(level, now);
        }
        if ((now + getId()) % 8 != 0) return;
        if (host != null) {
            if (!host.isAlive() || host.isRemoved() || host.guest != this) {
                host = null;
                clearPresentation();
            }
            else return;
        }
        if (board == null) {
            if (getVehicle() instanceof GoSeat) stopRiding();
            if (hallMember && now >= readyAt && now >= nextExhibition) tryExhibition(level, now);
            return;
        }
        if (board.isRemoved() || board.elder() != this || (guest != null && (!guest.isAlive() || guest.isRemoved()))) {
            release();
            return;
        }
        Player player = opponent == null ? null : level.getPlayerByUUID(opponent);
        if (guest != null ? hasSpectators(level, 18) : player != null && player.isAlive()
            && !player.isSpectator() && player.distanceToSqr(board.center()) < 16 * 16) {
            if (playing) seenAt = now;
        } else if (now - seenAt > 400) {
            release();
            return;
        }
        if (!playing) {
            boolean arrived = approach(board);
            boolean guestArrived = guest == null || guest.approach(board);
            if (arrived && guestArrived) {
                board.clear();
                playing = true;
                seenAt = now;
                nextMove = now + 55;
                updateMatchLabels(level);
                if (player != null) say("rank_match_started", player.getDisplayName());
            } else if (now - seenAt > 300) {
                if (player != null) GoFurniture.message(player, "rank_no_path");
                release();
            }
            return;
        }
        lookAtBoard(this);
        if (guest != null) lookAtBoard(guest);
        if (!scoring && plannedPoint < 0 && (guest != null || board.game().turn() == GoGame.WHITE) && now >= nextMove) {
            move(level, now);
        }
    }

    private boolean hasSpectators(ServerLevel level, int blocks) {
        return level.players().stream().anyMatch(player -> !player.isSpectator()
            && player.distanceToSqr(board == null ? position() : board.center()) < blocks * blocks);
    }

    private void tryExhibition(ServerLevel level, long now) {
        nextExhibition = now + 100 + getRandom().nextInt(140);
        if (!hasSpectators(level, 15)) return;
        var peers = level.getEntitiesOfClass(GoElder.class, getBoundingBox().inflate(12),
            other -> other != this && other.hallMember && other.isFreeForMatch()
                && now >= other.readyAt && now >= other.nextExhibition);
        if (peers.isEmpty()) return;
        GoElder peer = peers.getFirst();
        GoBoard found = findBoard(level, peer.position(), GoBoard::isHallBoard);
        if (found != null) startExhibition(peer, found, now);
    }

    boolean isFreeForMatch() {
        return isAlive() && !isRemoved() && board == null && host == null && getTarget() == null;
    }

    boolean startDirectedMatch(ServerLevel level, GoElder peer) {
        GoBoard found = findBoard(level, peer.position(), candidate -> candidate.game().isUnplayed());
        if (found == null) return false;
        startExhibition(peer, found, level.getGameTime());
        return true;
    }

    private void startExhibition(GoElder peer, GoBoard found, long now) {
        guest = peer;
        peer.host = this;
        peer.revision++;
        reserve(found, now);
    }

    private GoBoard findBoard(ServerLevel level, Vec3 other, Predicate<GoBoard> eligible) {
        BlockPos pos = blockPosition();
        GoBoard closest = null;
        double best = Double.POSITIVE_INFINITY;
        for (BlockPos point : BlockPos.betweenClosed(pos.offset(-12, -2, -12), pos.offset(12, 2, 12))) {
            if (!level.isLoaded(point) || !(level.getBlockEntity(point) instanceof GoBoard candidate)
                || candidate.face() != Direction.UP || candidate.elder() != null || candidate.robot() != null
                || !eligible.test(candidate)) continue;
            Vec3 center = candidate.center();
            double nearby = center.distanceToSqr(other);
            if (nearby > 10 * 10) continue;
            double distance = nearby + center.distanceToSqr(position());
            if (distance < best) {
                closest = candidate;
                best = distance;
            }
        }
        return closest;
    }

    private boolean approach(GoBoard target) {
        if (matchCushion != null && level() instanceof ServerLevel world) {
            if (getVehicle() instanceof GoSeat seat && seat.board().equals(matchCushion)) return true;
            if (GoSeat.isAvailable(world, matchCushion)) {
                Vec3 cushion = Vec3.atBottomCenterOf(matchCushion);
                if (distanceToSqr(cushion) <= 1.16 * 1.16) {
                    getNavigation().stop();
                    if (GoSeat.sit(this, matchCushion)) return true;
                } else if (!getNavigation().isDone() || walkTo(matchCushion)) {
                    return false;
                }
            }
            matchCushion = null;
        }
        Vec3 center = target.center();
        double radius = target.span() / 2.0 + 1.60;
        if (distanceToSqr(center) <= radius * radius) {
            getNavigation().stop();
            return true;
        }
        if (!getNavigation().isDone()) return false;
        for (Direction direction : Direction.orderedByNearest(this)) {
            if (!direction.getAxis().isHorizontal()) continue;
            Vec3 side = center.relative(direction, target.span() / 2.0 + .6);
            if (walkTo(BlockPos.containing(side))) break;
        }
        return false;
    }

    private boolean walkTo(BlockPos pos) {
        var path = getNavigation().createPath(pos, 0);
        return path != null && path.canReach() && getNavigation().moveTo(path, .91);
    }

    private BlockPos chooseCushion(GoBoard target, BlockPos occupied) {
        if (!(level() instanceof ServerLevel world)) return null;
        BlockPos anchor = target.getBlockPos();
        int span = target.span();
        BlockPos best = null;
        double cost = Double.POSITIVE_INFINITY;
        for (BlockPos cell : BlockPos.betweenClosed(anchor.offset(-1, 0, -1), anchor.offset(span, 0, span))) {
            boolean xEdge = cell.getX() < anchor.getX() || cell.getX() >= anchor.getX() + span;
            boolean zEdge = cell.getZ() < anchor.getZ() || cell.getZ() >= anchor.getZ() + span;
            if (xEdge == zEdge || cell.equals(occupied) || !world.isLoaded(cell) || !GoSeat.isAvailable(world, cell)) continue;
            double candidate = distanceToSqr(cell.getCenter());
            if (occupied != null) {
                Vec3 center = target.center();
                Vec3 otherSide = occupied.getCenter().subtract(center);
                if (cell.getCenter().subtract(center).dot(otherSide) >= 0) candidate += 20;
            }
            if (candidate < cost) {
                cost = candidate;
                best = cell.immutable();
            }
        }
        return best;
    }

    private void lookAtBoard(GoElder npc) {
        Vec3 center = board.center();
        npc.getLookControl().setLookAt(center.x, center.y, center.z);
        if (npc.getVehicle() instanceof GoSeat) {
            Vec3 toward = center.subtract(npc.position());
            float yaw = (float) Math.toDegrees(Math.atan2(-toward.x, toward.z));
            npc.setYRot(yaw);
            npc.setYBodyRot(yaw);
        }
    }

    private void reserve(GoBoard target, long now) {
        board = target;
        board.setElder(this);
        matchCushion = chooseCushion(target, null);
        if (guest != null) guest.matchCushion = guest.chooseCushion(target, matchCushion);
        playing = false;
        seenAt = now;
        strikes = 0;
        revision++;
    }

    boolean allows(ServerPlayer player, int color) {
        if (!player.getUUID().equals(opponent)) {
            GoFurniture.message(player, "rank_board_reserved");
            return false;
        }
        if (!playing) {
            GoFurniture.message(player, "rank_arriving");
            return false;
        }
        if (scoring) {
            GoFurniture.message(player, "score_analyzing");
            return false;
        }
        if (color == GoGame.BLACK && board.game().turn() == GoGame.BLACK) return true;
        tellCheating(player);
        return false;
    }

    void playerMoved(int captured) {
        strikes = 0;
        nextMove = level().getGameTime() + 32;
        if (captured > 0) say("rank_player_captured", captured);
        if (level() instanceof ServerLevel world) updateMatchLabels(world);
    }

    void tellCheating(ServerPlayer player) {
        if (!playing || scoring || !player.getUUID().equals(opponent)) return;
        if (++strikes < 3) {
            say("rank_warning", strikes);
            return;
        }
        say("rank_angry");
        finish(player.level(), null, false);
        setTarget(player);
        angerUntil = level().getGameTime() + 500;
    }

    private void move(ServerLevel level, long now) {
        GoGame game = board.game();
        int color = game.turn();
        GoElder actor = guest != null && color == GoGame.WHITE ? guest : this;
        if (pendingMove == null) {
            pendingMove = GoRobotAi.requestRank(game, color, actor.rank(), getRandom().nextLong());
            return;
        }
        if (!pendingMove.isDone()) return;
        int point = pendingMove.getNow(-1);
        pendingMove = null;
        if (point < 0) {
            game.pass(color);
            if (guest == null) say("rank_pass");
            afterNpcMove(level, now);
        } else if (game.preview(point, (byte) color, color).accepted()) {
            plannedPoint = point;
            releaseAt = now + PLACE_RELEASE_TICK;
            actor.entityData.set(ANIMATION_BOARD, board.getBlockPos());
            actor.entityData.set(ANIMATION_POINT, point);
            actor.entityData.set(ANIMATION_COLOR, color);
            actor.entityData.set(ANIMATION_START, now);
        }
    }

    private void placePlannedMove(ServerLevel level, long now) {
        int point = plannedPoint;
        plannedPoint = -1;
        GoGame game = board.game();
        int color = game.turn();
        GoElder actor = guest != null && color == GoGame.WHITE ? guest : this;
        var placed = game.play(point, (byte) color, color);
        if (!placed.accepted()) return;
        actor.entityData.set(LAST_PLACEMENT, now);
        int[] rewards = new int[GoGame.PALETTE_SIZE];
        for (byte stone : placed.captures()) rewards[stone]++;
        GoFurniture.dropStones(level, actor.blockPosition(), rewards);
        if (guest == null) {
            int column = point % board.game().size();
            say("rank_move", String.valueOf((char) ('A' + column + (column >= 8 ? 1 : 0))),
                board.game().size() - point / board.game().size());
            if (!placed.captures().isEmpty()) say("rank_captured", placed.captures().size());
        }
        afterNpcMove(level, now);
    }

    private void afterNpcMove(ServerLevel level, long now) {
        GoGame game = board.game();
        board.sync();
        updateMatchLabels(level);
        if (game.passes() >= 2) {
            if (guest == null && level.getPlayerByUUID(opponent) instanceof ServerPlayer human) conclude(human);
            else release();
        } else if (guest != null && game.kifu().moves().size() >= 180) {
            release();
        } else {
            nextMove = now + 29;
        }
    }

    private void updateMatchLabels(ServerLevel world) {
        int turn = board.game().turn();
        if (guest != null) {
            matchLabels(GoGame.BLACK, getId(), matchRank(guest.rank()), turn);
            guest.matchLabels(GoGame.WHITE, getId(), matchRank(rank()), turn);
        } else {
            var player = world.getPlayerByUUID(opponent);
            if (player != null) matchLabels(GoGame.WHITE, getId(), player.getDisplayName(), turn);
        }
    }

    private static Component matchRank(int rank) {
        return Component.translatable("mcgogame.go_match_rank", rank);
    }

    private void matchLabels(int color, int match, Component other, int turn) {
        Component side = Component.translatable(color == GoGame.BLACK
            ? "mcgogame.go_match_black" : "mcgogame.go_match_white");
        String label = color == turn ? "mcgogame.go_match_playing" : "mcgogame.go_match_side";
        entityData.set(MATCH_SIDE, Component.translatable(label, match, side, matchRank(rank()))
            .withStyle(color == GoGame.BLACK ? net.minecraft.ChatFormatting.GOLD : net.minecraft.ChatFormatting.WHITE));
        entityData.set(MATCH_OPPONENT, Component.translatable("mcgogame.go_match_opponent", other));
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer requester) {
            ItemStack stack = requester.getItemInHand(hand);
            if (stack.is(McGo.MATCH_DIRECTOR)) GoMatchDirector.select(requester, stack, this);
            else ServerPlayNetworking.send(requester, new GoElderDialogue(getId(), revision, status(requester), rank()));
        }
        return InteractionResult.SUCCESS;
    }

    private int status(ServerPlayer player) {
        if (getTarget() != null) return GoElderDialogue.ANGRY;
        if (host != null || guest != null) return GoElderDialogue.EXHIBITION;
        if (board != null && !board.isRemoved()) {
            if (!player.getUUID().equals(opponent)) return GoElderDialogue.RESERVED;
            return playing ? GoElderDialogue.MATCH : GoElderDialogue.ARRIVING;
        }
        return level().getGameTime() < readyAt ? GoElderDialogue.RESTING : GoElderDialogue.READY;
    }

    void choose(ServerPlayer player, int menuRevision, int action) {
        if (menuRevision != revision) return;
        int status = status(player);
        if (action == GoElderDialogue.Choice.INVITE
            && (status == GoElderDialogue.READY || status == GoElderDialogue.RESTING || status == GoElderDialogue.EXHIBITION)) {
            invite(player, status == GoElderDialogue.RESTING);
        } else if ((status == GoElderDialogue.MATCH || status == GoElderDialogue.ARRIVING)
            && action == GoElderDialogue.Choice.RESIGN) {
            say("rank_resigned", player.getDisplayName());
            if (playing) finish(player.level(), null, false);
            else release();
        } else if (status == GoElderDialogue.MATCH && action == GoElderDialogue.Choice.COUNT) {
            conclude(player);
        } else if (status == GoElderDialogue.MATCH && !scoring && action == GoElderDialogue.Choice.PASS
            && board.game().pass(GoGame.BLACK)) {
            board.sync();
            updateMatchLabels(player.level());
            if (board.game().passes() >= 2) conclude(player);
            else nextMove = player.level().getGameTime() + 24;
        }
    }

    private void invite(ServerPlayer player, boolean resting) {
        ItemStack emerald = ItemStack.EMPTY;
        if (resting) {
            emerald = player.getOffhandItem();
            if (!emerald.is(Items.EMERALD)) emerald = player.getInventory().getNonEquipmentItems().stream()
                .filter(stack -> stack.is(Items.EMERALD)).findFirst().orElse(ItemStack.EMPTY);
            if (emerald.isEmpty()) {
                GoFurniture.message(player, "rank_need_emerald");
                return;
            }
        }
        if (host != null) host.release();
        if (guest != null) release();
        GoBoard found = findBoard(player.level(), player.position(), candidate -> true);
        if (found == null) {
            GoFurniture.message(player, "rank_need_board");
            return;
        }
        if (!emerald.isEmpty()) {
            emerald.shrink(1);
            player.getInventory().setChanged();
        }
        opponent = player.getUUID();
        reserve(found, player.level().getGameTime());
        GoFurniture.message(player, "rank_arriving");
    }

    private void conclude(ServerPlayer player) {
        if (scoring) return;
        scoring = true;
        if (pendingMove != null) pendingMove.cancel(false);
        pendingMove = null;
        plannedPoint = -1;
        entityData.set(ANIMATION_POINT, -1);
        int matchRevision = revision;
        var world = player.level();
        GoScoring.settle(board.game()).thenAccept(result -> world.getServer().execute(() -> {
            if (!isAlive() || isRemoved() || revision != matchRevision || board == null
                || board.isRemoved() || board.elder() != this) return;
            say("rank_result", result.settlement());
            finish(world, world.getPlayerByUUID(opponent) instanceof ServerPlayer winner ? winner : null,
                result.ready() && result.blackMarginTenths() > 0);
        }));
    }

    private void finish(ServerLevel level, ServerPlayer player, boolean won) {
        if (won && player != null) {
            ItemStack prize = new ItemStack(McGo.headband(rank()));
            if (!player.addItem(prize) && !prize.isEmpty()) player.drop(prize, false);
            GoFurniture.message(player, "rank_reward", rank());
        }
        readyAt = level.getGameTime() + REST_TICKS;
        release();
    }

    private void release() {
        revision++;
        scoring = false;
        if (pendingMove != null) pendingMove.cancel(false);
        pendingMove = null;
        plannedPoint = -1;
        clearPresentation();
        if (board != null && board.elder() == this) board.setElder(null);
        board = null;
        opponent = null;
        playing = false;
        long retry = level().getGameTime() + 320;
        if (guest != null) {
            guest.host = null;
            guest.clearPresentation();
            guest.revision++;
            guest.nextExhibition = retry;
            guest.getNavigation().stop();
            guest = null;
        }
        nextExhibition = retry;
        getNavigation().stop();
    }

    private void clearPresentation() {
        entityData.set(MATCH_SIDE, Component.empty());
        entityData.set(MATCH_OPPONENT, Component.empty());
        entityData.set(ANIMATION_POINT, -1);
        matchCushion = null;
        if (getVehicle() instanceof GoSeat) stopRiding();
    }

    private void say(String key, Object... arguments) {
        if (level() instanceof ServerLevel level) {
            var speech = Component.translatable("chat.type.text", getDisplayName(),
                Component.translatable("mcgogame." + key, arguments));
            level.getServer().getPlayerList().broadcastSystemMessage(speech, false);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("go_rank", rank());
        output.putBoolean("go_hall_member", hallMember);
        output.putLong("ready_at", readyAt);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        hallMember = input.getBooleanOr("go_hall_member", false);
        int stored = input.getIntOr("go_rank", hallMember ? 0 : 1);
        setRank(stored == 0 ? randomRank(getRandom()) : stored);
        readyAt = input.getLongOr("ready_at", 0);
    }
}
