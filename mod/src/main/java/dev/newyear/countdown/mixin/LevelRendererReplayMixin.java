package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.replay.ReplayExport;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ChunkLoadingRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 영상 장면을 게임 화면 뒤에서 그리는 동안, 게임 화면이 기대는 것은 내 자리에 그대로 둔다:
 * 청크 격자의 중심, 가림 계산, 반투명 블록 정렬. (영상 카메라로 옮기면 매 프레임 두 자리를 오가며 청크를 다시 짓는다)
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererReplayMixin {
    @Inject(method = "repositionCamera", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$keepGrid(CallbackInfo ci) {
        if (ReplayExport.inPass()) ci.cancel();
    }

    @Inject(method = "scheduleTranslucentSectionResort", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$keepTranslucentSort(CallbackInfo ci) {
        if (ReplayExport.inPass()) ci.cancel();
    }

    /** 가림 계산은 게임 화면에 맡긴다 (청크 소식도 영상 장면에서는 가져가지 않는다: LevelExtractorMixin). */
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;update(Lnet/minecraft/client/renderer/state/level/CameraRenderState;ILnet/minecraft/client/renderer/state/level/ChunkLoadingRenderState;)V"))
    private void newyearcountdown$keepOcclusion(SectionOcclusionGraph graph, CameraRenderState camera, int fov, ChunkLoadingRenderState chunks) {
        if (!ReplayExport.inPass()) graph.update(camera, fov, chunks);
    }
}
