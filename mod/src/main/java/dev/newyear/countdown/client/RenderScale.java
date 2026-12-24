package dev.newyear.countdown.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.client.replay.ReplayExport;
import dev.newyear.countdown.mixin.GameRendererAccessor;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * 3D 화면만 낮은 해상도로 그려 창 크기로 키운다. 글자와 메뉴(HUD·인벤토리)는 늘 원래 해상도다.
 * 화면 점이 많은 노트북(LG 그램 2560×1600)의 내장 그래픽에서는 칠할 점의 수가 곧 프레임이다: 60% 면 점이 36% 로 준다.
 */
public final class RenderScale {
    private static final RenderPipeline UPSCALE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(ModReg.id("pipeline/upscale"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(ModReg.id("core/upscale"))
            .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .build());

    private static TextureTarget small;
    private static RenderTarget window;
    private static boolean broken;

    private RenderScale() {}

    /** 클래스를 일찍 불러 파이프라인을 자원 읽기 전에 등록한다. */
    public static void init() {}

    /** 월드를 그리기 직전: 그릴 곳을 작은 화면으로 바꾼다. */
    public static void begin(GameRenderer gr) {
        window = null;
        if (ReplayExport.inPass()) return;   // 영상은 정해진 해상도로 만든다
        RenderTarget main = gr.mainRenderTarget();
        // 포토부스 사진은 줄이지 않는다
        int percent = broken || ShaderPacks.inUse() || PhotoBoothSession.isViewing() ? 100 : ClientConfig.get().renderScale;
        boolean scaled = percent < 100;
        int w = scaled ? Math.max(1, Math.round(main.width * percent / 100f)) : main.width;
        int h = scaled ? Math.max(1, Math.round(main.height * percent / 100f)) : main.height;
        GameRendererAccessor acc = (GameRendererAccessor) gr;
        try {
            if (scaled) {
                if (small == null) small = new TextureTarget("newyearcountdown scaled", w, h, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
                else if (small.width != w || small.height != h) small.resize(w, h);
            } else if (small != null) {
                small.destroyBuffers();
                small = null;
            }
            // 손의 깊이와 테두리 빛 버퍼도 같은 크기여야 한다
            RenderTarget hand = acc.newyearcountdown$hud3DTarget();
            if (hand.width != w || hand.height != h) {
                hand.resize(w, h);
                Minecraft.getInstance().levelRenderer.resize(w, h);
            }
        } catch (RuntimeException e) {
            broken = true;
            NewYearCountdown.LOGGER.error("[그리기] 3D 해상도를 낮추지 못해 원래 해상도로 그립니다", e);
            return;
        }
        if (!scaled) return;
        window = main;
        acc.newyearcountdown$setMainRenderTarget(small);
    }

    /** 월드와 손을 다 그린 뒤: 창 크기로 키운다. 그 뒤에 화면 효과와 메뉴가 원래 해상도로 그려진다. */
    public static void end(GameRenderer gr) {
        if (window == null) return;
        ((GameRendererAccessor) gr).newyearcountdown$setMainRenderTarget(window);
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "newyearcountdown upscale", window.getColorTextureView(), Optional.empty())) {
            p.setPipeline(RenderSystem.getCompiledPipeline(UPSCALE));
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("InSampler", small.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            p.draw(3, 1, 0, 0);
        } catch (RuntimeException e) {
            broken = true;
            NewYearCountdown.LOGGER.error("[그리기] 3D 화면을 키우지 못해 원래 해상도로 그립니다", e);
        }
        window = null;
    }
}
