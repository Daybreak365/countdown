package dev.newyear.countdown.client.cigar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.newyear.countdown.ModReg;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/** 시가 그리기에서 되풀이하는 것: 실수 텍스처, 화면 전체 묶음(다중 타깃), 상수 버퍼. */
final class Gpu {
    static final GpuFormat F16 = GpuFormat.RGBA16_FLOAT, R32 = GpuFormat.R32_FLOAT;
    static final BlendFunction ADD = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE);

    private Gpu() {}

    static final class Tex implements AutoCloseable {
        final GpuTexture tex;
        final GpuTextureView view;
        final int w, h;

        Tex(String name, GpuFormat f, int w, int h) {
            this.w = w;
            this.h = h;
            tex = RenderSystem.getDevice().createTexture("newyearcountdown cigar " + name,
                    GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_RENDER_ATTACHMENT, f, w, h, 1, 1);
            view = RenderSystem.getDevice().createTextureView(tex);
        }

        void clear(CommandEncoder enc, float r, float g, float b, float a) {
            enc.clearColorTexture(tex, new Vector4f(r, g, b, a));
        }

        @Override
        public void close() {
            view.close();
            tex.close();
        }
    }

    static void close(Tex... all) {
        for (Tex t : all) if (t != null) t.close();
    }

    static GpuSampler nearest() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    }

    static GpuSampler linear() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }

    static BindGroupLayout layout(String[] uniforms, String... samplers) {
        BindGroupLayout.Builder b = BindGroupLayout.builder();
        for (String u : uniforms) b.withUniform(u, UniformType.UNIFORM_BUFFER);
        for (String s : samplers) b.withUniform(s, UniformType.COMBINED_IMAGE_SAMPLER);
        return b.build();
    }

    /** 화면(격자) 전체를 한 번 칠하는 파이프라인. world 면 투영 행렬도 받는다. */
    static RenderPipeline screen(String name, String shader, boolean world, String[] defines, BlendFunction blend, GpuFormat[] out, BindGroupLayout... layouts) {
        RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withLocation(ModReg.id("pipeline/cigar_" + name))
                .withFragmentShader(ModReg.id("core/" + shader))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
        if (world) b.withVertexShader(ModReg.id("core/fw_screen")).withBindGroupLayout(BindGroupLayouts.PROJECTION);
        else b.withVertexShader("core/screenquad");
        for (BindGroupLayout l : layouts) b.withBindGroupLayout(l);
        for (String d : defines) {
            int e = d.indexOf('=');
            if (e < 0) b.withShaderDefine(d);
            else b.withShaderDefine(d.substring(0, e), Integer.parseInt(d.substring(e + 1)));
        }
        for (int i = 0; i < out.length; i++) b.withColorTargetState(i, new ColorTargetState(Optional.ofNullable(blend), out[i], ColorTargetState.WRITE_ALL));
        return RenderPipelines.register(b.build());
    }

    static final String[] NONE = {};

    /** 화면 전체 삼각형 한 장을 여러 타깃에 그린다. */
    static void pass(CommandEncoder enc, String name, RenderPipeline pipe, Consumer<RenderPass> bind, GpuTextureView... out) {
        RenderPassDescriptor.Builder d = RenderPassDescriptor.builder(() -> "newyearcountdown cigar " + name);
        for (GpuTextureView v : out) d.withColorAttachment(v);
        try (RenderPass p = enc.createRenderPass(d.build())) {
            p.setPipeline(RenderSystem.getCompiledPipeline(pipe));
            RenderSystem.bindDefaultUniforms(p);
            bind.accept(p);
            p.draw(3, 1, 0, 0);
        }
    }

    /** GPU 가 실제로 쓴 시간 (타임스탬프). 결과는 몇 프레임 뒤에 읽는다. */
    static final class Timer implements AutoCloseable {
        private static final int N = 48, ROT = 5;
        private final GpuQueryPool[] pools = new GpuQueryPool[ROT];
        private final String[][] names = new String[ROT][N];
        private final int[] used = new int[ROT];
        private int cur;
        final java.util.LinkedHashMap<String, Float> ms = new java.util.LinkedHashMap<>();
        float total;

        void begin(CommandEncoder enc) {
            cur = (cur + 1) % ROT;
            if (pools[cur] == null) pools[cur] = RenderSystem.getDevice().createTimestampQueryPool(N);
            else if (used[cur] > 1) {
                var v = pools[cur].getValues(0, used[cur]);
                float period = RenderSystem.getDevice().getDeviceInfo().timestampPeriod(), sum = 0;
                java.util.Map<String, Float> now = new java.util.LinkedHashMap<>();
                for (int i = 1; i < used[cur]; i++) {
                    if (v[i].isPresent() && v[i - 1].isPresent()) {
                        float d = (v[i].getAsLong() - v[i - 1].getAsLong()) * period / 1e6f;
                        now.merge(names[cur][i], d, Float::sum);
                        sum += d;
                    }
                }
                for (var e : now.entrySet()) ms.merge(e.getKey(), e.getValue(), (a, b) -> a * 0.95f + b * 0.05f);
                for (String k : ms.keySet()) if (!now.containsKey(k)) ms.compute(k, (a, b) -> b * 0.95f);
                total = total * 0.95f + sum * 0.05f;
            }
            used[cur] = 0;
            mark(enc, "start");
        }

        /** 앞 표시부터 여기까지를 name 의 시간으로 센다. */
        void mark(CommandEncoder enc, String name) {
            if (pools[cur] == null || used[cur] >= N) return;
            names[cur][used[cur]] = name;
            enc.writeTimestamp(pools[cur], used[cur]++);
        }

        @Override
        public String toString() {
            StringBuilder b = new StringBuilder(String.format("GPU %.2fms", total));
            ms.forEach((k, v) -> b.append(String.format(" %s %.2f", k, v)));
            return b.toString();
        }

        @Override
        public void close() {
            for (GpuQueryPool p : pools) if (p != null) p.close();
        }
    }

    /** std140 상수를 차례로 적는다. */
    static final class Ubo implements AutoCloseable {
        private ByteBuffer b;

        @Override
        public void close() {
            MemoryUtil.memFree(b);
            b = null;
        }

        Ubo begin() {
            if (b == null) b = MemoryUtil.memAlloc(8192);
            b.clear();
            return this;
        }

        Ubo v(double x, double y, double z, double w) {
            b.putFloat((float) x).putFloat((float) y).putFloat((float) z).putFloat((float) w);
            return this;
        }

        Ubo i(int x, int y, int z, int w) {
            b.putInt(x).putInt(y).putInt(z).putInt(w);
            return this;
        }

        Ubo m(Matrix4fc m) {
            m.get(b.position(), b);
            b.position(b.position() + 64);
            return this;
        }

        GpuBufferSlice upload(CommandEncoder enc) {
            b.flip();
            return enc.transientMemory().uploadGpu(b, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM);
        }
    }
}
