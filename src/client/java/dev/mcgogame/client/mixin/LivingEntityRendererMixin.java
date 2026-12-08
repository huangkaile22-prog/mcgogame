package dev.mcgogame.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mcgogame.client.GoAvatarPose;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        at = @At("TAIL"))
    private void mcgogame$submitPlacement(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector queue,
                                          CameraRenderState camera, CallbackInfo callback) {
        if (state instanceof GoAvatarPose player && player.mcgogame$placement() != null) {
            player.mcgogame$placement().submit(pose, queue, state.lightCoords);
        }
    }
}
