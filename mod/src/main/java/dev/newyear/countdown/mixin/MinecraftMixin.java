package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.GeoBuffers;
import dev.newyear.countdown.client.JjanClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 짠 의자에 앉아 있는 동안 좌클릭은 공격·블록 파괴 대신 한 모금이다. 프레임이 시작될 때 모델 기록용 배열을 되돌려 받는다. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "renderFrame", at = @At("HEAD"))
    private void newyearcountdown$reuseBuffers(CallbackInfo ci) {
        GeoBuffers.beginFrame();
        dev.newyear.countdown.client.fishing.FishingClient.frame();
    }

    /** 찌가 물에 있는 동안의 우클릭은 낚시가 맡는다 (챔질·당기기·거두기). */
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$fish(CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.player != null && dev.newyear.countdown.client.fishing.FishingClient.onUse(mc.player)) ci.cancel();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$sip(CallbackInfoReturnable<Boolean> cir) {
        if (JjanClient.onAttack()) cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$noBreak(boolean down, CallbackInfo ci) {
        if (JjanClient.seated()) ci.cancel();
    }
}
