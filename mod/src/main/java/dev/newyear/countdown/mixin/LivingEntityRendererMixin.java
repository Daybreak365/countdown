package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.newyear.countdown.client.JjanSelf;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 짠 시점에서 잔을 가리는 내 몸은 반투명하게 그린다 (JjanSelf). 바닐라의 반투명 길(투명 상태를 관전자가 볼 때)은 불투명도가 15% 로 정해져 있어
 * 그 값을 바꾸고, 잔(반투명 커스텀 도형)보다 늦게 그리도록 다음 순서로 낸다. 같은 순서면 반투명 모델이 잔보다 먼저 그려져 몸 뒤의 잔이 지워진다.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

    @ModifyExpressionValue(method = SUBMIT, at = @At(value = "CONSTANT", args = "intValue=654311423"))
    private int newyearcountdown$selfAlpha(int color, @Local(argsOnly = true) LivingEntityRenderState state) {
        return JjanSelf.isGhost(state) ? JjanSelf.ghostColor() : color;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @WrapOperation(method = SUBMIT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel"
            + "(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
    private void newyearcountdown$selfAfterGlasses(SubmitNodeCollector collector, Model model, Object state, PoseStack pose, RenderType type,
                                                  int light, int overlay, int color, UvMapping uv, int outline, Operation<Void> original) {
        if (state instanceof LivingEntityRenderState s && JjanSelf.isGhost(s)) {
            collector.order(1).submitModel(model, state, pose, JjanSelf.ghostType(s, type), light, overlay, color, uv, outline);
            return;
        }
        original.call(collector, model, state, pose, type, light, overlay, color, uv, outline);
    }
}
