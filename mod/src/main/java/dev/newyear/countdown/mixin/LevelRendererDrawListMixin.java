package dev.newyear.countdown.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 청크 구역마다 매 프레임 모든 층의 버퍼 자리를 찾는데, 그릴 것이 없는 층은 찾은 자리를 쓰지 않는다 (slice 와 draw 가 둘 다 있어야 그린다).
 * 그런 층은 찾지 않는다. 시야가 멀수록 구역이 많아 차이가 난다. 구역마다 불리므로 배열을 만드는 WrapOperation 대신 Redirect 를 쓴다.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererDrawListMixin {
    @Redirect(method = "extractSectionDrawGroups", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;getRenderSectionSlice(Lnet/minecraft/client/renderer/chunk/SectionMesh;Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;)Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSectionBufferSlice;"))
    private SectionRenderDispatcher.@Nullable RenderSectionBufferSlice newyearcountdown$onlyDrawnLayers(
            SectionRenderDispatcher dispatcher, SectionMesh mesh, ChunkSectionLayer layer) {
        return mesh.getSectionDraw(layer) == null ? null : dispatcher.getRenderSectionSlice(mesh, layer);
    }
}
