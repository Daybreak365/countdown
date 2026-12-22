package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 보호 구역의 그림·액자·끈 매듭은 무엇에도 떨어지지 않는다. */
@Mixin(BlockAttachedEntity.class)
abstract class BlockAttachedZoneMixin {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void newyear$keep(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (Zones.protectsEntity((BlockAttachedEntity) (Object) this, source.getEntity())) cir.setReturnValue(false);
    }
}
