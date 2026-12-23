package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.newyear.countdown.client.JjanSelf;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 바닐라는 카메라가 몸에서 떨어지지 않았으면(1인칭) 카메라 주인을 그리지 않는다.
 * 짠 시점은 1인칭인 채로 카메라만 자리 뒤 위로 옮기므로, 그때는 앉은 내 몸도 그린다 (JjanSelf).
 */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
    @ModifyExpressionValue(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean newyearcountdown$showSeatedSelf(boolean detached) {
        return detached || JjanSelf.shown() || dev.newyear.countdown.client.MatchSession.isActive();
    }

    @org.spongepowered.asm.mixin.Shadow
    @org.spongepowered.asm.mixin.Final
    private net.minecraft.client.renderer.state.level.LevelRenderState levelRenderState;

    /** 불꽃 쇼 동안 구름을 걷는다: 구름 색의 불투명도를 줄인다 (0 이면 아예 그리지 않는다). */
    @Inject(method = "extract", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/level/LevelRenderState;cloudColor:I",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void newyearcountdown$clearCloudsForShow(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        float k = dev.newyear.countdown.client.fireworks.FireworksClient.cloudVisibility();
        if (k >= 1f) return;
        int c = levelRenderState.cloudColor;
        levelRenderState.cloudColor = net.minecraft.util.ARGB.color(Math.round(net.minecraft.util.ARGB.alpha(c) * k), c);
    }

    // ------------------------------------------------------------------ 영상 장면 (게임 화면 뒤에서 한 번 더 그린다)

    @org.spongepowered.asm.mixin.Shadow
    private double prevCamRotX;

    @org.spongepowered.asm.mixin.Shadow
    private double prevCamRotY;

    @org.spongepowered.asm.mixin.Unique
    private double newyearcountdown$liveRotX, newyearcountdown$liveRotY;

    @Inject(method = "extract", at = @At("HEAD"))
    private void newyearcountdown$saveLiveFrustumState(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!dev.newyear.countdown.client.replay.ReplayExport.inPass()) return;
        newyearcountdown$liveRotX = prevCamRotX;
        newyearcountdown$liveRotY = prevCamRotY;
    }

    @Inject(method = "extract", at = @At("RETURN"))
    private void newyearcountdown$restoreLiveFrustumState(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!dev.newyear.countdown.client.replay.ReplayExport.inPass()) return;
        // 게임 화면은 자기 방향을 기준으로 계속 판단해야 한다 (영상 카메라 방향이 남으면 매 프레임 다시 고른다)
        prevCamRotX = newyearcountdown$liveRotX;
        prevCamRotY = newyearcountdown$liveRotY;
    }

    /** 영상 장면: 청크 고칠 곳을 적는 격자는 내 자리에 둔다 (옮겼다 돌아오면 가장자리 청크를 모두 새로 짓는다). */
    @org.spongepowered.asm.mixin.injection.Redirect(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/SectionUpdateTracker;repositionCamera(Lnet/minecraft/core/SectionPos;)V"))
    private void newyearcountdown$keepUpdateTracker(net.minecraft.client.SectionUpdateTracker tracker, net.minecraft.core.SectionPos pos) {
        if (!dev.newyear.countdown.client.replay.ReplayExport.inPass()) tracker.repositionCamera(pos);
    }

    /** 영상 장면: 새로 불러온·비운 청크 소식은 게임 화면이 받는다 (영상 장면이 가져가면 게임 쪽 가림 계산이 놓친다). */
    @org.spongepowered.asm.mixin.injection.Redirect(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientChunkCache;flipUpdateTrackingSets()V"))
    private void newyearcountdown$keepChunkNews(net.minecraft.client.multiplayer.ClientChunkCache cache) {
        if (!dev.newyear.countdown.client.replay.ReplayExport.inPass()) cache.flipUpdateTrackingSets();
    }

    /** 영상 장면: 막 놓은 블록의 잠깐 보이는 모습은 게임 화면 몫이다. */
    @Inject(method = "drainTransientBlockQueue", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$keepTransientBlocks(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (dev.newyear.countdown.client.replay.ReplayExport.inPass()) ci.cancel();
    }

    /** 영상 장면: 보이는 청크를 늘 새로 고른다. 게임 화면이 받을 '다시 골라라' 표시는 건드리지 않는다. */
    @org.spongepowered.asm.mixin.injection.Redirect(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;consumeFrustumUpdate()Z"))
    private boolean newyearcountdown$filmFrustumUpdate(net.minecraft.client.renderer.SectionOcclusionGraph graph) {
        return dev.newyear.countdown.client.replay.ReplayExport.inPass() || graph.consumeFrustumUpdate();
    }

    /**
     * 영상 장면: 게임의 가림 계산은 내 눈 기준이라 영상 카메라에서 보이는 청크가 빠진다.
     * 그래서 불러온 청크 가운데 영상 카메라 시야에 드는 것을 모두 고른다.
     */
    @Inject(method = "applyFrustum", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$filmSections(net.minecraft.client.renderer.culling.Frustum frustum,
                                               org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!dev.newyear.countdown.client.replay.ReplayExport.inPass()) return;
        dev.newyear.countdown.client.replay.ReplayExport.pickSections(frustum);
        ci.cancel();
    }

    /** 영상 만들기: 기록 속 꼭두각시가 대신 서는 엔티티(플레이어·움직인 것)는 지금 모습을 그리지 않는다. */
    @Inject(method = "isEntityVisible", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$hideForFilm(net.minecraft.world.entity.Entity entity, net.minecraft.client.renderer.culling.Frustum frustum,
                                               double x, double y, double z, float partial, long time, CallbackInfoReturnable<Boolean> cir) {
        if (dev.newyear.countdown.client.replay.ReplayExport.hides(entity)) cir.setReturnValue(false);
    }
}
