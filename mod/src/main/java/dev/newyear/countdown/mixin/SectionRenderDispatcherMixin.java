package dev.newyear.countdown.mixin;

import com.mojang.blaze3d.vertex.TlsfAllocator;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 자기 순서(인덱스)가 따로 있는 층은 반투명뿐이다. 나머지 층은 인덱스 자리를 찾아도 쓰지 않으므로 찾지 않는다 (구역마다 매 프레임). */
@Mixin(SectionRenderDispatcher.class)
public abstract class SectionRenderDispatcherMixin {
    @Redirect(method = "getRenderSectionSlice", require = 0, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/mojang/blaze3d/vertex/UberGpuBuffer;getAllocation(Ljava/lang/Object;)Lcom/mojang/blaze3d/vertex/TlsfAllocator$Allocation;"))
    private TlsfAllocator.@Nullable Allocation newyearcountdown$onlyOwnIndices(UberGpuBuffer<SectionMesh> buffer, Object key, SectionMesh mesh, ChunkSectionLayer layer) {
        SectionMesh.SectionDraw draw = mesh.getSectionDraw(layer);
        return draw != null && !draw.hasCustomIndexBuffer() ? null : buffer.getAllocation(mesh);
    }
}
