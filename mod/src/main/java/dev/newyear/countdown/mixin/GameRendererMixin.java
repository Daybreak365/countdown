package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.fireworks.Sparklers;
import dev.newyear.countdown.client.replay.ReplayExport;
import com.llamalad7.mixinextras.sugar.Local;
import dev.newyear.countdown.client.RenderScale;
import dev.newyear.countdown.client.ShaderPacks;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1인칭 손을 그리는 동안: 스파클러 끝 위치를 손 카메라 좌표로 받는다. 영상 장면을 그리는 동안에는 손·흔들림·블록 테두리를 뺀다. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /** 3D 화면을 낮은 해상도로 그렸다가 키운다 (RenderScale). 손까지 모두 끝난 뒤에 키우도록 월드 그리기의 바깥에 둔다. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
    private void newyearcountdown$smallScreen(CallbackInfo ci) {
        RenderScale.begin((GameRenderer) (Object) this);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V", shift = At.Shift.AFTER))
    private void newyearcountdown$fullScreen(CallbackInfo ci) {
        RenderScale.end((GameRenderer) (Object) this);
    }

    @Inject(method = "render3dHud", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$handPhase(CallbackInfo ci, @Local(argsOnly = true) CameraRenderState camera) {
        ShaderPacks.drawLate(camera);
        if (ReplayExport.inPass()) {
            // 영상 카메라는 몸에서 떨어져 있다: 손·화면 효과(불붙음 등)는 지금 내 것이라 그리지 않는다
            ci.cancel();
            return;
        }
        Sparklers.phase = 2;
    }

    @Inject(method = "render3dHud", at = @At("RETURN"))
    private void newyearcountdown$endHandPhase(CallbackInfo ci) {
        Sparklers.phase = 0;
    }

    /** 영상 장면에는 지금 내가 다치거나 걷는 흔들림을 넣지 않는다. */
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$noHurtShake(CallbackInfo ci) {
        if (ReplayExport.inPass()) ci.cancel();
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$noViewBob(CallbackInfo ci) {
        if (ReplayExport.inPass()) ci.cancel();
    }

    /** 영상 장면에는 지금 내가 바라보는 블록의 테두리를 그리지 않는다. */
    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$noOutline(CallbackInfoReturnable<Boolean> cir) {
        if (ReplayExport.inPass()) cir.setReturnValue(false);
    }

    /** 게임 화면을 다 그린 뒤 (창에 내보내기 전): 뒤에서 만드는 영상의 장면을 화면 밖에 그린다. */
    @Inject(method = "render", at = @At("RETURN"))
    private void newyearcountdown$filmAfterFrame(CallbackInfo ci) {
        ReplayExport.afterRender();
    }
}
