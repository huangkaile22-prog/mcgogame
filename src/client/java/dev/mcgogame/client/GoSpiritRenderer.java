package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mcgogame.GoSpirit;
import dev.mcgogame.GoSpiritKind;
import dev.mcgogame.McGo;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;

final class GoSpiritRenderer extends EntityRenderer<GoSpirit, GoSpiritRenderer.State> {
    private static final int GRID = 36;
    private static final int STRIDE = GRID + 1;
    private static final float HEIGHT = 2.75f;

    // Contours in each supplied image's UV space, from the hat down around the shoulders.
    private static final Portrait[] PORTRAITS = {
        portrait(GoSpiritKind.SAI, 1662, 1024,
            .24f, 0, .57f, 0, .62f, .26f, .68f, .38f, .80f, .49f, .84f, .58f,
            .90f, .69f, .98f, .94f, 1, 1, 0, 1, .034f, .85f, .15f, .66f,
            .20f, .57f, .22f, .28f),
        portrait(GoSpiritKind.CHU_YING, 1260, 1159,
            .17f, .095f, .30f, .038f, .76f, .015f, .85f, .14f, .88f, .35f,
            .88f, .49f, .87f, .60f, .97f, .70f, 1, .88f, .99f, 1,
            0, 1, 0, .76f, .08f, .68f, .13f, .58f, .08f, .46f, .10f, .25f),
        portrait(GoSpiritKind.KE_JIE, 261, 261,
            .04f, .04f, .28f, .012f, .70f, .036f, .87f, .09f, .97f, .22f,
            .96f, .36f, .87f, .52f, .85f, .65f, .77f, .80f, .70f, .92f,
            .61f, 1, 0, 1, 0, .74f, .06f, .60f, .02f, .48f)
    };

    private record Portrait(Identifier texture, float width, int[] colors) {}

    GoSpiritRenderer(EntityRendererProvider.Context context) { super(context); }

    static final class State extends EntityRenderState {
        GoSpiritKind kind;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    protected AABB getBoundingBoxForCulling(GoSpirit spirit) {
        return super.getBoundingBoxForCulling(spirit).inflate(HEIGHT * 0.8);
    }

    @Override
    public void extractRenderState(GoSpirit spirit, State state, float partialTick) {
        super.extractRenderState(spirit, state, partialTick);
        state.kind = spirit.kind();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        super.submit(state, pose, queue, camera);
        if (state.isInvisible) return;

        Portrait portrait = PORTRAITS[state.kind.ordinal()];
        double hover = .095 * Math.sin(state.ageInTicks * .12 + state.kind.ordinal() * 1.7);
        int light = LightCoordsUtil.lightCoordsWithEmission(state.lightCoords, 9);
        pose.pushPose();
        pose.translate(0, HEIGHT / 2 + hover, 0);
        pose.mulPose(camera.orientation);
        queue.submitCustomGeometry(pose, RenderTypes.entityTranslucent(portrait.texture()), (transform, buffer) -> {
            int[] colors = portrait.colors();
            for (int y = 0; y < GRID; y++) {
                for (int x = 0; x < GRID; x++) {
                    int top = y * STRIDE + x;
                    int bottom = top + STRIDE;
                    if (((colors[top] | colors[top + 1] | colors[bottom] | colors[bottom + 1]) >>> 24) == 0) continue;
                    vertex(transform, buffer, portrait.width(), x, y + 1, colors[bottom], light);
                    vertex(transform, buffer, portrait.width(), x + 1, y + 1, colors[bottom + 1], light);
                    vertex(transform, buffer, portrait.width(), x + 1, y, colors[top + 1], light);
                    vertex(transform, buffer, portrait.width(), x, y, colors[top], light);
                }
            }
        });
        pose.popPose();
    }

    private static Portrait portrait(GoSpiritKind kind, int imageWidth, int imageHeight, float... contour) {
        int[] colors = new int[STRIDE * STRIDE];
        for (int y = 0; y <= GRID; y++) {
            float v = (float) y / GRID;
            for (int x = 0; x <= GRID; x++) {
                float u = (float) x / GRID;
                float silhouette = smooth(-.055f, .105f, signedDistance(u, v, contour));
                float imageEdge = smooth(0, .065f, Math.min(u, 1 - u)) * smooth(0, .094f, v);
                float dissolve = 1 - smooth(.63f, 1, v);
                float opacity = .89f * silhouette * imageEdge * dissolve;
                colors[y * STRIDE + x] = ((int) (opacity * 255) << 24) | tint(kind.tint(), opacity);
            }
        }
        return new Portrait(McGo.id("textures/spirit/" + kind.id() + ".png"), HEIGHT * imageWidth / imageHeight, colors);
    }

    private static float signedDistance(float u, float v, float[] contour) {
        boolean inside = false;
        float nearest = Float.POSITIVE_INFINITY;
        for (int start = 0, end = contour.length - 2; start < contour.length; end = start, start += 2) {
            float x = contour[start], y = contour[start + 1];
            float dx = contour[end] - x, dy = contour[end + 1] - y;
            float projection = Math.clamp(((u - x) * dx + (v - y) * dy) / (dx * dx + dy * dy), 0, 1);
            float gapX = u - (x + projection * dx), gapY = v - (y + projection * dy);
            nearest = Math.min(nearest, gapX * gapX + gapY * gapY);
            if ((y > v) != (contour[end + 1] > v) && u < x + (v - y) * dx / dy) inside = !inside;
        }
        return (float) Math.sqrt(nearest) * (inside ? 1 : -1);
    }

    private static float smooth(float from, float to, float value) {
        float t = Math.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static int tint(int color, float opacity) {
        float strength = .13f + .32f * (1 - opacity);
        int red = (int) (255 - (255 - ((color >> 16) & 255)) * strength);
        int green = (int) (255 - (255 - ((color >> 8) & 255)) * strength);
        int blue = (int) (255 - (255 - (color & 255)) * strength);
        return (red << 16) | (green << 8) | blue;
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float width,
                               int x, int y, int color, int light) {
        float u = (float) x / GRID, v = (float) y / GRID;
        buffer.addVertex(pose, (u - .5f) * width, (.5f - v) * HEIGHT, 0)
            .setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light).setNormal(pose, 0, 0, 1);
    }
}
