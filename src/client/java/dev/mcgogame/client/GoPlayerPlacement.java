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

    static GoBoardRenderer.Hand firstPerson(GoStoneBoard board, float partialTick) {
        var client = Minecraft.getInstance();
        if (client.player == null || level != board.getLevel() || !client.options.getCameraType().isFirstPerson()) return null;
        Active move = ACTIVE.get(client.player.getId());
        if (move == null || move.action().pickup() || !matches(move, board)) return null;
        double age = level.getGameTime() + partialTick - move.started();
        if (age < 0 || age >= GoBoard.ANIMATION_TICKS) return null;
        var camera = client.gameRenderer.getMainCamera();
        var origin = Vec3.atLowerCornerOf(board.getBlockPos());
        boolean right = (client.player.getMainArm() == HumanoidArm.RIGHT) == move.action().mainHand();
        float side = right ? 1 : -1;
        Vec3 eye = camera.position().subtract(origin);
        Vec3 shoulder = eye.add(new Vec3(camera.rotation().transform(new Vector3f(side * .26f, -.29f, -.03f))));
        Vec3 rest = eye.add(new Vec3(camera.rotation().transform(new Vector3f(side * .18f, -.15f, -.42f))));
        Vec3 target = board.surface(move.action().point(), GoBoard.HEIGHT + .009).subtract(origin);
        Vec3 grip = grip(board, rest, target, age);
        byte stone = age < GoBoard.RELEASE_TICK ? move.action().stone() : 0;
        return new GoBoardRenderer.Hand(shoulder, grip, client.player.getSkin().body().texturePath(), stone,
            (float) ease((age - GoBoard.RELEASE_TICK) / 2), right);
    }

    public record Pose(GoBoardRenderer.Hand hand, ItemStackRenderState stone, Vec3 stonePosition,
                       float width, float height, boolean slim) {
        public boolean right() { return hand.right(); }

        public void submit(PoseStack matrices, SubmitNodeCollector queue, int light) {
            GoGeometry.playerHand(matrices, queue, hand, light, slim);
            if (stone == null) return;
            matrices.pushPose();
            matrices.translate(stonePosition.x, stonePosition.y, stonePosition.z);
            matrices.scale(width, height, width);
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
        Vec3 grip = grip(board, rest, target, placingAge);
        boolean carrying = placingAge < GoBoard.RELEASE_TICK;
        var hand = new GoBoardRenderer.Hand(shoulder, grip, state.skin.body().texturePath(), action.stone(),
            carrying ? .14f : .9f, right);
        ItemStackRenderState stone = null;
        if (carrying || action.pickup()) {
            stone = new ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(stone, new ItemStack(McGo.stoneItem(action.stone())),
                ItemDisplayContext.NONE, level, player, 0);
        }
        float height = board.stoneScale();
        Vec3 stonePosition = carrying ? grip : target;
        return new Pose(hand, stone, stonePosition, height * board.span(), height, state.skin.model() == PlayerModelType.SLIM);
    }

    private static Vec3 grip(GoStoneBoard board, Vec3 rest, Vec3 target, double age) {
        Vec3 above = target.relative(board.face(), .14);
        int release = GoBoard.RELEASE_TICK;
        if (age < 5) return rest.lerp(above, ease(age / 5));
        if (age < release) return above.lerp(target, ease((age - 5) / (release - 5)));
        double t = (age - release) / (GoBoard.ANIMATION_TICKS - release);
        return target.lerp(rest, ease(t)).relative(board.face(), .15 * Math.sin(Math.PI * t));
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
