package dev.newyear.countdown.ai.mixin;

import dev.newyear.countdown.ai.script.WishBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 소원이 만든 철 블록으로는 철 골렘을 세우지 못한다 (잡으면 철이 나온다). */
@Mixin(CarvedPumpkinBlock.class)
abstract class WishGolemMixin {
    @Inject(method = "trySpawnGolem", at = @At("HEAD"), cancellable = true)
    private void wishai$still(Level level, BlockPos pos, CallbackInfo ci) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2)))
            if (WishBlocks.marked(level, p)) { ci.cancel(); return; }
    }
}
