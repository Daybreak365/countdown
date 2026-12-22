package dev.newyear.countdown.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import dev.newyear.countdown.client.decor.DecorGpu;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

/** 줄조명·네온 등의 불투명 부분을 바닐라 불투명 묶음의 끝에서 함께 그린다 (유리·물 뒤에서도 보이게). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererDecorMixin {
    @Inject(method = "executeSolid", at = @At("TAIL"))
    private void newyearcountdown$decor(CallbackInfo ci, @Local(argsOnly = true) RenderPass pass) {
        DecorGpu.solid(pass);
    }
}
