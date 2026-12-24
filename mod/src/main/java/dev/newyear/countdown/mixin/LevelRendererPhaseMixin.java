package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.ShaderPacks;
import dev.newyear.countdown.client.fireworks.Sparklers;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 월드를 그리는 동안: 스파클러 끝 위치를 세계 좌표로 받는다 (인벤토리 그림과 구별). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererPhaseMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void newyearcountdown$worldPhase(CallbackInfo ci) {
        Sparklers.phase = 1;
        ShaderPacks.frame();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void newyearcountdown$endWorldPhase(CallbackInfo ci) {
        Sparklers.phase = 0;
    }
}
