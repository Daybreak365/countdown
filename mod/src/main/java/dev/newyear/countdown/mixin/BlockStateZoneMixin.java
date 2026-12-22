package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보호 구역에서는 자라고 녹고 시드는 무작위 틱이 돌지 않는다. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateZoneMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void newyear$still(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (Zones.frozen(level, pos)) ci.cancel();
    }
}
