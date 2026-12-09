package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.GoBoard;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoStonePlacement;
import dev.mcgogame.McGo;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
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

    static void hideHeldStones(GoBoard board, float partialTick, BitSet hidden) {
        var client = Minecraft.getInstance();
        if (level == null || board.getLevel() != level) return;
        for (Active move : ACTIVE.values()) {
            var action = move.action();
            if (!action.board().equals(board.getBlockPos()) || level.getGameTime() + partialTick - move.started() >= GoBoard.RELEASE_TICK
                || !(level.getEntity(action.playerId()) instanceof Avatar avatar) || avatar.isInvisible() || avatar.isSpectator()
                || (avatar == client.player && client.options.getCameraType().isFirstPerson())) continue;
            if (action.point() < board.game().points() && board.game().at(action.point()) == action.stone()) hidden.set(action.point());
        }
    }

    public record Pose(GoBoardRenderer.Hand hand, ItemStackRenderState stone, int span, boolean slim) {
        public boolean right() { return hand.right(); }

        public void submit(PoseStack matrices, SubmitNodeCollector queue, int light) {
            GoGeometry.playerHand(matrices, queue, hand, light, slim);
            if (stone == null) return;
            Vec3 grip = hand.grip();
            matrices.pushPose();
            matrices.translate(grip.x, grip.y, grip.z);
            matrices.scale(.047f * span, .047f, .047f * span);
            stone.submit(matrices, queue, light, OverlayTexture.NO_OVERLAY, 0);
            matrices.popPose();
        }
    }

    public static Pose extract(Avatar player, AvatarRenderState state, float partialTick, Vec3 offset) {
        var client = Minecraft.getInstance();
        Active move = ACTIVE.get(player.getId());
        if (move == null || player.level() != level || state.isInvisible || state.isSpectator
            || (player == client.player && client.options.getCameraType().isFirstPerson())
            || !(level.getBlockEntity(move.action().board()) instanceof GoBoard board)) return null;
        double age = level.getGameTime() + partialTick - move.started();
        if (age < 0 || age >= GoBoard.ANIMATION_TICKS) return null;

        var action = move.action();
        if (action.point() >= board.game().points()) return null;
        boolean right = (state.mainArm == HumanoidArm.RIGHT) == action.mainHand();
        Vec3 forward = Vec3.directionFromRotation(0, state.bodyRot);
        Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(right ? .30 : -.30);
        Vec3 shoulder = side.add(0, (state.isCrouching ? 1.22 : 1.33) * state.scale, 0);
        Vec3 rest = shoulder.add(forward.scale(.20)).add(0, -.47, 0);
        Vec3 target = board.surface(action.point(), GoBoard.HEIGHT + .016).subtract(player.getPosition(partialTick)).subtract(offset);
        Vec3 above = target.relative(board.face(), .14);
        int release = GoBoard.RELEASE_TICK;
        Vec3 grip;
        if (age < 5) grip = rest.lerp(above, ease(age / 5));
        else if (age < release) grip = above.lerp(target, ease((age - 5) / (release - 5)));
        else {
            double t = (age - release) / (GoBoard.ANIMATION_TICKS - release);
            grip = target.lerp(rest, ease(t)).relative(board.face(), .15 * Math.sin(Math.PI * t));
        }
        var hand = new GoBoardRenderer.Hand(shoulder, grip, state.skin.body().texturePath(), action.stone(),
            age < release ? .14f : .9f, right);
        ItemStackRenderState stone = null;
        if (age < release) {
            stone = new ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(stone, new ItemStack(McGo.stoneItem(action.stone())),
                ItemDisplayContext.NONE, level, player, 0);
        }
        return new Pose(hand, stone, board.span(), state.skin.model() == PlayerModelType.SLIM);
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
