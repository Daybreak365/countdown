package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 보호 구역의 모래·자갈은 떨어지지 않는다 (블록은 남고 떨어지는 것만 생기는 복제도 막는다). */
@Mixin(FallingBlock.class)
abstract class FallingBlockZoneMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void newyear$hold(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (Zones.frozen(level, pos)) ci.cancel();
    }
}
