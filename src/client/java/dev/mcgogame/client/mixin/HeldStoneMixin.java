package dev.mcgogame.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mcgogame.McGo;
import dev.mcgogame.client.GoAvatarPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class HeldStoneMixin {
    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
    private void mcgogame$waveFan(ItemInHandRenderer renderer, LivingEntity player, ItemStack stack,
                                  ItemDisplayContext display, PoseStack pose, SubmitNodeCollector queue, int light,
                                  Operation<Void> original, AbstractClientPlayer avatar, float partialTick, float pitch,
                                  InteractionHand hand) {
        if (hand != InteractionHand.OFF_HAND || !(stack.getItem() instanceof dev.mcgogame.GoFan) || !stack.has(McGo.FAN_ACTIVE)) {
            original.call(renderer, player, stack, display, pose, queue, light);
            return;
        }
        float side = display == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1 : 1;
        float wave = GoAvatarPose.fanWave(avatar.tickCount + partialTick);
        pose.pushPose();
        pose.translate(side * (.04 + .055 * wave), .15 + .065 * wave, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(side * (14 + 12 * wave)));
        pose.mulPose(Axis.YP.rotationDegrees(13 * wave));
        original.call(renderer, player, stack, display, pose, queue, light);
        pose.popPose();
    }

    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack mcgogame$hideRetractedPointer(ItemStack stack) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return player != null && player.isUsingItem() && player.getUseItem().is(McGo.GUIDE_STICK)
            && stack.is(McGo.GUIDE_STICK) ? ItemStack.EMPTY : stack;
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void mcgogame$replaceStoneHand(AbstractClientPlayer player, float partialTick, float pitch,
                                          InteractionHand hand, float swing, ItemStack stack, float equipped,
                                          PoseStack pose, SubmitNodeCollector queue, int light, CallbackInfo callback) {
        if (hand == InteractionHand.MAIN_HAND
            && dev.mcgogame.client.GoGeometry.pickup(pose, queue, player, partialTick, light)) {
            callback.cancel();
        } else if (dev.mcgogame.client.GoPlayerPlacement.renderFirstPerson(pose, queue, player, hand, partialTick, light)) {
            callback.cancel();
        } else if (McGo.stone(stack) != 0) {
            boolean right = (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT)
                == (hand == InteractionHand.MAIN_HAND);
            dev.mcgogame.client.GoGeometry.held(pose, queue, player, stack, right, light);
            callback.cancel();
        }
    }
}
