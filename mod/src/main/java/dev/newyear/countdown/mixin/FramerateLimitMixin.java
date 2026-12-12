package dev.newyear.countdown.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 영상 만들기: 진행 화면을 띄워 두었거나 창을 내렸거나 자리를 비웠으면 프레임 제한을 풀어 최대한 빨리 만든다 (직접 플레이하는 동안은 내 설정대로). */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitMixin {
    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void newyearcountdown$unlimitedWhileFilming(CallbackInfoReturnable<Integer> cir) {
        if (dev.newyear.countdown.client.replay.ReplayExport.unthrottled()) cir.setReturnValue(260);
    }
}
