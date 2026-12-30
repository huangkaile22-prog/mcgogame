package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.GoBoard;
import com.mojang.math.Axis;
import net.minecraft.core.Direction;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoSpiritHint;
import dev.mcgogame.GoSpiritKind;
import dev.mcgogame.GoStoneBoard;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.mcgogame.McGo;
import java.util.Arrays;
import java.util.BitSet;
import java.util.WeakHashMap;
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
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class GoBoardRenderer<T extends BlockEntity & GoStoneBoard> implements BlockEntityRenderer<T, GoBoardRenderer.State> {
    private final ItemModelResolver models;
    private final WeakHashMap<GoBoard, GoCaptureMotion> captures = new WeakHashMap<>();

    GoBoardRenderer(BlockEntityRendererProvider.Context context) {
        models = context.itemModelResolver();
    }

    static final class State extends BlockEntityRenderState {
        final byte[] stones = new byte[GoGame.POINTS];
        final boolean[] dead = new boolean[GoGame.POINTS];
        final ItemStackRenderState[] palette = new ItemStackRenderState[GoGame.PALETTE_SIZE];
        final BitSet resolved = new BitSet(GoGame.PALETTE_SIZE);
        float scale;
        boolean showDead;
        final BitSet hidden = new BitSet(GoGame.POINTS);
        final BitSet lifted = new BitSet(GoGame.POINTS);
        double lift;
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
    public void extractRenderState(T board, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(board, state, overlay);
        state.hidden.clear();
        state.lifted.clear();
        state.resolved.clear();
        state.span = board.span();
        state.roads = board.roads();
        state.face = board.face();
        state.scale = board.stoneScale();
        GoGame game = board instanceof GoBoard go ? go.game() : null;
        state.lastPlacedPoint = game == null ? -1 : game.lastPlacedPoint();
        state.hint = board instanceof GoBoard go ? GoSpiritHints.visible(go) : null;
        state.showDead = game != null && game.phase() != GoGame.Phase.PLAY;
        for (int point = 0; point < board.points(); point++) {
            byte stone = board.stoneAt(point);
            state.stones[point] = stone;
            state.dead[point] = state.showDead && game.dead(point);
        }
        GoPlayerPlacement.updateVisibleStones(board, partialTick, state.hidden, state.stones);
        if (board instanceof GoBoard go && go.getLevel() != null) {
            captures.computeIfAbsent(go, key -> new GoCaptureMotion())
                .extract(go.game(), go.getLevel().getGameTime(), partialTick, state);
        }
        for (int point = 0; point < board.points(); point++) resolve(board, state, state.stones[point]);
    }

    private void resolve(T board, State state, byte stone) {
        if (stone == 0 || state.resolved.get(stone)) return;
        models.updateForTopItem(state.palette[stone], new ItemStack(McGo.stoneItem(stone)), ItemDisplayContext.NONE,
            board.getLevel(), null, stone);
        state.resolved.set(stone);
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
        float markerScale = state.scale / GoStoneBoard.STONE_SCALE;
        for (int point = 0; point < state.roads * state.roads; point++) {
            byte stone = state.stones[point];
            if (stone == 0 || state.hidden.get(point)) continue;
            Vec3 base = at(point, state.span, state.roads, GoBoard.HEIGHT + 0.0006);
            if (state.lifted.get(point)) {
                double rise = state.lift * Math.min(.30, state.scale * 2.6);
                float size = state.scale * (float)(1 - GoGeometry.ease((state.lift - .2) / .8));
                if (size > .0001f) drawStone(state, pose, queue, stone, base.add(0, rise, 0), size);
                continue;
            }
            drawStone(state, pose, queue, stone, base, state.scale);
            double markerHeight = state.scale * (GoGame.doubleConvex(stone) ? .59 : .26);
            if (point == state.lastPlacedPoint) {
                GoGeometry.lastMoveMarker(pose, queue, base.add(0, markerHeight, 0), markerScale);
            }
            if (state.showDead && state.dead[point]) {
                GoGeometry.ring(pose, queue, base.add(0, markerHeight, 0), 0xfcec795f, markerScale);
            }
        }
        if (state.hint != null) {
            Vec3 marker = at(state.hint.point(), state.span, state.roads, GoBoard.HEIGHT + .012);
            GoGeometry.spiritMarker(pose, queue, marker, state.span, GoSpiritKind.byId(state.hint.kind()).tint());
        }
        pose.popPose();
    }

    private static Vec3 at(int point, int span, int roads, double height) {
        return new Vec3(GoBoard.x(point, roads) * span, height, GoBoard.z(point, roads) * span);
    }

    private static void drawStone(State state, PoseStack pose, SubmitNodeCollector queue, byte stone, Vec3 base, float scale) {
        pose.pushPose();
        pose.translate(base.x, base.y + GoStoneBoard.STONE_MODEL_OFFSET * scale, base.z);
        pose.scale(scale, scale, scale);
        state.palette[stone].submit(pose, queue, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
