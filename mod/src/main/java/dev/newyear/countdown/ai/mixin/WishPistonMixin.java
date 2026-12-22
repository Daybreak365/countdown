package dev.newyear.countdown.ai.mixin;

import dev.newyear.countdown.ai.script.WishBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 피스톤으로 밀어 소원의 표시를 떼어 낼 수 없다. */
@Mixin(PistonBaseBlock.class)
abstract class WishPistonMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private static void wishai$stuck(BlockState state, Level level, BlockPos pos, Direction dir, boolean destroyable, Direction piston, CallbackInfoReturnable<Boolean> cir) {
        if (WishBlocks.marked(level, pos)) cir.setReturnValue(false);
    }
}
