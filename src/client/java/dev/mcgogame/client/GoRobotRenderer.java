package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.GoRobot;
import dev.mcgogame.GoFurniture;
import dev.mcgogame.GoStoneBoard;
import net.minecraft.core.BlockPos;
import dev.mcgogame.McGo;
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

final class GoRobotRenderer implements BlockEntityRenderer<GoRobot, GoRobotRenderer.State> {
    private static final Vec3 SHOULDER = new Vec3(.5, .68, .5);
    private final ItemModelResolver items;

    GoRobotRenderer(BlockEntityRendererProvider.Context context) { items = context.itemModelResolver(); }

    static final class State extends BlockEntityRenderState {
        Vec3 grip, side;
        float jaw, stoneWidth, stoneHeight;
        final ItemStackRenderState stone = new ItemStackRenderState();
        boolean carrying;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public boolean shouldRenderOffScreen() { return true; }

    @Override
    public void extractRenderState(GoRobot robot, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(robot, state, overlay);
        var facing = robot.facing();
        Vec3 rest = new Vec3(.5, .64, .5).relative(facing, .29);
        state.grip = rest;
        state.jaw = .032f;
        state.carrying = false;
        if (robot.getLevel() != null && robot.target() != null) {
            double age = robot.getLevel().getGameTime() + partialTick - robot.animationStart();
            if (age >= 0 && age < GoRobot.ANIMATION_TICKS) {
                Vec3 target = robot.target().subtract(Vec3.atLowerCornerOf(robot.getBlockPos()));
                Vec3 lifted = target.add(0, .18, 0);
                if (age < 8) state.grip = rest.lerp(lifted, ease(age / 8));
                else if (age < GoRobot.RELEASE_TICK)
                    state.grip = lifted.lerp(target, ease((age - 8) / (GoRobot.RELEASE_TICK - 8)));
                else state.grip = target.lerp(rest, ease((age - GoRobot.RELEASE_TICK)
                    / (GoRobot.ANIMATION_TICKS - GoRobot.RELEASE_TICK))).add(0, .19 * Math.sin(Math.PI
                    * (age - GoRobot.RELEASE_TICK) / (GoRobot.ANIMATION_TICKS - GoRobot.RELEASE_TICK)), 0);
                state.carrying = age < GoRobot.RELEASE_TICK && robot.animationColor() != 0;
                state.jaw = state.carrying ? .018f : .042f;
                if (state.carrying) {
                    var board = GoFurniture.boardAt(robot.getLevel(), BlockPos.containing(robot.target()));
                    state.stoneHeight = board == null ? GoStoneBoard.STONE_SCALE : board.stoneScale();
                    state.stoneWidth = board == null ? state.stoneHeight : state.stoneHeight * board.span();
                    items.updateForTopItem(state.stone, new ItemStack(McGo.stoneItem((byte) robot.animationColor())),
                        ItemDisplayContext.NONE, robot.getLevel(), null, 0);
                }
            }
        }
        Vec3 reach = state.grip.subtract(SHOULDER).multiply(1, 0, 1);
        state.side = reach.lengthSqr() > .0001 ? new Vec3(-reach.z, 0, reach.x).normalize()
            : Vec3.ZERO.relative(facing.getClockWise(), 1);
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        Vec3 wrist = state.grip.add(0, .075, 0);
        Vec3 hinge = new Vec3(SHOULDER.x + (wrist.x - SHOULDER.x) * .47,
            Math.max(.75, wrist.y + .23), SHOULDER.z + (wrist.z - SHOULDER.z) * .47);
        int light = state.lightCoords;
        GoGeometry.beam(pose, queue, SHOULDER, hinge, .115f, 0xff9baeb6, light);
        GoGeometry.beam(pose, queue, hinge, hinge.add(0, .045, 0), .14f, 0xff34464e, light);
        GoGeometry.beam(pose, queue, hinge, wrist, .081f, 0xffb4c5ca, light);
        GoGeometry.beam(pose, queue, wrist.subtract(state.side.scale(.057)), wrist.add(state.side.scale(.057)),
            .043f, 0xff364851, light);
        Vec3 left = state.side.scale(state.jaw);
        for (Vec3 end : new Vec3[] {state.grip.add(left), state.grip.subtract(left)}) {
            GoGeometry.beam(pose, queue, end, end.add(0, .067, 0), .022f, 0xffd3a251, light);
        }
        if (state.carrying) {
            pose.pushPose();
            pose.translate(state.grip.x, state.grip.y + .01, state.grip.z);
            pose.scale(state.stoneWidth, state.stoneHeight, state.stoneWidth);
            state.stone.submit(pose, queue, light, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }
}
