package dev.newyear.countdown.client.fireworks;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * 보통 품질부터 쓰는 그리기 경로. 바닐라 장면을 다 그린 뒤({@code END_MAIN}) 이 순서로 그린다.
 *
 * <ol>
 *   <li>조명(최고부터): 장면을 복사해 두고, 화면 깊이로 되살린 위치·면 방향에 불꽃 빛을 더한다. 그림자는 블록 격자 광선 추적.</li>
 *   <li>연기: 지형과 닿는 가장자리를 부드럽게(깊이를 읽어 직접 가린다).</li>
 *   <li>빛: 별·꼬리를 16비트 실수 버퍼(HDR)에 더한다. 겹쳐도 값이 잘리지 않는다.</li>
 *   <li>반사(높음부터): 반사면에 비친 별을 절반 크기 버퍼에 그린다.</li>
 *   <li>블룸: 절반 크기부터 여러 단계로 줄였다 키우며 번지게 한다.</li>
 *   <li>합성: 톤매핑해 장면에 스크린 혼합. 물 반사·하늘 물들이기도 여기서.</li>
 * </ol>
 *
 * 어느 단계든 예외가 나면 이 경로를 끄고 낮음(바닐라 묶음 그리기)으로 돌아간다.
 */
final class FwGpu {
    private static final UniformType SAMPLER = UniformType.COMBINED_IMAGE_SAMPLER;

    private static final BindGroupLayout FRAME = BindGroupLayout.builder().withUniform("FwFrame", UniformType.UNIFORM_BUFFER).build();
    private static final BindGroupLayout SCENE_DEPTH = BindGroupLayout.builder().withUniform("SceneDepth", SAMPLER).build();
    private static final BindGroupLayout LIGHT_IN = BindGroupLayout.builder()
            .withUniform("SceneDepth", SAMPLER)
            .withUniform("SceneColor", SAMPLER)
            .withUniform("Voxels", SAMPLER)
            .withUniform("LightMap", SAMPLER)
            .withUniform("WaterMask", SAMPLER)
            .build();
    private static final BindGroupLayout BLOOM_IN = BindGroupLayout.builder()
            .withUniform("InSampler", SAMPLER)
            .withUniform("FwBloom", UniformType.UNIFORM_BUFFER)
            .build();
    private static final BindGroupLayout COMPOSITE_IN = BindGroupLayout.builder()
            .withUniform("HdrSampler", SAMPLER)
            .withUniform("BloomSampler", SAMPLER)
            .withUniform("ReflSampler", SAMPLER)
            .withUniform("SceneDepth", SAMPLER)
            .withUniform("WaterMask", SAMPLER)
            .withUniform("Voxels", SAMPLER)
            .build();

    private static final BlendFunction ADD_ALL = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE);

    private static final RenderPipeline GLOW_HDR = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(ModReg.id("pipeline/firework_glow_hdr"))
                    .withVertexShader(ModReg.id("core/firework"))
                    .withFragmentShader(ModReg.id("core/firework_glow"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(Optional.of(ADD_ALL), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                    .withCull(false)
                    .build());

    /** 반사: 반사면 아래로 뒤집은 별. 지형 깊이와 비교하지 않는다(물 위인지는 합성에서 가린다). */
    private static final RenderPipeline GLOW_REFL = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(ModReg.id("pipeline/firework_glow_reflection"))
                    .withVertexShader(ModReg.id("core/firework"))
                    .withFragmentShader(ModReg.id("core/firework_glow"))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(Optional.of(ADD_ALL), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL))
                    .withCull(false)
                    .build());

    private static final RenderPipeline SMOKE_SOFT = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(ModReg.id("pipeline/firework_smoke_soft"))
                    .withVertexShader(ModReg.id("core/firework"))
                    .withFragmentShader(ModReg.id("core/firework_smoke"))
                    .withShaderDefine("SOFT")
                    .withBindGroupLayout(SCENE_DEPTH)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withCull(false)
                    .build());

    private static final RenderPipeline LIGHT = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(FRAME)
                    .withBindGroupLayout(LIGHT_IN)
                    .withLocation(ModReg.id("pipeline/firework_light"))
                    .withVertexShader(ModReg.id("core/fw_screen"))
                    .withFragmentShader(ModReg.id("core/fw_light"))
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .withColorTargetState(new ColorTargetState(Optional.of(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)),
                            GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
                    .build());

    private static final RenderPipeline BLOOM_DOWN = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(BLOOM_IN)
                    .withLocation(ModReg.id("pipeline/firework_bloom_down"))
                    .withVertexShader("core/screenquad")
                    .withFragmentShader(ModReg.id("core/fw_bloom_down"))
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL))
                    .build());

    private static final RenderPipeline BLOOM_UP = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(BLOOM_IN)
                    .withLocation(ModReg.id("pipeline/firework_bloom_up"))
                    .withVertexShader("core/screenquad")
                    .withFragmentShader(ModReg.id("core/fw_bloom_up"))
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .withColorTargetState(new ColorTargetState(Optional.of(ADD_ALL), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL))
                    .build());

    /** 스크린 혼합: 결과 = 빛 × (1 - 장면) + 장면. 알파는 그대로. */
    private static final RenderPipeline COMPOSITE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(FRAME)
                    .withBindGroupLayout(COMPOSITE_IN)
                    .withLocation(ModReg.id("pipeline/firework_composite"))
                    .withVertexShader(ModReg.id("core/fw_screen"))
                    .withFragmentShader(ModReg.id("core/fw_composite"))
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .withColorTargetState(new ColorTargetState(Optional.of(new BlendFunction(BlendFactor.ONE_MINUS_DST_COLOR, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE)),
                            GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
                    .build());

    /** 클래스를 일찍 불러 파이프라인을 자원 읽기 전에 등록한다. */
    static void init() {}

    // ------------------------------------------------------------------ 품질 단계별

    /** 블룸 단계 수 (보통 4, 높음 5, 최고·광선 추적 6). */
    private static final int[] BLOOM_LEVELS = {0, 4, 5, 6, 6};
    private static final float[] BLOOM = {0f, 0.45f, 0.5f, 0.55f, 0.55f};
    /** 조명에 쓰는 빛 수, 그림자 광선 수, 광선 최대 걸음. */
    static final int[] LIGHTS = {0, 8, 8, 10, 16};
    static final int[] SHADOW_RAYS = {0, 0, 0, 1, 4};
    private static final int[] STEPS = {0, 0, 0, 48, 96};

    private static final int VERT = 24;
    private static final int FRAME_SIZE = 64 + 16 * 7 + 16 * 16 * 2 + 16 * 4 * 2;

    // ------------------------------------------------------------------ 자원

    final FwVoxels voxels = new FwVoxels();
    final FwWater water = new FwWater();
    private TextureTarget hdr, refl, scene;
    private final TextureTarget[] mips = new TextureTarget[6];
    private int mipCount, w, h;
    private GpuTexture dummyTex;
    private GpuTextureView dummy;
    private ByteBuffer vbuf;
    private ByteBuffer ubo;
    private boolean disabled;
    private final long startNs = System.nanoTime();

    boolean disabled() {
        return disabled;
    }

    /** END_MAIN 에서 부른다: 이번 프레임에 렌더러가 모은 것을 그린다. */
    void render(FireworksRenderer r, CameraRenderState cam, int tier) {
        if (disabled) return;
        try {
            draw(r, cam, tier);
        } catch (Throwable t) {
            disabled = true;
            NewYearCountdown.LOGGER.error("[불꽃] 고급 그리기에 실패해 기본 그리기로 돌아갑니다", t);
        }
    }

    private void draw(FireworksRenderer r, CameraRenderState cam, int tier) {
        boolean lightPass = tier >= 3 && r.gpuLights > 0 && r.lightEnabled;
        boolean reflect = r.refl.quads > 0;
        if (r.glow.quads == 0 && r.smoke.quads == 0 && !reflect && !lightPass) return;

        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        if (main.getColorTexture() == null || main.getDepthTexture() == null) return;
        CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
        ensureTargets(enc, main.width, main.height, tier);
        GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        // 그리기 전에 올릴 것은 모두 올린다(그리기 묶음 안에서는 복사 명령을 쓸 수 없는 백엔드가 있다)
        boolean grid = tier >= 3 && r.lightEnabled;
        if (grid) voxels.upload(enc);
        if (tier >= 2) water.upload(enc);
        GpuBufferSlice frame = writeFrame(enc, r, cam, tier, reflect);
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms()
                .writeTransform(RenderSystem.getModelViewMatrixCopy(), new Vector4f(1f, 1f, 1f, 1f), new Vector3f(), new Matrix4f());
        GpuBufferSlice smokeV = r.smoke.quads > 0 ? upload(enc, r.smoke, r.smokeOrder()) : null;
        GpuBufferSlice glowV = r.glow.quads > 0 ? upload(enc, r.glow, null) : null;
        GpuBufferSlice reflV = reflect ? upload(enc, r.refl, null) : null;
        RenderSystem.AutoStorageIndexBuffer quadIdx = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indices = quadIdx.getBuffer(Math.max(4, Math.max(r.glow.quads, Math.max(r.smoke.quads, r.refl.quads))) * 6);
        GpuBufferSlice[] bloomDown = new GpuBufferSlice[mipCount];
        GpuBufferSlice[] bloomUp = new GpuBufferSlice[mipCount];
        int sw = w, sh = h;
        for (int i = 0; i < mipCount; i++) {
            bloomDown[i] = bloomUbo(enc, 1f / sw, 1f / sh, i == 0 ? 1f : 0f, 0f);
            sw = mips[i].width;
            sh = mips[i].height;
        }
        for (int i = mipCount - 1; i > 0; i--) bloomUp[i] = bloomUbo(enc, 1f / mips[i].width, 1f / mips[i].height, 1f, 1f);

        // 1) 조명
        if (lightPass) {
            enc.copyTextureToTexture(main.getColorTexture(), scene.getColorTexture(), 0, 0, 0, 0, 0, w, h);
            try (RenderPass p = enc.createRenderPass(() -> "newyearcountdown fireworks light", main.getColorTextureView(), Optional.empty())) {
                p.setPipeline(RenderSystem.getCompiledPipeline(LIGHT));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("FwFrame", frame);
                p.setUniform("SceneDepth", main.getDepthTextureView(), nearest);
                p.setUniform("SceneColor", scene.getColorTextureView(), nearest);
                p.setUniform("Voxels", voxels.view() != null ? voxels.view() : dummy, nearest);
                p.setUniform("LightMap", mc.gameRenderer.lightmap(), nearest);
                p.setUniform("WaterMask", water.view() != null ? water.view() : dummy, nearest);
                p.draw(3, 1, 0, 0);
            }
        }

        // 2) 연기
        if (smokeV != null) {
            try (RenderPass p = enc.createRenderPass(() -> "newyearcountdown fireworks smoke", main.getColorTextureView(), Optional.empty())) {
                p.setPipeline(RenderSystem.getCompiledPipeline(SMOKE_SOFT));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("DynamicTransforms", transform);
                p.setUniform("SceneDepth", main.getDepthTextureView(), nearest);
                quads(p, smokeV, indices, quadIdx, r.smoke.quads);
            }
        }

        // 3) 빛 → HDR
        try (RenderPass p = enc.createRenderPass(() -> "newyearcountdown fireworks glow", hdr.getColorTextureView(),
                Optional.of(new Vector4f(0f, 0f, 0f, 0f)), main.getDepthTextureView(), OptionalDouble.empty())) {
            if (glowV != null) {
                p.setPipeline(RenderSystem.getCompiledPipeline(GLOW_HDR));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("DynamicTransforms", transform);
                quads(p, glowV, indices, quadIdx, r.glow.quads);
            }
        }

        // 4) 반사
        if (reflV != null) {
            try (RenderPass p = enc.createRenderPass(() -> "newyearcountdown fireworks reflection", refl.getColorTextureView(),
                    Optional.of(new Vector4f(0f, 0f, 0f, 0f)))) {
                p.setPipeline(RenderSystem.getCompiledPipeline(GLOW_REFL));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("DynamicTransforms", transform);
                quads(p, reflV, indices, quadIdx, r.refl.quads);
            }
        }

        // 5) 블룸
        GpuTextureView src = hdr.getColorTextureView();
        for (int i = 0; i < mipCount; i++) {
            GpuTextureView s = src;
            GpuBufferSlice u = bloomDown[i];
            try (RenderPass p = enc.createRenderPass(() -> "newyearcountdown fireworks bloom down", mips[i].getColorTextureView(), Optional.empty())) {
                p.setPipeline(RenderSystem.getCompiledPipeline(BLOOM_DOWN));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("FwBloom", u);
                p.setUniform("InSampler", s, linear);
                p.draw(3, 1, 0, 0);
            }
            src = mips[i].getColorTextureView();
        }
        for (int i = mipCount - 1; i > 0; i--) {
            GpuTextureView s = mips[i].getColorTextureView();
            GpuBufferSlice u = bloomUp[i];
            try (RenderPass p = enc.createRenderPass(() -> "newyearcountdown fireworks bloom up", mips[i - 1].getColorTextureView(), Optional.empty())) {
                p.setPipeline(RenderSystem.getCompiledPipeline(BLOOM_UP));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("FwBloom", u);
                p.setUniform("InSampler", s, linear);
                p.draw(3, 1, 0, 0);
            }
        }

        // 6) 합성
        try (RenderPass p = enc.createRenderPass(() -> "newyearcountdown fireworks composite", main.getColorTextureView(), Optional.empty())) {
            p.setPipeline(RenderSystem.getCompiledPipeline(COMPOSITE));
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("FwFrame", frame);
            p.setUniform("HdrSampler", hdr.getColorTextureView(), nearest);
            p.setUniform("BloomSampler", mipCount > 0 ? mips[0].getColorTextureView() : dummy, linear);
            p.setUniform("ReflSampler", reflect && refl != null ? refl.getColorTextureView() : dummy, linear);
            p.setUniform("SceneDepth", main.getDepthTextureView(), nearest);
            p.setUniform("WaterMask", water.view() != null ? water.view() : dummy, nearest);
            p.setUniform("Voxels", voxels.view() != null && grid ? voxels.view() : dummy, nearest);
            p.draw(3, 1, 0, 0);
        }
    }

    private static void quads(RenderPass p, GpuBufferSlice vertices, GpuBuffer indices, RenderSystem.AutoStorageIndexBuffer idx, int quads) {
        p.setVertexBuffer(0, vertices);
        p.setIndexBuffer(indices, idx.type());
        p.drawIndexed(quads * 6, 1, 0, 0, 0);
    }

    // ------------------------------------------------------------------ 올리기

    /** 렌더러 버퍼(x y z u v 실수 + ARGB) → 정점 형식(위치·UV·색 RGBA 바이트). order 가 있으면 그 차례로. */
    private GpuBufferSlice upload(CommandEncoder enc, FireworksRenderer.Buf b, int[] order) {
        int quads = b.quads;
        int bytes = quads * 4 * VERT;
        if (vbuf == null || vbuf.capacity() < bytes) {
            if (vbuf != null) MemoryUtil.memFree(vbuf);
            vbuf = MemoryUtil.memAlloc(Math.max(bytes, 64 * 1024) * 3 / 2);
        }
        // 바로 메모리에 쓴다(ByteBuffer.put 은 한 번마다 경계를 검사해 수만 개면 눈에 띄게 느리다)
        long base = MemoryUtil.memAddress0(vbuf);
        long p = base;
        float[] v = b.v;
        int[] c = b.c;
        for (int qi = 0; qi < quads; qi++) {
            int q = order == null ? qi : order[qi];
            int vi = q * 4;
            for (int k = 0; k < 4; k++, vi++, p += VERT) {
                int o = vi * 5;
                MemoryUtil.memPutFloat(p, v[o]);
                MemoryUtil.memPutFloat(p + 4, v[o + 1]);
                MemoryUtil.memPutFloat(p + 8, v[o + 2]);
                MemoryUtil.memPutFloat(p + 12, v[o + 3]);
                MemoryUtil.memPutFloat(p + 16, v[o + 4]);
                int argb = c[vi];
                // 메모리 차례 R G B A
                MemoryUtil.memPutByte(p + 20, (byte) (argb >> 16));
                MemoryUtil.memPutByte(p + 21, (byte) (argb >> 8));
                MemoryUtil.memPutByte(p + 22, (byte) argb);
                MemoryUtil.memPutByte(p + 23, (byte) (argb >>> 24));
            }
        }
        vbuf.clear();
        vbuf.limit((int) (p - base));
        return enc.transientMemory().uploadGpu(vbuf, VERT, GpuBuffer.USAGE_VERTEX);
    }

    private ByteBuffer uboBuffer() {
        if (ubo == null) ubo = MemoryUtil.memAlloc(1024);
        ubo.clear();
        return ubo;
    }

    private static GpuBufferSlice uploadUbo(CommandEncoder enc, ByteBuffer data) {
        return enc.transientMemory().uploadGpu(data, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM);
    }

    private GpuBufferSlice bloomUbo(CommandEncoder enc, float x, float y, float z, float wv) {
        ByteBuffer b = uboBuffer();
        Std140Builder.intoBuffer(b).putVec4(x, y, z, wv);
        b.position(16).flip();
        return uploadUbo(enc, b);
    }

    private GpuBufferSlice writeFrame(CommandEncoder enc, FireworksRenderer r, CameraRenderState cam, int tier, boolean reflect) {
        ByteBuffer b = uboBuffer();
        Std140Builder s = Std140Builder.intoBuffer(b);
        double cx = cam.pos.x, cy = cam.pos.y, cz = cam.pos.z;
        int bx = (int) Math.floor(cx), by = (int) Math.floor(cy), bz = (int) Math.floor(cz);
        float time = (float) ((System.nanoTime() - startNs) / 1e9 % 3600.0);
        s.putMat4f(new Matrix4f(cam.viewRotationMatrix).invert());
        s.putVec4((float) (cx - bx), (float) (cy - by), (float) (cz - bz), time);
        s.putIVec4(bx, by, bz, tier);
        boolean grid = tier >= 3 && voxels.ready();
        s.putIVec4(voxels.originX(), voxels.originY(), voxels.originZ(), grid ? 1 : 0);
        s.putIVec4(water.originX(), water.originZ(), reflect ? 1 : 0, tier >= 4 && grid ? 1 : 0);
        s.putVec4((float) (water.planeY() - cy), 1f, 1f, tier >= 2 && water.active() ? 1f : 0f);
        s.putVec4(1.55f, BLOOM[tier], 0.32f, r.lightEnabled ? 1f : 0f);   // 하늘 물들이기도 '빛 효과' 설정을 따른다
        int n = r.gpuLights;
        s.putIVec4(n, r.lightEnabled ? r.gpuShadows : 0, STEPS[tier], 750);
        float[] lp = r.gpuLightPos, lc = r.gpuLightCol, sp = r.gpuShadowPos;
        for (int i = 0; i < 16; i++) s.putVec4(lp[i * 4], lp[i * 4 + 1], lp[i * 4 + 2], lp[i * 4 + 3]);
        for (int i = 0; i < 16; i++) s.putVec4(lc[i * 4], lc[i * 4 + 1], lc[i * 4 + 2], lc[i * 4 + 3]);
        for (int i = 0; i < 4; i++) s.putVec4(sp[i * 4], sp[i * 4 + 1], sp[i * 4 + 2], 0f);
        float[] pp = r.gpuShadowPrev;
        for (int i = 0; i < 4; i++) s.putVec4(pp[i * 4], pp[i * 4 + 1], pp[i * 4 + 2], pp[i * 4 + 3]);
        b.position(FRAME_SIZE).flip();
        return uploadUbo(enc, b);
    }

    // ------------------------------------------------------------------ 버퍼

    private void ensureTargets(CommandEncoder enc, int width, int height, int tier) {
        int levels = BLOOM_LEVELS[tier];
        while (levels > 1 && (width >> levels < 8 || height >> levels < 8)) levels--;
        if (width != w || height != h) {
            closeTargets();
            w = width;
            h = height;
        }
        if (hdr == null) hdr = new TextureTarget("newyearcountdown fireworks hdr", w, h, GpuFormat.RGBA16_FLOAT, null);
        if (levels != mipCount) {
            for (int i = 0; i < mips.length; i++) {
                if (mips[i] != null) mips[i].destroyBuffers();
                mips[i] = null;
            }
            for (int i = 0; i < levels; i++) {
                mips[i] = new TextureTarget("newyearcountdown fireworks bloom " + i, Math.max(1, w >> (i + 1)), Math.max(1, h >> (i + 1)), GpuFormat.RGBA16_FLOAT, null);
            }
            mipCount = levels;
        }
        if (tier >= 2 && refl == null) refl = new TextureTarget("newyearcountdown fireworks reflection", Math.max(1, w / 2), Math.max(1, h / 2), GpuFormat.RGBA16_FLOAT, null);
        if (tier >= 3 && scene == null) scene = new TextureTarget("newyearcountdown fireworks scene", w, h, GpuFormat.RGBA8_UNORM, null);
        if (dummy == null) {
            dummyTex = RenderSystem.getDevice().createTexture("newyearcountdown fireworks dummy",
                    GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_RENDER_ATTACHMENT, GpuFormat.RGBA8_UNORM, 1, 1, 1, 1);
            dummy = RenderSystem.getDevice().createTextureView(dummyTex);
            enc.clearColorTexture(dummyTex, new Vector4f(0f, 0f, 0f, 0f));
        }
    }

    private void closeTargets() {
        if (hdr != null) hdr.destroyBuffers();
        if (refl != null) refl.destroyBuffers();
        if (scene != null) scene.destroyBuffers();
        for (int i = 0; i < mips.length; i++) {
            if (mips[i] != null) mips[i].destroyBuffers();
            mips[i] = null;
        }
        hdr = refl = scene = null;
        mipCount = 0;
    }

    /** 불꽃이 한동안 없으면 큰 버퍼를 놓아 준다. */
    void release() {
        closeTargets();
        voxels.close();
        water.close();
    }

    /** 다시 쓰지 않을 때 (영상용): 작은 것까지 모두 놓는다. */
    void dispose() {
        release();
        if (dummy != null) {
            dummy.close();
            dummyTex.close();
            dummy = null;
            dummyTex = null;
        }
    }
}
