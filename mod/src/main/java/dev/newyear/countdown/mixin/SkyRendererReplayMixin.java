package dev.newyear.countdown.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.newyear.countdown.client.replay.ReplayExport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 하늘은 만들 때 받은 주 버퍼에 그린다. 영상 장면을 그리는 동안에는 영상 버퍼에 그려야 한다
 * (아니면 영상 카메라의 하늘이 게임 화면 위쪽을 덮어 HUD·먼 블록이 지워지고, 영상에는 하늘이 빠진다).
 */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererReplayMixin {
    @Redirect(method = "render", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.GETFIELD,
            target = "Lnet/minecraft/client/renderer/SkyRenderer;renderTarget:Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
    private RenderTarget newyearcountdown$filmTarget(SkyRenderer self) {
        return ReplayExport.inPass() ? Minecraft.getInstance().gameRenderer.mainRenderTarget() : ((SkyRendererAccessor) self).newyearcountdown$renderTarget();
    }
}
