package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mcgogame.GoPickup;
import dev.mcgogame.McGo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class GoGeometry {
    private static final int[][] FACES = {
        {0, 2, 3, 1}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 4, 6, 2}, {1, 3, 7, 5}
    };
    private static final int[][] NORMALS = {
        {0, 0, -1}, {0, 0, 1}, {0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}
    };

    private static final int[][] MARKER_CORNERS = {{0, -1}, {-1, 0}, {0, 1}, {1, 0}};

    private static final int GRASP_TICK = 9;
    private static final int PICKUP_TICKS = 18;
    private static GoPickup pickup;
    private static ClientLevel pickupLevel;
    private static long pickupStart;

    private GoGeometry() {}

    static void cancelPickup() {
        pickup = null;
        pickupLevel = null;
    }

    static void startPickup(GoPickup action) {
        pickupLevel = Minecraft.getInstance().level;
        if (pickupLevel == null) return;
        pickup = action;
        pickupStart = pickupLevel.getGameTime();
    }

    public static boolean pickup(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                                 float partialTick, int light) {
        if (pickup == null || player.level() != pickupLevel) return false;
        double age = pickupLevel.getGameTime() - pickupStart + partialTick;
        if (age >= PICKUP_TICKS) {
            pickup = null;
            pickupLevel = null;
            return false;
        }
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 delta = pickup.target().subtract(camera.position());
        var inverse = new Quaternionf(camera.rotation()).conjugate();
        Vec3 target = new Vec3(inverse.transform(new Vector3f((float) delta.x, (float) delta.y, (float) delta.z)));
        Vec3 lift = new Vec3(inverse.transform(new Vector3f(0, .14f, 0)));
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        Vec3 rest = restGrip(right);
        Vec3 grip;
        if (age < 6) {
            grip = rest.lerp(target.add(lift), ease(age / 6));
        } else if (age < GRASP_TICK) {
            grip = target.add(lift.scale(1 - ease((age - 6) / (GRASP_TICK - 6))));
        } else {
            double progress = ease((age - GRASP_TICK) / (PICKUP_TICKS - GRASP_TICK));
            grip = target.lerp(rest, progress).add(lift.scale(Math.sin(Math.PI * progress)));
        }
        float opening = age < GRASP_TICK ? (float) (1 - ease((age - 7) / 2)) : 0;
        renderHand(pose, queue, player, right, grip, opening, light);
        boolean grasped = age >= GRASP_TICK;
        float scale = grasped ? net.minecraft.util.Mth.lerp((float) ease((age - GRASP_TICK) / (PICKUP_TICKS - GRASP_TICK)),
            pickup.scale(), .052f) : pickup.scale();
        drawHeldStone(pose, queue, player, new ItemStack(McGo.stoneItem(pickup.stone())),
            grasped ? grip : target, scale, light);
        return true;
    }

    private static double ease(double time) {
        double t = Math.clamp(time, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static Vec3 restGrip(boolean right) {
        return new Vec3(right ? .18 : -.18, -.15, -.42);
    }

    static void ring(PoseStack pose, SubmitNodeCollector queue, Vec3 center, int color, float span) {
        queue.submitCustomGeometry(pose, RenderTypes.debugQuads(), (transform, vertices) -> {
            for (int side = 0; side < 16; side++) {
                double a = side * Math.PI / 8;
                double b = (side + 1) * Math.PI / 8;
                ringVertex(transform, vertices, center, 0.017 * span, a, color);
                ringVertex(transform, vertices, center, 0.017 * span, b, color);
                ringVertex(transform, vertices, center, 0.022 * span, b, color);
                ringVertex(transform, vertices, center, 0.022 * span, a, color);
            }
        });
    }

    static void lastMoveMarker(PoseStack pose, SubmitNodeCollector queue, Vec3 center, float span) {
        // The same vanilla entity layer as the spectator display remains visible under shader packs.
        diamondMarker(pose, queue, center, .015 * span, 0xff302218, 0xffffcf58);
    }

    static void spiritMarker(PoseStack pose, SubmitNodeCollector queue, Vec3 center, int span, int tint) {
        diamondMarker(pose, queue, center, .023 * span, 0xff28213d, tint);
    }

    private static void diamondMarker(PoseStack pose, SubmitNodeCollector queue, Vec3 center, double radius,
                                      int outline, int fill) {
        var layer = RenderTypes.entityCutoutCull(McGo.id("textures/display/pixel.png"));
        queue.submitCustomGeometry(pose, layer, (transform, vertices) -> {
            for (int i = 0; i < MARKER_CORNERS.length; i++) {
                int next = (i + 1) % MARKER_CORNERS.length;
                markerVertex(transform, vertices, center, i, radius, outline);
                markerVertex(transform, vertices, center, next, radius, outline);
                markerVertex(transform, vertices, center, next, radius * .70, outline);
                markerVertex(transform, vertices, center, i, radius * .70, outline);
            }
            for (int i = 0; i < MARKER_CORNERS.length; i++) {
                markerVertex(transform, vertices, center, i, radius * .70, fill);
            }
        });
    }

    private static void markerVertex(PoseStack.Pose pose, VertexConsumer vertices, Vec3 center, int index,
                                     double radius, int color) {
        int[] corner = MARKER_CORNERS[index];
        vertices.addVertex(pose, (float) (center.x + radius * corner[0]), (float) center.y,
                (float) (center.z + radius * corner[1]))
            .setColor(color).setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(0xf000f0).setNormal(pose, 0, 1, 0);
    }

    private static void ringVertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 center,
                                   double radius, double angle, int color) {
        buffer.addVertex(pose, (float) (center.x + radius * Math.cos(angle)), (float) center.y,
            (float) (center.z + radius * Math.sin(angle))).setColor(color);
    }

    public static void held(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                            ItemStack stack, boolean right, int light) {
        Vec3 grip = restGrip(right);
        renderHand(pose, queue, player, right, grip, 0, light);
        drawHeldStone(pose, queue, player, stack, grip, .052f, light);
    }

    static void renderHand(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                                   boolean right, Vec3 grip, float opening, int light) {
        Vec3 shoulder = new Vec3(right ? .27 : -.27, -.29, -.04);
        hand(pose, queue, new GoBoardRenderer.Hand(shoulder, grip, player.getSkin().body().texturePath(),
            (byte) 0, opening, right), light);
    }

    static void drawHeldStone(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                                      ItemStack stack, Vec3 center, float scale, int light) {
        var state = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack,
            ItemDisplayContext.NONE, player.level(), player, 0);
        pose.pushPose();
        pose.translate(center.x, center.y + .25 * scale, center.z);
        pose.scale(scale, scale, scale);
        state.submit(pose, queue, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    static void hand(PoseStack pose, SubmitNodeCollector queue, GoBoardRenderer.Hand hand, int light) {
        hand(pose, queue, hand, light, false, 0);
    }

    static void sleevedHand(PoseStack pose, SubmitNodeCollector queue, GoBoardRenderer.Hand hand, int light) {
        hand(pose, queue, hand, light, true, 0);
    }

    static void playerHand(PoseStack pose, SubmitNodeCollector queue, GoBoardRenderer.Hand hand, int light, boolean slim) {
        hand(pose, queue, hand, light, false, slim ? .171f : .226f);
    }

    private static void hand(PoseStack pose, SubmitNodeCollector queue, GoBoardRenderer.Hand hand, int light,
                             boolean sleeved, float playerArmWidth) {
        Vec3 flat = hand.grip().subtract(hand.shoulder()).multiply(1, 0, 1).normalize();
        if (flat.lengthSqr() < .0001) flat = new Vec3(0, 0, -1);
        Vec3 wrist = hand.grip().subtract(flat.scale(.092)).add(0, .014, 0);
        Vec3 elbow = hand.shoulder().lerp(wrist, .48).add(0, -.055, 0);
        if (sleeved) {
            beam(pose, queue, hand.shoulder(), elbow, .226f, 0xff31615c, light);
            beam(pose, queue, elbow, wrist.subtract(flat.scale(.065)), .167f, 0xff31615c, light);
            beam(pose, queue, wrist.subtract(flat.scale(.085)), wrist.subtract(flat.scale(.05)),
                .169f, 0xffb39055, light);
        } else if (playerArmWidth > 0) {
            float u = (hand.right() ? 46.5f : 37.5f) / 64;
            float v = (hand.right() ? 22.5f : 54.5f) / 64;
            segment(pose, queue, hand.skin(), hand.shoulder(), elbow, playerArmWidth, light, u, v);
            segment(pose, queue, hand.skin(), elbow, wrist, playerArmWidth * .78f, light, u, v + .047f);
        } else {
            segment(pose, queue, hand.skin(), hand.shoulder(), elbow, .068f, light);
            segment(pose, queue, hand.skin(), elbow, wrist, .052f, light);
        }

        pose.pushPose();
        pose.translate(hand.grip().x, hand.grip().y, hand.grip().z);
        pose.mulPose(new Quaternionf().rotationTo(0, 0, 1, (float) flat.x, 0, (float) flat.z));
        double side = hand.right() ? 1 : -1;
        double spread = hand.opening() * .019;
        box(pose, queue, hand.skin(), light, -.027f, -.004f, -.099f, .027f, .029f, -.045f);
        finger(pose, queue, hand.skin(), light, side * -.012, .009, -.051,
            side * -.008, -.014 - spread, -.024, side * -.002, -.012 - spread, .009, .012f);
        finger(pose, queue, hand.skin(), light, side * .002, .019, -.047,
            side * .003, .023 + spread, -.023, side * .001, .012 + spread, .010, .012f);
        finger(pose, queue, hand.skin(), light, side * .014, .013, -.052,
            side * .019, .010, -.035, side * .018, -.003, -.041, .011f);
        finger(pose, queue, hand.skin(), light, side * .023, .013, -.060,
            side * .028, .007, -.044, side * .025, -.004, -.051, .010f);
        finger(pose, queue, hand.skin(), light, side * -.022, .007, -.077,
            side * -.031, .001, -.061, side * -.024, -.003, -.045, .014f);
        pose.popPose();
    }

    private static void finger(PoseStack pose, SubmitNodeCollector queue, Identifier skin, int light,
                               double rootX, double rootY, double rootZ, double jointX, double jointY,
                               double jointZ, double tipX, double tipY, double tipZ, float width) {
        Vec3 joint = new Vec3(jointX, jointY, jointZ);
        segment(pose, queue, skin, new Vec3(rootX, rootY, rootZ), joint, width, light);
        segment(pose, queue, skin, joint, new Vec3(tipX, tipY, tipZ), width * .84f, light);
    }

    private static void segment(PoseStack pose, SubmitNodeCollector queue, Identifier skin,
                                Vec3 origin, Vec3 tip, float width, int light) {
        segment(pose, queue, skin, origin, tip, width, light, 46.5f / 64, 29.5f / 64);
    }

    private static void segment(PoseStack pose, SubmitNodeCollector queue, Identifier skin,
                                Vec3 origin, Vec3 tip, float width, int light, float u, float v) {
        Vec3 direction = tip.subtract(origin).normalize();
        pose.pushPose();
        pose.translate(origin.x, origin.y, origin.z);
        pose.mulPose(new Quaternionf().rotationTo(0, 0, 1, (float) direction.x, (float) direction.y, (float) direction.z));
        float half = width * 0.5f;
        cuboid(pose, queue, skin, light, 0xffffffff, u, v,
            -half, -half, -half, half, half, (float) origin.distanceTo(tip));
        pose.popPose();
    }

    static void beam(PoseStack pose, SubmitNodeCollector queue, Vec3 start, Vec3 end,
                     float width, int tint, int light) {
        Vec3 offset = end.subtract(start);
        if (offset.lengthSqr() < .000001) return;
        Vec3 axis = offset.normalize();
        pose.pushPose();
        pose.translate(start.x, start.y, start.z);
        pose.mulPose(new Quaternionf().rotationTo(0, 0, 1, (float) axis.x, (float) axis.y, (float) axis.z));
        float half = width / 2;
        cuboid(pose, queue, McGo.id("textures/display/pixel.png"), light, tint, .5f, .5f,
            -half, -half, -half, half, half, (float) offset.length() + half);
        pose.popPose();
    }

    private static void box(PoseStack pose, SubmitNodeCollector queue, Identifier skin, int light,
                            float x1, float y1, float z1, float x2, float y2, float z2) {
        cuboid(pose, queue, skin, light, 0xffffffff, 46.5f / 64, 29.5f / 64, x1, y1, z1, x2, y2, z2);
    }

    private static void cuboid(PoseStack pose, SubmitNodeCollector queue, Identifier texture, int light, int tint,
                               float u, float v, float x1, float y1, float z1, float x2, float y2, float z2) {
        queue.submitCustomGeometry(pose, RenderTypes.entitySolid(texture), (transform, buffer) -> {
            for (int side = 0; side < FACES.length; side++) {
                int[] normal = NORMALS[side];
                for (int vertex : FACES[side]) {
                    buffer.addVertex(transform, (vertex & 1) == 0 ? x1 : x2,
                            (vertex & 2) == 0 ? y1 : y2, (vertex & 4) == 0 ? z1 : z2)
                        .setColor(tint).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(transform, normal[0], normal[1], normal[2]);
                }
            }
        });
    }
}
