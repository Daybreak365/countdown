package dev.newyear.countdown.mixin;

import dev.newyear.countdown.fishing.WinterRodItem;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 낚싯대는 누를 때마다 손이 내려갔다 올라오지 않는다: 챌 때와 감을 때 낚싯대가 스스로 움직인다 (FishingAnim). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
    private void newyearcountdown$keepRodUp(InteractionHand hand, CallbackInfo ci) {
        if (((LocalPlayer) (Object) this).getItemInHand(hand).getItem() instanceof WinterRodItem) ci.cancel();
    }
}
