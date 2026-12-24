package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.SebaePose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1인칭으로 세배하는 동안에는 화면 앞의 손/아이템을 그리지 않는다 (시점이 바닥까지 내려가므로).
 * 짠 시점에서도 그리지 않는다 (카메라가 내 머리를 떠나 탁자를 내려다본다: 원작처럼 잔만 보인다).
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandsMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$hideWhileBowing(float partialTicks, com.mojang.blaze3d.vertex.PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector,
                                                  net.minecraft.client.renderer.state.level.PlayerRenderState state, net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState hands, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && SebaePose.isBowing(mc.player.getUUID())) ci.cancel();
        else if (dev.newyear.countdown.client.JjanCamera.active() || dev.newyear.countdown.client.BlackoutPose.mine() || dev.newyear.countdown.client.MatchSession.viewing()) ci.cancel();
        else if (dev.newyear.countdown.client.cigar.CigarClient.hidesHands(hands.mainHandItem)) ci.cancel();   // 시가를 쥔 두 손을 따로 그린다
        else if (dev.newyear.countdown.client.DartsClient.drawHand(poseStack, collector, state.avatarRenderState)) ci.cancel();   // 다트를 쥔 손
    }
}
