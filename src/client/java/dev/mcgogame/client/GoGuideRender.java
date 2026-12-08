package dev.mcgogame.client;

import dev.mcgogame.GoGuideStick;
import dev.mcgogame.McGo;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

final class GoGuideRender {
    private GoGuideRender() {}

    static void draw(LevelRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        var pose = context.poseStack();
        var queue = context.submitNodeCollector();
        Vec3 camera = context.levelState().cameraRenderState.pos;
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        for (var player : client.level.players()) {
            if (!player.isUsingItem() || !player.getUseItem().is(McGo.GUIDE_STICK) || player.isInvisible()) continue;
            Vec3 aim = player.getViewVector(partial);
            Vec3 side = new Vec3(-aim.z, 0, aim.x).normalize();
            if ((player.getMainArm() == HumanoidArm.RIGHT) != (player.getUsedItemHand() == InteractionHand.MAIN_HAND))
                side = side.scale(-1);
            Vec3 eye = player.getEyePosition(partial);
            Vec3 start = eye.add(aim.scale(.24)).add(side.scale(.25)).add(0, -.34, 0);
            Vec3 target = player.pick(GoGuideStick.RANGE, partial, false).getLocation();
            var direction = target.subtract(start);
            if (direction.length() > GoGuideStick.RANGE) target = start.add(direction.normalize().scale(GoGuideStick.RANGE));

            double extension = Math.clamp((player.getTicksUsingItem(partial) + 1) / 6, .12, 1);
            target = start.lerp(target, extension);
            start = start.subtract(camera);
            target = target.subtract(camera);
            Vec3 collar = start.lerp(target, .19);
            Vec3 tipBase = start.lerp(target, .98);
            GoGeometry.beam(pose, queue, start, collar, .054f, 0xff694737, 0xf000f0);
            GoGeometry.beam(pose, queue, collar, tipBase, .026f, 0xffcaa36c, 0xf000f0);
            GoGeometry.beam(pose, queue, tipBase, target, .039f, 0xffee8d3d, 0xf000f0);
        }
    }
}
