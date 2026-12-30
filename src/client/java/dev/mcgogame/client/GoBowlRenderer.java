package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mcgogame.GoBowl;
import dev.mcgogame.GoGame;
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

final class GoBowlRenderer implements BlockEntityRenderer<GoBowl, GoBowlRenderer.State> {
    private static final int DISPLAY_LIMIT = 16;
    private static final float SCALE = .092f;
    private final ItemModelResolver resolver;

    GoBowlRenderer(BlockEntityRendererProvider.Context context) {
        resolver = context.itemModelResolver();
    }

    static final class State extends BlockEntityRenderState {
        final byte[] stones = new byte[DISPLAY_LIMIT];
        final ItemStackRenderState[] models = new ItemStackRenderState[GoGame.PALETTE_SIZE];
        int size;
        double surface;

        State() {
            Arrays.setAll(models, index -> new ItemStackRenderState());
        }
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(GoBowl bowl, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(bowl, state, overlay);
        byte waiting = GoPlayerPlacement.waitingInBowl(bowl, partialTick);
        int count = bowl.size() + (waiting == 0 ? 0 : 1);
        state.size = Math.min(count, DISPLAY_LIMIT);
        state.surface = GoBowl.surface(count);
        boolean[] resolved = new boolean[GoGame.PALETTE_SIZE];
        for (int i = 0; i < state.size; i++) {
            byte stone = i == 0 && waiting != 0 ? waiting : bowl.stoneAt(count - 1 - i);
            state.stones[i] = stone;
            if (!resolved[stone]) {
                resolver.updateForTopItem(state.models[stone], new ItemStack(McGo.stoneItem(stone)),
                    ItemDisplayContext.NONE, bowl.getLevel(), null, stone);
                resolved[stone] = true;
            }
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        for (int i = 0; i < state.size; i++) {
            int cell = (i * 5 + 6) % DISPLAY_LIMIT;
            pose.pushPose();
            pose.translate(.365 + .09 * (cell % 4), state.surface + .04 + .009 * (cell % 3),
                .365 + .09 * (cell / 4));
            pose.mulPose(Axis.YP.rotationDegrees(i * 37 % 90));
            pose.scale(SCALE, SCALE, SCALE);
            state.models[state.stones[i]].submit(pose, queue, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }
}
