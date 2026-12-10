package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Matrix3f;
import dev.mcgogame.GoPickup;
import dev.mcgogame.McGo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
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

    static final float HELD_STONE_SCALE = .052f;
    private record SkinSample(float u, float v) {}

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
        Vec3 grip = pickupGrip(rest, target, lift, age);
        float opening = age < GRASP_TICK ? (float) (1 - ease((age - 7) / 2)) : 0;
        renderHand(pose, queue, right, grip, opening);
        boolean grasped = age >= GRASP_TICK;
        float scale = grasped ? net.minecraft.util.Mth.lerp((float) ease((age - GRASP_TICK) / (PICKUP_TICKS - GRASP_TICK)),
            pickup.scale(), HELD_STONE_SCALE) : pickup.scale();
        drawHeldStone(pose, queue, player, new ItemStack(McGo.stoneItem(pickup.stone())),
            grasped ? grip : target, scale, light);
        return true;
    }

    static double ease(double time) {
        double t = Math.clamp(time, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static Vec3 placementGrip(Vec3 rest, Vec3 target, Vec3 lift, double age, int release, int duration) {
        double pickupAge = age < release
            ? net.minecraft.util.Mth.lerp(age / release, PICKUP_TICKS, GRASP_TICK)
            : net.minecraft.util.Mth.lerp((age - release) / (duration - release), GRASP_TICK, 0);
        return pickupGrip(rest, target, lift, pickupAge);
    }

    private static Vec3 pickupGrip(Vec3 rest, Vec3 target, Vec3 lift, double age) {
        if (age < 6) return rest.lerp(target.add(lift), ease(age / 6));
        if (age < GRASP_TICK) return target.add(lift.scale(1 - ease((age - 6) / (GRASP_TICK - 6))));
        double progress = ease((age - GRASP_TICK) / (PICKUP_TICKS - GRASP_TICK));
        return target.lerp(rest, progress).add(lift.scale(Math.sin(Math.PI * progress)));
    }

    static Vec3 restGrip(boolean right) {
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
        renderHand(pose, queue, right, grip, 0);
        drawHeldStone(pose, queue, player, stack, grip, HELD_STONE_SCALE, light);
    }

    static void renderHand(PoseStack pose, SubmitNodeCollector queue,
                                   boolean right, Vec3 grip, float opening) {
        double side = right ? 1 : -1;
        Vec3 wrist = grip.add(side * .085, -.059, .075);
        Vec3 shoulder = new Vec3(side * .52, -.54, -.38);
        Vec3 elbow = shoulder.lerp(wrist, .48).add(side * .025, -.035, 0);
        var layer = RenderTypes.entityTranslucent(McGo.id("textures/display/pixel.png"));
        queue.submitCustomGeometry(pose, layer, (view, vertices) -> {
            armPart(view, vertices, shoulder, elbow, .077, .059);
            armPart(view, vertices, elbow, wrist, .064, .052);
            armPart(view, vertices, grip.add(side * .029, -.011, .015), grip.add(side * .09, -.069, .075),
                .054, .033);
            float release = Math.clamp(opening, 0, 1);
            fingerPart(view, vertices, grip.add(side * .042, .007, .014), side, -.13 - release * .18, .047);
            fingerPart(view, vertices, grip.add(side * .041, -.018, .020), side, .10 + release * .18, .044);
            fingerPart(view, vertices, grip.add(side * .051, -.022, .030), side, .44, .031);
            fingerPart(view, vertices, grip.add(side * .054, -.029, .036), side, .56, .026);
            fingerPart(view, vertices, grip.add(side * .055, -.044, .018), side, -.48, .030);
        });
    }

    private static SkinSample handSample(boolean right) {
        return new SkinSample((right ? 45.5f : 37.5f) / 64, (right ? 30.5f : 62.5f) / 64);
    }

    private static void fingerPart(PoseStack.Pose pose, VertexConsumer vertices, Vec3 start, double side,
                                   double pitch, double length) {
        Vec3 joint = start.add(-side * Math.cos(pitch) * length * .55, -Math.sin(pitch) * length * .55, 0);
        Vec3 end = joint.add(-side * Math.cos(pitch + .16) * length * .45, -Math.sin(pitch + .16) * length * .45, -.004);
        armPart(pose, vertices, start, joint, .011, .012);
        armPart(pose, vertices, joint, end, .010, .011);
    }

    private static void armPart(PoseStack.Pose pose, VertexConsumer vertices, Vec3 from, Vec3 to, double width,
                                double depth) {
        // Build the hand in camera space without a scale or an axis rotation near the projection plane.
        Vec3 forward = to.subtract(from).normalize();
        Vec3 across = forward.cross(new Vec3(0, 0, 1)).normalize().scale(width * .5);
        Vec3 thickness = forward.cross(across.normalize()).scale(depth * .5);
        var corners = new Vec3[8];
        for (int i = 0; i < corners.length; i++) {
            corners[i] = ((i & 4) == 0 ? from : to)
                .add(across.scale((i & 1) == 0 ? -1 : 1)).add(thickness.scale((i & 2) == 0 ? -1 : 1));
        }
        for (int[] face : FACES) {
            Vec3 normal = corners[face[1]].subtract(corners[face[0]])
                .cross(corners[face[2]].subtract(corners[face[0]])).normalize();
            int tint = normal.y > .45 ? 0xffb88360 : normal.y < -.45 ? 0xff87583e : 0xffa47151;
            for (int i = 0; i < face.length; i++) {
                Vec3 point = corners[face[i]];
                float u = 0.5f + (i < 2 ? -.019f : .019f);
                float v = 0.5f + (i == 0 || i == 3 ? -.017f : .008f);
                vertices.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(tint)
                    .setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0)
                    .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
            }
        }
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
        var palm = handSample(hand.right());
        if (sleeved) {
            beam(pose, queue, hand.shoulder(), elbow, .226f, 0xff31615c, light);
            beam(pose, queue, elbow, wrist.subtract(flat.scale(.065)), .167f, 0xff31615c, light);
            beam(pose, queue, wrist.subtract(flat.scale(.085)), wrist.subtract(flat.scale(.05)),
                .169f, 0xffb39055, light);
        } else if (playerArmWidth > 0) {
            float v = (hand.right() ? 22.5f : 54.5f) / 64;
            segment(pose, queue, hand.skin(), hand.shoulder(), elbow, playerArmWidth, light, new SkinSample(palm.u(), v));
            segment(pose, queue, hand.skin(), elbow, wrist, playerArmWidth * .78f, light, new SkinSample(palm.u(), v + .047f));
        } else {
            segment(pose, queue, hand.skin(), hand.shoulder(), elbow, .068f, light, palm);
            segment(pose, queue, hand.skin(), elbow, wrist, .052f, light, palm);
        }

        pose.pushPose();
        pose.translate(hand.grip().x, hand.grip().y, hand.grip().z);
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(flat.x, flat.z)));
        double side = hand.right() ? 1 : -1;
        float opening = Math.clamp(hand.opening(), 0, 1);
        skinBox(pose, queue, hand.skin(), light, palm, -.027f, -.004f, -.099f, .027f, .029f, -.045f);
        finger(pose, queue, hand.skin(), light, palm, side * -.012, .009, -.050, 19 + 8 * opening, -11, .011f);
        finger(pose, queue, hand.skin(), light, palm, side * .002, .019, -.047, -10 - 8 * opening, 12, .011f);
        finger(pose, queue, hand.skin(), light, palm, side * .014, .013, -.055, 28, 23, .010f);
        finger(pose, queue, hand.skin(), light, palm, side * .023, .013, -.066, 38, 27, .009f);
        finger(pose, queue, hand.skin(), light, palm, side * -.023, .007, -.079, 44, -24, .013f);
        pose.popPose();
    }

    private static void finger(PoseStack pose, SubmitNodeCollector queue, Identifier skin, int light, SkinSample sample,
                               double x, double y, double z, float pitch, float bend, float width) {
        float half = width * .5f;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        skinBox(pose, queue, skin, light, sample, -half, -half, 0, half, half, .025f);
        pose.translate(0, 0, .024);
        pose.mulPose(Axis.XP.rotationDegrees(bend));
        skinBox(pose, queue, skin, light, sample, -half * .8f, -half * .8f, 0, half * .8f, half * .8f, .017f);
        pose.popPose();
    }

    private static void segment(PoseStack pose, SubmitNodeCollector queue, Identifier skin,
                                Vec3 origin, Vec3 tip, float width, int light, SkinSample sample) {
        Vec3 offset = tip.subtract(origin);
        double length = offset.length();
        if (length < .0001) return;
        Vec3 forward = offset.scale(1 / length);
        Vec3 reference = Math.abs(forward.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 side = reference.cross(forward).normalize();
        Vec3 up = forward.cross(side);
        var rotation = new Matrix3f().setColumn(0, (float) side.x, (float) side.y, (float) side.z)
            .setColumn(1, (float) up.x, (float) up.y, (float) up.z)
            .setColumn(2, (float) forward.x, (float) forward.y, (float) forward.z);
        pose.pushPose();
        pose.translate(origin.x, origin.y, origin.z);
        pose.mulPose(new Quaternionf().setFromNormalized(rotation));
        float half = width * 0.5f;
        skinBox(pose, queue, skin, light, sample, -half, -half, -half, half, half, (float) length);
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

    private static void skinBox(PoseStack pose, SubmitNodeCollector queue, Identifier skin, int light, SkinSample sample,
                                float x1, float y1, float z1, float x2, float y2, float z2) {
        // Build the cube at its true dimensions so shader normals use an orthonormal pose.
        var cube = new ModelPart.Cube(0, 0, x1 * 16, y1 * 16, z1 * 16,
            (x2 - x1) * 16, (y2 - y1) * 16, (z2 - z1) * 16, 0, 0, 0, false, 64, 64,
            EnumSet.allOf(Direction.class));
        for (var polygon : cube.polygons) {
            var vertices = polygon.vertices();
            // Leave a nonzero UV area inside the sampled texel for shader tangent calculation.
            float halfTexel = .003f;
            vertices[0] = vertices[0].remap(sample.u() - halfTexel, sample.v() - halfTexel);
            vertices[1] = vertices[1].remap(sample.u() + halfTexel, sample.v() - halfTexel);
            vertices[2] = vertices[2].remap(sample.u() + halfTexel, sample.v() + halfTexel);
            vertices[3] = vertices[3].remap(sample.u() - halfTexel, sample.v() + halfTexel);
        }
        var model = new ModelPart(List.of(cube), Map.of());
        queue.submitModelPart(model, pose, RenderTypes.entityTranslucent(skin), light, OverlayTexture.NO_OVERLAY, null);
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
