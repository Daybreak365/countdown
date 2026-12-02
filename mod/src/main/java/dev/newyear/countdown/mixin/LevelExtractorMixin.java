package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.newyear.countdown.client.JjanSelf;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 바닐라는 카메라가 몸에서 떨어지지 않았으면(1인칭) 카메라 주인을 그리지 않는다.
 * 짠 시점은 1인칭인 채로 카메라만 자리 뒤 위로 옮기므로, 그때는 앉은 내 몸도 그린다 (JjanSelf).
 */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
    @ModifyExpressionValue(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean newyearcountdown$showSeatedSelf(boolean detached) {
        return detached || JjanSelf.shown();
    }
}
