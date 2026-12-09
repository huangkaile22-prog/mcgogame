package dev.mcgogame.client.mixin;

import dev.mcgogame.GoSeat;
import dev.mcgogame.client.GoAvatarPose;
import dev.mcgogame.client.GoPlayerPlacement;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("TAIL"))
    private void mcgogame$seatPose(Avatar player, AvatarRenderState state, float partialTick, CallbackInfo callback) {
        GoAvatarPose pose = (GoAvatarPose) state;
        var fan = player.getOffhandItem();
        pose.mcgogame$setFanning(fan.getItem() instanceof dev.mcgogame.GoFan && fan.has(dev.mcgogame.McGo.FAN_ACTIVE));
        pose.mcgogame$setSeated(player.getVehicle() instanceof GoSeat);
        pose.mcgogame$setReach(dev.mcgogame.McGo.stone(player.getMainHandItem()) != 0 ? 0.35f : 0);
        var offset = ((AvatarRenderer<?>) (Object) this).getRenderOffset(state);
        var placement = GoPlayerPlacement.extract(player, state, partialTick, offset);
        pose.mcgogame$setPlacement(placement);
        if (placement != null) {
            (placement.right() ? state.rightHandItemState : state.leftHandItemState).clear();
        }
    }

    @Inject(method = "getRenderOffset(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)Lnet/minecraft/world/phys/Vec3;",
        at = @At("RETURN"), cancellable = true)
    private void mcgogame$groundPose(AvatarRenderState state, CallbackInfoReturnable<Vec3> callback) {
        if (((GoAvatarPose) state).mcgogame$isSeated()) {
            callback.setReturnValue(callback.getReturnValue().add(0, -0.63, 0));
        }
    }
}
