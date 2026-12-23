package dev.newyear.countdown.mixin;

import dev.newyear.countdown.client.BlackoutPose;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 블랙아웃으로 쓰러져 있는 동안, 큐를 잡거나 다트를 겨누는 동안은 걷거나 뛸 수 없다. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void newyearcountdown$blackout(CallbackInfo ci) {
        if (!BlackoutPose.mine() && !dev.newyear.countdown.client.MatchSession.isActive() && !dev.newyear.countdown.client.DartsClient.isAiming()) return;
        keyPresses = Input.EMPTY;
        moveVector = Vec2.ZERO;
    }
}
