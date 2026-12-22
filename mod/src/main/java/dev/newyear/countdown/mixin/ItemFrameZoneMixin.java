package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 액자는 맞으면 먼저 속의 물건을 떨어뜨리므로 따로 막는다. */
@Mixin(ItemFrame.class)
abstract class ItemFrameZoneMixin {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void newyear$keep(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (Zones.protectsEntity((ItemFrame) (Object) this, source.getEntity())) cir.setReturnValue(false);
    }
}
