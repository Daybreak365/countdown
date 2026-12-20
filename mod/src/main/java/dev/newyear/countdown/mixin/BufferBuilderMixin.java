package dev.newyear.countdown.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.newyear.countdown.client.BulkVertices;
import java.nio.ByteOrder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** 이 모드의 큰 모델을 정점 하나씩이 아니라 한꺼번에 넘긴다 (GeoBuffers). 바닐라가 쓰는 길은 그대로다. */
@Mixin(BufferBuilder.class)
public abstract class BufferBuilderMixin implements BulkVertices {
    @Shadow @Final private static int MAX_VERTEX_COUNT;
    @Shadow @Final private ByteBufferBuilder buffer;
    @Shadow @Final private PrimitiveTopology primitiveTopology;
    @Shadow @Final private boolean entityFormat;
    @Shadow @Final private int vertexSize;
    @Shadow private long vertexPointer;
    @Shadow private int vertices;

    @Shadow
    private void ensureBuilding() {}

    @Shadow
    private void endLastVertex() {}

    @Override
    public long newyearcountdown$reserve(int count) {
        if (!entityFormat || vertexSize != BYTES || primitiveTopology != PrimitiveTopology.QUADS || ByteOrder.nativeOrder() != ByteOrder.LITTLE_ENDIAN) return 0L;
        ensureBuilding();
        endLastVertex();
        if (count <= 0 || vertices + count > MAX_VERTEX_COUNT) return 0L;
        long at = buffer.reserve(count * BYTES);
        vertices += count;
        vertexPointer = at + (long) (count - 1) * BYTES;
        return at;
    }
}
