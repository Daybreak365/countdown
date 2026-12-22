package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 보호 구역 안에서 블록이 다른 블록으로 바뀌는 모든 길의 마지막 문. */
@Mixin(Level.class)
abstract class LevelZoneMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true)
    private void newyear$guard(BlockPos pos, BlockState state, int flags, int limit, CallbackInfoReturnable<Boolean> cir) {
        if (Zones.vetoes((Level) (Object) this, pos, state)) cir.setReturnValue(false);
    }

    /** 부서지며 물건을 떨어뜨리는 길: 블록은 남고 물건만 복제되는 일이 없게 먼저 막는다. */
    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z", at = @At("HEAD"), cancellable = true)
    private void newyear$guardDestroy(BlockPos pos, boolean drop, Entity by, int limit, CallbackInfoReturnable<Boolean> cir) {
        if (Zones.vetoes((Level) (Object) this, pos, null)) cir.setReturnValue(false);
    }
}
