package dev.newyear.countdown.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import dev.newyear.countdown.client.MeshGpu;
import dev.newyear.countdown.client.decor.DecorGpu;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

/** 줄조명·네온 등의 불투명 부분을 바닐라 불투명 묶음의 끝에서 함께 그린다 (유리·물 뒤에서도 보이게). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererDecorMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;submitFeatures(Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/renderer/SubmitNodeCollector;Z)V"))
    private void newyearcountdown$collectMeshes(CallbackInfo ci, @Local(argsOnly = true) CameraRenderState camera) {
        MeshGpu.begin(camera);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = "Lnet/minecraft/client/renderer/LevelRenderer;submitFeatures(Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/renderer/SubmitNodeCollector;Z)V"))
    private void newyearcountdown$uploadMeshes(CallbackInfo ci) {
        MeshGpu.upload();
    }

    @Inject(method = "executeSolid", at = @At(value = "INVOKE", shift = At.Shift.AFTER, ordinal = 0, target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V"))
    private void newyearcountdown$meshes(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
        MeshGpu.draw(pass);
    }

    @Inject(method = "executeSolid", at = @At("TAIL"))
    private void newyearcountdown$decor(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
        DecorGpu.solid(pass);
    }
}
