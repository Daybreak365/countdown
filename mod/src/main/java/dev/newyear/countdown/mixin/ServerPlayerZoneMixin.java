package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 보호 구역 밖에서 탄 보트·수레를 기억한다. 내릴 때는 LivingEntityZoneMixin. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerZoneMixin {
    @Inject(method = "startRiding", at = @At("RETURN"))
    private void newyear$board(Entity vehicle, boolean force, boolean events, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) Zones.boarded((ServerPlayer) (Object) this, vehicle);
    }
}
