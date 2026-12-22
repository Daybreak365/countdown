package dev.newyear.countdown.mixin;

import dev.newyear.countdown.protect.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 구역 안의 피스톤은 움직이지 않고, 밖의 피스톤은 구역의 블록을 밀거나 당기지 못한다. */
@Mixin(PistonBaseBlock.class)
abstract class PistonZoneMixin {
    @Inject(method = "checkIfExtend", at = @At("HEAD"), cancellable = true)
    private void newyear$still(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (Zones.frozen(level, pos)) ci.cancel();
    }

    @Inject(method = "moveBlocks", at = @At("HEAD"), cancellable = true)
    private void newyear$spare(Level level, BlockPos pos, Direction dir, boolean extending, CallbackInfoReturnable<Boolean> cir) {
        if (level.isClientSide()) return;
        PistonStructureResolver r = new PistonStructureResolver(level, pos, dir, extending);
        r.resolve();
        Direction to = extending ? dir : dir.getOpposite();
        boolean hit = Zones.frozen(level, pos.relative(dir));
        for (BlockPos p : r.getToPush()) hit |= Zones.frozen(level, p) || Zones.frozen(level, p.relative(to));
        for (BlockPos p : r.getToDestroy()) hit |= Zones.frozen(level, p);
        if (hit) cir.setReturnValue(false);
    }
}
