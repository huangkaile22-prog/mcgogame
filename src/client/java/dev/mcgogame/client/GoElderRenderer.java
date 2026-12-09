package dev.mcgogame.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.GoBoard;
import dev.mcgogame.GoElder;
import dev.mcgogame.GoFurniture;
import dev.mcgogame.GoSeat;
import dev.mcgogame.McGo;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class GoElderRenderer extends HumanoidMobRenderer<GoElder, GoElderRenderer.State, GoElderRenderer.Model> {
    private static final Identifier TEXTURE = McGo.id("textures/entity/go_elder.png");
    private static final double SEAT_OFFSET = -.60;
    private final ItemModelResolver items;

    GoElderRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(layer().bakeRoot()), .4f);
        items = context.getItemModelResolver();
        var armor = ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel<State>::new);
        addLayer(new HumanoidArmorLayer<>(this, armor, context.getEquipmentRenderer()));
    }

    static final class State extends HumanoidRenderState {
        boolean seated, carrying;
        GoBoardRenderer.Hand hand;
        final ItemStackRenderState stone = new ItemStackRenderState();
        float stoneScale;
        float stoneWidth;
        Component side, opponent;
    }

    static final class Model extends HumanoidModel<State> {
        Model(ModelPart root) { super(root); }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            rightArm.visible = state.hand == null;
            if (state.seated) {
                rightLeg.xRot = leftLeg.xRot = -1.38f;
                rightLeg.yRot = .54f;
                leftLeg.yRot = -.54f;
                rightLeg.zRot = .13f;
                leftLeg.zRot = -.13f;
                rightArm.xRot = -.58f;
                leftArm.xRot = -.52f;
            }
        }
    }

    private static LayerDefinition layer() {
        var mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        var root = mesh.getRoot();
        root.getChild("head").addOrReplaceChild("topknot", CubeListBuilder.create()
            .texOffs(40, 0).addBox(-2, -10, -1, 4, 2, 4), PartPose.ZERO);
        root.getChild("head").addOrReplaceChild("beard", CubeListBuilder.create()
            .texOffs(40, 8).addBox(-2, -2, -4.7f, 4, 3, 1), PartPose.ZERO);
        for (String leg : new String[] {"left_leg", "right_leg"}) {
            root.getChild(leg).addOrReplaceChild("robe", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-2.15f, 0, -2.45f, 4.3f, 10, 4.9f), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public Identifier getTextureLocation(State state) { return TEXTURE; }

    @Override
    public Vec3 getRenderOffset(State state) {
        return super.getRenderOffset(state).add(0, state.seated ? SEAT_OFFSET : 0, 0);
    }

    @Override
    public void extractRenderState(GoElder npc, State state, float partialTick) {
        super.extractRenderState(npc, state, partialTick);
        state.seated = npc.getVehicle() instanceof GoSeat;
        state.side = npc.matchSide();
        state.opponent = npc.matchOpponent();
        if (!state.side.equals(Component.empty())) state.nameTag = null;
        state.hand = null;
        state.carrying = false;
        double age = npc.level().getGameTime() + (double) partialTick - npc.animationStart();
        int point = npc.animationPoint();
        if (point < 0 || age < 0 || age >= GoElder.PLACE_ANIMATION_TICKS) return;
        GoBoard board = GoFurniture.boardAt(npc.level(), npc.animationBoard());
        if (board == null || point >= board.points()) return;

        Vec3 forward = Vec3.directionFromRotation(0, state.bodyRot);
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 shoulder = right.scale(.30).add(0, 1.29, 0);
        Vec3 rest = shoulder.add(forward.scale(.16)).add(0, -.51, 0);
        Vec3 target = board.surface(point, GoBoard.HEIGHT + .018).subtract(npc.getPosition(partialTick))
            .add(0, state.seated ? -SEAT_OFFSET : 0, 0);
        Vec3 above = target.add(0, .14, 0);
        int release = GoElder.PLACE_RELEASE_TICK;
        Vec3 grip;
        if (age < 8) grip = rest.lerp(above, ease(age / 8));
        else if (age < release) grip = above.lerp(target, ease((age - 8) / (release - 8)));
        else {
            double progress = (age - release) / (GoElder.PLACE_ANIMATION_TICKS - release);
            grip = target.lerp(rest, ease(progress)).add(0, .16 * Math.sin(Math.PI * progress), 0);
        }
        byte color = (byte) npc.animationColor();
        state.carrying = age < release && color != 0;
        state.hand = new GoBoardRenderer.Hand(shoulder, grip, TEXTURE, color, state.carrying ? .14f : .9f, true);
        if (state.carrying) {
            state.stoneScale = board.stoneScale();
            state.stoneWidth = state.stoneScale * board.span();
            items.updateForTopItem(state.stone, new ItemStack(McGo.stoneItem(color)),
                ItemDisplayContext.NONE, npc.level(), npc, 0);
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        super.submit(state, pose, queue, camera);
        if (state.distanceToCameraSq < 14 * 14 && !state.side.equals(Component.empty())) {
            pose.pushPose();
            pose.translate(0, 1.92, 0);
            pose.scale(.77f, .77f, .77f);
            queue.submitNameTag(pose, Vec3.ZERO, -11, state.side, false, state.lightCoords, state.distanceToCameraSq, camera);
            queue.submitNameTag(pose, Vec3.ZERO, 0, state.opponent, false, state.lightCoords, state.distanceToCameraSq, camera);
            pose.popPose();
        }
        if (state.hand == null) return;
        GoGeometry.sleevedHand(pose, queue, state.hand, state.lightCoords);
        if (state.carrying) {
            Vec3 grip = state.hand.grip();
            pose.pushPose();
            pose.translate(grip.x, grip.y, grip.z);
            pose.scale(state.stoneWidth, state.stoneScale, state.stoneWidth);
            state.stone.submit(pose, queue, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
