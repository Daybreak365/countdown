package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.JjanCamera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 짠 시점에서는 블록 선택 테두리를 그리지 않는다 (카메라가 내 시선과 다른 곳을 본다: 탁자 위에 엉뚱한 네모가 뜬다). */
@Mixin(GameRenderer.class)
public abstract class JjanBlockOutlineMixin {
    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$noOutlineInJjanView(CallbackInfoReturnable<Boolean> cir) {
        if (JjanCamera.active()) cir.setReturnValue(false);
    }
}
