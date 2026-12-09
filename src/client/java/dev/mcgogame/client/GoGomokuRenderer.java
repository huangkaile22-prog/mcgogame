package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.GoBoard;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoGomoku;
import dev.mcgogame.McGo;
import java.util.Arrays;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class GoGomokuRenderer implements BlockEntityRenderer<GoGomoku, GoGomokuRenderer.State> {
    private static final float SCALE = .053f;
    private final ItemModelResolver models;

    GoGomokuRenderer(BlockEntityRendererProvider.Context context) { models = context.itemModelResolver(); }

    static final class State extends BlockEntityRenderState {
        final byte[] stones = new byte[GoGomoku.POINTS];
        final ItemStackRenderState[] palette = new ItemStackRenderState[GoGame.PALETTE_SIZE];

        State() { Arrays.setAll(palette, index -> new ItemStackRenderState()); }
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(GoGomoku board, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(board, state, overlay);
        boolean[] resolved = new boolean[GoGame.PALETTE_SIZE];
        for (int point = 0; point < state.stones.length; point++) {
            byte stone = board.stoneAt(point);
            state.stones[point] = stone;
            if (stone != 0 && !resolved[stone]) {
                models.updateForTopItem(state.palette[stone], new ItemStack(McGo.stoneItem(stone)),
                    ItemDisplayContext.NONE, board.getLevel(), null, stone);
                resolved[stone] = true;
            }
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        for (int point = 0; point < state.stones.length; point++) {
            byte stone = state.stones[point];
            if (stone == 0) continue;
            pose.pushPose();
            pose.translate(GoBoard.x(point, GoGomoku.SIZE), GoBoard.HEIGHT + .4375 * SCALE,
                GoBoard.z(point, GoGomoku.SIZE));
            pose.scale(SCALE, SCALE, SCALE);
            state.palette[stone].submit(pose, queue, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }
}
