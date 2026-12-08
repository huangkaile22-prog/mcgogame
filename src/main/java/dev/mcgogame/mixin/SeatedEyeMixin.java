package dev.mcgogame.mixin;

import dev.mcgogame.GoSeat;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class SeatedEyeMixin {
    @Inject(method = "getEyeHeight()F", at = @At("HEAD"), cancellable = true)
    private void mcgogame$seatEyeHeight(CallbackInfoReturnable<Float> callback) {
        Entity entity = (Entity) (Object) this;
        if (entity.getVehicle() instanceof GoSeat) callback.setReturnValue(0.91f);
    }

    @Inject(method = "getEyeY", at = @At("HEAD"), cancellable = true)
    private void mcgogame$seatEyeY(CallbackInfoReturnable<Double> callback) {
        Entity entity = (Entity) (Object) this;
        if (entity.getVehicle() instanceof GoSeat) callback.setReturnValue(entity.getY() + entity.getEyeHeight());
    }
}
