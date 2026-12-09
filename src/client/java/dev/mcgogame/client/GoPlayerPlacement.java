package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.GoBoard;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoStonePlacement;
import dev.mcgogame.GoStoneBoard;
import dev.mcgogame.McGo;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import net.minecraft.util.Mth;
import net.minecraft.core.Direction;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class GoPlayerPlacement {
    private GoPlayerPlacement() {}

    private record Active(GoStonePlacement action, long started) {}
    private static final Map<Integer, Active> ACTIVE = new HashMap<>();
    private static ClientLevel level;

    static void tick(Minecraft client) {
        if (level != client.level) {
            ACTIVE.clear();
            level = client.level;
        }
        if (level != null) ACTIVE.values().removeIf(move -> level.getGameTime() - move.started() >= GoBoard.ANIMATION_TICKS);
    }

    static void start(Minecraft client, GoStonePlacement action) {
        tick(client);
        if (level != null && action.point() >= 0 && action.point() < GoGame.POINTS
            && action.stone() > 0 && action.stone() < GoGame.PALETTE_SIZE) {
            ACTIVE.put(action.playerId(), new Active(action, level.getGameTime()));
            if (!action.pickup() && client.player != null && client.player.getId() == action.playerId()) GoGeometry.cancelPickup();
        }
    }

    private static boolean matches(Active move, GoStoneBoard board) {
        var action = move.action();
        if (!action.board().equals(board.getBlockPos()) || action.point() >= board.points()) return false;
        return board.stoneAt(action.point()) == (action.pickup() ? 0 : action.stone());
    }

    public static boolean placing(AbstractClientPlayer player, InteractionHand hand) {
        Active move = ACTIVE.get(player.getId());
        return move != null && player.level() == level && !move.action().pickup()
            && move.action().mainHand() == (hand == InteractionHand.MAIN_HAND)
            && level.getBlockEntity(move.action().board()) instanceof GoStoneBoard board && matches(move, board);
    }

    static void hideHeldStones(GoStoneBoard board, float partialTick, BitSet hidden) {
        if (level == null || board.getLevel() != level) return;
        for (Active move : ACTIVE.values()) {
            var action = move.action();
            if (action.pickup() || level.getGameTime() + partialTick - move.started() >= GoBoard.RELEASE_TICK
                || !(level.getEntity(action.playerId()) instanceof Avatar avatar) || avatar.isInvisible() || avatar.isSpectator()) continue;
            if (matches(move, board)) hidden.set(action.point());
        }
    }

    public static boolean renderFirstPerson(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                                            InteractionHand hand, float partialTick, int light) {
        if (!placing(player, hand)) return false;
        Active move = ACTIVE.get(player.getId());
        if (!(level.getBlockEntity(move.action().board()) instanceof GoStoneBoard board)) return false;
        double age = level.getGameTime() + partialTick - move.started();
        if (age < 0 || age >= GoBoard.ANIMATION_TICKS) return false;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        var inverse = new Quaternionf(camera.rotation()).conjugate();
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == move.action().mainHand();
        Vec3 rest = new Vec3(right ? .18 : -.18, -.15, -.42);
        Vec3 origin = board.surface(move.action().point(), GoBoard.HEIGHT + .016);
        Vec3 target = transform(inverse, origin.subtract(camera.position()));
        double depth = -target.z;
        if (depth < .08) return false;
        // Project the intersection onto the hand layer so a close board cannot pull the mesh into the camera.
        target = target.scale(.48 / depth);
        target = new Vec3(Math.clamp(target.x, -.39, .39), Math.clamp(target.y, -.30, .20), -.48);
        Vec3 normal = transform(inverse, normal(board.face())).multiply(1, 1, 0);
        Vec3 grip = grip(normal, rest, target, age);
        // Move the held hand as one rigid pose instead of stretching an arm toward the board.
        pose.pushPose();
        Vec3 shift = grip.subtract(rest);
        pose.translate(shift.x, shift.y, shift.z);
        GoGeometry.renderHand(pose, queue, player, right, rest, (float) ease((age - GoBoard.RELEASE_TICK) / 2), light);
        if (age < GoBoard.RELEASE_TICK) {
            GoGeometry.drawHeldStone(pose, queue, player, new ItemStack(McGo.stoneItem(move.action().stone())),
                rest, GoGeometry.HELD_STONE_SCALE, light);
        }
        pose.popPose();
        return true;
    }

    private static Vec3 transform(Quaternionf rotation, Vec3 vector) {
        return new Vec3(rotation.transform(new Vector3f((float) vector.x, (float) vector.y, (float) vector.z)));
    }

    private static Vec3 normal(Direction face) {
        return new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
    }

    private static void orient(PoseStack pose, Direction face) {
        if (face == Direction.UP) return;
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(90));
    }

    private static float heldScale(GoStoneBoard board, double placingAge) {
        return Mth.lerp((float) ease((placingAge - 4) / (GoBoard.RELEASE_TICK - 4)), .052f, board.stoneScale());
    }

    public record Pose(GoBoardRenderer.Hand hand, ItemStackRenderState stone, Vec3 stonePosition,
                       float scale, Direction face, boolean slim) {
        public boolean right() { return hand.right(); }

        public void submit(PoseStack matrices, SubmitNodeCollector queue, int light) {
            GoGeometry.playerHand(matrices, queue, hand, light, slim);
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
            || (player == client.player && client.options.getCameraType().isFirstPerson())
            || !(level.getBlockEntity(move.action().board()) instanceof GoStoneBoard board) || !matches(move, board)) return null;
        double age = level.getGameTime() + partialTick - move.started();
        if (age < 0 || age >= GoBoard.ANIMATION_TICKS) return null;

        var action = move.action();
        double placingAge = action.pickup() ? GoBoard.ANIMATION_TICKS - age : age;
        boolean right = (state.mainArm == HumanoidArm.RIGHT) == action.mainHand();
        Vec3 forward = Vec3.directionFromRotation(0, state.bodyRot);
        Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(right ? .30 : -.30);
        Vec3 shoulder = side.add(0, (state.isCrouching ? 1.22 : 1.33) * state.scale, 0);
        Vec3 rest = shoulder.add(forward.scale(.20)).add(0, -.47, 0);
        Vec3 target = board.surface(action.point(), GoBoard.HEIGHT + .016).subtract(player.getPosition(partialTick)).subtract(offset);
        Vec3 normal = normal(board.face());
        Vec3 grip = grip(normal, rest, target, placingAge);
        boolean carrying = placingAge < GoBoard.RELEASE_TICK;
        var hand = new GoBoardRenderer.Hand(shoulder, grip, state.skin.body().texturePath(), action.stone(),
            carrying ? .14f : .9f, right);
        ItemStackRenderState stone = null;
        if (carrying || action.pickup()) {
            stone = new ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(stone, new ItemStack(McGo.stoneItem(action.stone())),
                ItemDisplayContext.NONE, level, player, 0);
        }
        float scale = carrying ? heldScale(board, placingAge) : board.stoneScale();
        Vec3 stonePosition = (carrying ? grip : target).add(normal.scale(GoStoneBoard.STONE_MODEL_OFFSET * scale - .016));
        return new Pose(hand, stone, stonePosition, scale, board.face(), state.skin.model() == PlayerModelType.SLIM);
    }

    private static Vec3 grip(Vec3 normal, Vec3 rest, Vec3 target, double age) {
        Vec3 above = target.add(normal.scale(.14));
        int release = GoBoard.RELEASE_TICK;
        if (age < 5) return rest.lerp(above, ease(age / 5));
        if (age < release) return above.lerp(target, ease((age - 5) / (release - 5)));
        double t = (age - release) / (GoBoard.ANIMATION_TICKS - release);
        return target.lerp(rest, ease(t)).add(normal.scale(.15 * Math.sin(Math.PI * t)));
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
