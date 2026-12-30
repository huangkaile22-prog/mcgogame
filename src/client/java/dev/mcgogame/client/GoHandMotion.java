package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.GoBoard;
import dev.mcgogame.GoGame;
import dev.mcgogame.GoStoneBoard;
import dev.mcgogame.McGo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static dev.mcgogame.client.GoGeometry.ease;

/** One clock for a stone and its fingers. Pickup follows the same arc in reverse. */
final class GoHandMotion {
    static final float HELD = .052f;
    private static final Vec3 UP = new Vec3(0,1,0);
    private GoHandMotion() {}

    record Phase(double reach, double arc, double open, double slide, boolean carrying, double withdraw, boolean pickup) {
        Vec3 position(Vec3 rest, Vec3 contact, Vec3 normal, double height) {
            return rest.lerp(contact, reach).add(normal.scale(height * arc));
        }
    }

    static Phase phase(double age, boolean pickup) {
        double t = pickup ? GoBoard.ANIMATION_TICKS - age : age;
        double dt = t - GoBoard.RELEASE_TICK;
        boolean carrying = pickup ? dt <= 0 : dt < 0;
        // Float over the intersection, lower the wrist, pause for contact, then peel away.
        double progress = dt <= 0 ? t / GoBoard.RELEASE_TICK
            : 1 - (dt - .55) / (GoBoard.ANIMATION_TICKS - GoBoard.RELEASE_TICK - .55);
        double reach = ease(progress / .94);
        double arc = Math.sin(Math.PI * ease(progress)) * (.76 + .42 * reach);
        double open = ease(dt / 1.9) * (1 - ease((dt - 3.2) / 3.8));
        double slide = ease((dt + 2.25) / 2.1) * (1 - ease((dt - 3) / 4));
        return new Phase(reach, arc, open, slide, carrying, ease((dt - 4.0) / 3.0), pickup);
    }

    static double half(byte stone) {
        return GoGame.doubleConvex(stone) ? .281 : .112;
    }

    static Vec3 center(GoStoneBoard board, int point, byte stone) {
        return board.surface(point, GoBoard.HEIGHT + .0006 + half(stone) * board.stoneScale());
    }

    static Vec3 rest(boolean right) {
        return new Vec3(right ? .161 : -.161, -.103, -.385);
    }

    private static Vec3 transform(Quaternionf rotation, Vec3 vector) {
        return new Vec3(rotation.transform(new Vector3f((float)vector.x, (float)vector.y, (float)vector.z)));
    }

    static void idle(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                     ItemStack stack, boolean right, int light) {
        render(pose, queue, player, stack, right, light, rest(right), HELD, UP, phase(0, false));
    }

    static boolean animate(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                           byte stone, boolean right, int light, Vec3 center, Vec3 normal,
                           float scale, Phase phase) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        var inverse = new Quaternionf(camera.rotation()).conjugate();
        Vec3 target = transform(inverse, center.subtract(camera.position()));
        if (-target.z < .08) return false;
        // Match apparent size and screen position without projecting the shoulder into the board.
        double depth = Math.clamp(-target.z, .39, .47 + ease((target.length() - .55) / 2.6) * .28);
        double ratio = depth / -target.z;
        Vec3 contact = target.scale(ratio);
        if (Math.abs(contact.x) > depth * 1.55 || Math.abs(contact.y) > depth) return false;
        render(pose, queue, player, new ItemStack(McGo.stoneItem(stone)), right, light, contact,
            (float)Math.clamp(scale * ratio, .006, .094), transform(inverse, normal), phase);
        return true;
    }

    private static void render(PoseStack pose, SubmitNodeCollector queue, AbstractClientPlayer player,
                               ItemStack stack, boolean right, int light, Vec3 contact, float endScale,
                               Vec3 normal, Phase phase) {
        int sign = right ? 1 : -1;
        double reach = phase.reach();
        Vec3 center = phase.position(rest(right), contact, normal, .060)
            .add(sign * .018 * phase.arc(), .008 * phase.arc(), 0);
        // Match the empty vanilla hand at the lower edge. With stones left, close
        // on the next one during the return instead of popping it in at tick 15.
        boolean main = right == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
        ItemStack next = main ? player.getMainHandItem() : player.getOffhandItem();
        boolean regrip = !phase.pickup() && phase.withdraw() > 0 && McGo.stone(next) != 0;
        if (!regrip) center = center.add(sign * .068 * phase.withdraw(), -.19 * phase.withdraw(), 0);
        float scale = (float)(HELD + (endScale - HELD) * reach);
        if (regrip) {
            scale *= (float)phase.withdraw();
            stack = next;
        }
        double half = half(McGo.stone(stack));
        Vec3 back = new Vec3(sign * .94, -.29 + .23 * reach + .05 * phase.arc(), .17 + .31 * reach).normalize();
        Vec3 up = new Vec3(-sign * .075, .92, .39).lerp(normal, reach).normalize();
        Vec3 shoulder = new Vec3(sign * .53, -.53, -.295);
        var grip = new GoHandMesh.Grip(center, back, up, right, .001, half * scale * 1000, phase.open(), phase.slide());
        GoHandMesh.submit(pose, queue, grip, shoulder);
        if (!phase.carrying() && (!regrip || scale < .001)) return;
        var model = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(model, stack,
            ItemDisplayContext.NONE, player.level(), player, 0);
        pose.pushPose();
        pose.translate(center.x, center.y, center.z);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float)up.x, (float)up.y, (float)up.z));
        pose.scale(scale, scale, scale);
        pose.translate(0, GoStoneBoard.STONE_MODEL_OFFSET - half, 0);
        model.submit(pose, queue, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
