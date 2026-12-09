package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.GoBoard;
import com.mojang.math.Axis;
import net.minecraft.core.Direction;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoSpiritHint;
import dev.mcgogame.GoSpiritKind;
import dev.mcgogame.McGo;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class GoBoardRenderer implements BlockEntityRenderer<GoBoard, GoBoardRenderer.State> {
    private static final double STONE_SCALE = 0.047;
    private static final double MODEL_Y_OFFSET = 0.4375 * STONE_SCALE;
    private final ItemModelResolver models;

    GoBoardRenderer(BlockEntityRendererProvider.Context context) {
        models = context.itemModelResolver();
    }

    static final class State extends BlockEntityRenderState {
        final byte[] stones = new byte[GoGame.POINTS];
        final boolean[] dead = new boolean[GoGame.POINTS];
        final ItemStackRenderState[] palette = new ItemStackRenderState[GoGame.PALETTE_SIZE];
        final List<Hand> hands = new ArrayList<>(2);
        boolean showDead;
        final BitSet hidden = new BitSet(GoGame.POINTS);
        int lastPlacedPoint = -1;
        GoSpiritHint hint;
        int span;
        int roads;
        Direction face;

        State() {
            Arrays.setAll(palette, index -> new ItemStackRenderState());
        }
    }

    record Hand(Vec3 shoulder, Vec3 grip, Identifier skin, byte stone, float opening, boolean right) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public void extractRenderState(GoBoard board, State state, float partialTick, Vec3 camera,
                                    ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(board, state, overlay);
        state.hands.clear();
        state.hidden.clear();
        state.lastPlacedPoint = board.game().lastPlacedPoint();
        state.hint = GoSpiritHints.visible(board);
        state.span = board.span();
        state.roads = board.game().size();
        state.face = board.face();
        state.showDead = board.game().phase() != GoGame.Phase.PLAY;
        Arrays.fill(state.stones, (byte) 0);
        for (int point = 0; point < state.roads * state.roads; point++) {
            state.stones[point] = board.game().at(point);
            state.dead[point] = board.game().dead(point);
        }
        if (board.getLevel() == null) return;
        double now = board.getLevel().getGameTime() + partialTick;
        double age = now - board.moveTime();
        Minecraft client = Minecraft.getInstance();
        GoPlayerPlacement.hideHeldStones(board, partialTick, state.hidden);
        if (client.player != null && GoClient.clickedBoard == board && GoClient.placing(client.player)
            && client.options.getCameraType().isFirstPerson()) {
            if (age < GoBoard.RELEASE_TICK) state.hidden.set(board.animatedPoint());
            state.hands.add(hand(board, client.player, age));
        }
        for (byte id = 1; id < state.palette.length; id++) {
            models.updateForTopItem(state.palette[id], new ItemStack(McGo.stoneItem(id)), ItemDisplayContext.NONE,
                board.getLevel(), null, id);
        }
    }

    private static Hand hand(GoBoard board, AbstractClientPlayer avatar, double age) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        boolean right = (avatar.getMainArm() == HumanoidArm.RIGHT) == (GoClient.clickedHand == net.minecraft.world.InteractionHand.MAIN_HAND);
        float side = right ? 1 : -1;
        Vec3 eye = camera.position().subtract(Vec3.atLowerCornerOf(board.getBlockPos()));
        Vec3 shoulder = eye.add(new Vec3(camera.rotation().transform(new org.joml.Vector3f(side * .26f, -.29f, -.03f))));
        Vec3 rest = eye.add(new Vec3(camera.rotation().transform(new org.joml.Vector3f(side * .18f, -.15f, -.42f))));
        Vec3 grip;
        byte held;
        float open;
        int point = board.animatedPoint();
        Vec3 target = board.surface(point, GoBoard.HEIGHT + .009).subtract(Vec3.atLowerCornerOf(board.getBlockPos()));
        Vec3 above = target.relative(board.face(), .095);
        if (age < 5) {
            grip = rest.lerp(above, eased(age / 5));
        } else if (age < GoBoard.RELEASE_TICK) {
            grip = above.lerp(target, eased((age - 5) / (GoBoard.RELEASE_TICK - 5)));
        } else {
            grip = target.lerp(rest, eased((age - GoBoard.RELEASE_TICK) / 7));
        }
        held = age < GoBoard.RELEASE_TICK ? board.game().at(point) : 0;
        open = (float) eased((age - GoBoard.RELEASE_TICK) / 2);
        return new Hand(shoulder, grip, avatar.getSkin().body().texturePath(), held, open, right);
    }

    private static double eased(double time) {
        double t = Math.clamp(time, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        pose.pushPose();
        if (state.face != Direction.UP) {
            pose.translate(.5, 1, .5);
            pose.mulPose(Axis.YP.rotationDegrees(-state.face.toYRot()));
            pose.translate(-.5, 0, -.5);
            pose.mulPose(Axis.XP.rotationDegrees(90));
        }
        for (int point = 0; point < state.roads * state.roads; point++) {
            byte stone = state.stones[point];
            if (stone == 0 || state.hidden.get(point)) continue;
            Vec3 base = at(point, state.span, state.roads, GoBoard.HEIGHT + 0.0006);
            drawStone(state, pose, queue, stone, base);
            if (point == state.lastPlacedPoint) {
                GoGeometry.lastMoveMarker(pose, queue, base.add(0, .022, 0), state.span);
            }
            if (state.showDead && state.dead[point]) {
                GoGeometry.ring(pose, queue, base.add(0, 0.021, 0), 0xfcec795f, state.span);
            }
        }
        if (state.hint != null) {
            Vec3 marker = at(state.hint.point(), state.span, state.roads, GoBoard.HEIGHT + .012);
            GoGeometry.spiritMarker(pose, queue, marker, state.span, GoSpiritKind.byId(state.hint.kind()).tint());
        }
        pose.popPose();
        for (Hand hand : state.hands) {
            GoGeometry.hand(pose, queue, hand, state.lightCoords);
            if (hand.stone() != 0) drawStone(state, pose, queue, hand.stone(), hand.grip().add(0, -0.008, 0));
        }
    }

    private static Vec3 at(int point, int span, int roads, double height) {
        return new Vec3(GoBoard.x(point, roads) * span, height, GoBoard.z(point, roads) * span);
    }

    private static void drawStone(State state, PoseStack pose, SubmitNodeCollector queue, byte stone, Vec3 base) {
        pose.pushPose();
        pose.translate(base.x, base.y + MODEL_Y_OFFSET, base.z);
        pose.scale((float) STONE_SCALE * state.span, (float) STONE_SCALE, (float) STONE_SCALE * state.span);
        state.palette[stone].submit(pose, queue, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
