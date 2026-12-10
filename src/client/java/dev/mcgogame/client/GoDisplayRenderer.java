package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mcgogame.GoBoard;
import dev.mcgogame.GoDisplay;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoReading;
import dev.mcgogame.GoScoring;
import dev.mcgogame.McGo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

final class GoDisplayRenderer implements BlockEntityRenderer<GoDisplay, GoDisplayRenderer.State> {
    // Use a vanilla entity layer so shader packs can route the display through their world pipeline.
    private static final RenderType SCREEN = RenderTypes.entityCutoutCull(McGo.id("textures/display/pixel.png"));
    private static final int FULL_BRIGHT = 0xf000f0;

    GoDisplayRenderer(BlockEntityRendererProvider.Context context) {}

    static final class State extends BlockEntityRenderState {
        GoReading reading;
        GoGame board;
        GoScoring.Evaluation estimate;
        float yaw, size;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public boolean shouldRenderOffScreen() { return true; }

    @Override
    public int getViewDistance() { return 128; }

    @Override
    public void extractRenderState(GoDisplay display, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(display, state, overlay);
        if (display.reading() != null && !display.reading().equals(state.reading)) {
            state.board = display.reading().position();
            state.estimate = GoScoring.estimate(state.board, display.reading().analysis());
        }
        state.reading = display.reading();
        state.yaw = -display.front().toYRot();
        state.size = display.width() / 4f;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        if (state.reading == null) return;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        pose.translate(-.5, 0, .503);
        pose.scale(state.size, state.size, 1);
        queue.submitCustomGeometry(pose, SCREEN, (transform, vertices) -> {
            quad(transform, vertices, .09f, .09f, 2.91f, 2.91f, .001f, 0xffd7ae6e);
            for (int line = 0; line < state.board.size(); line++) {
                float p = grid(GoBoard.x(line, state.board.size()));
                quad(transform, vertices, p - .011f, grid(GoBoard.MARGIN), p + .011f,
                    grid(1 - GoBoard.MARGIN), .018f, 0xff574029);
                quad(transform, vertices, grid(GoBoard.MARGIN), p - .005f, grid(1 - GoBoard.MARGIN),
                    p + .005f, .018f, 0xff574029);
            }
            for (int point = 0; point < state.board.points(); point++) {
                float x = grid(GoBoard.x(point, state.board.size())), y = 3 - grid(GoBoard.z(point, state.board.size()));
                int stone = GoGame.color(state.board.at(point));
                float bias = state.reading.analysis().biasAt(point);
                int owner = bias > 0 ? GoGame.BLACK : GoGame.WHITE;
                if (stone != 0) {
                    for (int side = 0; side < 12; side++) {
                        double a = side * Math.PI / 6, b = (side + 1) * Math.PI / 6;
                        int color = stone == GoGame.BLACK ? 0xff1c2024 : 0xfff7f3df;
                        pixel(transform, vertices, x, y, .048f, color);
                        pixel(transform, vertices, x + .061f * (float) Math.cos(a),
                            y + .061f * (float) Math.sin(a), .048f, color);
                        pixel(transform, vertices, x + .061f * (float) Math.cos(b),
                            y + .061f * (float) Math.sin(b), .048f, color);
                        pixel(transform, vertices, x, y, .048f, color);
                    }
                }
                if (GoGrid.visibleBias(bias) && (owner != stone || state.board.dead(point))) {
                    float spacing = grid(GoBoard.x(1, state.board.size())) - grid(GoBoard.x(0, state.board.size()));
                    float half = spacing * (.165f + .12f * Math.abs(bias));
                    int base = stone == 0 ? 0xffad895a : stone == GoGame.BLACK ? 0xff1c2024 : 0xfff7f3df;
                    int tint = net.minecraft.util.ARGB.srgbLerp(GoGrid.markerOpacity(bias), base, GoGrid.markerColor(bias));
                    quad(transform, vertices, x - half, y - half, x + half, y + half, .055f, tint);
                }
            }
        });

        var score = state.estimate.territory().score();
        row(pose, queue, 2.76f, Component.translatable("mcgogame.display_title"), 0xff8de4d1);
        row(pose, queue, 2.47f, state.estimate.result(), 0xfff9da9b);
        if (state.estimate.ready()) row(pose, queue, 2.29f, Component.translatable("mcgogame.score_continued_play"), 0xffa8bcc6);
        row(pose, queue, 2.12f, Component.translatable("mcgogame.display_colors"), 0xffa8bcc6);
        if (state.estimate.ready()) {
            row(pose, queue, 1.84f, Component.translatable("mcgogame.display_stones", score.blackStones(), score.whiteStones()), -1);
            row(pose, queue, 1.56f, Component.translatable("mcgogame.display_territory", score.blackEmpty(), score.whiteEmpty()), -1);
            row(pose, queue, 1.0f, Component.translatable("mcgogame.display_area", score.black(), score.white()), -1);
        }
        row(pose, queue, 1.28f, Component.translatable("mcgogame.display_captures",
            state.reading.blackPrisoners(), state.reading.whitePrisoners()), -1);
        row(pose, queue, .68f, Component.translatable("mcgogame.display_komi"), 0xffa8bcc6);
        pose.popPose();
    }

    private static float grid(double index) { return .09f + 2.82f * (float) index; }

    private static void row(PoseStack pose, SubmitNodeCollector queue, float y, Component text, int color) {
        var font = Minecraft.getInstance().font;
        float scale = Math.min(.018f, .88f / Math.max(1, font.width(text)));
        pose.pushPose();
        pose.translate(3.03, y, .008);
        pose.scale(scale, -scale, scale);
        queue.submitText(pose, 0, 0, text.getVisualOrderText(), false, Font.DisplayMode.NORMAL,
            FULL_BRIGHT, color, 0, 0);
        pose.popPose();
    }

    private static void pixel(PoseStack.Pose transform, VertexConsumer vertices, float x, float y, float z, int color) {
        vertices.addVertex(transform, x, y, z).setColor(color).setUv(.5f, .5f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(transform, 0, 0, 1);
    }

    private static void quad(PoseStack.Pose transform, VertexConsumer vertices, float x1, float y1,
                             float x2, float y2, float z, int color) {
        pixel(transform, vertices, x1, y1, z, color);
        pixel(transform, vertices, x2, y1, z, color);
        pixel(transform, vertices, x2, y2, z, color);
        pixel(transform, vertices, x1, y2, z, color);
    }
}
