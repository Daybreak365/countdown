package dev.newyear.countdown.ai.mixin;

import dev.newyear.countdown.ai.script.WishBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 소원이 놓은 블록의 표시를 블록과 함께 지운다. */
@Mixin(Level.class)
abstract class WishLevelMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
    private void wishai$changed(BlockPos pos, BlockState state, int flags, int limit, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) WishBlocks.changed((Level) (Object) this, pos, state);
    }
}
