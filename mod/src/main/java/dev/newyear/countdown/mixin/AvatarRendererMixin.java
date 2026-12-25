package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.Limbs;
import dev.newyear.countdown.client.SebaePose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1인칭 손은 팔꿈치를 편 채로 그리고, 세배하는 플레이어의 이름표는 머리 높이로 내린다. 짠 시점에서 잔을 가리는 내 몸은 반투명하게 그린다. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(method = "renderHand", at = @At("HEAD"))
    private void newyearcountdown$straightArm(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin,
                                             ModelPart arm, boolean hasSleeve, CallbackInfo ci) {
        // 모델은 모든 플레이어가 함께 쓰므로, 마지막으로 그린 플레이어의 굽힘이 1인칭 손에 남지 않게 한다
        Limbs.bend(arm, 0f);
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"), require = 0)
    private void newyearcountdown$lowerNameTag(net.minecraft.world.entity.Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        if (dev.newyear.countdown.client.JjanSelf.ghost(entity)) {
            // 짠 시점에서 잔을 가리는 내 몸: 바닐라의 반투명 길로 그린다 (불투명도·순서는 LivingEntityRendererMixin)
            state.isInvisible = true;
            state.isInvisibleToPlayer = false;
        }
        if (dev.newyear.countdown.client.PhotoBoothSession.isViewing()) {   // 포토부스 촬영 시점: 사진에 이름표가 찍히지 않게
            state.nameTag = null;
            state.scoreText = null;
            return;
        }
        if (entity instanceof net.minecraft.world.entity.player.Player player) {
            dev.newyear.countdown.client.MatchPoses.extract(player, state);
            dev.newyear.countdown.client.NewspaperSeat.extract(player, state);
        }
        if (state.nameTag != null) {   // 짠: 취기 단계에 따라 이름표 색이 달라진다
            int tint = dev.newyear.countdown.client.JjanClient.nameTint(entity.getUUID());
            if (tint >= 0) state.nameTag = state.nameTag.copy().withStyle(s -> s.withColor(tint));
        }
        if (state.nameTagAttachment == null) return;
        float[] off = SebaePose.cameraOffset(entity.getUUID());
        float drop = dev.newyear.countdown.client.BlackoutPose.drop(entity.getUUID());
        if (drop > 0) state.nameTagAttachment = state.nameTagAttachment.subtract(0, drop, 0);
        if (entity instanceof net.minecraft.world.entity.player.Player seated) state.nameTagAttachment = state.nameTagAttachment.subtract(0, dev.newyear.countdown.client.NewspaperSeat.drop(seated), 0);
        if (off != null) state.nameTagAttachment = state.nameTagAttachment.subtract(0, off[0], 0);
    }

    /** 반투명한 내 몸에는 갑옷·망토·든 물건을 얹지 않는다 (그것들은 불투명해서 잔을 그대로 가린다). */
    @Inject(method = "shouldRenderLayers(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)Z", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$noLayersOnGhost(AvatarRenderState state, CallbackInfoReturnable<Boolean> cir) {
        if (dev.newyear.countdown.client.JjanSelf.isGhost(state) || dev.newyear.countdown.client.MatchPoses.armOnly(state.id)) cir.setReturnValue(false);
    }
}
