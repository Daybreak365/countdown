package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.fireworks.FireworksLight;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 불꽃 빛이 있는 동안 라이트맵을 매 프레임 다시 계산하고, 하늘빛을 불꽃 색으로 물들인다. */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class FireworksLightmapMixin {
    @Shadow
    private boolean needsUpdate;

    @Inject(method = "extract", at = @At("HEAD"))
    private void newyearcountdown$fireworksForceUpdate(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        if (FireworksLight.needsUpdate()) this.needsUpdate = true;
    }

    @Inject(method = "extract", at = @At("TAIL"))
    private void newyearcountdown$fireworksTint(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        FireworksLight.apply(state);
    }
}
