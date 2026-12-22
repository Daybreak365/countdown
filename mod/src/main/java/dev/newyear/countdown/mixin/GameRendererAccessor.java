package dev.newyear.countdown.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 영상 만들기: 게임 화면을 다 그린 뒤 같은 프레임에 영상 장면을 화면 밖 버퍼에 한 번 더 그린다.
 * 그동안만 주 버퍼를 영상 버퍼로 바꾸고, 라이트맵·안개·전역 값을 그 장면에 맞춘다.
 */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    @Mutable
    @Accessor("mainRenderTarget")
    void newyearcountdown$setMainRenderTarget(RenderTarget target);

    @Accessor("hud3DTarget")
    RenderTarget newyearcountdown$hud3DTarget();

    @Accessor("lightmap")
    Lightmap newyearcountdown$lightmap();

    @Accessor("lightmapRenderStateExtractor")
    LightmapRenderStateExtractor newyearcountdown$lightmapExtractor();

    @Accessor("fogRenderer")
    FogRenderer newyearcountdown$fogRenderer();

    @Accessor("globalSettingsUniform")
    GlobalSettingsUniform newyearcountdown$globalSettings();

    @Accessor("renderBuffers")
    RenderBuffers newyearcountdown$renderBuffers();

    @Invoker("extractCamera")
    void newyearcountdown$extractCamera(DeltaTracker deltaTracker, float worldPartialTicks);
}
