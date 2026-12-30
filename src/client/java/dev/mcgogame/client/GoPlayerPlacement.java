package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mcgogame.GoBoard;
import dev.mcgogame.GoBowl;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoPickup;
import dev.mcgogame.GoStoneBoard;
import dev.mcgogame.GoStonePlacement;
import dev.mcgogame.McGo;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class GoPlayerPlacement {
    private GoPlayerPlacement() {}

    private record Contact(Vec3 center, Direction face, float scale) {}

    private static final class Active {
        final int playerId;
        final BlockPos source;
        final int point;
        final byte stone;
        final boolean mainHand, pickup;
        final Contact bowl;
        final long started;
        boolean seenInHand;

        Active(int playerId, BlockPos source, int point, byte stone, boolean mainHand, boolean pickup, Contact bowl) {
            this.playerId = playerId;
            this.source = source;
            this.point = point;
            this.stone = stone;
            this.mainHand = mainHand;
            this.pickup = pickup;
            this.bowl = bowl;
            started = level.getGameTime();
        }

        boolean ended() {
            if (level.getGameTime() - started >= GoBoard.ANIMATION_TICKS) return true;
            if (!pickup || !(level.getEntity(playerId) instanceof Avatar player)) return false;
            // The inventory packet may arrive after the animation. Once it arrives,
            // relinquish the hand immediately when the player switches items.
            ItemStack held = mainHand ? player.getMainHandItem() : player.getOffhandItem();
            if (McGo.stone(held) == stone) seenInHand = true;
            else if (seenInHand || !held.isEmpty()) return true;
            return false;
        }

        GoHandMotion.Phase phase(float partialTick) {
            return GoHandMotion.phase((level.getGameTime() - started) + (double) partialTick, pickup);
        }

        boolean matches(GoStoneBoard board) {
            return bowl == null && source.equals(board.getBlockPos()) && point < board.points()
                && board.stoneAt(point) == (pickup ? 0 : stone);
        }

        Contact contact() {
            var entity = level.getBlockEntity(source);
            if (bowl != null) return entity instanceof GoBowl ? bowl : null;
            if (!(entity instanceof GoStoneBoard board) || !matches(board)) return null;
            return new Contact(GoHandMotion.center(board, point, stone), board.face(), board.stoneScale());
        }
    }

    private static final Map<Integer, Active> ACTIVE = new HashMap<>();
    private static ClientLevel level;

    static void tick(Minecraft client) {
        if (level != client.level) {
            ACTIVE.clear();
            level = client.level;
        }
        if (level != null) ACTIVE.values().removeIf(Active::ended);
    }

    static void startPickup(Minecraft client, GoPickup pickup) {
        tick(client);
        // Board pickups also send GoStonePlacement. Only the bowl needs the separate target packet.
        BlockPos pos = BlockPos.containing(pickup.target());
        if (level == null || client.player == null || !(level.getBlockEntity(pos) instanceof GoBowl)) return;
        Vec3 center = pickup.target().add(0, (GoHandMotion.half(pickup.stone()) - GoStoneBoard.STONE_MODEL_OFFSET) * pickup.scale(), 0);
        int id = client.player.getId();
        ACTIVE.put(id, new Active(id, pos, -1, pickup.stone(), true, true, new Contact(center, Direction.UP, pickup.scale())));
    }

    static byte waitingInBowl(GoBowl source, float partialTick) {
        var player = Minecraft.getInstance().player;
        if (player == null || source.getLevel() != level || player.isSpectator() || player.isInvisible()) return 0;
        Active move = ACTIVE.get(player.getId());
        return move != null && move.bowl != null && source.getBlockPos().equals(move.source)
            && !move.phase(partialTick).carrying() ? move.stone : 0;
    }

    static void start(Minecraft client, GoStonePlacement action) {
        tick(client);
        if (level != null && action.point() >= 0 && action.point() < GoGame.POINTS
            && action.stone() > 0 && action.stone() < GoGame.PALETTE_SIZE) {
            // A newer action at this intersection supersedes any previous player's motion.
            ACTIVE.values().removeIf(move -> move.point == action.point() && move.source.equals(action.board()));
            ACTIVE.put(action.playerId(), new Active(action.playerId(), action.board(), action.point(),
                action.stone(), action.mainHand(), action.pickup(), null));
        }
    }

    public static boolean placing(AbstractClientPlayer player, InteractionHand hand) {
        Active move = ACTIVE.get(player.getId());
        return move != null && player.level() == level && !move.pickup
            && move.mainHand == (hand == InteractionHand.MAIN_HAND) && move.contact() != null;
    }

    static void updateVisibleStones(GoStoneBoard board, float partialTick, BitSet hidden, byte[] stones) {
        if (level == null || board.getLevel() != level) return;
        for (Active move : ACTIVE.values()) {
            if (!move.matches(board) || !(level.getEntity(move.playerId) instanceof Avatar avatar)
                || avatar.isInvisible() || avatar.isSpectator()) continue;
            if (move.phase(partialTick).carrying()) {
                if (!move.pickup) hidden.set(move.point);
            } else if (move.pickup) {
                stones[move.point] = move.stone;
            }
        }
    }

    public static boolean renderFirstPerson(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                                            InteractionHand hand, float partialTick, int light) {
        if (level == null || player.level() != level) return false;
        Active move = ACTIVE.get(player.getId());
        if (move == null || (hand == InteractionHand.MAIN_HAND) != move.mainHand) return false;
        var contact = move.contact();
        if (contact == null) return false;
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == move.mainHand;
        return GoHandMotion.animate(pose, queue, player, move.stone, right, light,
            contact.center(), normal(contact.face()), contact.scale(), move.phase(partialTick));
    }

    private static Vec3 normal(Direction face) {
        return new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
    }

    private static void orient(PoseStack pose, Direction face) {
        if (face == Direction.UP) return;
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(90));
    }

    public record Pose(GoBoardRenderer.Hand hand, ItemStackRenderState stone, Vec3 stonePosition,
                       float scale, Direction face, boolean slim, GoHandMesh.Grip fingers) {
        public boolean right() { return hand.right(); }

        public void submit(PoseStack matrices, SubmitNodeCollector queue, int light) {
            Vec3 elbow = GoGeometry.playerArm(matrices, queue, hand, fingers.wrist(), light, slim);
            GoHandMesh.submitAvatar(matrices, queue, fingers, hand.skin(), light, elbow);
            if (stone == null) return;
            matrices.pushPose();
            matrices.translate(stonePosition.x, stonePosition.y, stonePosition.z);
            orient(matrices, face);
            matrices.scale(scale, scale, scale);
            stone.submit(matrices, queue, light, OverlayTexture.NO_OVERLAY, 0);
            matrices.popPose();
        }
    }

    public static Pose extract(Avatar player, AvatarRenderState state, float partialTick, Vec3 offset) {
        var client = Minecraft.getInstance();
        Active move = ACTIVE.get(player.getId());
        if (move == null || player.level() != level || state.isInvisible || state.isSpectator
            || (player == client.player && client.options.getCameraType().isFirstPerson())) return null;
        var contact = move.contact();
        if (contact == null) return null;
        var phase = move.phase(partialTick);
        boolean right = (state.mainArm == HumanoidArm.RIGHT) == move.mainHand;
        Vec3 forward = Vec3.directionFromRotation(0, state.bodyRot);
        Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(right ? .30 : -.30);
        Vec3 shoulder = side.add(0, state.isCrouching ? 1.22 : 1.33, 0).scale(state.scale);
        Vec3 rest = shoulder.add(forward.scale(.26 * state.scale)).add(0, -.56 * state.scale, 0);
        Vec3 target = contact.center()
            .subtract(player.getPosition(partialTick)).subtract(offset);
        Vec3 normal = normal(contact.face());
        // Keep the elbow attached. For distant intersections bridge only the final part of the arc.
        Vec3 delta = target.subtract(shoulder);
        double limit = 1.30 * state.scale;
        Vec3 end = delta.length() > limit ? shoulder.add(delta.normalize().scale(limit)) : target;
        Vec3 grip = phase.position(rest, end, normal, .14);
        Vec3 tangent = shoulder.subtract(grip);
        tangent = tangent.subtract(normal.scale(tangent.dot(normal)));
        if (tangent.lengthSqr() < .0001) tangent = contact.face() == Direction.UP ? forward.reverse() : new Vec3(0,1,0);
        Vec3 back = tangent.normalize().add(normal.scale(.55)).normalize();
        double transfer = GoGeometry.ease((phase.reach() - .72) / .28);
        double extra = Math.min(1, end.distanceTo(target) * 3) * transfer;
        double open = Math.max(phase.open(), extra);
        float scale = (float)(GoHandMotion.HELD + (contact.scale() - GoHandMotion.HELD) * transfer);
        double unit = (state.skin.model() == PlayerModelType.SLIM ? .00168 : .00186) * state.scale;
        double half = GoHandMotion.half(move.stone);
        var fingers = new GoHandMesh.Grip(grip, back, normal, right, unit, Math.min(21, half * scale / unit),
            open, Math.max(phase.slide(), extra));
        var hand = new GoBoardRenderer.Hand(shoulder, grip, state.skin.body().texturePath(), move.stone, (float)open, right);
        ItemStackRenderState stone = null;
        if (phase.carrying()) {
            stone = new ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(stone, new ItemStack(McGo.stoneItem(move.stone)),
                ItemDisplayContext.NONE, level, player, 0);
        }
        Vec3 position = grip.add(target.subtract(end).scale(transfer))
            .add(normal.scale((GoStoneBoard.STONE_MODEL_OFFSET - half) * scale));
        return new Pose(hand, stone, position, scale, contact.face(), state.skin.model() == PlayerModelType.SLIM, fingers);
    }
}
