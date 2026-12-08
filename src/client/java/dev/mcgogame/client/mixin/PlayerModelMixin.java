package dev.mcgogame.client.mixin;

import dev.mcgogame.client.GoAvatarPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void mcgogame$groundPose(AvatarRenderState state, CallbackInfo callback) {
        GoAvatarPose pose = (GoAvatarPose) state;

        PlayerModel model = (PlayerModel) (Object) this;
        if (pose.mcgogame$isSeated()) {
            model.leftLeg.xRot = model.rightLeg.xRot = -1.43f;
            model.leftLeg.yRot = 0.54f;
            model.rightLeg.yRot = -0.54f;
            model.leftArm.xRot = model.rightArm.xRot = -.42f;
            model.leftArm.yRot = .12f;
            model.rightArm.yRot = -.12f;
        }
        var workingArm = state.mainArm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        workingArm.xRot -= .86f * pose.mcgogame$reach();
        if (pose.mcgogame$isFanning() && !state.isFallFlying && !state.isVisuallySwimming) {
            boolean right = state.mainArm == HumanoidArm.LEFT;
            var fanArm = right ? model.rightArm : model.leftArm;
            float side = right ? 1 : -1;
            float wave = GoAvatarPose.fanWave(state.ageInTicks);
            fanArm.xRot = -1.26f + .17f * wave;
            fanArm.yRot = side * (.13f + .11f * wave);
            fanArm.zRot = side * (.30f + .12f * wave);
        }
        var placement = pose.mcgogame$placement();
        if (placement != null) {
            (placement.right() ? model.rightArm : model.leftArm).visible = false;
            (placement.right() ? model.rightSleeve : model.leftSleeve).visible = false;
        }
    }
}
